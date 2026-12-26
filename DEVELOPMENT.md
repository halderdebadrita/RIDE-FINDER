# Development guide

## Prerequisites

| Tool | Version | Notes |
|---|---|---|
| Java | 21 | Newer JDKs compile, but the project targets 21 |
| Maven | 3.9+ | |
| Node.js | 20+ (22 recommended) | |
| PostgreSQL | 16+ with PostGIS 3 | Port 5433 by default |
| Docker | optional | Runs the full stack. Testcontainers uses it when it's available |

The PowerShell scripts in `scripts/` use portable copies in a git-ignored `.tools/` folder when one exists:
- `.tools/jdk-21*`
- `.tools/maven`
- `.tools/pgsql`
- `.tools/m2` (Maven repository)

Otherwise they use whatever is on `PATH`.

## Running locally without Docker

```powershell
./scripts/db.ps1 init      # first time only: cluster on :5433, role ridefinder/ridefinder, DBs ridefinder + ridefinder_test
./scripts/db.ps1 start
./scripts/backend.ps1      # builds and runs with the "local" profile on :8080
./scripts/frontend.ps1     # Vite dev server on :5173, proxies /api and /ws to :8080
```

On Windows, PowerShell may block local scripts. Run them like this:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\db.ps1 start
```

Alternatively, allow local scripts once with `Set-ExecutionPolicy -Scope CurrentUser RemoteSigned`.

The `local` profile:
- disables Redis and uses in-memory rate limiting;
- logs emails instead of sending them;
- exposes `GET /api/v1/dev/outbox?email=…` so you can read verification and reset links;
- seeds development data on an empty database.

### Seeded accounts (development only)

All use the password `RideFinder@123`. They are fictional people with fictional data.

| Email | Notes |
|---|---|
| admin@srmist.edu.in | Admin |
| aarav.menon@srmist.edu.in | Hosts Potheri → Airport, departing at 18:10 the day after seeding |
| diya.krishnan@srmist.edu.in | Woman; hosts a women-only SRM → Central ride |
| rohan.iyer@srmist.edu.in | SRM-verified; has a completed ride with reviews |
| meera.shankar@srmist.edu.in | Woman; has a saved route |
| karthik.raj@srmist.edu.in | Has an "Airport runs" saved route |
| ananya.das@srmist.edu.in | Woman |
| vikram.nair@srmist.edu.in | Hosts SRM → Velachery |

Seeding runs only when the `users` table is empty. To reseed, drop and recreate the database. Flyway rebuilds the schema on the next start.

## Configuration

All settings live in `backend/src/main/resources/application.yml` and can be overridden with environment variables. See [`.env.example`](.env.example).

| Variable | Default | Purpose |
|---|---|---|
| `JWT_SECRET` | dev placeholder | HS256 key, at least 32 bytes. **Required in `prod`** |
| `ALLOWED_EMAIL_DOMAINS` | `srmist.edu.in` | Comma-separated domains allowed to register |
| `BOOTSTRAP_ADMIN_EMAILS` | empty | Emails that get the ADMIN role on registration |
| `REFRESH_COOKIE_SECURE` | `false` (`true` in prod) | Set the Secure flag on the refresh cookie |
| `EMAIL_PROVIDER` | `log` | `log` or `resend` |
| `RESEND_API_KEY` | empty | Needed only when `EMAIL_PROVIDER=resend` |
| `ROUTING_PROVIDER` | `osrm` | `osrm` or `estimate` |
| `OSRM_BASE_URL` | public demo server | Self-host OSRM for real traffic |
| `GEOCODING_ENABLED` | `true` | Nominatim place search. Curated places work without it |
| `RATE_LIMIT_BACKEND` | `memory` | `memory` or `redis` |
| `JOBS_ENABLED` | `true` | Scheduled departure reminders (60 and 15 min) and stale-ride expiry. If you run several backend instances, enable it on one only |
| `RIDE_EXPIRE_AFTER` | `PT6H` | How long after departure an open or full ride is closed: cancelled as expired if nobody joined, otherwise completed |
| `RIDE_CLOSE_IN_PROGRESS_AFTER` | `PT12H` | How long after departure a started ride is completed automatically |
| `DEV_SEED` / `DEV_OUTBOX` | `true` | Must be `false` anywhere public. `prod` forces seed off and the outbox controller is excluded there |

Matching weights and thresholds are under `app.matching` in `application.yml`.

Profiles:
- `local`: the default
- `docker`: used by Compose
- `test`: used by integration tests; deterministic routing, no network
- `prod`: requires secrets and uses secure cookies

## Tests

### Backend

```powershell
./scripts/backend.ps1 test
# or: cd backend; mvn test
```

- **Unit tests** cover the match scorer, eligibility rules, fare splitter, email domain policy, routing fallback, and saved-route schedules.
- **Integration tests** (`*IntegrationTest`) use a real PostGIS database:
  - With Docker available, a `postgis/postgis` Testcontainer starts automatically.
  - Otherwise, or when `TEST_DATABASE_URL` is set, they use that database (default `jdbc:postgresql://localhost:5433/ridefinder_test`).
  - Tables are truncated before each test.
