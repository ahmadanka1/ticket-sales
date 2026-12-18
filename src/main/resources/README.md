# Ticket Sales

A small Spring Boot service for listing and reserving seats at events. The main point of the project is that **two simultaneous requests for the same seat cannot both succeed**, which is enforced by the database and demonstrated below.

## Requirements
- Java 21 (JDK)
- Docker (to run PostgreSQL 16)
- Built with Spring Boot 4.2.0. The Maven wrapper (`mvnw` / `mvnw.cmd`) is included, so Maven is not needed separately.
- Git Bash, or any shell that can run `bash`, to run `test.sh`

## Run locally

```bash
git clone https://github.com/ahmadanka1/ticket-sales.git
cd ticket-sales

# 1. Start PostgreSQL (Docker Desktop must be running)
docker run --name ticketdb -e POSTGRES_PASSWORD=secret -e POSTGRES_DB=tickets -p 5432:5432 -d postgres:16

# 2. Start the service. On first start it creates the tables and indexes.
./mvnw spring-boot:run        # Mac / Linux / Git Bash
mvnw.cmd spring-boot:run      # Windows CMD / PowerShell
```

Wait for `Started TicketSalesApplication`, then in a second terminal:

```bash
# 3. Seed 5 events and 12,000 seats (run this ONCE, a second run adds duplicates)
docker exec -i ticketdb psql -U postgres -d tickets < seed.sql

# 4. Refresh table statistics (needed for the index-only scan shown below)
docker exec -i ticketdb psql -U postgres -d tickets -c "VACUUM ANALYZE seats;"

# 5. Check it works
curl -i localhost:8080/events/1/seats/free
```

The service listens on **http://localhost:8080**. Database settings are in `src/main/resources/application.properties`. They point at `localhost:5432`, database `tickets`, user `postgres`, password `secret`. No environment variables are needed. If port 5432 is taken, change the left side of `-p 5432:5432` and the port in `application.properties`.

To stop or restart the database later: `docker stop ticketdb` / `docker start ticketdb`. Data persists until the container is removed.

## Data model

Three related tables, created from the JPA entities:

| Table | Columns | Constraints |
|---|---|---|
| `events` | id, name, starts_at | primary key |
| `seats` | id, event_id, label, status (`FREE` / `RESERVED`) | FK `event_id` → `events(id)`; unique `(event_id, label)` |
| `orders` | id, seat_id, customer, created_at | FK `seat_id` → `seats(id)`; **unique `seat_id`** |

`seed.sql` inserts 5 events with 2,400 seats each, **12,000 seats in total**, with labels `A-1` to `X-100`.

## Endpoints

| Method | Path | Body | Success | Failures |
|---|---|---|---|---|
| GET | `/events/{eventId}/seats/free` | none | `200` list of free seats `[{"id","label","status"}]` | `404` event does not exist; `400` eventId is not a number |
| POST | `/events/{eventId}/seats/{seatId}/reserve` | `{"customer": "alice"}` | `201` `{"orderId","seatId","customer"}` | `409` seat already reserved; `404` seat does not exist for this event; `400` customer empty or longer than 100 characters; `400` body missing or not valid JSON; `400` an id is not a number |

Every error response has the same shape, naming the field at fault:
```json
{"field": "seatId", "message": "seat is already reserved"}
```

## Listing free seats: performance

The query behind `GET /events/{eventId}/seats/free`:

```sql
select id, label, status from seats
where event_id = 1 and status = 'FREE' order by label;
```

**Before: no index added for this query** (12,000 seats; it could only use the index from the unique constraint on `(event_id, label)`):

```
 Sort  (cost=322.63..328.63 rows=2400 width=17) (actual time=27.154..27.663 rows=2400 loops=1)
   Sort Key: label
   Sort Method: quicksort  Memory: 209kB
   ->  Bitmap Heap Scan on seats  (cost=62.88..187.88 rows=2400 width=17) (actual time=1.212..4.798 rows=2400 loops=1)
         Recheck Cond: (event_id = 1)
         Filter: ((status)::text = 'FREE'::text)
         Heap Blocks: exact=89
         ->  Bitmap Index Scan on ukf6963r9r4duvjjlw3rbfixovg  (cost=0.00..62.28 rows=2400 width=0) (actual time=1.155..1.157 rows=2400 loops=1)
               Index Cond: (event_id = 1)
 Planning Time: 3.691 ms
 Execution Time: 28.904 ms
```
Most of the time goes to the **Sort**: rows come out of the bitmap scan in no useful order.

