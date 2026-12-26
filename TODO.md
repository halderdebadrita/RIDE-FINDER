# TODO

Status of each requirement in the product brief, and what remains. Each item says how it was checked:
**[unit]**/**[int]** backend unit or PostGIS integration tests, **[e2e]** `scripts/e2e_scenarios.py` against a running backend,
**[ui]** clicked through in a browser. ✅ means built and checked as listed; 🟡 means built but not (fully) exercised.

## Done

- ✅ **P0 foundation**
  - SRM-only registration, email verification, login [int, e2e, ui].
  - Refresh-token rotation with reuse detection and CSRF header [int, e2e].
  - Password reset [int]; change password and sign out everywhere [e2e, ui for sign-out].
  - Suspension, ban, reinstate and role-based access [int, e2e]; onboarding and profile [ui]; rate limiting [not exercised; limits raised in tests].
- ✅ **P1 core**
  - Ride create [e2e, ui], edit incl. route lock once riders join [e2e], cancel [int], start and complete [int, e2e].
  - Route-overlap matching with PostGIS, scoring and explanations [unit, int, e2e, ui].
  - Join requests with concurrency-safe acceptance [int (6 parallel accepts), e2e, ui].
  - Distance-based fare split [unit, ui]; browse and filter [e2e].
- ✅ **P2**
  - Group chat over STOMP: members receive, outsiders refused on SUBSCRIBE and SEND [int over a real socket, ui]; REST fallback [e2e].
  - In-app notifications [int, ui]; WebSocket push to the owner only [int over a real socket]; email via the log provider and dev outbox only.
  - Women-only enforcement [int, e2e, ui]; trip-share links [int, e2e, ui]; reports and blocks [e2e, ui for the admin queue].
  - Emergency contacts, preferences and avatar upload incl. 2 MB / content checks [e2e].
- ✅ **Ride lifecycle jobs**
  - Stale-ride expiry: unjoined rides are cancelled as expired with no host penalty, joined or stuck rides are completed, and pending requests are rejected with a notification [int].
  - Departure reminders at 60 and 15 minutes, members only, deduplicated, never both on a late run [int].
- ✅ **P3**
  - Saved routes with alerts [int, ui].
  - Reviews and ratings [int, e2e]; admin hide/restore [e2e].
  - Admin dashboard, users, reports, rides, reviews and audit log [e2e, ui].
- ✅ **Tests:** 57 backend, 15 frontend, and a 64-check end-to-end script.
- ✅ **Local scripts:** `db.ps1 status`, `backend.ps1 run` and `test`, `frontend.ps1 test` and `build` were run.

## Built but not exercised

- 🟡 **UI not clicked through:** edit ride form, start/complete buttons, review form, forgot/reset password pages, profile edit and avatar picker, report modal. Their APIs are covered as listed above.
- 🟡 **Admin bootstrap** from environment variables. Testing used the dev-seeded admin.
- 🟡 **Redis-backed rate limiting** (`RATE_LIMIT_BACKEND=redis`). Tests and local runs used the in-memory limiter.
- 🟡 **Scripts not run:** `db.ps1 init/start/stop` and `backend.ps1 package` (a cluster was already running).
- 🟡 **Docker images and `docker compose up`** are written but haven't been built: Docker wasn't available on the development machine. CI builds both images.
- 🟡 **The GitHub Actions workflow** hasn't run yet. It runs on the first push.
- 🟡 **Resend email delivery** is implemented but untested against the real API. All testing used the log provider.

## Next steps (priority order)

1. **Self-hosted routing.** Run OSRM with a Tamil Nadu or India extract, or add an `OpenRouteServiceRoutingProvider`. The public OSRM demo server isn't meant for production traffic.
2. **Nominatim policy.** Set a contact email in `GEOCODING_USER_AGENT`, or switch to a hosted geocoder before launch.
3. **Avatar storage.** Move from local disk to object storage (S3-compatible) and resize images on upload.
4. **Chat extras.** Unread counts per ride, typing indicators, and moderation for reported messages.
5. **Admin tools.** Search reports by user, export the audit log, and add an ID-check workflow for "SRM verified".
6. **Accessibility pass.** Screen-reader audit of the map views (add a text alternative listing route points) and a contrast check of the warning tones.
7. **Observability.** Structured JSON logs, request ids, and Prometheus metrics via Micrometer.
8. **Load test the matching query** with realistic data volumes, and tune the candidate limits and GiST indexes.
9. **Job leadership.** Use a ShedLock-style database lock so the scheduled jobs can run safely on several instances without per-instance `JOBS_ENABLED` settings.
10. **Reminder after reschedule.** A ride moved later after its reminder was sent doesn't get a second reminder (the dedupe key is per ride). Include the departure time in the key if this matters.

## Known limitations

- **No live location.** Trip-share links show the planned route and status only. This is deliberate, and the UI says so.
- **No in-app payments.** Riders settle with the host directly.
- **Fare split assumes a constant cost per kilometre** along the route.
- **The time window is applied to departure time only.** Arrival-time constraints aren't modelled.
- **Admin "estimated savings" is a rough indicator**, explained on the dashboard.
