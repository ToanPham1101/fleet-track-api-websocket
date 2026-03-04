-- V2: Seed a demo tenant, admin user, and sample geofences
-- Password: admin123 (BCrypt hash)

INSERT INTO tenants (id, name, slug, settings) VALUES
    ('a0000000-0000-0000-0000-000000000001', 'Acme Logistics', 'acme-logistics',
     '{"heartbeatTimeoutSeconds": 30, "defaultSpeedLimitKmh": 120}');

INSERT INTO users (id, tenant_id, email, password_hash, full_name, role) VALUES
    ('b0000000-0000-0000-0000-000000000001',
     'a0000000-0000-0000-0000-000000000001',
     'admin@acme.com',
     '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy',
     'Admin User', 'ADMIN');

-- Sample devices
INSERT INTO devices (id, tenant_id, device_serial, label, type) VALUES
    ('c0000000-0000-0000-0000-000000000001',
     'a0000000-0000-0000-0000-000000000001',
     'VH-3892', 'Delivery Truck #1', 'VEHICLE'),
    ('c0000000-0000-0000-0000-000000000002',
     'a0000000-0000-0000-0000-000000000001',
     'VH-3893', 'Delivery Truck #2', 'VEHICLE');

-- Sample geofence: Warehouse polygon (Lower Manhattan area)
INSERT INTO geofences (id, tenant_id, name, type, boundary) VALUES
    ('d0000000-0000-0000-0000-000000000001',
     'a0000000-0000-0000-0000-000000000001',
     'Warehouse A - Manhattan',
     'INCLUSION',
     ST_GeomFromText('POLYGON((-74.015 40.710, -74.005 40.710, -74.005 40.715, -74.015 40.715, -74.015 40.710))', 4326));

-- Sample geofence: No-go zone (restricted area)
INSERT INTO geofences (id, tenant_id, name, type, boundary, speed_limit_kmh) VALUES
    ('d0000000-0000-0000-0000-000000000002',
     'a0000000-0000-0000-0000-000000000001',
     'School Zone - Speed Limit',
     'SPEED_ZONE',
     ST_GeomFromText('POLYGON((-74.000 40.720, -73.995 40.720, -73.995 40.725, -74.000 40.725, -74.000 40.720))', 4326),
     30);