- **The concurrency test** fires 6 simultaneous accepts at a one-seat ride and asserts that exactly one succeeds.

**Windows note.** On some Windows machines, Java NIO fails with "Unable to establish loopback connection" because the default temp folder can't host Unix-domain sockets. Point it elsewhere:

```powershell
$env:JAVA_TOOL_OPTIONS = "-Djdk.net.unixdomain.tmpdir=C:/some/writable/dir"
mvn test
java -jar target/ride-finder-backend-0.1.0.jar
```

`JAVA_TOOL_OPTIONS` reaches Surefire's forked test JVM too. Don't pass `-Dname.with.dots=value` straight to `mvn` from Windows PowerShell 5.1: it splits those arguments. Use `--%` or an environment variable instead. The scripts in `scripts/` handle all of this.

### Frontend

```powershell
cd frontend
npm run typecheck
npm test
npm run build
```

### End-to-end scenarios against a running backend

```powershell
python scripts/e2e_scenarios.py --base http://localhost:8080
```

This creates fresh fictional accounts and runs 64 checks over HTTP. They cover scenarios A–K (matching, requests, concurrent last-seat accepts, chat access, reviews, women-only enforcement, share links, blocking, refresh-token reuse detection, admin restrictions) plus account settings (preferences, emergency contacts, avatar upload limits, change password, sign out everywhere) and admin moderation (verify, suspend, reinstate, ban, hide and restore review, audit log). The moderation checks sign in as the dev-seeded admin. It reads verification links from the dev outbox, so it needs the `local` or `docker` profile.

## API documentation

With the backend running:
- OpenAPI JSON: http://localhost:8080/v3/api-docs
- Swagger UI: http://localhost:8080/swagger-ui.html

## Troubleshooting

| Symptom | Fix |
|---|---|
| `Unable to establish loopback connection` on startup | See the Windows note above |
| Matches show "Distances estimated" | OSRM was unreachable. The app falls back to straight-line × 1.35 and retries after 60 s |
| Place search returns only curated places | Nominatim is unreachable, rate-limited, or `GEOCODING_ENABLED=false` |
| 403 on every API call after login | The account's email isn't verified. Use the link from the dev outbox |
| Schema validation error on boot | The database was created by an older migration. Recreate it in development |

## Conventions

- **Backend packages are feature modules.** Controllers stay thin. Services own transactions and authorisation checks. DTOs are records, and entities never leave the service layer.
- **Every user-facing rule is enforced server-side.** The frontend mirrors rules only for better feedback.
- **Times are stored and sent as UTC instants.** Users type and see times in IST (`Asia/Kolkata`).
