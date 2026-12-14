# TransitFlow — Public Transport Reliability & Passenger Information System

TransitFlow is a full-stack real-time public transport tracking, historical-pattern ETA prediction, disruption management, and route performance analytics platform modeled after Pune's **PMPML** bus network (inspired by `https://maps.reclaim.city/pmpml/`).

## Core Modules
1. **Bus & Route Registration** (`/api/routes`, `/api/buses`) — Register buses (fleet ID, `MH-12` registration, depot, AC/EV flags, capacity), routes, and ordered stop sequences with OSRM road-snapped polylines (`pune-route-shapes.json` + `/api/routes/{id}/snap-to-roads`).
2. **Stop & Route Mapping + Trip Planner** (`/api/stops`, `/api/stops/nearby`, `/api/routes/plan`) — Interactive OpenStreetMap (Leaflet) map with PostGIS `location` GiST index + `ST_DWithin` spatial queries in Docker/PostgreSQL, Haversine fallback in local dev, and direct/1-transfer Pune trip planning.
3. **Vehicle GPS Ingestion & GTFS / GTFS-RT Protobuf** (`/api/telemetry/gps`, `/api/gtfs/import`, `/api/gtfs-rt/vehicle-positions`, `/api/gtfs-rt/vehicle-positions.pb`, `/api/gtfs-rt/ingest-pb`) — Live GPS ingestion, GTFS Static `.zip` import/export, GTFS-Realtime JSON + binary Protobuf feeds, external `.pb` feed poller, and autonomous Pune PMPML simulator.
4. **Historical-Pattern ETA Engine** (`/api/stops/{id}/arrivals`, `/api/telemetry/vehicles/{id}/eta`) — Blends **weekday/weekend & recency-weighted time-of-day historical segment speeds** with **live GPS speed**, **occupancy-adjusted stop dwell times**, and **active disruption penalties**, returning min–max arrival windows.
5. **Delay, Disruption & Bus Bunching Detection** (`/api/disruptions`) — Operator disruption reporting + automatic `DelayMonitorWorker` delay and bus bunching detection with one-click layover hold.
6. **Passenger Notifications** (`/api/subscriptions`, `/api/notifications`, WebSocket `/ws-native`) — Stop/route arrival, delay, and overcrowding alerts pushed over STOMP WebSockets.
7. **Operator Control Panel (JWT RBAC)** (`/api/auth/login`) — Protected by Spring Security (`ROLE_OPERATOR` HS256 JWT; demo credentials: `operator` / `transitflow-op-2026`). Pause/speed-up GPS simulator, simulate breakdowns, hold bunched buses, register buses/routes, and import/export GTFS feeds.
8. **Route Performance Analytics** (`/api/analytics/overview`) — On-Time Performance (OTP %), headway regularity, crowding levels, and 24-hour Pune congestion curves.

---

## Quick Start (Zero-Setup Local Dev Mode)

Requires **Java 21+** and **Node.js 20+** (no Docker, PostgreSQL, or Redis required in `dev` profile):

### 1. Start the Spring Boot Backend
```powershell
cd backend
.\mvnw.cmd spring-boot:run
```
Backend starts on `http://localhost:8080` with H2 in-memory DB, in-memory live vehicle cache, seeded Pune PMPML network (8 routes, 49 stops, 21 buses), and live GPS simulator.

### 2. Start the React + Leaflet Frontend
```powershell
cd frontend
npm.cmd install
npm.cmd run dev
```
Open `http://localhost:5173`.

---

## Full Production Stack (Docker Compose: PostgreSQL/PostGIS + Redis)

```bash
docker compose up --build
```
- **PostgreSQL 16 + PostGIS 3.4** (`postgis/postgis:16-3.4`) for relational + `ST_DWithin` spatial queries
- **Redis 7** (`redis:7-alpine`) for low-latency `LiveVehicleStore` caching
- **Spring Boot (`docker` profile)** on port `8080`
- **Nginx + React SPA** on port `5173`
