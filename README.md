# Ticket Sales

A Spring Boot REST service for listing and reserving seats at events. Users register and log in, reserve seats, and manage their own orders. The two things it is built to get right: **two simultaneous requests for one seat can never both succeed**, and **a user can never read or change another user's orders**.

**Live:** https://ticket-sales-qv6o.onrender.com (free hosting: the first request after a period of inactivity can take up to about a minute while the instance wakes up)

## Prerequisites
- Java 21 (JDK)
- Docker (Docker Desktop), used to run PostgreSQL 16 locally
- Git Bash, or any shell that can run `bash`, to run `test.sh`
- Built with Spring Boot 4.2.0 and PostgreSQL 16. The Maven wrapper (`mvnw` / `mvnw.cmd`) is included, so Maven is not needed.

## Run it locally

```bash
git clone https://github.com/ahmadanka1/ticket-sales.git
cd ticket-sales

# 1. Start PostgreSQL 16
docker run --name ticketdb -e POSTGRES_PASSWORD=secret -e POSTGRES_DB=tickets -p 5432:5432 -d postgres:16

# 2. Create your local settings file (it is git-ignored)
cp .env.example .env

# 3. Start the service. On first start it creates the tables and indexes.
./mvnw spring-boot:run        # Mac / Linux / Git Bash
mvnw.cmd spring-boot:run      # Windows CMD / PowerShell
```

Wait for `Started TicketSalesApplication`, then in a second terminal:

```bash
# 4. Seed 5 events and 12,000 seats (run ONCE: a second run adds duplicates)
docker exec -i ticketdb psql -U postgres -d tickets < seed.sql

# 5. Refresh table statistics (needed for the index-only scan described below)
docker exec -i ticketdb psql -U postgres -d tickets -c "VACUUM ANALYZE seats;"

# 6. Call an endpoint
curl -i localhost:8080/events/1/seats/free
```

The service listens on http://localhost:8080. If port 5432 is taken, change the left side of `-p 5432:5432` and set `DATABASE_URL` accordingly.

### Environment variables

| Variable | Required | Default | Where the value comes from |
|---|---|---|---|
| `DATABASE_PASSWORD` | **Yes.** The service does not start without it. | none | Locally: `.env` (copied from `.env.example`, value `secret` for the Docker command above). In production: the Neon dashboard. |
| `DATABASE_URL` | No | `jdbc:postgresql://localhost:5432/tickets` | In production: `jdbc:postgresql://<neon-host>/<database>?sslmode=require` (no user or password inside it). |
| `DATABASE_USER` | No | `postgres` | In production: the Neon role name. |
| `PORT` | No | `8080` | Set automatically by the hosting platform. |

A local `.env` file is read automatically if it exists in the working directory. It is listed in `.gitignore` and `.dockerignore`, so no secret is committed or baked into the image.

## Try it

```bash
BASE=http://localhost:8080        # or https://ticket-sales-qv6o.onrender.com

# register (public) -> 201
curl -i -X POST $BASE/auth/register -H "Content-Type: application/json" \
  -d '{"username":"alice","password":"password123"}'

# reserve seat 6 of event 1 -> 201 {"orderId":..,"seatId":6,"username":"alice"}
curl -i -u alice:password123 -X POST $BASE/events/1/seats/6/reserve

# the same request again (a retry) -> 200 with the SAME orderId
curl -i -u alice:password123 -X POST $BASE/events/1/seats/6/reserve

# without credentials -> 401
curl -i -X POST $BASE/events/1/seats/6/reserve
```

## Data model

| Table | Columns | Constraints and indexes |
|---|---|---|
| `users` | id, username, password_hash | unique `username`; password stored as a BCrypt hash |
| `events` | id, name, starts_at | primary key |
| `seats` | id, event_id, label, status (`FREE` / `RESERVED`) | FK `event_id` → `events`; unique `(event_id, label)`; covering index `(event_id, status, label, id)` |
| `orders` | id, seat_id, owner_id, created_at | FK `seat_id` → `seats`, **unique** `seat_id`; FK `owner_id` → `users` |

`seed.sql` inserts 5 events with 2,400 seats each (12,000 seats), labelled `A-1` to `X-100`. Tables are created by Hibernate (`ddl-auto=update`).

## API reference

Authentication is **HTTP Basic** (`-u username:password`), over HTTPS in production. Every error response has the same shape and names the field at fault:

```json
{"field": "seatId", "message": "seat is already reserved"}
```

