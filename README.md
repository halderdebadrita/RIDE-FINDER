# Ride Finder

Ride Finder is a ride cost-sharing app for students of SRM Institute of Science and Technology, Kattankulathur. Students post trips they are already taking, and other students whose routes overlap can ask to join and split the fare by distance.

It is not a taxi service. Hosts share costs for journeys they would make anyway.

## What it does

- **SRM-only accounts.** Sign-up requires an `@srmist.edu.in` email (configurable) and email verification.
- **Route-overlap matching.** A search for Estancia → Guindy at 6:25 PM finds a Potheri → Airport ride at 6:10 PM:
  - PostGIS proximity search over the stored route polylines.
  - Pickup and drop-off positions along the route.
  - Time windows, the detour to each rider's doorstep, and weighted scoring that can be configured.
  - A plain-language reason shown for every match.
- **Join workflow.** Rider requests → host accepts or declines → seat is allocated. Seat allocation is safe under concurrent accepts (row locks plus database constraints).
- **Distance-based fare split.** Each stretch of the route is shared by whoever is on board for it. Rounding uses the largest remainder, so shares always add up to the fare.
- **Group chat per ride.** Live over WebSocket (STOMP), with a REST fallback. Only the host and confirmed riders can read or post, and the server checks this.
- **Safety:**
  - Women-only rides, enforced by the backend.
  - Revocable, time-limited trip-share links. These are not live GPS.
  - Reports, blocking and emergency contacts.
  - Admin moderation with an audit log.
- **Ratings and reviews** after completed rides. Only travellers on that ride can review each other, once each.
- **Saved routes with alerts.** In-app and email notifications when a matching ride is posted.
- **Admin dashboard.** Usage statistics, user moderation (suspend, ban, reinstate, verify), report queue, ride and review moderation.

## Stack

| Layer | Technology |
|---|---|
| Backend | Java 21, Spring Boot 3.5, Spring Security (JWT access tokens + rotating HttpOnly refresh cookie), Spring Data JPA / Hibernate Spatial, Flyway, WebSocket/STOMP, Bean Validation, MapStruct, Lombok, Actuator, springdoc-openapi |
| Database | PostgreSQL 16+ with PostGIS 3 |
| Cache / rate limits | In-memory by default, Redis in Docker/production |
| Routing | OSRM (swappable `RoutingProvider`) with an offline estimate fallback |
| Places | Curated SRM/Chennai places plus OpenStreetMap Nominatim search |
| Email | Resend (optional). Logged to the console and outbox otherwise |
| Frontend | React 19, TypeScript, Vite, Tailwind CSS 4, TanStack Query, React Router, Leaflet + OpenStreetMap, Zod, Lucide, STOMP.js |
| Tests | JUnit 5, Spring Boot Test, Testcontainers / PostGIS; Vitest + React Testing Library |
| Delivery | Docker, Docker Compose, GitHub Actions |

## Quick start (Docker)

```bash
cp .env.example .env          # set JWT_SECRET to a long random value
docker compose up --build
```

- App: http://localhost:8081
- API docs: http://localhost:8080/swagger-ui.html

Development data is seeded on first start: 8 fictional students, with password `RideFinder@123`. For example `aarav.menon@srmist.edu.in` (host of a Potheri → Airport ride), `karthik.raj@srmist.edu.in`, and `admin@srmist.edu.in` (admin).

## Quick start (without Docker)

You need:
- Java 21
- Maven 3.9+
- Node 20+
- PostgreSQL 16+ with PostGIS, on port 5433

See [DEVELOPMENT.md](DEVELOPMENT.md) for details.

```powershell
./scripts/db.ps1 init        # once
./scripts/db.ps1 start
./scripts/backend.ps1        # http://localhost:8080
./scripts/frontend.ps1       # http://localhost:5173
```

On Windows, PowerShell may block local scripts. Run them like this:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\db.ps1 start
```

Alternatively, allow local scripts once with `Set-ExecutionPolicy -Scope CurrentUser RemoteSigned`.

## Repository layout

```
backend/          Spring Boot modular monolith (auth, users, rides, requests, matching, fares, chat,
                  notifications, savedroutes, reviews, safety, admin, places, routing, email)
frontend/         React + Vite single-page app
infrastructure/   Database init scripts used by Docker Compose
docs/             Architecture, matching, security and API notes
scripts/          Local helper scripts (PowerShell) and the end-to-end scenario runner
docker-compose.yml
DEVELOPMENT.md    Setup, configuration, testing and troubleshooting
TODO.md           Known gaps and next steps
```

## Documentation

- [docs/architecture.md](docs/architecture.md): modules, data model and request flows
- [docs/matching.md](docs/matching.md): how route-overlap matching and fare splitting work
- [docs/security.md](docs/security.md): authentication, authorisation and privacy decisions
- [docs/api.md](docs/api.md): endpoint overview (full OpenAPI at `/swagger-ui.html`)
