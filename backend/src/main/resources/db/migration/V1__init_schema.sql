-- Ride Finder core schema
CREATE EXTENSION IF NOT EXISTS postgis;
CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- ---------------------------------------------------------------- users
CREATE TABLE users (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email                 VARCHAR(255) NOT NULL,
    password_hash         VARCHAR(100) NOT NULL,
    full_name             VARCHAR(120) NOT NULL,
    department            VARCHAR(120),
    year_of_study         SMALLINT CHECK (year_of_study BETWEEN 1 AND 6),
    gender                VARCHAR(20)  NOT NULL DEFAULT 'UNDISCLOSED',
    role                  VARCHAR(20)  NOT NULL DEFAULT 'STUDENT',
    status                VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    email_verified        BOOLEAN      NOT NULL DEFAULT FALSE,
    email_verified_at     TIMESTAMPTZ,
    verification_level    VARCHAR(30)  NOT NULL DEFAULT 'UNVERIFIED',
    onboarded             BOOLEAN      NOT NULL DEFAULT FALSE,
    avatar_path           VARCHAR(255),
    phone                 VARCHAR(20),
    bio                   VARCHAR(300),
    contact_preference    VARCHAR(20)  NOT NULL DEFAULT 'IN_APP',
    rating_sum            INTEGER      NOT NULL DEFAULT 0,
    rating_count          INTEGER      NOT NULL DEFAULT 0,
    rides_completed       INTEGER      NOT NULL DEFAULT 0,
    rides_cancelled       INTEGER      NOT NULL DEFAULT 0,
    token_version         INTEGER      NOT NULL DEFAULT 0,
    suspended_until       TIMESTAMPTZ,
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT chk_users_role   CHECK (role IN ('STUDENT', 'ADMIN')),
    CONSTRAINT chk_users_status CHECK (status IN ('ACTIVE', 'SUSPENDED', 'BANNED')),
    CONSTRAINT chk_users_gender CHECK (gender IN ('FEMALE', 'MALE', 'NON_BINARY', 'UNDISCLOSED'))
);
CREATE UNIQUE INDEX ux_users_email ON users (lower(email));

