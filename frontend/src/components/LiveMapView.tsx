import React, { useEffect, useMemo, useRef, useState } from 'react';
import L from 'leaflet';
import {
  AlertTriangle,
  Bus,
  Clock,
  Crosshair,
  MapPin,
  Navigation,
  Search,
  Sparkles,
  Users,
  X,
  Zap
} from 'lucide-react';
import { api, formatEtaWindow } from '../api';
import {
  DisruptionEvent,
  LiveVehicleState,
  StopEtaPrediction,
  TransitRoute,
  TransitStop
} from '../types';

interface Props {
  routes: TransitRoute[];
  stops: TransitStop[];
  vehicles: LiveVehicleState[];
  disruptions: DisruptionEvent[];
  onQuickSubscribe: (routeId: number | null, stopId: number | null) => void;
}

type TileStyle = 'voyager' | 'dark' | 'osm';
type FleetFilter = 'ALL' | 'DELAYED' | 'CROWDED' | 'ELECTRIC' | 'AC';

const TILE_URLS: Record<TileStyle, { url: string; attribution: string }> = {
  voyager: {
    url: 'https://{s}.basemaps.cartocdn.com/rastertiles/voyager/{z}/{x}/{y}{r}.png',
    attribution: '&copy; OpenStreetMap &copy; CARTO'
  },
  dark: {
    url: 'https://{s}.basemaps.cartocdn.com/dark_all/{z}/{x}/{y}{r}.png',
    attribution: '&copy; OpenStreetMap &copy; CARTO'
  },
  osm: {
    url: 'https://tile.openstreetmap.org/{z}/{x}/{y}.png',
    attribution: '&copy; OpenStreetMap contributors'
  }
};

