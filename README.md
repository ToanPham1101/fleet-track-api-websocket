# Fleet Tracker Platform — Real-Time Fleet & Asset Tracking System

A production-grade, multi-tenant fleet tracking SaaS backend built with **Java 21**, **Spring Boot 3.3**, **MQTT**, **WebSocket (STOMP)**, **PostgreSQL + PostGIS**, and **Redis**.

## Architecture Overview

```
┌──────────────┐     MQTT (5s)      ┌─────────────────┐
│  50K+ GPS    │───────────────────▶│  EMQX Broker     │
│  Devices     │  $share/ingest/..  │  (Shared Sub)    │
└──────────────┘                    └────────┬─────────┘
                                             │
                                    ┌────────▼─────────┐
                                    │ fleet-mqtt-ingest │ ×N instances
                                    │ (Validate, Batch  │
                                    │  Insert, Publish) │
                                    └──┬────────────┬───┘
                                       │            │
                              Batch    │            │ Redis Stream
                              Insert   │            │ "fleet:positions"
                                       │            │
                               ┌───────▼──┐    ┌────▼──────────────┐
                               │PostgreSQL │    │ fleet-alerting    │
                               │+ PostGIS  │◀───│ (Geofence Eval,  │
                               │           │    │  Offline Detect,  │
                               └───────────┘    │  Speed Check)     │
                                                └────┬──────────────┘
                                                     │ Redis Pub/Sub
                                                     │ "fleet:alerts"
                                                ┌────▼──────────────┐
┌──────────────┐    STOMP/WS       │ fleet-ws-gateway  │ ×N instances
│  Dashboard   │◀──────────────────│ (STOMP Broadcast,  │
│  Clients     │                   │  JWT Auth)         │
└──────────────┘                   └────────────────────┘

┌──────────────┐    REST/JSON      ┌────────────────────┐
│  Admin/Ops   │◀─────────────────▶│ fleet-api          │
│  Clients     │                   │ (CRUD, Trip Replay,│
└──────────────┘                   │  Dashboard, Auth)  │
                                   └────────────────────┘
```

---

## Business Domain: Fleet & Asset Tracking SaaS

A multi-tenant platform serving logistics companies, delivery services, and municipal transit agencies. Each tenant manages their own fleet of vehicles, defines geofences, receives alerts, and views a live map dashboard.

---

## Business Use Cases

### 1. Real-Time Location Ingestion
Devices publish GPS coordinates via MQTT every 5 seconds. Backend validates payloads, rejects stale timestamps (>30s drift), deduplicates bursts, and batch-inserts to PostGIS.

### 2. Geofence Management & Evaluation
Operators create polygon geofences via REST API (GeoJSON). On every incoming position, PostGIS evaluates `ST_Contains` against active geofences pre-filtered by `ST_DWithin` (5km radius) for performance.

### 3. Geofence Alert Generation
ENTER/EXIT/DWELL transitions generate typed alerts with configurable cooldown suppression (default 60s). Alerts are persisted and broadcast via WebSocket.

### 4. Device Online/Offline Detection
Scheduled task (every 10s) finds devices whose `last_seen_at` exceeds the heartbeat window (30s), marks them OFFLINE, and generates alerts. No per-device timers — scales to 50K+ devices.

### 5. Speed Zone Violation Detection
When a device is inside a SPEED_ZONE geofence and exceeds the configured speed limit, a SPEEDING alert is generated.

### 6. Trip Replay & Historical Query
REST API returns paginated historical positions for a device within a time range, with optional spatial bounding box filter using `ST_Intersects`.

### 7. Real-Time Dashboard Push
STOMP-over-WebSocket sessions subscribe to tenant-specific topics. Backend broadcasts position updates and alerts only to the relevant tenant's connected clients.

### 8. Multi-Tenant Fleet Administration
CRUD for tenants, users (ADMIN/OPERATOR/VIEWER roles), devices, and geofences with strict tenant isolation via `tenant_id` column enforcement.

---

## Module Structure

