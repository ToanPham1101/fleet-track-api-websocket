-- V1: Core schema for Fleet Tracker Platform
-- Requires PostgreSQL 14+ with PostGIS extension

-- Enable PostGIS
CREATE EXTENSION IF NOT EXISTS postgis;

-- ============================================================
-- TENANTS
-- ============================================================
CREATE TABLE tenants (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name        VARCHAR(100) NOT NULL UNIQUE,
    slug        VARCHAR(50)  NOT NULL UNIQUE,
    settings    JSONB DEFAULT '{}',
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ============================================================
-- USERS
-- ============================================================
CREATE TABLE users (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id       UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    email           VARCHAR(255) NOT NULL,
    password_hash   VARCHAR(255) NOT NULL,
    full_name       VARCHAR(100) NOT NULL,
    role            VARCHAR(20)  NOT NULL DEFAULT 'VIEWER'
                    CHECK (role IN ('SUPER_ADMIN','ADMIN','OPERATOR','VIEWER')),
    active          BOOLEAN NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (tenant_id, email)
);

CREATE INDEX idx_users_email ON users(email);

-- ============================================================
-- DEVICES
-- ============================================================
CREATE TABLE devices (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id       UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    device_serial   VARCHAR(50) NOT NULL,
    label           VARCHAR(100),
    type            VARCHAR(20) NOT NULL DEFAULT 'VEHICLE'
                    CHECK (type IN ('VEHICLE','ASSET','PERSON')),
    status          VARCHAR(10) NOT NULL DEFAULT 'OFFLINE'
                    CHECK (status IN ('ONLINE','OFFLINE')),
    last_seen_at    TIMESTAMPTZ,
    last_lat        DOUBLE PRECISION,
    last_lng        DOUBLE PRECISION,
    last_speed      DOUBLE PRECISION,
    metadata        JSONB DEFAULT '{}',
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (tenant_id, device_serial)
);

CREATE INDEX idx_devices_tenant ON devices(tenant_id);
CREATE INDEX idx_devices_serial ON devices(device_serial);
CREATE INDEX idx_devices_status ON devices(tenant_id, status);

-- ============================================================
-- DEVICE POSITIONS (partitioned by recorded_at — monthly)
-- ============================================================
CREATE TABLE device_positions (
    id              BIGSERIAL,
    device_id       UUID NOT NULL,
    tenant_id       UUID NOT NULL,
    location        GEOMETRY(Point, 4326) NOT NULL,
    altitude        DOUBLE PRECISION,
    speed           DOUBLE PRECISION,
    heading         DOUBLE PRECISION,
    ignition        BOOLEAN,
    battery_pct     INT,
    recorded_at     TIMESTAMPTZ NOT NULL,
    received_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    raw_payload     JSONB,
    PRIMARY KEY (id, recorded_at)
) PARTITION BY RANGE (recorded_at);

-- Create partitions for the next 12 months
DO $$
DECLARE
    start_date DATE := date_trunc('month', CURRENT_DATE);
    end_date   DATE;
    partition_name TEXT;
BEGIN
    FOR i IN 0..11 LOOP
        end_date := start_date + INTERVAL '1 month';
        partition_name := 'device_positions_' || to_char(start_date, 'YYYY_MM');
        EXECUTE format(
            'CREATE TABLE IF NOT EXISTS %I PARTITION OF device_positions
             FOR VALUES FROM (%L) TO (%L)',
            partition_name, start_date, end_date
        );
        start_date := end_date;
    END LOOP;
END $$;

-- Spatial index (GIST) on location
CREATE INDEX idx_positions_location ON device_positions USING GIST (location);

-- BRIN index on recorded_at (efficient for append-only partitioned data)
CREATE INDEX idx_positions_recorded ON device_positions USING BRIN (recorded_at);

-- Composite index for device trip replay
CREATE INDEX idx_positions_device_time ON device_positions (device_id, recorded_at DESC);

-- Tenant filter index
CREATE INDEX idx_positions_tenant ON device_positions (tenant_id);

-- ============================================================
-- GEOFENCES
-- ============================================================
CREATE TABLE geofences (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id               UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    name                    VARCHAR(100) NOT NULL,
    type                    VARCHAR(20) NOT NULL DEFAULT 'INCLUSION'
                            CHECK (type IN ('INCLUSION','EXCLUSION','SPEED_ZONE')),
    boundary                GEOMETRY(Polygon, 4326) NOT NULL,
    speed_limit_kmh         INT,
    dwell_threshold_seconds INT,
    alert_cooldown_seconds  INT NOT NULL DEFAULT 60,
    metadata                JSONB DEFAULT '{}',
    active                  BOOLEAN NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Spatial index on geofence boundaries
CREATE INDEX idx_geofences_boundary ON geofences USING GIST (boundary);
CREATE INDEX idx_geofences_tenant_active ON geofences (tenant_id, active);

-- ============================================================
-- GEOFENCE-DEVICE STATE (tracks current inside/outside state)
-- ============================================================
CREATE TABLE geofence_device_state (
    device_id   UUID NOT NULL REFERENCES devices(id) ON DELETE CASCADE,
    geofence_id UUID NOT NULL REFERENCES geofences(id) ON DELETE CASCADE,
    inside      BOOLEAN NOT NULL DEFAULT FALSE,
    entered_at  TIMESTAMPTZ,
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (device_id, geofence_id)
);

-- ============================================================
-- ALERTS
-- ============================================================
CREATE TABLE alerts (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id       UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    device_id       UUID NOT NULL REFERENCES devices(id) ON DELETE CASCADE,
    geofence_id     UUID REFERENCES geofences(id) ON DELETE SET NULL,
    alert_type      VARCHAR(30) NOT NULL
                    CHECK (alert_type IN ('GEOFENCE_ENTER','GEOFENCE_EXIT','DWELL',
                                          'SPEEDING','DEVICE_OFFLINE','DEVICE_ONLINE')),
    severity        VARCHAR(10) NOT NULL DEFAULT 'INFO'
                    CHECK (severity IN ('INFO','WARNING','CRITICAL')),
    message         VARCHAR(500),
    payload         JSONB DEFAULT '{}',
    acknowledged    BOOLEAN NOT NULL DEFAULT FALSE,
    acknowledged_by UUID REFERENCES users(id),
    acknowledged_at TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_alerts_tenant_created ON alerts (tenant_id, created_at DESC);
CREATE INDEX idx_alerts_device ON alerts (device_id, created_at DESC);
CREATE INDEX idx_alerts_unack ON alerts (tenant_id) WHERE acknowledged = FALSE;