**First attempt, which did not help.** An index on `(event_id, status, label)` was ignored by the planner. The plan and cost estimates (322.63) were identical to the above. The query also selects `id`, so Postgres would have had to read the table for every row, and it judged sorting cheaper.

**After: covering index `(event_id, status, label, id)`**, defined on the `Seat` entity with `@Index` and created by Hibernate at startup:

```
 Index Only Scan using idx_seats_free_covering on seats  (cost=0.29..108.28 rows=2400 width=17) (actual time=1.249..7.152 rows=2400 loops=1)
   Index Cond: ((event_id = 1) AND (status = 'FREE'::text))
   Heap Fetches: 0
 Planning Time: 2.491 ms
 Execution Time: 7.729 ms
```
The Sort node is gone, because the index already returns rows in `label` order, and `Heap Fetches: 0` means the table is never touched. Execution time went from about 29 ms to about 8 ms. (The index-only scan needs the table's visibility map, which is why step 4 above runs `VACUUM ANALYZE`.)

**Endpoint response time** (`curl -w "%{time_total}"`, laptop, local Docker Postgres, 2,400 rows returned as JSON):

| Request | Time |
|---|---|
| 1st after startup (JVM and connection warm-up) | 2.26 s |
| 2nd | 72.7 ms |
| 3rd | 61.5 ms |
| 4th | 60.8 ms |

After warm-up the endpoint stays well under 200 ms. The very first request after a restart is slow.

## Reserving a seat: how the race is prevented

The naive approach is: read the seat, check that it is `FREE`, set it to `RESERVED`, save. Two requests can both read `FREE` before either writes, and both then succeed.

Instead, the check and the write are **one atomic SQL statement**:

```sql
UPDATE seats SET status = 'RESERVED'
WHERE id = ? AND event_id = ? AND status = 'FREE'
```

The statement returns the number of rows it changed. Postgres locks the row while updating it, so when two requests arrive together, only one update changes the row (result `1`); the other changes nothing (result `0`) and the service answers `409`. The seat update and the order insert run in a single `@Transactional` method, so they succeed or fail together. As a second safety net, `orders.seat_id` is unique, so the database would refuse a second order for the same seat even if the code had a bug.

### Demonstration

`test.sh` resets the data and then fires **20 concurrent reservations for seat 1**. The commands it runs:

```bash
( for i in $(seq 1 20); do
    curl -s -o /dev/null -w "%{http_code}\n" -X POST localhost:8080/events/1/seats/1/reserve \
      -H "Content-Type: application/json" -d "{\"customer\":\"user$i\"}" &
  done; wait ) | sort | uniq -c

docker exec -i ticketdb psql -U postgres -d tickets -c "select count(*) from orders where seat_id = 1;"
```

What came back:

```
      1 201
     19 409
orders for seat 1 (expect 1):    1
```

Exactly one request won, 19 were rejected with `409`, and the database holds one order for the seat.

Run it yourself (the app and the `ticketdb` container must be running; the script deletes all orders and marks every seat `FREE` first):

```bash
bash test.sh
```

It also checks the other cases: `201` for a normal reservation, `409` for a taken seat, `404` for an unknown seat and for a seat that belongs to another event, `400` for an empty customer, a missing body and a non-numeric id, and that a reserved seat disappears from the free list.

## Limits

What this service does not do, and what is known to be weak:
- **No authentication.** Anyone can list seats and reserve any seat. `customer` is just a free-text name.
- **Retries are not idempotent.** If a reservation succeeds but the response is lost, repeating the same request returns `409` rather than the original order. It is safe (no double booking) but not friendly. An idempotency key would fix it.
- **No cancel or release endpoint.** A reserved seat stays reserved. There are also no endpoints to create events or seats; data comes only from `seed.sql`.
- **No pagination.** The free-seat list returns every free seat for the event (2,400 in the seed).
- **Labels sort as text,** so the order is `A-1, A-10, A-100, A-11...`.
- **`seed.sql` is not repeatable.** Running it twice inserts the events and seats again.
- **Schema is managed by Hibernate (`ddl-auto=update`),** not by migrations. It only adds things and never removes them. The old index had to be dropped by hand when it was replaced.
- **The covering index adds write cost.** Every reservation updates `status`, which is part of the index, so the index entry is rewritten too. That is acceptable at this size, but I would measure it before scaling up.
- **The database password is in `application.properties`.** That is fine for a local Docker container but must come from the environment in any real deployment.
- **No automated tests.** Behaviour is checked by `test.sh` against a running instance.
- **Timings are from one laptop** and will vary on other machines.