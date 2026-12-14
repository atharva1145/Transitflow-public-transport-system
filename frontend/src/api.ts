import {
  BusVehicle,
  DisruptionEvent,
  DisruptionSeverity,
  DisruptionType,
  GtfsImportResult,
  LiveVehicleState,
  PassengerAlertSubscription,
  PassengerNotification,
  StopEtaPrediction,
  SystemOverview,
  TransitRoute,
  TransitStop,
  TripPlanOption,
  VehicleStatus
} from './types';

const TOKEN_KEY = 'transitflow_operator_token';

export function getOperatorToken(): string | null {
  try {
    return localStorage.getItem(TOKEN_KEY);
  } catch {
    return null;
  }
}

export function setOperatorToken(token: string | null): void {
  try {
    if (token) {
      localStorage.setItem(TOKEN_KEY, token);
    } else {
      localStorage.removeItem(TOKEN_KEY);
    }
  } catch {
    // ignore storage failures
  }
}

export function formatEtaWindow(eta: Pick<StopEtaPrediction, 'predictedArrivalSeconds' | 'minArrivalSeconds' | 'maxArrivalSeconds'>): string {
  const minM = Math.max(1, Math.round((eta.minArrivalSeconds ?? eta.predictedArrivalSeconds) / 60));
  const maxM = Math.max(minM, Math.round((eta.maxArrivalSeconds ?? eta.predictedArrivalSeconds) / 60));
  if (maxM - minM >= 1) {
    return `${minM}–${maxM} min`;
  }
  return `${Math.max(1, Math.round(eta.predictedArrivalSeconds / 60))} min`;
}

async function request<T>(url: string, options?: RequestInit): Promise<T> {
  const token = getOperatorToken();
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
    ...((options?.headers as Record<string, string>) || {})
  };
  if (token) {
    headers['Authorization'] = `Bearer ${token}`;
  }
  const res = await fetch(url, {
    ...options,
    headers
  });
  if (!res.ok) {
    const errText = await res.text();
    throw new Error(errText || `HTTP ${res.status}`);
  }
  return res.json();
}

export const api = {
  loginOperator: async (username: string, password: string) => {
    const res = await request<{ token: string; username: string; role: string }>('/api/auth/login', {
      method: 'POST',
      body: JSON.stringify({ username, password })
    });
    setOperatorToken(res.token);
    return res;
  },
  logoutOperator: () => setOperatorToken(null),

  getRoutes: () => request<TransitRoute[]>('/api/routes'),
  planTrip: (fromStopId: number, toStopId: number) =>
    request<TripPlanOption[]>(`/api/routes/plan?fromStopId=${fromStopId}&toStopId=${toStopId}`),
  snapRouteToRoads: (routeId: number) =>
    request<TransitRoute>(`/api/routes/${routeId}/snap-to-roads`, { method: 'POST' }),

  getStops: (query?: string) =>
    request<TransitStop[]>(query ? `/api/stops?query=${encodeURIComponent(query)}` : '/api/stops'),
  getNearbyStops: (lat: number, lon: number, radiusMeters = 1200) =>
    request<TransitStop[]>(`/api/stops/nearby?lat=${lat}&lon=${lon}&radiusMeters=${radiusMeters}`),
  getStopArrivals: (stopId: number) =>
    request<StopEtaPrediction[]>(`/api/stops/${stopId}/arrivals`),

  getLiveVehicles: (routeId?: number) =>
    request<LiveVehicleState[]>(routeId ? `/api/telemetry/live?routeId=${routeId}` : '/api/telemetry/live'),
  getVehicleEtas: (vehicleId: number) =>
    request<StopEtaPrediction[]>(`/api/telemetry/vehicles/${vehicleId}/eta`),
  ingestGps: (payload: {
    fleetNumber?: string;
    vehicleId?: number;
    latitude: number;
    longitude: number;
    speedKmh?: number;
    occupancyPercent?: number;
  }) =>
    request<LiveVehicleState>('/api/telemetry/gps', {
      method: 'POST',
      body: JSON.stringify(payload)
    }),

  getBuses: () => request<BusVehicle[]>('/api/buses'),
  registerBus: (payload: {
    fleetNumber: string;
    registrationNumber: string;
    depot: string;
    capacity: number;
    acBus: boolean;
    electric: boolean;
    assignedRouteId: number | null;
  }) =>
    request<BusVehicle>('/api/buses', {
      method: 'POST',
      body: JSON.stringify(payload)
    }),
  assignBusToRoute: (busId: number, routeId: number) =>
    request<BusVehicle>(`/api/buses/${busId}/assign/${routeId}`, { method: 'PUT' }),
  updateBusStatus: (busId: number, status: VehicleStatus) =>
    request<BusVehicle>(`/api/buses/${busId}/status`, {
      method: 'PATCH',
      body: JSON.stringify({ status })
    }),

  registerRoute: (payload: {
    routeCode: string;
    name: string;
    origin: string;
    destination: string;
    colorHex: string;
    headwayMinutes: number;
    avgScheduledSpeedKmh: number;
    stopIds: number[];
  }) =>
    request<TransitRoute>('/api/routes', {
      method: 'POST',
      body: JSON.stringify(payload)
    }),

  getDisruptions: (activeOnly = false) =>
    request<DisruptionEvent[]>(`/api/disruptions?activeOnly=${activeOnly}`),
  reportDisruption: (payload: {
    routeId: number | null;
    stopId: number | null;
    vehicleId: number | null;
    type: DisruptionType;
    severity: DisruptionSeverity;
    title: string;
    description: string;
    delayPenaltySeconds: number;
    reportedBy: string;
  }) =>
    request<DisruptionEvent>('/api/disruptions', {
      method: 'POST',
      body: JSON.stringify(payload)
    }),
  resolveDisruption: (id: number) =>
    request<DisruptionEvent>(`/api/disruptions/${id}/resolve`, { method: 'POST' }),

  getNotifications: () => request<PassengerNotification[]>('/api/notifications'),
  markNotificationsRead: () => request<{ status: string }>('/api/notifications/read-all', { method: 'POST' }),
  getSubscriptions: () => request<PassengerAlertSubscription[]>('/api/subscriptions'),
  createSubscription: (payload: {
    passengerName: string;
    channel: string;
    routeId: number | null;
    stopId: number | null;
    notifyMinutesBefore: number;
    notifyOnDelay: boolean;
    notifyOnOvercrowding: boolean;
  }) =>
    request<PassengerAlertSubscription>('/api/subscriptions', {
      method: 'POST',
      body: JSON.stringify(payload)
    }),
  deleteSubscription: (id: number) =>
    request<{ status: string }>(`/api/subscriptions/${id}`, { method: 'DELETE' }),

  getAnalyticsOverview: () => request<SystemOverview>('/api/analytics/overview'),
  configureSimulator: (running?: boolean, speedMultiplier?: number) => {
    const params = new URLSearchParams();
    if (running !== undefined) params.set('running', String(running));
    if (speedMultiplier !== undefined) params.set('speedMultiplier', String(speedMultiplier));
    return request<{ running: boolean; speedMultiplier: number }>(`/api/operator/simulator?${params.toString()}`, {
      method: 'POST'
    });
  },
  importGtfsZip: async (file: File): Promise<GtfsImportResult> => {
    const fd = new FormData();
    fd.append('file', file);
    const token = getOperatorToken();
    const res = await fetch('/api/gtfs/import', {
      method: 'POST',
      headers: token ? { Authorization: `Bearer ${token}` } : undefined,
      body: fd
    });
    if (!res.ok) throw new Error(await res.text());
    return res.json();
  }
};