CREATE TABLE user_preferences (
    user_id                        UUID PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    email_notifications            BOOLEAN NOT NULL DEFAULT TRUE,
    ride_alerts                    BOOLEAN NOT NULL DEFAULT TRUE,
    chat_email_notifications       BOOLEAN NOT NULL DEFAULT FALSE,
    share_phone_with_participants  BOOLEAN NOT NULL DEFAULT FALSE,
    women_only_default             BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at                     TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE emergency_contacts (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id      UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    name         VARCHAR(120) NOT NULL,
    phone        VARCHAR(20)  NOT NULL,
    relationship VARCHAR(60),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_emergency_contacts_user ON emergency_contacts (user_id);

-- ---------------------------------------------------------------- auth tokens
CREATE TABLE refresh_tokens (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id      UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash   VARCHAR(64) NOT NULL UNIQUE,
    family_id    UUID        NOT NULL,
    expires_at   TIMESTAMPTZ NOT NULL,
    revoked_at   TIMESTAMPTZ,
    replaced_by  UUID,
    user_agent   VARCHAR(255),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_refresh_tokens_user ON refresh_tokens (user_id);
CREATE INDEX ix_refresh_tokens_family ON refresh_tokens (family_id);

CREATE TABLE verification_tokens (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash  VARCHAR(64) NOT NULL UNIQUE,
    purpose     VARCHAR(30) NOT NULL CHECK (purpose IN ('EMAIL_VERIFICATION', 'PASSWORD_RESET')),
    expires_at  TIMESTAMPTZ NOT NULL,
    used_at     TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_verification_tokens_user ON verification_tokens (user_id, purpose);

-- Development-only outbox: emails are written here when no email provider is configured.
CREATE TABLE email_outbox (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    to_email    VARCHAR(255) NOT NULL,
    subject     VARCHAR(255) NOT NULL,
    body_text   TEXT         NOT NULL,
    provider    VARCHAR(30)  NOT NULL,
    status      VARCHAR(20)  NOT NULL,
    error       VARCHAR(500),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_email_outbox_to ON email_outbox (lower(to_email), created_at DESC);

-- ---------------------------------------------------------------- rides
CREATE TABLE rides (
    id                     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    host_id                UUID         NOT NULL REFERENCES users (id),
    origin_name            VARCHAR(200) NOT NULL,
    origin_point           geometry(Point, 4326) NOT NULL,
    destination_name       VARCHAR(200) NOT NULL,
    destination_point      geometry(Point, 4326) NOT NULL,
    route                  geometry(LineString, 4326) NOT NULL,
    route_distance_m       INTEGER      NOT NULL CHECK (route_distance_m > 0),
    route_duration_s       INTEGER      NOT NULL CHECK (route_duration_s > 0),
    route_source           VARCHAR(20)  NOT NULL,
    departure_time         TIMESTAMPTZ  NOT NULL,
    flexibility_minutes    INTEGER      NOT NULL DEFAULT 15 CHECK (flexibility_minutes BETWEEN 0 AND 180),
    total_seats            INTEGER      NOT NULL CHECK (total_seats BETWEEN 1 AND 7),
    seats_available        INTEGER      NOT NULL,
    vehicle_type           VARCHAR(20)  NOT NULL CHECK (vehicle_type IN ('CAB', 'AUTO', 'PERSONAL_CAR', 'OTHER')),
    estimated_fare         INTEGER      NOT NULL CHECK (estimated_fare >= 0 AND estimated_fare <= 100000),
    notes                  VARCHAR(500),
    pickup_notes           VARCHAR(300),
    women_only             BOOLEAN      NOT NULL DEFAULT FALSE,
    luggage_allowed        BOOLEAN      NOT NULL DEFAULT TRUE,
    no_smoking             BOOLEAN      NOT NULL DEFAULT TRUE,
    status                 VARCHAR(20)  NOT NULL DEFAULT 'OPEN',
    cancel_reason          VARCHAR(300),
    started_at             TIMESTAMPTZ,
    completed_at           TIMESTAMPTZ,
    cancelled_at           TIMESTAMPTZ,
    version                BIGINT       NOT NULL DEFAULT 0,
    created_at             TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at             TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT chk_rides_status CHECK (status IN ('OPEN', 'FULL', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT chk_rides_seats  CHECK (seats_available >= 0 AND seats_available <= total_seats)
);
CREATE INDEX ix_rides_route_gist       ON rides USING GIST (route);
CREATE INDEX ix_rides_origin_gist      ON rides USING GIST (origin_point);
CREATE INDEX ix_rides_destination_gist ON rides USING GIST (destination_point);
CREATE INDEX ix_rides_status_departure ON rides (status, departure_time);
CREATE INDEX ix_rides_host             ON rides (host_id, departure_time DESC);

CREATE TABLE ride_requests (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ride_id             UUID         NOT NULL REFERENCES rides (id) ON DELETE CASCADE,
    rider_id            UUID         NOT NULL REFERENCES users (id),
    pickup_name         VARCHAR(200) NOT NULL,
    pickup_point        geometry(Point, 4326) NOT NULL,
    dropoff_name        VARCHAR(200) NOT NULL,
    dropoff_point       geometry(Point, 4326) NOT NULL,
    pickup_fraction     DOUBLE PRECISION NOT NULL CHECK (pickup_fraction BETWEEN 0 AND 1),
    dropoff_fraction    DOUBLE PRECISION NOT NULL CHECK (dropoff_fraction BETWEEN 0 AND 1),
    message             VARCHAR(300),
    status              VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    decision_note       VARCHAR(300),
    decided_at          TIMESTAMPTZ,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT chk_requests_status   CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'WITHDRAWN')),
    CONSTRAINT chk_requests_fraction CHECK (dropoff_fraction > pickup_fraction)
);
-- A rider may have at most one live (pending/accepted) request per ride.
CREATE UNIQUE INDEX ux_requests_active ON ride_requests (ride_id, rider_id) WHERE status IN ('PENDING', 'ACCEPTED');
CREATE INDEX ix_requests_rider ON ride_requests (rider_id, created_at DESC);
CREATE INDEX ix_requests_ride  ON ride_requests (ride_id, status);

CREATE TABLE ride_participants (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ride_id             UUID         NOT NULL REFERENCES rides (id) ON DELETE CASCADE,
    user_id             UUID         NOT NULL REFERENCES users (id),
    request_id          UUID         NOT NULL REFERENCES ride_requests (id),
    pickup_name         VARCHAR(200) NOT NULL,
    dropoff_name        VARCHAR(200) NOT NULL,
    pickup_fraction     DOUBLE PRECISION NOT NULL,
    dropoff_fraction    DOUBLE PRECISION NOT NULL,
    status              VARCHAR(20)  NOT NULL DEFAULT 'CONFIRMED',
    joined_at           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    left_at             TIMESTAMPTZ,
    CONSTRAINT chk_participants_status CHECK (status IN ('CONFIRMED', 'CANCELLED', 'COMPLETED'))
);
CREATE UNIQUE INDEX ux_participants_active ON ride_participants (ride_id, user_id) WHERE status IN ('CONFIRMED', 'COMPLETED');
CREATE INDEX ix_participants_user ON ride_participants (user_id, status);

-- ---------------------------------------------------------------- chat (one conversation per ride)
CREATE TABLE messages (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ride_id     UUID         NOT NULL REFERENCES rides (id) ON DELETE CASCADE,
    sender_id   UUID REFERENCES users (id),
    kind        VARCHAR(20)  NOT NULL DEFAULT 'TEXT' CHECK (kind IN ('TEXT', 'SYSTEM')),
    body        VARCHAR(1000) NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_messages_ride ON messages (ride_id, created_at);

-- ---------------------------------------------------------------- notifications
CREATE TABLE notifications (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    type        VARCHAR(40)  NOT NULL,
    title       VARCHAR(160) NOT NULL,
    body        VARCHAR(500) NOT NULL,
    link        VARCHAR(255),
    ride_id     UUID REFERENCES rides (id) ON DELETE CASCADE,
    dedupe_key  VARCHAR(160),
    read_at     TIMESTAMPTZ,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_notifications_dedupe ON notifications (user_id, dedupe_key) WHERE dedupe_key IS NOT NULL;
CREATE INDEX ix_notifications_user ON notifications (user_id, created_at DESC);

-- ---------------------------------------------------------------- saved routes
CREATE TABLE saved_routes (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id             UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    label               VARCHAR(80)  NOT NULL,
    origin_name         VARCHAR(200) NOT NULL,
    origin_point        geometry(Point, 4326) NOT NULL,
    destination_name    VARCHAR(200) NOT NULL,
    destination_point   geometry(Point, 4326) NOT NULL,
    days_of_week        SMALLINT     NOT NULL DEFAULT 127 CHECK (days_of_week BETWEEN 1 AND 127),
    window_start        TIME         NOT NULL,
    window_end          TIME         NOT NULL,
    alerts_enabled      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT chk_saved_routes_window CHECK (window_end > window_start)
);
CREATE INDEX ix_saved_routes_user ON saved_routes (user_id);
CREATE INDEX ix_saved_routes_origin_gist ON saved_routes USING GIST (origin_point);

-- ---------------------------------------------------------------- reviews
CREATE TABLE reviews (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ride_id      UUID     NOT NULL REFERENCES rides (id) ON DELETE CASCADE,
    reviewer_id  UUID     NOT NULL REFERENCES users (id),
    reviewee_id  UUID     NOT NULL REFERENCES users (id),
    rating       SMALLINT NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment      VARCHAR(500),
    hidden       BOOLEAN  NOT NULL DEFAULT FALSE,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ux_reviews_once UNIQUE (ride_id, reviewer_id, reviewee_id),
    CONSTRAINT chk_reviews_self CHECK (reviewer_id <> reviewee_id)
);
CREATE INDEX ix_reviews_reviewee ON reviews (reviewee_id, created_at DESC);

-- ---------------------------------------------------------------- safety
CREATE TABLE reports (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reporter_id       UUID         NOT NULL REFERENCES users (id),
    reported_user_id  UUID         NOT NULL REFERENCES users (id),
    ride_id           UUID REFERENCES rides (id) ON DELETE SET NULL,
    category          VARCHAR(30)  NOT NULL CHECK (category IN ('HARASSMENT', 'INAPPROPRIATE_BEHAVIOUR', 'MISLEADING_DETAILS', 'UNSAFE_DRIVING', 'SUSPICIOUS_ACTIVITY', 'OTHER')),
    description       VARCHAR(2000) NOT NULL,
    status            VARCHAR(20)  NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'IN_REVIEW', 'RESOLVED', 'DISMISSED')),
    resolution_note   VARCHAR(1000),
    handled_by        UUID REFERENCES users (id),
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    resolved_at       TIMESTAMPTZ,
    CONSTRAINT chk_reports_self CHECK (reporter_id <> reported_user_id)
);
CREATE INDEX ix_reports_status ON reports (status, created_at DESC);

CREATE TABLE blocked_users (
    blocker_id  UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    blocked_id  UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (blocker_id, blocked_id),
    CONSTRAINT chk_block_self CHECK (blocker_id <> blocked_id)
);
CREATE INDEX ix_blocked_users_blocked ON blocked_users (blocked_id);

CREATE TABLE trip_shares (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ride_id               UUID        NOT NULL REFERENCES rides (id) ON DELETE CASCADE,
    user_id               UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash            VARCHAR(64) NOT NULL UNIQUE,
    include_participants  BOOLEAN     NOT NULL DEFAULT FALSE,
    include_emergency     BOOLEAN     NOT NULL DEFAULT FALSE,
    expires_at            TIMESTAMPTZ NOT NULL,
    revoked_at            TIMESTAMPTZ,
    view_count            INTEGER     NOT NULL DEFAULT 0,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_trip_shares_user ON trip_shares (user_id, created_at DESC);

CREATE TABLE admin_audit_logs (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    admin_id     UUID         NOT NULL REFERENCES users (id),
    action       VARCHAR(60)  NOT NULL,
    target_type  VARCHAR(30)  NOT NULL,
    target_id    UUID,
    details      VARCHAR(1000),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_admin_audit_created ON admin_audit_logs (created_at DESC);
