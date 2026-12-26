# Architecture

Ride Finder is a **modular monolith**: one Spring Boot application split into feature packages that talk through services and events. The React frontend is a separate single-page app.

```
browser ──HTTPS──▶ nginx / Vite ──/api──▶ Spring Boot ──JDBC──▶ PostgreSQL + PostGIS
                                  └─/ws──▶ (STOMP)        └────▶ Redis (rate limits, optional)
                                                           └────▶ OSRM, Nominatim, Resend (optional, with fallbacks)
```

## Backend modules (`com.ridefinder.*`)

| Package | Responsibility |
|---|---|
| `auth` | Registration (domain allow-list), email verification, login, refresh-token rotation, password reset/change |
| `security` | JWT filter, per-request account checks, rate limiting, `@CurrentUser` |
| `users` | Profiles, preferences, emergency contacts, avatars |
| `rides` | Ride lifecycle: create, edit, cancel, start, complete; visibility rules; browse |
| `requests` | Join requests and participants; concurrency-safe seat allocation |
| `matching` | Route-overlap search, scoring and explanations |
| `fares` | Distance-based fare split |
| `chat` | Ride group chat over STOMP and REST; membership checks on SUBSCRIBE and SEND |
| `notifications` | Idempotent in-app notifications, WebSocket push, email fan-out |
| `savedroutes` | Saved routes and ride alerts (event listener plus a 10-minute sweep) |
| `reviews` | Post-ride ratings and moderation |
| `safety` | Reports, blocks, trip-share links |
| `admin` | Dashboard stats, moderation, audit log |
| `places` | Curated places, Nominatim search, route preview |
| `routing` | `RoutingProvider` interface: OSRM implementation, estimate fallback, caching and back-off |
| `email` | Outbox table and sender (Resend or log), sent after the transaction commits |
| `dev` | Development seed data and outbox reader (never active in `prod`) |

## Data model

The tables come from Flyway `V1__init_schema.sql`:

- `users`, `user_preferences`, `emergency_contacts`
- `refresh_tokens` (SHA-256 hashes only, grouped in families), `verification_tokens` (hashed), `email_outbox`
- `rides`:
  - `origin_point` and `destination_point` are `geometry(Point, 4326)`; `route` is `geometry(LineString, 4326)`, with GiST indexes.
  - The `version` column supports optimistic locking.
  - `chk_rides_seats` guarantees `0 ≤ seats_available ≤ total_seats`.
- `ride_requests`: pickup and drop-off points plus their fractional positions along the route.
  - A partial unique index allows one active request per rider per ride.
  - A check guarantees drop-off comes after pickup.
- `ride_participants`: a partial unique index allows one active seat per rider per ride.
- `messages`; `notifications` (partial unique `(user_id, dedupe_key)`)
- `saved_routes` (day bitmask, time window); `reviews` (unique per ride, reviewer and reviewee; no self-review)
- `reports`, `blocked_users`, `trip_shares` (hashed tokens), `admin_audit_logs`

## Key flows

### Publishing a ride
1. Validation:
   - departure is between 5 minutes and 60 days ahead;
   - seats are between 1 and 7;
   - a women-only ride must have a woman host;
   - the host has no other ride within ±60 minutes.
2. The route is computed by the routing provider and stored as a PostGIS line.
3. After commit, `RidePublishedEvent` triggers saved-route alerts asynchronously.

### Joining a ride
1. **Request.** The ride row is locked. The server recomputes where the rider's pickup and drop-off fall on the route; client values are never trusted. Eligibility is checked (status, seats, women-only, blocks, duplicates). The host is notified.
2. **Accept.**
   - The ride row is locked first (`SELECT … FOR UPDATE`), then the request.
   - Status and seats are re-checked, a participant row is inserted, and the seat count decrements.
   - At zero seats the ride becomes `FULL`.
   - The CHECK constraint and unique indexes are a second line of defence.
3. **Leave or withdraw.** The seat is restored, a `FULL` ride reopens, and the cancellation is counted for reliability.

### Chat
- **CONNECT.** The STOMP CONNECT frame carries `Authorization: Bearer …`. The interceptor validates it and requires a verified account.
- **SUBSCRIBE** to `/topic/rides/{id}` and **SEND** to `/app/rides/{id}/messages` are each re-authorised against the database: the user must be the host or a confirmed participant.
- **System messages** (joined, left, cancelled) are posted by the services.

### Notifications
- `NotificationService.notify` inserts with `ON CONFLICT DO NOTHING` on a dedupe key, so alerts and reminders are idempotent.
- After commit it pushes to `/user/queue/notifications` and, if the user's preferences allow, queues an email.

### Scheduled ride lifecycle (`RideLifecycleJobs`)

- **Departure reminders**, every minute. The host and confirmed riders get one reminder when the ride is 15–60 minutes away (in-app and email, subject to preferences) and one when it is under 15 minutes away (in-app). The windows don't overlap, so a late run sends only the 15-minute reminder. Notification dedupe keys (`REMINDER_60:{ride}`, `REMINDER_15:{ride}`) make reruns harmless. Rides with nobody aboard get no reminder.
- **Stale-ride expiry**, every 15 minutes. Open or full rides more than `RIDE_EXPIRE_AFTER` (6 h) past departure are closed:
  - Nobody joined: the ride is cancelled with reason "Expired", the host is notified, and this doesn't count against the host's reliability.
  - Confirmed riders: the ride is completed so members can review each other.
  - In both cases, pending requests are rejected and the requesters notified.
  - Rides left `IN_PROGRESS` more than 12 h past departure are completed.
- Each ride is handled in its own transaction under the row lock, re-checking its state, so host actions and overlapping runs are safe. Set `JOBS_ENABLED=false` on all but one instance when scaling out.

## Frontend

- **Routing and data.** React Router with lazy-loaded pages. TanStack Query handles server state; mutations invalidate the affected queries.
- **Auth.**
  - The access token lives in memory only, never in `localStorage`.
  - On load, and on any 401, the client makes a single-flight `POST /auth/refresh` with the HttpOnly cookie.
  - The cookie is scoped to `/api/v1/auth` and `SameSite=Strict`, and refresh requires an `X-Requested-With` header.
- **Realtime.** One shared STOMP connection per tab (`src/lib/realtime.ts`) carries chat and notifications, with polling as a fallback.
- **Maps.** Leaflet with OpenStreetMap tiles. Routes are drawn from the backend's polylines.
- **Design.** Tokens live in `src/index.css`: navy "ink", warm "paper" and an electric lime "signal" accent. Display type is Bricolage Grotesque; body type is Inter. There is a mobile bottom navigation.
