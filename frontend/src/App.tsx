import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Client } from '@stomp/stompjs';
import {
  Activity,
  BarChart3,
  Bell,
  Bus,
  Clock,
  Map as MapIcon,
  Sliders,
  X
} from 'lucide-react';
import { api } from './api';
import {
  DisruptionEvent,
  LiveVehicleState,
  PassengerNotification,
  SystemOverview,
  TransitRoute,
  TransitStop
} from './types';
import { LiveMapView } from './components/LiveMapView';
import { StopEtaAlertsView } from './components/StopEtaAlertsView';
import { OperatorPanelView } from './components/OperatorPanelView';
import { AnalyticsView } from './components/AnalyticsView';

type Tab = 'map' | 'stops' | 'operator' | 'analytics';

export const App: React.FC = () => {
  const [tab, setTab] = useState<Tab>('map');
  const [routes, setRoutes] = useState<TransitRoute[]>([]);
  const [stops, setStops] = useState<TransitStop[]>([]);
  const [vehicles, setVehicles] = useState<LiveVehicleState[]>([]);
  const [disruptions, setDisruptions] = useState<DisruptionEvent[]>([]);
  const [notifications, setNotifications] = useState<PassengerNotification[]>([]);
  const [overview, setOverview] = useState<SystemOverview | null>(null);

  const [wsConnected, setWsConnected] = useState(false);
  const [notifOpen, setNotifOpen] = useState(false);
  const [toast, setToast] = useState<string | null>(null);
  const [preselectedStopId, setPreselectedStopId] = useState<number | null>(null);

  const stompRef = useRef<Client | null>(null);

  const showToast = useCallback((msg: string) => {
    setToast(msg);
  }, []);

  useEffect(() => {
    if (!toast) return;
    const t = setTimeout(() => setToast(null), 4000);
    return () => clearTimeout(t);
  }, [toast]);

  const loadSnapshot = useCallback(async () => {
    try {
      const [r, s, v, d, n, o] = await Promise.all([
        api.getRoutes(),
        api.getStops(),
        api.getLiveVehicles(),
        api.getDisruptions(false),
        api.getNotifications(),
        api.getAnalyticsOverview()
      ]);
      setRoutes(r);
      setStops(s);
      setVehicles(v);
      setDisruptions(d);
      setNotifications(n);
      setOverview(o);
    } catch {
      // Backend might still be booting
    }
  }, []);

  useEffect(() => {
    loadSnapshot();
    const poll = setInterval(() => {
      api.getLiveVehicles().then(setVehicles).catch(() => {});
      api.getAnalyticsOverview().then(setOverview).catch(() => {});
      api.getDisruptions(false).then(setDisruptions).catch(() => {});
    }, 5000);
    return () => clearInterval(poll);
  }, [loadSnapshot]);

  // Real-time WebSocket STOMP subscription
  useEffect(() => {
    const proto = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
    const wsUrl = `${proto}//${window.location.host}/ws-native`;

    const client = new Client({
      brokerURL: wsUrl,
      reconnectDelay: 4000,
      onConnect: () => {
        setWsConnected(true);
        client.subscribe('/topic/vehicles', (msg) => {
          const incoming: LiveVehicleState = JSON.parse(msg.body);
          setVehicles((prev) => {
            const idx = prev.findIndex((p) => p.vehicleId === incoming.vehicleId);
            if (idx === -1) return [...prev, incoming];
            const copy = [...prev];
            copy[idx] = incoming;
            return copy;
          });
        });

        client.subscribe('/topic/alerts', () => {
          api.getDisruptions(false).then(setDisruptions).catch(() => {});
        });

        client.subscribe('/topic/notifications', (msg) => {
          const notif: PassengerNotification = JSON.parse(msg.body);
          setNotifications((prev) => [notif, ...prev].slice(0, 50));
          showToast(`${notif.title}: ${notif.message}`);
        });
      },
      onDisconnect: () => setWsConnected(false),
      onWebSocketClose: () => setWsConnected(false)
    });

    client.activate();
    stompRef.current = client;
    return () => {
      client.deactivate();
    };
  }, [showToast]);

  const unreadCount = notifications.filter((n) => !n.readFlag).length;
  const activeDisruptionCount = disruptions.filter((d) => d.active).length;

  return (
    <div className="app-shell">
      <header className="topbar">
        <div className="brand">
          <div className="brand-icon">
            <Bus size={20} />
          </div>
          <div>
            <div className="brand-title">
              TransitFlow
              <span className={`live-pill ${wsConnected ? '' : 'offline'}`}>
                <span className="pulse-dot" />
                {wsConnected ? 'LIVE WS' : 'POLLING'}
              </span>
            </div>
            <div className="brand-sub">Pune PMPML Reliability & Pattern-Predicted ETA Platform</div>
          </div>
        </div>

        <nav className="nav-tabs">
          <button className={`nav-tab ${tab === 'map' ? 'active' : ''}`} onClick={() => setTab('map')}>
            <MapIcon size={15} /> Live Map
          </button>
          <button className={`nav-tab ${tab === 'stops' ? 'active' : ''}`} onClick={() => setTab('stops')}>
            <Clock size={15} /> Stop ETAs & Alerts
          </button>
          <button
            className={`nav-tab ${tab === 'operator' ? 'active' : ''}`}
            onClick={() => setTab('operator')}
          >
            <Sliders size={15} /> Operator Control
          </button>
          <button
            className={`nav-tab ${tab === 'analytics' ? 'active' : ''}`}
            onClick={() => setTab('analytics')}
          >
            <BarChart3 size={15} /> Analytics
          </button>
        </nav>

        <div className="topbar-right">
          <div className="stat-chip">
            <Activity size={13} color="#10b981" />
            <span>
              Buses: <strong>{vehicles.length}</strong>
            </span>
          </div>
          <div className="stat-chip">
            <span>
              OTP: <strong style={{ color: '#34d399' }}>{overview?.networkOtpPercent ?? 85}%</strong>
            </span>
          </div>
          {activeDisruptionCount > 0 && (
            <div className="stat-chip" style={{ borderColor: 'rgba(239,68,68,0.4)' }}>
              <span style={{ color: '#fca5a5' }}>
                Alerts: <strong>{activeDisruptionCount}</strong>
              </span>
            </div>
          )}

          <button
            className="icon-btn"
            onClick={() => {
              setNotifOpen((o) => !o);
              if (!notifOpen && unreadCount > 0) {
                api.markNotificationsRead().then(() => {
                  setNotifications((prev) => prev.map((n) => ({ ...n, readFlag: true })));
                });
              }
            }}
            title="Passenger Notifications"
          >
            <Bell size={17} />
            {unreadCount > 0 && <span className="badge-count">{unreadCount}</span>}
          </button>
        </div>
      </header>

      {notifOpen && (
        <div className="notif-popover">
          <div className="drawer-header">
            <strong style={{ fontSize: 13 }}>Passenger Notifications</strong>
            <button className="btn btn-sm" onClick={() => setNotifOpen(false)}>
              <X size={13} />
            </button>
          </div>
          <div className="drawer-body" style={{ maxHeight: 400 }}>
            {notifications.length === 0 ? (
              <div style={{ fontSize: 12, color: '#94a3b8' }}>
                No notifications yet. Subscribe to a stop or trigger a disruption to test live alerts.
              </div>
            ) : (
              notifications.map((n) => (
                <div
                  key={n.id}
                  style={{
                    padding: '9px 11px',
                    borderRadius: 10,
                    background: '#161f33',
                    border: '1px solid rgba(148,163,184,0.14)'
                  }}
                >
                  <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: 12 }}>
                    <strong>{n.title}</strong>
                    <span className="tag tag-medium">{n.category}</span>
                  </div>
                  <div style={{ fontSize: 11, color: '#cbd5e1', marginTop: 4 }}>{n.message}</div>
                </div>
              ))
            )}
          </div>
        </div>
      )}

      <main className="main-content">
        {tab === 'map' && (
          <LiveMapView
            routes={routes}
            stops={stops}
            vehicles={vehicles}
            disruptions={disruptions}
            onQuickSubscribe={(_routeId, stopId) => {
              if (stopId) setPreselectedStopId(stopId);
              setTab('stops');
            }}
          />
        )}
        {tab === 'stops' && (
          <StopEtaAlertsView
            routes={routes}
            stops={stops}
            preselectedStopId={preselectedStopId}
          />
        )}
        {tab === 'operator' && (
          <OperatorPanelView
            routes={routes}
            stops={stops}
            vehicles={vehicles}
            disruptions={disruptions}
            simulatorRunning={overview?.simulatorRunning ?? true}
            simulatorSpeed={overview?.simulatorSpeedMultiplier ?? 1}
            onRefreshAll={loadSnapshot}
            onToast={showToast}
          />
        )}
        {tab === 'analytics' && <AnalyticsView overview={overview} />}
      </main>

      {toast && (
        <div className="toast-banner">
          <Bell size={15} color="#38bdf8" />
          <span>{toast}</span>
        </div>
      )}
    </div>
  );
};

export default App;
