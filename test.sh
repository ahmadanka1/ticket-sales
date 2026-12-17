#!/bin/bash
H='Content-Type: application/json'
B=localhost:8080
DB="docker exec -i ticketdb psql -U postgres -d tickets -P pager=off -t -A"
code() { curl -s -o /dev/null -w "%{http_code}" "$@"; }
reserve() { code -X POST "$B/events/$1/seats/$2/reserve" -H "$H" -d "$3"; }

# wait for the app, then reset the data
curl -s -o /dev/null --retry 10 --retry-connrefused --retry-delay 1 $B/events/1/seats/free \
  || { echo "app not reachable on 8080"; exit 1; }
$DB -c "delete from orders; update seats set status='FREE';" > /dev/null

echo "reserve seat 6 (expect 201):     $(reserve 1 6 '{"customer":"alice"}')"
echo "same seat again (expect 409):    $(reserve 1 6 '{"customer":"bob"}')"
echo "unknown seat (expect 404):       $(reserve 1 999999 '{"customer":"x"}')"
echo "seat of another event (404):     $(reserve 2 1 '{"customer":"x"}')"
echo "empty customer (expect 400):     $(reserve 1 11 '{"customer":""}')"
echo "no body (expect 400):            $(code -X POST $B/events/1/seats/11/reserve -H "$H")"
echo "bad seat id (expect 400):        $(reserve 1 abc '{"customer":"x"}')"
echo "seat 6 still in free list (0):   $(curl -s $B/events/1/seats/free | grep -o '"id":6,' | wc -l)"
echo "orders for seat 6 (expect 1):    $($DB -c 'select count(*) from orders where seat_id = 6;')"

echo
echo "--- race: 20 concurrent requests for seat 1 ---"
( for i in $(seq 1 20); do
    curl -s -o /dev/null -w "%{http_code}\n" -X POST "$B/events/1/seats/1/reserve" \
      -H "$H" -d "{\"customer\":\"user$i\"}" &
  done; wait ) | sort | uniq -c
echo "orders for seat 1 (expect 1):    $($DB -c 'select count(*) from orders where seat_id = 1;')"