| Module | Port | Description |
|---|---|---|
| `fleet-common` | — | Shared DTOs, enums, exceptions, TenantContext |
| `fleet-domain` | — | JPA entities, repositories, Flyway migrations |
| `fleet-security` | — | JWT provider, auth filter, SecurityConfig |
| `fleet-mqtt-ingest` | 8081 | MQTT listener, batch inserts, Redis publishing |
| `fleet-alerting` | 8082 | Geofence eval, offline detection, speed check |
| `fleet-ws-gateway` | 8083 | STOMP WebSocket, Redis→WS broadcast |
| `fleet-api` | 8080 | REST API, Swagger UI, authentication |

---

## MQTT Topic Structure

| Topic | Direction | Purpose |
|---|---|---|
| `fleet/{tenantSlug}/device/{serial}/telemetry` | Device→Server | GPS telemetry |
| `fleet/{tenantSlug}/device/{serial}/status` | Device→Server (LWT) | Online/offline |
| `fleet/{tenantSlug}/device/{serial}/command` | Server→Device | Remote commands |

Shared subscription for load balancing:
```
$share/ingest-group/fleet/+/device/+/telemetry
```

### Sample MQTT Payload
```json
{
  "ts": 1741123200000,
  "lat": 40.7128,
  "lng": -74.0060,
  "alt": 12.5,
  "speed": 45.2,
  "heading": 182.3,
  "battery": 87,
  "ignition": true,
  "odometer": 123456
}
```

---

## WebSocket (STOMP) Topics

| Destination | Purpose |
|---|---|
| `/topic/tenant/{tenantId}/positions` | All device positions for tenant |
| `/topic/tenant/{tenantId}/device/{deviceId}/positions` | Single device |
| `/topic/tenant/{tenantId}/alerts` | Alerts for tenant |

### Sample WebSocket Broadcast Payload
```json
{
  "type": "POSITION",
  "tenantId": "a0000000-0000-0000-0000-000000000001",
  "timestamp": "2026-03-04T10:00:00Z",
  "payload": {
    "deviceId": "c0000000-...",
    "deviceSerial": "VH-3892",
    "lat": 40.7128,
    "lng": -74.006,
    "speed": 45.2,
    "heading": 182.3,
    "ignition": true,
    "recordedAt": "2026-03-04T10:00:00Z"
  }
}
```

### Sample Alert Payload
```json
{
  "type": "ALERT",
  "tenantId": "a0000000-...",
  "timestamp": "2026-03-04T10:00:05Z",
  "payload": {
    "alertId": "uuid",
    "alertType": "GEOFENCE_EXIT",
    "deviceSerial": "VH-3892",
    "geofenceName": "Warehouse A",
    "severity": "WARNING",
    "message": "Device VH-3892 exited geofence 'Warehouse A'"
  }
}
```

---

## REST API Endpoints

| Method | Endpoint | Auth | Description |
|---|---|---|---|
| POST | `/api/v1/auth/login` | Public | JWT token issuance |
| GET | `/api/v1/devices` | Bearer | List devices |
| POST | `/api/v1/devices` | ADMIN/OPERATOR | Create device |
| PUT | `/api/v1/devices/{id}` | ADMIN/OPERATOR | Update device |
| DELETE | `/api/v1/devices/{id}` | ADMIN | Delete device |
| GET | `/api/v1/devices/{id}/positions` | Bearer | Trip replay |
| GET | `/api/v1/geofences` | Bearer | List geofences |
| POST | `/api/v1/geofences` | ADMIN/OPERATOR | Create geofence (GeoJSON) |
| PUT | `/api/v1/geofences/{id}` | ADMIN/OPERATOR | Update geofence |
| DELETE | `/api/v1/geofences/{id}` | ADMIN | Delete geofence |
| GET | `/api/v1/alerts` | Bearer | Paginated alerts |
| PUT | `/api/v1/alerts/{id}/acknowledge` | Bearer | Acknowledge alert |
| GET | `/api/v1/dashboard/summary` | Bearer | Live counts |

---

## Database Schema

### Key Tables
- **tenants** — Multi-tenant root
- **users** — Email/password, roles (SUPER_ADMIN, ADMIN, OPERATOR, VIEWER)
- **devices** — Serial, type, status, last known position
- **device_positions** — **Partitioned by `recorded_at`** (monthly), PostGIS `GEOMETRY(Point, 4326)`, GIST + BRIN indexes
- **geofences** — PostGIS `GEOMETRY(Polygon, 4326)`, type (INCLUSION/EXCLUSION/SPEED_ZONE)
- **geofence_device_state** — Tracks current inside/outside per device-geofence pair
- **alerts** — Typed alerts with acknowledgment tracking

