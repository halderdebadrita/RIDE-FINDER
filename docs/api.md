# API overview

The base path is `/api/v1`. JSON in and out, and times are ISO-8601 UTC instants. The full schema is at `/v3/api-docs` (Swagger UI: `/swagger-ui.html`).

Errors use one shape:

```json
{ "status": 409, "code": "DUPLICATE_REQUEST", "message": "You already have an active request for this ride.", "fieldErrors": { } }
```

Auth column: 🔓 public · 👤 signed in (verified unless noted) · 🛡 admin.

## Auth
| Method | Path | Auth | Notes |
|---|---|---|---|
| POST | `/auth/register` | 🔓 | Allowed domains only. Sends a verification email |
| POST | `/auth/verify-email` | 🔓 | `{token}` → user. Doesn't sign in (the link may be opened on another device), so the client goes on to sign in |
| POST | `/auth/resend-verification` | 🔓 | Always 202 |
| POST | `/auth/login` | 🔓 | Sets the `rf_refresh` cookie and returns an access token |
| POST | `/auth/refresh` | cookie + `X-Requested-With` | Rotates the refresh token. Reuse revokes the family |
| POST | `/auth/logout` | cookie + `X-Requested-With` | |
| POST | `/auth/logout-all` | 👤 | Revokes all sessions |
| POST | `/auth/forgot-password`, `/auth/reset-password` | 🔓 | |
| POST | `/auth/change-password` | 👤 | |

## Users
| Method | Path | Notes |
|---|---|---|
| GET/PATCH | `/users/me` | Profile. Allowed for unverified users too |
| POST | `/users/me/avatar` | multipart `file`, at most 2 MB, PNG/JPEG/WebP |
| GET/PUT | `/users/me/preferences` | |
| GET/POST/DELETE | `/users/me/emergency-contacts[/{id}]` | Maximum 3 |
| GET | `/users/{id}` | Public profile (no email, phone or gender) |
| GET | `/users/{id}/reviews` | |

## Rides and requests
| Method | Path | Notes |
|---|---|---|
| POST | `/rides` | Create |
| GET | `/rides?from&to&vehicle&page&size` | Browse open rides visible to you |
| GET | `/rides/mine` | Hosting, joined, requests |
| GET/PATCH | `/rides/{id}` | Detail (shape depends on your role); host edits |
| POST | `/rides/{id}/cancel`, `/start`, `/complete` | Host |
| POST | `/rides/{id}/requests` | `{pickup, dropoff, message}` |
| GET | `/rides/{id}/requests` | Host |
| POST | `/requests/{id}/accept`, `/reject`, `/withdraw` | |
| POST | `/rides/{id}/leave` | Participant |
| POST | `/matches/search` | `{origin, destination, departureTime, flexibilityMinutes, vehiclePreference?, womenOnly?, sortBy?}` |

## Chat and notifications
| Method | Path | Notes |
|---|---|---|
| GET/POST | `/rides/{id}/messages?before&limit` | Members only |
| STOMP | CONNECT `/ws` with `Authorization: Bearer …` | |
| STOMP | SUBSCRIBE `/topic/rides/{id}`, SEND `/app/rides/{id}/messages` | Membership re-checked |
| STOMP | SUBSCRIBE `/user/queue/notifications` | |
| GET | `/notifications?unread&page&size`, `/notifications/unread-count` | |
| PATCH | `/notifications/{id}/read` · POST `/notifications/read-all` | |

## Saved routes, reviews, safety
| Method | Path | Notes |
|---|---|---|
| GET/POST/PUT/DELETE | `/saved-routes[/{id}]` | Maximum 10. `daysOfWeek` bitmask, Monday = bit 0 |
| GET | `/rides/{id}/review-targets` | |
| POST | `/rides/{id}/reviews` | Completed rides, co-travellers only, once |
| POST | `/reports` · GET `/reports/mine` | |
| GET | `/blocks` · POST/DELETE `/blocks/{userId}` | |
| POST/GET | `/rides/{id}/shares` · POST `/shares/{id}/revoke` | |
| GET | `/public/trips/{token}` | 🔓 read-only trip view |

## Places
| Method | Path | Notes |
|---|---|---|
| GET | `/places/popular` | Curated SRM/Chennai places |
| GET | `/places/search?q=` | Nominatim, Chennai area, cached and throttled |
| POST | `/places/route-preview` | `{from, to}` → distance, duration, polyline |

## Admin 🛡
`/admin/dashboard`, `/admin/users` (+ `/{id}/suspend|ban|reinstate|verify`), `/admin/rides` (+ `/{id}/cancel`), `/admin/reports` (+ PATCH `/{id}`), `/admin/reviews` (+ `/{id}/hide`), `/admin/audit-logs`.
