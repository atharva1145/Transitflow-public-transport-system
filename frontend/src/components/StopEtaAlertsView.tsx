import React, { useEffect, useState } from 'react';
import { ArrowRight, BellPlus, Clock, Compass, MapPin, Route, Sparkles, Trash2 } from 'lucide-react';
import { api, formatEtaWindow } from '../api';
import {
  PassengerAlertSubscription,
  StopEtaPrediction,
  TransitRoute,
  TransitStop,
  TripPlanOption
} from '../types';

interface Props {
  routes: TransitRoute[];
  stops: TransitStop[];
  preselectedStopId: number | null;
}

const PUNE_HUBS = [
  { label: 'Swargate Hub', lat: 18.499, lon: 73.8583 },
  { label: 'Shivajinagar', lat: 18.5342, lon: 73.8483 },
  { label: 'Pune Station', lat: 18.5196, lon: 73.8554 },
  { label: 'Deccan Gymkhana', lat: 18.5184, lon: 73.8406 },
  { label: 'Hinjawadi Ph 1', lat: 18.5936, lon: 73.738 },
  { label: 'Hadapsar', lat: 18.5003, lon: 73.9392 }
];

export const StopEtaAlertsView: React.FC<Props> = ({ routes, stops, preselectedStopId }) => {
  const [selectedStopId, setSelectedStopId] = useState<number>(
    preselectedStopId ?? stops[4]?.id ?? stops[0]?.id ?? 1
  );
  const [arrivals, setArrivals] = useState<StopEtaPrediction[]>([]);
  const [nearbyStops, setNearbyStops] = useState<TransitStop[]>([]);
  const [subscriptions, setSubscriptions] = useState<PassengerAlertSubscription[]>([]);

  // Trip planner state
  const [fromStopId, setFromStopId] = useState<number>(stops[4]?.id ?? stops[0]?.id ?? 1);
  const [toStopId, setToStopId] = useState<number>(stops[33]?.id ?? stops[8]?.id ?? 2);
  const [tripPlans, setTripPlans] = useState<TripPlanOption[]>([]);
  const [planLoading, setPlanLoading] = useState(false);

  const [passengerName, setPassengerName] = useState('Commuter');
  const [subRouteId, setSubRouteId] = useState<string>('');
  const [notifyMin, setNotifyMin] = useState(5);
  const [notifyDelay, setNotifyDelay] = useState(true);
  const [notifyCrowd, setNotifyCrowd] = useState(true);

  useEffect(() => {
    if (preselectedStopId) setSelectedStopId(preselectedStopId);
  }, [preselectedStopId]);

  const loadArrivals = () => {
    if (!selectedStopId) return;
    api.getStopArrivals(selectedStopId).then(setArrivals).catch(() => {});
  };

  const loadSubscriptions = () => {
    api.getSubscriptions().then(setSubscriptions).catch(() => {});
  };

  useEffect(() => {
    loadArrivals();
    const t = setInterval(loadArrivals, 4000);
    return () => clearInterval(t);
  }, [selectedStopId]);

  useEffect(() => {
    loadSubscriptions();
    api.getNearbyStops(18.499, 73.8583, 2000).then(setNearbyStops).catch(() => {});
  }, []);

  const handlePlanTrip = async (e?: React.FormEvent) => {
    e?.preventDefault();
    if (!fromStopId || !toStopId || fromStopId === toStopId) return;
    setPlanLoading(true);
    try {
      const plans = await api.planTrip(fromStopId, toStopId);
      setTripPlans(plans);
    } catch {
      setTripPlans([]);
    } finally {
      setPlanLoading(false);
    }
  };

  useEffect(() => {
    if (stops.length >= 2 && fromStopId !== toStopId) {
      handlePlanTrip();
    }
  }, [stops.length]);

  const handleHubLookup = (lat: number, lon: number) => {
    api.getNearbyStops(lat, lon, 2500).then((list) => {
      setNearbyStops(list);
      if (list[0]) setSelectedStopId(list[0].id);
    });
  };

  const handleSubscribe = async (e: React.FormEvent) => {
    e.preventDefault();
    await api.createSubscription({
      passengerName,
      channel: 'WEB_PUSH',
      routeId: subRouteId ? Number(subRouteId) : null,
      stopId: selectedStopId,
      notifyMinutesBefore: notifyMin,
      notifyOnDelay: notifyDelay,
      notifyOnOvercrowding: notifyCrowd
    });
    loadSubscriptions();
  };

  const selectedStop = stops.find((s) => s.id === selectedStopId);

  return (
    <div className="page-scroll">
      <div className="page-container">
        {/* Origin-to-Destination Trip Planner */}
        <div className="card">
          <div className="card-title">
            <span style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
              <Route size={18} color="#38bdf8" />
              Pune PMPML Trip Planner (Direct & 1-Transfer Hubs)
            </span>
          </div>
          <form
            onSubmit={handlePlanTrip}
            style={{ display: 'flex', flexWrap: 'wrap', gap: 10, alignItems: 'flex-end', marginBottom: 14 }}
          >
            <div className="field" style={{ flex: 1, minWidth: 210 }}>
              <label>Origin Stop</label>
              <select value={fromStopId} onChange={(e) => setFromStopId(Number(e.target.value))}>
                {stops.map((s) => (
                  <option key={s.id} value={s.id}>
                    {s.name} ({s.area})
                  </option>
                ))}
              </select>
            </div>
            <div className="field" style={{ flex: 1, minWidth: 210 }}>
              <label>Destination Stop</label>
              <select value={toStopId} onChange={(e) => setToStopId(Number(e.target.value))}>
                {stops.map((s) => (
                  <option key={s.id} value={s.id}>
                    {s.name} ({s.area})
                  </option>
                ))}
              </select>
            </div>
            <button className="btn btn-primary" type="submit" disabled={planLoading || fromStopId === toStopId}>
              {planLoading ? 'Planning...' : 'Find Routes'}
            </button>
          </form>

          {tripPlans.length === 0 ? (
            <div style={{ fontSize: 12, color: '#94a3b8' }}>
              Select distinct origin and destination stops to compute direct or 1-transfer routes.
            </div>
          ) : (
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(290px, 1fr))', gap: 10 }}>
              {tripPlans.slice(0, 4).map((plan, idx) => (
                <div
                  key={idx}
                  style={{
                    padding: '11px 13px',
                    borderRadius: 12,
                    background: '#161f33',
                    border: '1px solid rgba(148,163,184,0.18)'
                  }}
                >
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8 }}>
                    <span className={`tag ${plan.transferCount === 0 ? 'tag-low' : 'tag-medium'}`}>
                      {plan.transferCount === 0 ? 'Direct' : '1 Transfer'}
                    </span>
                    <strong style={{ color: '#38bdf8', fontSize: 15 }}>~{plan.totalEstimatedMinutes} min</strong>
                  </div>
                  <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
                    {plan.legs.map((leg, lIdx) => (
                      <div key={lIdx} style={{ fontSize: 12, display: 'flex', alignItems: 'center', gap: 6, flexWrap: 'wrap' }}>
                        <span className="route-badge" style={{ background: leg.routeColor }}>
                          {leg.routeCode}
                        </span>
                        <span>{leg.fromStopName}</span>
                        <ArrowRight size={12} color="#64748b" />
                        <span>{leg.toStopName}</span>
                        <span style={{ color: '#94a3b8', fontSize: 11 }}>
                          ({leg.estimatedMinutes}m ride · {leg.waitMinutes}m wait
                          {leg.nextBusFleet ? ` · ${leg.nextBusFleet}` : ''})
                        </span>
                      </div>
                    ))}
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>

        <div className="card">
          <div className="card-title">
            <span style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
              <Compass size={18} color="#38bdf8" />
              Nearby Pune Stops Finder (Spatial Query)
            </span>
          </div>
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8, marginBottom: 12 }}>
            {PUNE_HUBS.map((h) => (
              <button
                key={h.label}
                className="btn btn-sm"
                onClick={() => handleHubLookup(h.lat, h.lon)}
              >
                <MapPin size={12} color="#38bdf8" />
                Near {h.label}
              </button>
            ))}
          </div>
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8 }}>
            {nearbyStops.map((s) => (
              <button
                key={s.id}
                className={`pill ${selectedStopId === s.id ? 'active' : ''}`}
                onClick={() => setSelectedStopId(s.id)}
              >
                {s.name} ({s.distanceMeters ? `${Math.round(s.distanceMeters)}m` : s.area})
              </button>
            ))}
          </div>
        </div>

        <div className="grid-2">
          <div className="card">
            <div className="card-title">
              <span style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                <Clock size={18} color="#38bdf8" />
                Live Arrival Board: {selectedStop?.name ?? 'Select Stop'}
              </span>
              <select
                value={selectedStopId}
                onChange={(e) => setSelectedStopId(Number(e.target.value))}
                style={{
                  background: '#161f33',
                  color: '#f8fafc',
                  border: '1px solid rgba(148,163,184,0.2)',
                  borderRadius: 8,
                  padding: '5px 10px'
                }}
              >
                {stops.map((s) => (
                  <option key={s.id} value={s.id}>
                    {s.name} ({s.area})
                  </option>
                ))}
              </select>
            </div>

            {arrivals.length === 0 ? (
              <div style={{ color: '#94a3b8', fontSize: 13 }}>
                No buses currently approaching this stop. Try another major hub like Swargate or Shivajinagar.
              </div>
            ) : (
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Route / Bus</th>
                    <th>Predicted Window</th>
                    <th>Pattern vs Sched</th>
                    <th>Load</th>
                  </tr>
                </thead>
                <tbody>
                  {arrivals.map((eta) => (
                    <tr key={`${eta.vehicleId}-${eta.routeId}`}>
                      <td>
                        <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                          <span className="route-badge" style={{ background: eta.routeColor }}>
                            {eta.routeCode}
                          </span>
                          <div>
                            <div style={{ fontWeight: 700 }}>{eta.fleetNumber}</div>
                            <div style={{ fontSize: 11, color: '#94a3b8' }}>
                              {(eta.distanceRemainingMeters / 1000).toFixed(2)} km · {eta.currentSpeedKmh.toFixed(0)} km/h
                            </div>
                          </div>
                        </div>
                      </td>
                      <td>
                        <div style={{ fontSize: 15, fontWeight: 800, color: '#38bdf8' }}>
                          {formatEtaWindow(eta)}
                        </div>
                        <div style={{ fontSize: 10, color: '#94a3b8' }}>
                          {Math.round(eta.confidenceScore * 100)}% conf
                        </div>
                      </td>
                      <td>
                        <div style={{ fontSize: 11, display: 'flex', alignItems: 'center', gap: 4 }}>
                          <Sparkles size={11} color="#38bdf8" />
                          {eta.predictionBasis}
                        </div>
                        <div style={{ fontSize: 11, color: eta.delaySeconds > 90 ? '#fbbf24' : '#34d399' }}>
                          Sched {Math.max(1, Math.round(eta.scheduledArrivalSeconds / 60))}m (
                          {eta.delaySeconds > 0 ? `+${Math.round(eta.delaySeconds / 60)}m` : 'On time'})
                        </div>
                      </td>
                      <td>
                        <span className={`tag tag-${eta.occupancyLevel.toLowerCase()}`}>
                          {eta.occupancyPercent}%
                        </span>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </div>

          <div className="card">
            <div className="card-title">
              <span style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                <BellPlus size={18} color="#38bdf8" />
                Passenger Arrival & Delay Alerts
              </span>
            </div>
            <form onSubmit={handleSubscribe} className="form-grid" style={{ marginBottom: 16 }}>
              <div className="field">
                <label>Passenger Name</label>
                <input
                  value={passengerName}
                  onChange={(e) => setPassengerName(e.target.value)}
                  required
                />
              </div>
              <div className="field">
                <label>Filter Route (optional)</label>
                <select value={subRouteId} onChange={(e) => setSubRouteId(e.target.value)}>
                  <option value="">Any Route at Stop</option>
                  {routes.map((r) => (
                    <option key={r.id} value={r.id}>
                      {r.routeCode} — {r.name}
                    </option>
                  ))}
                </select>
              </div>
              <div className="field">
                <label>Notify Minutes Before Arrival</label>
                <input
                  type="number"
                  min={1}
                  max={30}
                  value={notifyMin}
                  onChange={(e) => setNotifyMin(Number(e.target.value))}
                />
              </div>
              <div className="field" style={{ justifyContent: 'flex-end', gap: 6 }}>
                <label style={{ display: 'flex', alignItems: 'center', gap: 6, cursor: 'pointer' }}>
                  <input
                    type="checkbox"
                    checked={notifyDelay}
                    onChange={(e) => setNotifyDelay(e.target.checked)}
                  />
                  Notify on delays
                </label>
                <label style={{ display: 'flex', alignItems: 'center', gap: 6, cursor: 'pointer' }}>
                  <input
                    type="checkbox"
                    checked={notifyCrowd}
                    onChange={(e) => setNotifyCrowd(e.target.checked)}
                  />
                  Notify on overcrowding
                </label>
              </div>
              <div style={{ gridColumn: '1 / -1' }}>
                <button className="btn btn-primary" type="submit">
                  <BellPlus size={14} /> Subscribe for {selectedStop?.name}
                </button>
              </div>
            </form>

            <div style={{ fontSize: 12, fontWeight: 700, color: '#94a3b8', marginBottom: 8 }}>
              Active Alert Subscriptions ({subscriptions.length})
            </div>
            <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
              {subscriptions.map((sub) => {
                const stopName = stops.find((s) => s.id === sub.stopId)?.name ?? 'All Stops';
                const routeCode = routes.find((r) => r.id === sub.routeId)?.routeCode ?? 'Any Route';
                return (
                  <div
                    key={sub.id}
                    style={{
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                      padding: '8px 12px',
                      background: '#161f33',
                      borderRadius: 10,
                      border: '1px solid rgba(148,163,184,0.14)'
                    }}
                  >
                    <div>
                      <div style={{ fontSize: 13, fontWeight: 600 }}>
                        {sub.passengerName} · {stopName}
                      </div>
                      <div style={{ fontSize: 11, color: '#94a3b8' }}>
                        Route {routeCode} · {sub.notifyMinutesBefore} min window
                      </div>
                    </div>
                    <button
                      className="btn btn-sm btn-danger"
                      onClick={() => api.deleteSubscription(sub.id).then(loadSubscriptions)}
                    >
                      <Trash2 size={13} />
                    </button>
                  </div>
                );
              })}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};