| Method | Path | Auth | Input | Success | Failures |
|---|---|---|---|---|---|
| POST | `/auth/register` | public | JSON `{"username","password"}`; username 3-50 chars of letters, digits, `_ . -`; password 8-72 chars | `201` `{"id","username"}` | `409` username taken; `400` invalid field (names it) or body missing/not JSON |
| GET | `/events/{eventId}/seats/free` | public | query `limit` (default 100, clamped to 1-500), `after` (a seat label: return only labels sorted after it) | `200` `[{"id","label","status"}]` | `404` event does not exist; `400` a numeric parameter is not a number |
| POST | `/events/{eventId}/seats/{seatId}/reserve` | required | no body | `201` `{"orderId","seatId","username"}` new order; `200` the same body when this user already holds the seat (a retry) | `409` seat reserved by another user; `404` seat does not exist for this event; `401` no or wrong credentials; `400` an id is not a number |
| GET | `/orders` | required | none | `200` list of your orders `[{"orderId","seatId","eventId","seatLabel","createdAt"}]` | `401` |
| GET | `/orders/{id}` | required | none | `200` one order | `404` no such order **for you** (another user's order also gives 404); `401`; `400` id not a number |
| DELETE | `/orders/{id}` | required | none | `204` order deleted and seat freed | `404` no such order for you; `401`; `400` id not a number |

A request to a protected route without valid credentials returns `401` with `{"field":"Authorization","message":"missing or invalid credentials"}`.

## How the key guarantees work

### Two requests cannot both get one seat
The naive version (read the seat, check it is `FREE`, set it `RESERVED`, save) has a gap: two requests can both read `FREE` before either writes. Instead the check and the write are one atomic statement:

```sql
UPDATE seats SET status = 'RESERVED' WHERE id = ? AND event_id = ? AND status = 'FREE'
```

It returns how many rows it changed. Postgres locks the row while updating, so only one of two simultaneous statements changes it (result `1`); the other changes nothing (result `0`). The seat update and the order insert run in one `@Transactional` method, so they succeed or fail together. As a second safety net, `orders.seat_id` is unique.

### The reservation is safe to retry
If a reservation succeeds but the response is lost, the client will retry. A repeat is recognised by the natural identity of the operation: **the logged-in user plus the seat**. When the conditional update changes 0 rows, the service checks whether the order for that seat belongs to the caller. If so it returns that order with `200` and creates nothing. If it belongs to someone else, the answer is `409`. No idempotency key is needed because the request already carries its own identity. An idempotency key would be the right tool for an operation with no such identity, such as a payment amount.

### A user cannot reach another user's orders
The owner of a new order comes from the credentials, never from the request body. Every order query filters by owner id in the same `WHERE` clause (`... where o.id = :id and o.owner.id = :ownerId`). Someone else's order returns `404`, not `403`, so a caller cannot learn that an order id exists. Cancelling deletes the order and frees the seat in one transaction.

## Tests

`test.sh` is a self-checking script (PASS/FAIL per check) that runs against a local instance. **It deletes all orders and frees all seats first, so it is for the local database only.** The app and the `ticketdb` container must be running.

```bash
bash test.sh      # expected: 28 passed, 0 failed
```

It checks: `401` for missing and wrong credentials; duplicate and invalid registrations; reserve, retry (same `orderId`) and conflict; unknown seat, a seat from another event and a non-numeric id; **isolation** (bob's list is empty, bob cannot read or cancel alice's order, alice's order survives, cancelling frees the seat); and two concurrent races.

Results of the two races:

```
Race 1: 20 identical concurrent requests by alice for one seat
  1 x 201, 19 x 200 (same orderId), exactly 1 order row

Race 2: alice and bob, 10 concurrent requests each, for one seat
  winner: 1 x 201 and 9 x 200;  loser: 10 x 409;  exactly 1 order row
```

## Performance

`GET /events/{id}/seats/free` runs:

```sql
select id, label, status from seats
where event_id = 1 and status = 'FREE' and label > '' order by label limit 100;
```

**Before the index** (12,000 seats, event 1 with 2,400 free; only the index from the unique constraint on `(event_id, label)` available):

```
 Sort  (cost=322.63..328.63 rows=2400 width=17) (actual time=27.154..27.663 rows=2400 loops=1)
   Sort Key: label
   ->  Bitmap Heap Scan on seats  (actual time=1.212..4.798 rows=2400 loops=1)
         Filter: ((status)::text = 'FREE'::text)
         ->  Bitmap Index Scan on ukf6963r9r4duvjjlw3rbfixovg  (actual time=1.155..1.157 rows=2400 loops=1)
 Execution Time: 28.904 ms
```

Most of the time is the Sort: rows leave the bitmap scan in no useful order. A first attempt, an index on `(event_id, status, label)`, was ignored by the planner (identical plan and cost), because the query also selects `id`, so every row would still need a table visit.

**After: covering index `(event_id, status, label, id)`**, defined with `@Index` on the entity:

```
 Index Only Scan using idx_seats_free_covering on seats  (cost=0.29..108.28 rows=2400 width=17) (actual time=1.249..7.152 rows=2400 loops=1)
   Index Cond: ((event_id = 1) AND (status = 'FREE'::text))
   Heap Fetches: 0
 Execution Time: 7.729 ms
```

The Sort is gone (the index is already in `label` order) and the table is never touched: about 29 ms down to about 8 ms. Index-only scans need the table's visibility map, which is why the run instructions include `VACUUM ANALYZE`.

**Endpoint timing, local** (laptop, Docker Postgres, all 2,400 rows returned, measured before pagination was added): 79-116 ms on the first warm requests, then 61-73 ms.

**Endpoint timing, live** (free Render instance and free Neon database, both in Frankfurt; measured with curl from Lebanon, so every figure includes the network):

| Request | Measured |
|---|---|
| Not touching the database (`GET /orders` without credentials) | 0.18-0.58 s |
| One-row query (unknown event) | 0.20-0.47 s |
| Free list, all 2,400 rows (103 KB of JSON) | 0.68-0.89 s |
| Free list, default page of 100 rows (520 bytes compressed) | 0.21-0.72 s |

About 0.2 s of every live figure is network and TLS from my location, so the live numbers are not a measurement of the query. The extra half second for 2,400 rows was payload serialisation on a small free CPU, which is why the list is paginated (`limit`, default 100, plus a keyset cursor `after`, which reuses the index order) and responses are compressed.

## Deployment

The service runs on Render (free web service, built from the `Dockerfile` on `main`) with a Neon PostgreSQL database, both in Frankfurt. The configuration is three environment variables (`DATABASE_URL`, `DATABASE_USER`, `DATABASE_PASSWORD`); `PORT` is set by Render. The Dockerfile is multi-stage: it builds the jar with the Maven wrapper, then runs it on a JRE image. Neon was seeded once from a laptop:

```bash
export PGPASSWORD='<neon password>' PGSSLMODE=require NEON_HOST=<direct (non-pooled) neon host>
docker run --rm -i -e PGPASSWORD -e PGSSLMODE postgres:16 psql -h $NEON_HOST -U <neon role> -d <database> < seed.sql
docker run --rm -e PGPASSWORD -e PGSSLMODE postgres:16 psql -h $NEON_HOST -U <neon role> -d <database> -c "VACUUM ANALYZE seats;"
```

No Render health-check path is set: the public seat endpoint returns `404` until the database is seeded.

## What I would revisit at ten times the traffic

- **Authentication cost.** HTTP Basic verifies a BCrypt hash on every request, which is deliberately CPU-heavy. I would log in once and issue short-lived tokens or sessions.
- **One small instance.** The free tier is a single, small, sleeping instance. I would run several instances behind a load balancer and size the database connection pool to match.
- **The free-seat query.** It is index-only today, but at much higher read volume I would cache it briefly per event and accept slightly stale lists, since the reservation itself is always checked atomically in the database.
- **Hot seats.** All contention for one seat serialises on one row lock, which is correct here. For very popular events I would add a short seat hold with an expiry, and a queue in front of the reservation.
- **Schema changes.** Hibernate's `ddl-auto=update` only adds things and cannot drop or rename. I would move to versioned migrations (for example Flyway) with an expand, migrate, contract process.
- **The covering index adds write cost**, since `status` is part of it and every reservation rewrites that index entry. I would measure it under load.
- **Abuse protection.** There is no rate limiting on login or registration.

## Limits: what it does not do, and what is known to be weak

- **No rate limiting or lockout**, so Basic-auth logins can be guessed repeatedly.
- **No email verification, password reset, logout or token expiry.** Basic credentials are sent with every request, so it must only be used over HTTPS (the hosted URL is).
- **Usernames are case-sensitive**: `Alice` and `alice` are different accounts. Password rules are length-only.
- **Events and seats come only from `seed.sql`.** There are no endpoints to create them, and no seat holds or expiry.
- **Labels sort as text** (`A-1, A-10, A-100, A-11, ...`), and the `after` cursor follows the same order.
- **`limit` outside 1-500 is clamped, not rejected.**
- **`seed.sql` is not repeatable**: running it twice inserts the events and seats again.
- **Hibernate manages the schema** (see above); a column dropped from an entity stays in an existing database.
- **`test.sh` runs against a local database only.** There are no unit tests, and the live deployment was checked with the same curl sequence by hand.
- **Cold starts.** On the free tiers both the app and the database sleep when idle, so the first request can be slow.
- **The local development password `secret`** (a throwaway Docker container) appears in early commits. It protected nothing real, and no credentials for the hosted database were ever committed.