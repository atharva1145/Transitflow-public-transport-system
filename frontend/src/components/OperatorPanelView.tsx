import React, { useEffect, useState } from 'react';
import {
  AlertTriangle,
  Bus,
  CheckCircle2,
  Download,
  Lock,
  LogOut,
  Pause,
  Play,
  Plus,
  Route,
  Sliders,
  Unlock,
  Upload,
  Zap
} from 'lucide-react';
import { api, getOperatorToken } from '../api';
import {
  BusVehicle,
  DisruptionEvent,
  DisruptionSeverity,
  DisruptionType,
  LiveVehicleState,
  TransitRoute,
  TransitStop,
  VehicleStatus
} from '../types';

interface Props {
  routes: TransitRoute[];
  stops: TransitStop[];
  vehicles: LiveVehicleState[];
  disruptions: DisruptionEvent[];
  simulatorRunning: boolean;
  simulatorSpeed: number;
  onRefreshAll: () => void;
  onToast: (msg: string) => void;
}

export const OperatorPanelView: React.FC<Props> = ({
  routes,
  stops,
  vehicles,
  disruptions,
  simulatorRunning,
  simulatorSpeed,
  onRefreshAll,
  onToast
}) => {
  const [buses, setBuses] = useState<BusVehicle[]>([]);
  const [authenticated, setAuthenticated] = useState<boolean>(Boolean(getOperatorToken()));
  const [loginUser, setLoginUser] = useState('operator');
  const [loginPass, setLoginPass] = useState('transitflow-op-2026');

  // Register Bus Form
  const [fleetNumber, setFleetNumber] = useState('');
  const [regNumber, setRegNumber] = useState('');
  const [depot, setDepot] = useState('Swargate Depot');
  const [capacity, setCapacity] = useState(52);
  const [acBus, setAcBus] = useState(true);
  const [electric, setElectric] = useState(true);
  const [busRouteId, setBusRouteId] = useState<string>(String(routes[0]?.id ?? ''));

  // Report Disruption Form
  const [dRouteId, setDRouteId] = useState<string>(String(routes[0]?.id ?? ''));
  const [dType, setDType] = useState<DisruptionType>('TRAFFIC_CONGESTION');
  const [dSeverity, setDSeverity] = useState<DisruptionSeverity>('HIGH');
  const [dTitle, setDTitle] = useState('');
  const [dDesc, setDDesc] = useState('');
  const [dPenaltyMin, setDPenaltyMin] = useState(5);

  // Register Route Form
  const [rCode, setRCode] = useState('');
  const [rName, setRName] = useState('');
  const [rOrigin, setROrigin] = useState('');
  const [rDest, setRDest] = useState('');
  const [rColor, setRColor] = useState('#06b6d4');
  const [rStopIds, setRStopIds] = useState<number[]>([]);

  const loadBuses = () => {
    api.getBuses().then(setBuses).catch(() => {});
  };

  useEffect(() => {
    loadBuses();
  }, [vehicles.length]);

  const handleLogin = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await api.loginOperator(loginUser, loginPass);
      setAuthenticated(true);
      onToast('Signed in as PMPML Operator');
    } catch {
      onToast('Invalid operator credentials');
    }
  };

  const handleLogout = () => {
    api.logoutOperator();
    setAuthenticated(false);
    onToast('Signed out of operator mode');
  };

  const handleToggleSim = async () => {
    try {
      await api.configureSimulator(!simulatorRunning, simulatorSpeed);
      onToast(!simulatorRunning ? 'GPS Simulator resumed' : 'GPS Simulator paused');
      onRefreshAll();
    } catch (err: any) {
      onToast(err.message || 'Sign in as Operator required');
    }
  };

  const handleSpeedChange = async (mult: number) => {
    try {
      await api.configureSimulator(simulatorRunning, mult);
      onToast(`Simulator speed set to ${mult}x`);
      onRefreshAll();
    } catch (err: any) {
      onToast(err.message || 'Sign in as Operator required');
    }
  };

  const handleRegisterBus = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await api.registerBus({
        fleetNumber,
        registrationNumber: regNumber,
        depot,
        capacity,
        acBus,
        electric,
        assignedRouteId: busRouteId ? Number(busRouteId) : null
      });
      setFleetNumber('');
      setRegNumber('');
      loadBuses();
      onRefreshAll();
      onToast(`Registered new bus ${fleetNumber}`);
    } catch (err: any) {
      onToast(err.message || 'Failed to register bus');
    }
  };

  const handleReportDisruption = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await api.reportDisruption({
        routeId: dRouteId ? Number(dRouteId) : null,
        stopId: null,
        vehicleId: null,
        type: dType,
        severity: dSeverity,
        title: dTitle,
        description: dDesc,
        delayPenaltySeconds: dPenaltyMin * 60,
        reportedBy: 'PMPML Control Room'
      });
      setDTitle('');
      setDDesc('');
      onRefreshAll();
      onToast('Disruption reported and broadcast via WebSocket');
    } catch (err: any) {
      onToast(err.message || 'Failed to report disruption');
    }
  };

  const handleRegisterRoute = async (e: React.FormEvent) => {
    e.preventDefault();
    if (rStopIds.length < 2) {
      onToast('Select at least 2 stops for a new route');
      return;
    }
    try {
      await api.registerRoute({
        routeCode: rCode,
        name: rName,
        origin: rOrigin,
        destination: rDest,
        colorHex: rColor,
        headwayMinutes: 15,
        avgScheduledSpeedKmh: 22,
        stopIds: rStopIds
      });
      setRCode('');
      setRName('');
      setROrigin('');
      setRDest('');
      setRStopIds([]);
      onRefreshAll();
      onToast(`Route ${rCode} created with road-snapped polyline`);
    } catch (err: any) {
      onToast(err.message || 'Failed to create route');
    }
  };

  const handleGtfsUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    try {
      const res = await api.importGtfsZip(file);
      onRefreshAll();
      onToast(`GTFS Imported: ${res.routesImported} routes, ${res.stopsImported} stops`);
    } catch (err: any) {
      onToast(err.message || 'GTFS import failed');
    }
  };

  const triggerDemoBreakdown = async () => {
    const bus = buses.find((b) => b.status === 'IN_SERVICE');
    if (!bus) return;
    try {
      await api.reportDisruption({
        routeId: bus.assignedRoute?.id ?? null,
        stopId: null,
        vehicleId: bus.id,
        type: 'BREAKDOWN',
        severity: 'CRITICAL',
        title: `Breakdown on ${bus.fleetNumber} (Route ${bus.assignedRoute?.routeCode ?? '-'})`,
        description: 'Simulated mechanical fault — replacement shuttle dispatched from depot.',
        delayPenaltySeconds: 420,
        reportedBy: 'Operator Demo Trigger'
      });
      loadBuses();
      onRefreshAll();
      onToast(`Simulated breakdown on ${bus.fleetNumber}`);
    } catch (err: any) {
      onToast(err.message || 'Sign in as Operator required');
    }
  };

  const handleHoldTrailingBus = async (d: DisruptionEvent) => {
    if (!d.vehicleId) return;
    try {
      await api.updateBusStatus(d.vehicleId, 'LAYOVER');
      await api.resolveDisruption(d.id);
      loadBuses();
      onRefreshAll();
      onToast('Trailing bus held at layover to restore headway');
    } catch (err: any) {
      onToast(err.message || 'Sign in as Operator required');
    }
  };

  return (
    <div className="page-scroll">
      <div className="page-container">
        {/* Operator JWT Authentication Banner */}
        <div className="card" style={{ borderColor: authenticated ? 'rgba(16,185,129,0.4)' : 'rgba(245,158,11,0.4)' }}>
          <div className="card-title" style={{ marginBottom: authenticated ? 0 : 12 }}>
            <span style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
              {authenticated ? <Unlock size={17} color="#34d399" /> : <Lock size={17} color="#fbbf24" />}
              {authenticated ? 'Operator Authenticated (ROLE_OPERATOR JWT Active)' : 'Operator Authentication Required for Mutations'}
            </span>
            {authenticated && (
              <button className="btn btn-sm" onClick={handleLogout}>
                <LogOut size={13} /> Sign Out
              </button>
            )}
          </div>
          {!authenticated && (
            <form onSubmit={handleLogin} style={{ display: 'flex', flexWrap: 'wrap', gap: 10, alignItems: 'flex-end' }}>
              <div className="field">
                <label>Username</label>
                <input value={loginUser} onChange={(e) => setLoginUser(e.target.value)} required />
              </div>
              <div className="field">
                <label>Password</label>
                <input type="password" value={loginPass} onChange={(e) => setLoginPass(e.target.value)} required />
              </div>
              <button className="btn btn-primary" type="submit">
                <Unlock size={14} /> Sign In as Operator
              </button>
            </form>
          )}
        </div>

        {/* Simulator & GTFS Control Bar */}
        <div className="card">
          <div className="card-title">
            <span style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
              <Sliders size={18} color="#38bdf8" />
              Operator Control Center & GPS Simulator
            </span>
            <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
              <button
                className={`btn btn-sm ${simulatorRunning ? 'btn-danger' : 'btn-success'}`}
                onClick={handleToggleSim}
              >
                {simulatorRunning ? <Pause size={14} /> : <Play size={14} />}
                {simulatorRunning ? 'Pause GPS Stream' : 'Resume GPS Stream'}
              </button>
              {[0.5, 1, 2, 4].map((mult) => (
                <button
                  key={mult}
                  className={`btn btn-sm ${simulatorSpeed === mult ? 'btn-primary' : ''}`}
                  onClick={() => handleSpeedChange(mult)}
                >
                  {mult}x
                </button>
              ))}
              <button className="btn btn-sm btn-danger" onClick={triggerDemoBreakdown}>
                <Zap size={14} /> Simulate Breakdown
              </button>
              <a className="btn btn-sm" href="/api/gtfs/export-sample" download>
                <Download size={14} /> Export GTFS .zip
              </a>
              <label className="btn btn-sm" style={{ cursor: 'pointer' }}>
                <Upload size={14} /> Import GTFS .zip
                <input type="file" accept=".zip" hidden onChange={handleGtfsUpload} />
              </label>
            </div>
          </div>
          <div style={{ fontSize: 12, color: '#94a3b8' }}>
            GTFS-Realtime feeds:{' '}
            <a href="/api/gtfs-rt/vehicle-positions" target="_blank" rel="noreferrer" style={{ color: '#38bdf8' }}>
              JSON
            </a>{' '}
            ·{' '}
            <a href="/api/gtfs-rt/vehicle-positions.pb" target="_blank" rel="noreferrer" style={{ color: '#38bdf8' }}>
              Binary Protobuf (.pb)
            </a>
          </div>
        </div>

        {/* Active Disruptions & Report Disruption */}
        <div className="grid-2">
          <div className="card">
            <div className="card-title">
              <span style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                <AlertTriangle size={18} color="#f59e0b" />
                Report Delay / Disruption
              </span>
            </div>
            <form onSubmit={handleReportDisruption} className="form-grid">
              <div className="field">
                <label>Affected Route</label>
                <select value={dRouteId} onChange={(e) => setDRouteId(e.target.value)}>
                  <option value="">Network-wide</option>
                  {routes.map((r) => (
                    <option key={r.id} value={r.id}>
                      {r.routeCode} — {r.name}
                    </option>
                  ))}
                </select>
              </div>
              <div className="field">
                <label>Disruption Type</label>
                <select value={dType} onChange={(e) => setDType(e.target.value as DisruptionType)}>
                  <option value="TRAFFIC_CONGESTION">Traffic Congestion</option>
                  <option value="BREAKDOWN">Bus Breakdown</option>
                  <option value="DETOUR">Route Detour</option>
                  <option value="SIGNAL_FAILURE">Signal Failure</option>
                  <option value="OVERCROWDING">Severe Overcrowding</option>
                  <option value="BUS_BUNCHING">Bus Bunching</option>
                  <option value="WEATHER">Monsoon / Weather</option>
                </select>
              </div>
              <div className="field">
                <label>Severity</label>
                <select
                  value={dSeverity}
                  onChange={(e) => setDSeverity(e.target.value as DisruptionSeverity)}
                >
                  <option value="LOW">LOW</option>
                  <option value="MEDIUM">MEDIUM</option>
                  <option value="HIGH">HIGH</option>
                  <option value="CRITICAL">CRITICAL</option>
                </select>
              </div>
              <div className="field">
                <label>ETA Delay Penalty (min)</label>
                <input
                  type="number"
                  min={1}
                  max={30}
                  value={dPenaltyMin}
                  onChange={(e) => setDPenaltyMin(Number(e.target.value))}
                />
              </div>
              <div className="field" style={{ gridColumn: '1 / -1' }}>
                <label>Headline</label>
                <input
                  placeholder="e.g. Waterlogging near Deccan Gymkhana"
                  value={dTitle}
                  onChange={(e) => setDTitle(e.target.value)}
                  required
                />
              </div>
              <div className="field" style={{ gridColumn: '1 / -1' }}>
                <label>Details</label>
                <input
                  placeholder="Optional corridor instructions for commuters"
                  value={dDesc}
                  onChange={(e) => setDDesc(e.target.value)}
                />
              </div>
              <div style={{ gridColumn: '1 / -1' }}>
                <button className="btn btn-primary" type="submit">
                  <AlertTriangle size={14} /> Broadcast Disruption
                </button>
              </div>
            </form>
          </div>

          <div className="card">
            <div className="card-title">
              <span>Disruption & Bunching Log ({disruptions.filter((d) => d.active).length} active)</span>
            </div>
            <div style={{ display: 'flex', flexDirection: 'column', gap: 8, maxHeight: 330, overflowY: 'auto' }}>
              {disruptions.map((d) => (
                <div
                  key={d.id}
                  style={{
                    padding: '10px 12px',
                    borderRadius: 10,
                    background: '#161f33',
                    border: `1px solid ${d.active ? 'rgba(239,68,68,0.35)' : 'rgba(148,163,184,0.12)'}`,
                    display: 'flex',
                    justifyContent: 'space-between',
                    alignItems: 'center',
                    gap: 10
                  }}
                >
                  <div>
                    <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
                      <span className={`tag tag-${d.severity.toLowerCase()}`}>{d.severity}</span>
                      <strong style={{ fontSize: 13 }}>{d.title}</strong>
                    </div>
                    <div style={{ fontSize: 11, color: '#94a3b8', marginTop: 3 }}>
                      {d.description || `${d.type} · +${Math.round(d.delayPenaltySeconds / 60)}m penalty`}
                    </div>
                  </div>
                  <div style={{ display: 'flex', gap: 6, flexShrink: 0 }}>
                    {d.active && d.type === 'BUS_BUNCHING' && d.vehicleId && (
                      <button
                        className="btn btn-sm btn-primary"
                        onClick={() => handleHoldTrailingBus(d)}
                      >
                        Hold Bus
                      </button>
                    )}
                    {d.active ? (
                      <button
                        className="btn btn-sm btn-success"
                        onClick={() =>
                          api
                            .resolveDisruption(d.id)
                            .then(() => {
                              loadBuses();
                              onRefreshAll();
                              onToast('Disruption resolved');
                            })
                            .catch((err: any) => onToast(err.message || 'Auth required'))
                        }
                      >
                        <CheckCircle2 size={13} /> Resolve
                      </button>
                    ) : (
                      <span className="tag tag-low">Resolved</span>
                    )}
                  </div>
                </div>
              ))}
            </div>
          </div>
        </div>

        {/* Fleet Management & Route Registration */}
        <div className="grid-2">
          <div className="card">
            <div className="card-title">
              <span style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                <Bus size={18} color="#38bdf8" />
                Register New Bus
              </span>
            </div>
            <form onSubmit={handleRegisterBus} className="form-grid">
              <div className="field">
                <label>Fleet Code</label>
                <input
                  placeholder="e.g. PMP-1039"
                  value={fleetNumber}
                  onChange={(e) => setFleetNumber(e.target.value)}
                  required
                />
              </div>
              <div className="field">
                <label>Registration Number</label>
                <input
                  placeholder="e.g. MH-12-PQ-8890"
                  value={regNumber}
                  onChange={(e) => setRegNumber(e.target.value)}
                  required
                />
              </div>
              <div className="field">
                <label>Depot</label>
                <input value={depot} onChange={(e) => setDepot(e.target.value)} />
              </div>
              <div className="field">
                <label>Assigned Route</label>
                <select value={busRouteId} onChange={(e) => setBusRouteId(e.target.value)}>
                  {routes.map((r) => (
                    <option key={r.id} value={r.id}>
                      {r.routeCode} — {r.name}
                    </option>
                  ))}
                </select>
              </div>
              <div className="field">
                <label>Passenger Capacity</label>
                <input
                  type="number"
                  value={capacity}
                  onChange={(e) => setCapacity(Number(e.target.value))}
                />
              </div>
              <div className="field" style={{ justifyContent: 'flex-end', gap: 6 }}>
                <label style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
                  <input type="checkbox" checked={electric} onChange={(e) => setElectric(e.target.checked)} />
                  Electric Bus
                </label>
                <label style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
                  <input type="checkbox" checked={acBus} onChange={(e) => setAcBus(e.target.checked)} />
                  Air Conditioned
                </label>
              </div>
              <div style={{ gridColumn: '1 / -1' }}>
                <button className="btn btn-primary" type="submit">
                  <Plus size={14} /> Add Bus to Active Fleet
                </button>
              </div>
            </form>
          </div>

          <div className="card">
            <div className="card-title">
              <span style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                <Route size={18} color="#38bdf8" />
                Register New Route
              </span>
            </div>
            <form onSubmit={handleRegisterRoute} className="form-grid">
              <div className="field">
                <label>Route Code</label>
                <input
                  placeholder="e.g. 301"
                  value={rCode}
                  onChange={(e) => setRCode(e.target.value)}
                  required
                />
              </div>
              <div className="field">
                <label>Line Color</label>
                <input type="color" value={rColor} onChange={(e) => setRColor(e.target.value)} />
              </div>
              <div className="field" style={{ gridColumn: '1 / -1' }}>
                <label>Route Name</label>
                <input
                  placeholder="e.g. Swargate - Koregaon Park - Kharadi"
                  value={rName}
                  onChange={(e) => setRName(e.target.value)}
                  required
                />
              </div>
              <div className="field">
                <label>Origin</label>
                <input
                  placeholder="Swargate"
                  value={rOrigin}
                  onChange={(e) => setROrigin(e.target.value)}
                />
              </div>
              <div className="field">
                <label>Destination</label>
                <input
                  placeholder="Kharadi"
                  value={rDest}
                  onChange={(e) => setRDest(e.target.value)}
                />
              </div>
              <div className="field" style={{ gridColumn: '1 / -1' }}>
                <label>Select Ordered Stops ({rStopIds.length} selected)</label>
                <div
                  style={{
                    display: 'flex',
                    flexWrap: 'wrap',
                    gap: 5,
                    maxHeight: 110,
                    overflowY: 'auto',
                    padding: 8,
                    background: '#161f33',
                    borderRadius: 8
                  }}
                >
                  {stops.map((s) => {
                    const idx = rStopIds.indexOf(s.id);
                    const picked = idx >= 0;
                    return (
                      <button
                        type="button"
                        key={s.id}
                        className={`pill ${picked ? 'active' : ''}`}
                        onClick={() =>
                          setRStopIds((prev) =>
                            picked ? prev.filter((id) => id !== s.id) : [...prev, s.id]
                          )
                        }
                      >
                        {picked ? `${idx + 1}. ` : ''}
                        {s.name}
                      </button>
                    );
                  })}
                </div>
              </div>
              <div style={{ gridColumn: '1 / -1' }}>
                <button className="btn btn-primary" type="submit">
                  <Plus size={14} /> Create Route
                </button>
              </div>
            </form>
          </div>
        </div>

        {/* Fleet Assignment Table */}
        <div className="card">
          <div className="card-title">
            <span>Fleet Dispatch Table ({buses.length} Buses)</span>
          </div>
          <div style={{ overflowX: 'auto' }}>
            <table className="data-table">
              <thead>
                <tr>
                  <th>Fleet</th>
                  <th>Registration</th>
                  <th>Depot</th>
                  <th>Assigned Route</th>
                  <th>Status</th>
                </tr>
              </thead>
              <tbody>
                {buses.map((b) => (
                  <tr key={b.id}>
                    <td>
                      <strong>{b.fleetNumber}</strong>{' '}
                      {b.electric && <span className="tag tag-low">EV</span>}
                    </td>
                    <td className="mono">{b.registrationNumber}</td>
                    <td>{b.depot}</td>
                    <td>
                      <select
                        value={b.assignedRoute?.id ?? ''}
                        onChange={(e) =>
                          api
                            .assignBusToRoute(b.id, Number(e.target.value))
                            .then(() => {
                              loadBuses();
                              onRefreshAll();
                              onToast(`Reassigned ${b.fleetNumber}`);
                            })
                            .catch((err: any) => onToast(err.message || 'Auth required'))
                        }
                        style={{
                          background: '#161f33',
                          color: '#f8fafc',
                          border: '1px solid rgba(148,163,184,0.2)',
                          borderRadius: 7,
                          padding: '4px 8px'
                        }}
                      >
                        {routes.map((r) => (
                          <option key={r.id} value={r.id}>
                            {r.routeCode} — {r.name}
                          </option>
                        ))}
                      </select>
                    </td>
                    <td>
                      <select
                        value={b.status}
                        onChange={(e) =>
                          api
                            .updateBusStatus(b.id, e.target.value as VehicleStatus)
                            .then(() => {
                              loadBuses();
                              onRefreshAll();
                            })
                            .catch((err: any) => onToast(err.message || 'Auth required'))
                        }
                        style={{
                          background: '#161f33',
                          color: '#f8fafc',
                          border: '1px solid rgba(148,163,184,0.2)',
                          borderRadius: 7,
                          padding: '4px 8px'
                        }}
                      >
                        <option value="IN_SERVICE">IN_SERVICE</option>
                        <option value="DELAYED">DELAYED</option>
                        <option value="LAYOVER">LAYOVER</option>
                        <option value="BREAKDOWN">BREAKDOWN</option>
                        <option value="OFF_DUTY">OFF_DUTY</option>
                      </select>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      </div>
    </div>
  );
};
