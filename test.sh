#!/bin/bash
B=localhost:8080
H='Content-Type: application/json'
A='alice:password123'
BO='bob:password456'
DB="docker exec -i ticketdb psql -U postgres -d tickets -P pager=off -t -A"
PASS=0; FAIL=0

code() { curl -s -o /dev/null -w "%{http_code}" "$@"; }
check() {   # name, expected, actual
  if [ "$2" == "$3" ]; then PASS=$((PASS+1)); echo "PASS  $1"
  else FAIL=$((FAIL+1)); echo "FAIL  $1 (expected $2, got $3)"; fi
}
reserve() { code -u "$1" -X POST "$B/events/$2/seats/$3/reserve"; }   # user, event, seat

# --- setup: wait for the app, reset orders and seats, make sure both users exist
curl -s -o /dev/null --retry 10 --retry-connrefused --retry-delay 1 $B/events/1/seats/free \
  || { echo "app not reachable on 8080"; exit 1; }
$DB -c "delete from orders; update seats set status='FREE';" > /dev/null
code -X POST $B/auth/register -H "$H" -d '{"username":"alice","password":"password123"}' > /dev/null
code -X POST $B/auth/register -H "$H" -d '{"username":"bob","password":"password456"}' > /dev/null

echo "== accounts and 401"
check "register duplicate username"        409 "$(code -X POST $B/auth/register -H "$H" -d '{"username":"alice","password":"password123"}')"
check "register short password"            400 "$(code -X POST $B/auth/register -H "$H" -d '{"username":"carol","password":"short"}')"
check "reserve without credentials"        401 "$(code -X POST $B/events/1/seats/6/reserve)"
check "reserve with wrong password"        401 "$(reserve alice:wrongpass 1 6)"
check "list orders without credentials"    401 "$(code $B/orders)"
check "free seats are public"              200 "$(code $B/events/1/seats/free)"

echo "== reserve, retry, conflict"
OUT=$(curl -s -w "\n%{http_code}" -u $A -X POST $B/events/1/seats/6/reserve)
S1=$(echo "$OUT" | tail -n1); OID=$(echo "$OUT" | head -n1 | grep -o '"orderId":[0-9]*' | grep -o '[0-9]*')
OUT=$(curl -s -w "\n%{http_code}" -u $A -X POST $B/events/1/seats/6/reserve)
S2=$(echo "$OUT" | tail -n1); OID2=$(echo "$OUT" | head -n1 | grep -o '"orderId":[0-9]*' | grep -o '[0-9]*')
check "first reserve"                      201 "$S1"
check "retry by same user"                 200 "$S2"
check "retry returns the same orderId"     "$OID" "$OID2"
check "other user gets conflict"           409 "$(reserve $BO 1 6)"
check "one order row for the seat"         1   "$($DB -c 'select count(*) from orders where seat_id = 6;')"
check "unknown seat"                       404 "$(reserve $A 1 999999)"
check "seat of another event"              404 "$(reserve $A 2 1)"
check "non-numeric seat id"                400 "$(reserve $A 1 abc)"

echo "== isolation between users (order $OID belongs to alice)"
check "bob's order list is empty"          "[]" "$(curl -s -u $BO $B/orders)"
check "bob cannot read alice's order"      404 "$(code -u $BO $B/orders/$OID)"
check "bob cannot cancel alice's order"    404 "$(code -u $BO -X DELETE $B/orders/$OID)"
check "alice's order survived"             200 "$(code -u $A $B/orders/$OID)"
check "alice cancels her order"            204 "$(code -u $A -X DELETE $B/orders/$OID)"
check "seat is free again"                 1   "$(curl -s $B/events/1/seats/free?limit=500 | grep -o '"id":6,' | wc -l | tr -d ' ')"
check "cancelled order is gone"            404 "$(code -u $A $B/orders/$OID)"

echo "== race 1: 20 identical concurrent requests by alice for seat 11"
RACE1=$( for i in $(seq 1 20); do
  curl -s -o /dev/null -w "%{http_code}\n" -u $A -X POST $B/events/1/seats/11/reserve &
done; wait )
echo "$RACE1" | sort | uniq -c
check "exactly one 201"                    1   "$(echo "$RACE1" | grep -c '^201$')"
check "nineteen 200 (retries)"             19  "$(echo "$RACE1" | grep -c '^200$')"
check "one order row for seat 11"          1   "$($DB -c 'select count(*) from orders where seat_id = 11;')"

echo "== race 2: alice and bob, 10 concurrent requests each, for seat 16"
RACE2=$( for i in $(seq 1 10); do
  curl -s -o /dev/null -w "alice %{http_code}\n" -u $A -X POST $B/events/1/seats/16/reserve &
  curl -s -o /dev/null -w "bob %{http_code}\n"   -u $BO -X POST $B/events/1/seats/16/reserve &
done; wait )
echo "$RACE2" | sort | uniq -c
check "exactly one 201 in total"           1   "$(echo "$RACE2" | grep -c ' 201$')"
check "ten conflicts (all of the loser)"   10  "$(echo "$RACE2" | grep -c ' 409$')"
check "nine retries of the winner"         9   "$(echo "$RACE2" | grep -c ' 200$')"
check "one order row for seat 16"          1   "$($DB -c 'select count(*) from orders where seat_id = 16;')"

echo
echo "$PASS passed, $FAIL failed"
[ "$FAIL" -eq 0 ]