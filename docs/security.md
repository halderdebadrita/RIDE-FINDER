# Security and privacy

## Authentication

- **Passwords.**
  - Hashed with BCrypt (cost 12).
  - Policy: 8–72 characters with a letter and a digit.
  - Login runs a hash comparison even for unknown emails, to reduce timing differences.
- **Access tokens.**
  - HS256 JWTs valid for 15 minutes, carrying the user id, role and a token version.
  - Every request reloads the account and rejects suspended or banned users, or tokens whose version is stale.
  - A password reset, "sign out everywhere" or an admin action bumps the token version, which invalidates tokens immediately.
- **Refresh tokens.**
  - A random 256-bit value. Only its SHA-256 is stored.
  - Sent as the `rf_refresh` cookie: `HttpOnly`, `SameSite=Strict`, path `/api/v1/auth`, and `Secure` in production.
  - Each refresh rotates the token within a *family*. Reusing an old token revokes the whole family, which detects theft.
  - Refresh and logout require an `X-Requested-With` header as a CSRF guard, on top of SameSite.
- **Email verification and password-reset tokens.** Random, single-use, time-limited, and stored hashed.
- **Account enumeration.** "Forgot password" and "resend verification" always return the same response.

## Authorisation

- Only addresses on the domain allow-list can register. The check compares the exact domain after `@`, so look-alikes such as `fake-srmist.edu.in` or `srmist.edu.in.evil.com` are rejected.
- Unverified accounts can sign in but cannot use any ride, chat or user API; only the `VERIFIED` authority can.
- Admin APIs require `ROLE_ADMIN`, enforced by both a URL rule and `@PreAuthorize`. Admins cannot act on themselves or on other admins, and every admin action goes to `admin_audit_logs`.
- Resource rules are enforced in services, not only in the UI:
  - Only the host can manage requests, edit, start or complete a ride.
  - Participants, the fare split and phone numbers are visible only to ride members.
  - Phone numbers are shown only when the user opts in.
  - Chat access is re-checked on every STOMP SUBSCRIBE and SEND.
  - Women-only and blocked rides return 404 to ineligible users, so they don't reveal that the ride exists.
  - Reviews require a completed ride that both people travelled on, and can be left once.

## Abuse limits

- **Per-IP rate limits.** Auth endpoints allow 20 requests a minute; the rest of the API allows 300. The limiter is in-memory, or Redis-backed with `RATE_LIMIT_BACKEND=redis`.
- **Per-user limits:**
  - 10 reports a day;
  - 10 saved routes;
  - 3 emergency contacts;
  - one active request per ride;
  - hosts can't publish overlapping rides.
- **Avatar uploads** are type-checked by magic bytes (PNG, JPEG or WebP), capped at 2 MB and served with fixed names.

## Privacy

- Gender is collected only to enforce women-only rides. It is never returned in public profiles.
- Trip-share links:
  - use a random token, stored hashed and shown once;
  - expire after 48 hours at most and can be revoked;
  - show first names only, and emergency contacts only if the sharer opts in.
- **Trip-share links are not live location tracking**, and the UI says so plainly.
- Secrets come from the environment. `application-prod.yml` has no defaults for them, and `.env*` files are git-ignored except `.env.example`.
- Development seed data is fictional and is disabled in `prod`.
- The dev outbox endpoint exists only outside `prod`, and only when `app.dev.outbox=true`.