### Example PostGIS Query (Geofence Evaluation)
```sql
SELECT g.id, g.name, g.type,
       ST_Contains(g.boundary, ST_SetSRID(ST_MakePoint(-74.006, 40.7128), 4326)) AS inside_now
FROM geofences g
WHERE g.tenant_id = :tenantId
  AND g.active = TRUE
  AND ST_DWithin(
        g.boundary::geography,
        ST_SetSRID(ST_MakePoint(-74.006, 40.7128), 4326)::geography,
        5000)
```

---

## Scaling Strategy

### MQTT Ingestion (10K msg/sec target)
- EMQX shared subscription (`$share/ingest-group/...`) load-balances across N ingest instances
- Each instance buffers positions in a `BlockingQueue` and batch-inserts via JDBC (500 rows/flush, every 1s)
- After DB write, events published to Redis Streams

### High-Frequency PostGIS Inserts
- JDBC `batchUpdate` with `ST_SetSRID(ST_MakePoint())` — no ORM overhead
- Monthly range-partitioned `device_positions` table
- BRIN index on `recorded_at` (optimal for append-only time-series)
- GIST index on `location` for spatial queries

### WebSocket Scaling
- Sticky sessions (IP hash) at load balancer
- Each gateway subscribes to Redis Pub/Sub + Redis Streams
- Only broadcasts to locally connected STOMP sessions
- ~50KB per session → 10K users ≈ 500MB per gateway instance

### Offline Detection
- Single `@Scheduled` task every 10s
- Bulk UPDATE: `SET status='OFFLINE' WHERE status='ONLINE' AND last_seen_at < cutoff`
- No per-device timers

---

## Security

| Layer | Mechanism |
|---|---|
| API Auth | JWT (access + refresh tokens), BCrypt passwords |
| Tenant Isolation | `TenantContext` ThreadLocal from JWT `tenantId` claim |
| WebSocket Auth | JWT in STOMP CONNECT headers, tenant validation on SUBSCRIBE |
| MQTT Auth | Device username/password or mTLS, broker ACL per device topic |
| Rate Limiting | Bucket4j or Spring Cloud Gateway at API layer |

---

## Trade-offs & Bottlenecks

| Concern | Trade-off | Mitigation |
|---|---|---|
| Insert throughput vs. alert latency | Batching delays geofence eval | Evaluate geofences before batch write; alerts are real-time |
| Redis Pub/Sub fan-out | Every WS gateway gets every event | Acceptable at 10K/s; switch to Kafka at 100K+ |
| Single DB for positions | 50K devices × 0.2 writes/s = 10K/s | Partitioning + BRIN indexes; shard or TimescaleDB beyond 200K devices |
| Geofence eval cost | ~2-5ms per position with ST_DWithin pre-filter | In-memory R-tree (JTS) for tenants with 1000+ geofences |
| WebSocket memory | ~50KB per STOMP session | 4-8 gateway instances behind LB |
| Data retention | ~70GB/month at 50K devices | 90-day raw retention, then downsample/compress |

---

## Quick Start

```bash
# 1. Start infrastructure
docker compose up -d

# 2. Build all modules
mvn clean install -DskipTests

# 3. Start services (in separate terminals)
java -jar fleet-api/target/fleet-api-1.0-SNAPSHOT.jar
java -jar fleet-mqtt-ingest/target/fleet-mqtt-ingest-1.0-SNAPSHOT.jar
java -jar fleet-alerting/target/fleet-alerting-1.0-SNAPSHOT.jar
java -jar fleet-ws-gateway/target/fleet-ws-gateway-1.0-SNAPSHOT.jar

# 4. Login
curl -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"admin@acme.com","password":"admin123"}'

# 5. Swagger UI
open http://localhost:8080/swagger-ui.html

# 6. Simulate MQTT telemetry
mosquitto_pub -h localhost -t "fleet/acme-logistics/device/VH-3892/telemetry" \
  -m '{"ts":1741123200000,"lat":40.7128,"lng":-74.006,"alt":12.5,"speed":45.2,"heading":182.3,"battery":87,"ignition":true,"odometer":123456}'
```