export const LiveMapView: React.FC<Props> = ({
  routes,
  stops,
  vehicles,
  disruptions,
  onQuickSubscribe
}) => {
  const mapContainerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<L.Map | null>(null);
  const tileLayerRef = useRef<L.TileLayer | null>(null);
  const routeLayerRef = useRef<L.LayerGroup | null>(null);
  const stopLayerRef = useRef<L.LayerGroup | null>(null);
  const busMarkersRef = useRef<Map<number, L.Marker>>(new Map());

  const [tileStyle, setTileStyle] = useState<TileStyle>('dark');
  const [searchQuery, setSearchQuery] = useState('');
  const [fleetFilter, setFleetFilter] = useState<FleetFilter>('ALL');
  const [selectedRouteId, setSelectedRouteId] = useState<number | null>(null);
  const [selectedVehicleId, setSelectedVehicleId] = useState<number | null>(null);
  const [selectedStop, setSelectedStop] = useState<TransitStop | null>(null);
  const [vehicleEtas, setVehicleEtas] = useState<StopEtaPrediction[]>([]);
  const [stopEtas, setStopEtas] = useState<StopEtaPrediction[]>([]);
  const [followBus, setFollowBus] = useState(false);

  const filteredRoutes = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    if (!q) return routes;
    return routes.filter(
      (r) =>
        r.routeCode.toLowerCase().includes(q) ||
        r.name.toLowerCase().includes(q) ||
        r.origin.toLowerCase().includes(q) ||
        r.destination.toLowerCase().includes(q) ||
        r.stops.some((s) => s.stopName.toLowerCase().includes(q))
    );
  }, [routes, searchQuery]);

  const filteredVehicles = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return vehicles.filter((v) => {
      if (selectedRouteId !== null && v.routeId !== selectedRouteId) return false;
      if (fleetFilter === 'DELAYED' && v.delaySeconds <= 180 && v.status !== 'DELAYED') return false;
      if (
        fleetFilter === 'CROWDED' &&
        v.occupancyLevel !== 'HIGH' &&
        v.occupancyLevel !== 'OVERCROWDED'
      ) {
        return false;
      }
      if (fleetFilter === 'ELECTRIC' && !v.electric) return false;
      if (fleetFilter === 'AC' && !v.acBus) return false;
      if (!q) return true;
      return (
        v.fleetNumber.toLowerCase().includes(q) ||
        v.registrationNumber.toLowerCase().includes(q) ||
        v.routeCode.toLowerCase().includes(q) ||
        v.routeName.toLowerCase().includes(q) ||
        v.nextStopName.toLowerCase().includes(q)
      );
    });
  }, [vehicles, selectedRouteId, fleetFilter, searchQuery]);

  const selectedVehicle = useMemo(
    () => vehicles.find((v) => v.vehicleId === selectedVehicleId) ?? null,
    [vehicles, selectedVehicleId]
  );

  // Initialize Leaflet map centered on Pune
  useEffect(() => {
    if (!mapContainerRef.current || mapRef.current) return;
    const map = L.map(mapContainerRef.current, {
      center: [18.5204, 73.8567],
      zoom: 12,
      zoomControl: false
    });
    L.control.zoom({ position: 'bottomleft' }).addTo(map);

    const tile = L.tileLayer(TILE_URLS.dark.url, {
      attribution: TILE_URLS.dark.attribution,
      maxZoom: 19
    }).addTo(map);

    tileLayerRef.current = tile;
    routeLayerRef.current = L.layerGroup().addTo(map);
    stopLayerRef.current = L.layerGroup().addTo(map);
    mapRef.current = map;

    return () => {
      map.remove();
      mapRef.current = null;
      busMarkersRef.current.clear();
    };
  }, []);

  // Switch map tile theme
  useEffect(() => {
    if (!mapRef.current) return;
    if (tileLayerRef.current) {
      mapRef.current.removeLayer(tileLayerRef.current);
    }
    const cfg = TILE_URLS[tileStyle];
    tileLayerRef.current = L.tileLayer(cfg.url, {
      attribution: cfg.attribution,
      maxZoom: 19
    }).addTo(mapRef.current);
  }, [tileStyle]);

  // Draw route polylines and stops
  useEffect(() => {
    const rGroup = routeLayerRef.current;
    const sGroup = stopLayerRef.current;
    if (!rGroup || !sGroup) return;

    rGroup.clearLayers();
    sGroup.clearLayers();

    routes.forEach((route) => {
      if (route.polyline.length < 2) return;
      const isSelected = selectedRouteId === null || selectedRouteId === route.id;
      const line = L.polyline(route.polyline, {
        color: route.colorHex || '#38bdf8',
        weight: selectedRouteId === route.id ? 6 : 3,
        opacity: isSelected ? (selectedRouteId === route.id ? 0.95 : 0.6) : 0.14
      });
      line.bindTooltip(`Route ${route.routeCode}: ${route.name}`, { sticky: true });
      line.on('click', () => {
        setSelectedRouteId((prev) => (prev === route.id ? null : route.id));
      });
      line.addTo(rGroup);
    });

    const visibleStopIds = new Set<number>();
    if (selectedRouteId !== null) {
      const r = routes.find((rt) => rt.id === selectedRouteId);
      r?.stops.forEach((s) => visibleStopIds.add(s.stopId));
    }

    stops.forEach((stop) => {
      if (selectedRouteId !== null && !visibleStopIds.has(stop.id)) return;
      const marker = L.circleMarker([stop.latitude, stop.longitude], {
        radius: selectedStop?.id === stop.id ? 8 : 5,
        color: '#f8fafc',
        weight: 2,
        fillColor: selectedStop?.id === stop.id ? '#38bdf8' : '#0f172a',
        fillOpacity: 1
      });
      marker.bindTooltip(`${stop.name} (${stop.area})`, { direction: 'top' });
      marker.on('click', () => {
        setSelectedVehicleId(null);
        setSelectedStop(stop);
      });
      marker.addTo(sGroup);
    });
  }, [routes, stops, selectedRouteId, selectedStop]);

  // Update live moving bus markers smoothly
  useEffect(() => {
    const map = mapRef.current;
    if (!map) return;

    const activeIds = new Set(filteredVehicles.map((v) => v.vehicleId));
    busMarkersRef.current.forEach((marker, id) => {
      if (!activeIds.has(id)) {
        map.removeLayer(marker);
        busMarkersRef.current.delete(id);
      }
    });

    filteredVehicles.forEach((v) => {
      const isSelected = v.vehicleId === selectedVehicleId;
      const isDelayed = v.delaySeconds > 180 || v.status === 'DELAYED';
      const isBreakdown = v.status === 'BREAKDOWN';
      const cls = [
        'bus-pill',
        isDelayed ? 'delayed' : '',
        isBreakdown ? 'breakdown' : '',
        isSelected ? 'selected' : ''
      ]
        .filter(Boolean)
        .join(' ');

      const crowdIcon = v.occupancyLevel === 'OVERCROWDED' ? ' !' : '';
      const icon = L.divIcon({
        className: 'bus-marker-wrap',
        html: `<div class="${cls}" style="background:${v.routeColor || '#0284c7'}">
          <span>${v.routeCode}${crowdIcon}</span>
        </div>`,
        iconSize: [0, 0]
      });

      const existing = busMarkersRef.current.get(v.vehicleId);
      if (existing) {
        existing.setLatLng([v.latitude, v.longitude]);
        existing.setIcon(icon);
      } else {
        const marker = L.marker([v.latitude, v.longitude], { icon });
        marker.on('click', () => {
          setSelectedStop(null);
          setSelectedVehicleId(v.vehicleId);
        });
        marker.addTo(map);
        busMarkersRef.current.set(v.vehicleId, marker);
      }
    });

    if (followBus && selectedVehicle) {
      map.panTo([selectedVehicle.latitude, selectedVehicle.longitude], { animate: true });
    }
  }, [filteredVehicles, selectedVehicleId, followBus, selectedVehicle]);

  // Fetch vehicle upcoming stop ETAs when selected
  useEffect(() => {
    if (selectedVehicleId === null) {
      setVehicleEtas([]);
      return;
    }
    let cancelled = false;
    const load = () => {
      api
        .getVehicleEtas(selectedVehicleId)
        .then((res) => {
          if (!cancelled) setVehicleEtas(res);
        })
        .catch(() => {});
    };
    load();
    const timer = setInterval(load, 4000);
    return () => {
      cancelled = true;
      clearInterval(timer);
    };
  }, [selectedVehicleId]);

  // Fetch stop arrivals when selected
  useEffect(() => {
    if (!selectedStop) {
      setStopEtas([]);
      return;
    }
    let cancelled = false;
    const load = () => {
      api
        .getStopArrivals(selectedStop.id)
        .then((res) => {
          if (!cancelled) setStopEtas(res);
        })
        .catch(() => {});
    };
    load();
    const timer = setInterval(load, 4000);
    return () => {
      cancelled = true;
      clearInterval(timer);
    };
  }, [selectedStop]);

  const handleSelectRoute = (route: TransitRoute) => {
    if (selectedRouteId === route.id) {
      setSelectedRouteId(null);
      return;
    }
    setSelectedRouteId(route.id);
    if (mapRef.current && route.polyline.length >= 2) {
      mapRef.current.fitBounds(L.latLngBounds(route.polyline), { padding: [45, 45] });
    }
  };

  return (
    <div className="map-layout">
      <aside className="sidebar">
        <div className="sidebar-section">
          <div className="search-box">
            <Search size={15} color="#94a3b8" />
            <input
              placeholder="Search route (103, 114), stop, or MH-12..."
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
            />
            {searchQuery && (
              <X
                size={14}
                style={{ cursor: 'pointer', color: '#94a3b8' }}
                onClick={() => setSearchQuery('')}
              />
            )}
          </div>
          <div className="filter-pills">
            {(['ALL', 'DELAYED', 'CROWDED', 'ELECTRIC', 'AC'] as FleetFilter[]).map((f) => (
              <button
                key={f}
                className={`pill ${fleetFilter === f ? 'active' : ''}`}
                onClick={() => setFleetFilter(f)}
              >
                {f === 'ALL' ? `All (${vehicles.length})` : f}
              </button>
            ))}
          </div>
        </div>

        <div className="sidebar-scroll">
          {disruptions.filter((d) => d.active).length > 0 && (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 6, marginBottom: 4 }}>
              {disruptions
                .filter((d) => d.active)
                .slice(0, 2)
                .map((d) => (
                  <div key={d.id} className="disruption-mini">
                    <div style={{ display: 'flex', alignItems: 'center', gap: 6, fontWeight: 700, color: '#fca5a5' }}>
                      <AlertTriangle size={13} />
                      <span>{d.title}</span>
                    </div>
                    <div style={{ fontSize: 11, color: '#cbd5e1', marginTop: 3 }}>
                      +{Math.round(d.delayPenaltySeconds / 60)} min ETA penalty
                    </div>
                  </div>
                ))}
            </div>
          )}

          <div style={{ fontSize: 11, fontWeight: 700, color: '#64748b', textTransform: 'uppercase', letterSpacing: '0.05em', marginTop: 4 }}>
            Pune PMPML Routes ({filteredRoutes.length})
          </div>

          {filteredRoutes.map((route) => {
            const count = vehicles.filter((v) => v.routeId === route.id).length;
            const hasAlert = disruptions.some((d) => d.active && d.routeId === route.id);
            return (
              <div
                key={route.id}
                className={`route-item ${selectedRouteId === route.id ? 'selected' : ''}`}
                onClick={() => handleSelectRoute(route)}
              >
                <div className="route-header">
                  <span className="route-badge" style={{ background: route.colorHex }}>
                    {route.routeCode}
                  </span>
                  <span className="route-name">{route.name}</span>
                  {hasAlert && <AlertTriangle size={14} color="#f87171" />}
                </div>
                <div className="route-meta">
                  <span>
                    {route.stops.length} stops · every {route.headwayMinutes}m
                  </span>
                  <span style={{ color: '#38bdf8', fontWeight: 600 }}>{count} live</span>
                </div>
              </div>
            );
          })}

          {searchQuery.trim().length > 0 && (
            <>
              <div style={{ fontSize: 11, fontWeight: 700, color: '#64748b', textTransform: 'uppercase', marginTop: 6 }}>
                Matching Stops
              </div>
              {stops
                .filter(
                  (s) =>
                    s.name.toLowerCase().includes(searchQuery.toLowerCase()) ||
                    s.area.toLowerCase().includes(searchQuery.toLowerCase())
                )
                .slice(0, 6)
                .map((stop) => (
                  <div
                    key={stop.id}
                    className="route-item"
                    onClick={() => {
                      setSelectedVehicleId(null);
                      setSelectedStop(stop);
                      mapRef.current?.setView([stop.latitude, stop.longitude], 14);
                    }}
                  >
                    <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                      <MapPin size={14} color="#38bdf8" />
                      <span style={{ fontSize: 13, fontWeight: 600 }}>{stop.name}</span>
                    </div>
                    <div className="route-meta">
                      <span>{stop.area}</span>
                      <span className="mono">{stop.stopCode}</span>
                    </div>
                  </div>
                ))}
            </>
          )}
        </div>
      </aside>

      <div className="map-stage">
        <div ref={mapContainerRef} style={{ width: '100%', height: '100%' }} />

        <div className="map-floating-controls">
          <div className="map-layer-switch">
            {(['dark', 'voyager', 'osm'] as TileStyle[]).map((style) => (
              <button
                key={style}
                className={`map-layer-btn ${tileStyle === style ? 'active' : ''}`}
                onClick={() => setTileStyle(style)}
              >
                {style === 'dark' ? 'Dark' : style === 'voyager' ? 'Clean' : 'OSM'}
              </button>
            ))}
          </div>
          {selectedRouteId !== null && (
            <button
              className="btn btn-sm"
              onClick={() => {
                setSelectedRouteId(null);
                mapRef.current?.setView([18.5204, 73.8567], 12);
              }}
            >
              Show All Routes
            </button>
          )}
        </div>

        {/* Selected Bus Live Card */}
        {selectedVehicle && (
          <div className="detail-drawer">
            <div className="drawer-header">
              <div>
                <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                  <span className="route-badge" style={{ background: selectedVehicle.routeColor }}>
                    {selectedVehicle.routeCode}
                  </span>
                  <strong>{selectedVehicle.fleetNumber}</strong>
                  <span className="mono" style={{ fontSize: 11, color: '#94a3b8' }}>
                    {selectedVehicle.registrationNumber}
                  </span>
                </div>
                <div style={{ fontSize: 12, color: '#94a3b8', marginTop: 4 }}>
                  {selectedVehicle.routeName} · {selectedVehicle.depot}
                </div>
              </div>
              <div style={{ display: 'flex', gap: 6 }}>
                <button
                  className={`btn btn-sm ${followBus ? 'btn-primary' : ''}`}
                  onClick={() => setFollowBus((f) => !f)}
                  title="Lock map camera to this bus"
                >
                  <Crosshair size={13} />
                  {followBus ? 'Following' : 'Follow'}
                </button>
                <button
                  className="btn btn-sm"
                  onClick={() => {
                    setSelectedVehicleId(null);
                    setFollowBus(false);
                  }}
                >
                  <X size={14} />
                </button>
              </div>
            </div>

            <div className="drawer-body">
              <div className="kpi-grid">
                <div className="kpi-box">
                  <div className="kpi-label">Live Speed</div>
                  <div className="kpi-value">{selectedVehicle.speedKmh.toFixed(1)} km/h</div>
                </div>
                <div className="kpi-box">
                  <div className="kpi-label">Crowding</div>
                  <div className="kpi-value">{selectedVehicle.occupancyPercent}%</div>
                </div>
                <div className="kpi-box">
                  <div className="kpi-label">Schedule</div>
                  <div
                    className="kpi-value"
                    style={{ color: selectedVehicle.delaySeconds > 180 ? '#fbbf24' : '#34d399' }}
                  >
                    {selectedVehicle.delaySeconds > 60
                      ? `+${Math.round(selectedVehicle.delaySeconds / 60)}m late`
                      : 'On Time'}
                  </div>
                </div>
              </div>

              <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                <span className={`tag tag-${selectedVehicle.occupancyLevel.toLowerCase()}`}>
                  <Users size={11} /> {selectedVehicle.occupancyLevel} ({selectedVehicle.passengerCount}/
                  {selectedVehicle.capacity})
                </span>
                {selectedVehicle.electric && (
                  <span className="tag tag-low">
                    <Zap size={11} /> E-Bus
                  </span>
                )}
                {selectedVehicle.acBus && <span className="tag tag-medium">AC</span>}
              </div>

              <div>
                <div style={{ fontSize: 12, fontWeight: 700, marginBottom: 6, display: 'flex', alignItems: 'center', gap: 6 }}>
                  <Sparkles size={13} color="#38bdf8" />
                  Upcoming Stops (Pattern-Predicted ETA)
                </div>
                {vehicleEtas.length === 0 ? (
                  <div style={{ fontSize: 12, color: '#94a3b8' }}>Turning at terminus...</div>
                ) : (
                  <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
                    {vehicleEtas.slice(0, 5).map((eta) => (
                      <div
                        key={eta.stopId}
                        style={{
                          display: 'flex',
                          justifyContent: 'space-between',
                          alignItems: 'center',
                          padding: '7px 10px',
                          background: '#161f33',
                          borderRadius: 9,
                          border: '1px solid rgba(148,163,184,0.14)'
                        }}
                      >
                        <div>
                          <div style={{ fontSize: 12, fontWeight: 600 }}>{eta.stopName}</div>
                          <div style={{ fontSize: 10, color: '#64748b' }}>
                            {(eta.distanceRemainingMeters / 1000).toFixed(2)} km · {eta.predictionBasis}
                          </div>
                        </div>
                        <div style={{ textAlign: 'right' }}>
                          <div style={{ fontSize: 13, fontWeight: 800, color: '#38bdf8' }}>
                            {formatEtaWindow(eta)}
                          </div>
                          <div style={{ fontSize: 10, color: eta.delaySeconds > 90 ? '#fbbf24' : '#34d399' }}>
                            {eta.delaySeconds > 60
                              ? `+${Math.round(eta.delaySeconds / 60)}m vs sched`
                              : 'On sched'}
                          </div>
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            </div>
          </div>
        )}

        {/* Selected Stop Live Arrival Board */}
        {selectedStop && (
          <div className="detail-drawer">
            <div className="drawer-header">
              <div>
                <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
                  <MapPin size={15} color="#38bdf8" />
                  <strong>{selectedStop.name}</strong>
                </div>
                <div style={{ fontSize: 12, color: '#94a3b8', marginTop: 3 }}>
                  {selectedStop.area} · <span className="mono">{selectedStop.stopCode}</span>
                </div>
              </div>
              <div style={{ display: 'flex', gap: 6 }}>
                <button
                  className="btn btn-sm btn-primary"
                  onClick={() => onQuickSubscribe(null, selectedStop.id)}
                >
                  Alert Me
                </button>
                <button className="btn btn-sm" onClick={() => setSelectedStop(null)}>
                  <X size={14} />
                </button>
              </div>
            </div>

            <div className="drawer-body">
              <div style={{ fontSize: 12, fontWeight: 700, display: 'flex', alignItems: 'center', gap: 6 }}>
                <Clock size={13} color="#38bdf8" />
                Live Arrivals & Historical Pattern Breakdown
              </div>

              {stopEtas.length === 0 ? (
                <div style={{ fontSize: 12, color: '#94a3b8' }}>
                  No active buses currently approaching this stop in their current direction.
                </div>
              ) : (
                <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
                  {stopEtas.slice(0, 6).map((eta) => (
                    <div
                      key={`${eta.vehicleId}-${eta.routeId}`}
                      style={{
                        padding: '10px 12px',
                        background: '#161f33',
                        borderRadius: 10,
                        border: '1px solid rgba(148,163,184,0.16)'
                      }}
                    >
                      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                        <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                          <span className="route-badge" style={{ background: eta.routeColor }}>
                            {eta.routeCode}
                          </span>
                          <div>
                            <div style={{ fontSize: 13, fontWeight: 700 }}>{eta.fleetNumber}</div>
                            <div style={{ fontSize: 11, color: '#94a3b8' }}>
                              {(eta.distanceRemainingMeters / 1000).toFixed(2)} km away · {eta.currentSpeedKmh.toFixed(0)} km/h
                            </div>
                          </div>
                        </div>
                        <div style={{ textAlign: 'right' }}>
                          <div style={{ fontSize: 16, fontWeight: 800, color: '#38bdf8' }}>
                            {formatEtaWindow(eta)}
                          </div>
                          <div style={{ fontSize: 10, color: '#94a3b8' }}>
                            Conf {(eta.confidenceScore * 100).toFixed(0)}%
                          </div>
                        </div>
                      </div>
                      <div
                        style={{
                          marginTop: 7,
                          paddingTop: 7,
                          borderTop: '1px solid rgba(148,163,184,0.12)',
                          display: 'flex',
                          justifyContent: 'space-between',
                          fontSize: 10,
                          color: '#94a3b8'
                        }}
                      >
                        <span>
                          Hist: {Math.round(eta.historicalPatternSeconds / 60)}m · Live:{' '}
                          {Math.round(eta.liveSpeedSeconds / 60)}m · Dwell: {eta.dwellSeconds}s
                          {eta.disruptionPenaltySeconds > 0
                            ? ` · Disrupt +${Math.round(eta.disruptionPenaltySeconds / 60)}m`
                            : ''}
                        </span>
                        <span className={`tag tag-${eta.occupancyLevel.toLowerCase()}`}>
                          {eta.occupancyPercent}%
                        </span>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>
        )}
      </div>
    </div>
  );
};
