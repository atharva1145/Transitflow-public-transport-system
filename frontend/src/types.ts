export type OccupancyLevel = 'LOW' | 'MEDIUM' | 'HIGH' | 'OVERCROWDED';
export type VehicleStatus = 'IN_SERVICE' | 'LAYOVER' | 'DELAYED' | 'BREAKDOWN' | 'OFF_DUTY';
export type DisruptionType =
  | 'TRAFFIC_CONGESTION'
  | 'BREAKDOWN'
  | 'DETOUR'
  | 'WEATHER'
  | 'OVERCROWDING'
  | 'SIGNAL_FAILURE'
  | 'BUS_BUNCHING';
export type DisruptionSeverity = 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL';

export interface RouteStop {
  stopId: number;
  stopCode: string;
  stopName: string;
  area: string;
  latitude: number;
  longitude: number;
  sequenceOrder: number;
  distanceFromStartMeters: number;
  scheduledMinutesFromStart: number;
}

export interface TransitRoute {
  id: number;
  routeCode: string;
  name: string;
  origin: string;
  destination: string;
  colorHex: string;
  headwayMinutes: number;
  avgScheduledSpeedKmh: number;
  active: boolean;
  polyline: [number, number][];
  stops: RouteStop[];
  activeVehicleCount: number;
}

export interface TransitStop {
  id: number;
  stopCode: string;
  name: string;
  area: string;
  latitude: number;
  longitude: number;
  shelter: boolean;
  wheelchairAccessible: boolean;
  distanceMeters?: number | null;
}

export interface LiveVehicleState {
  vehicleId: number;
  fleetNumber: string;
  registrationNumber: string;
  routeId: number | null;
  routeCode: string;
  routeName: string;
  routeColor: string;
  depot: string;
  latitude: number;
  longitude: number;
  speedKmh: number;
  heading: number;
  occupancyPercent: number;
  passengerCount: number;
  capacity: number;
  occupancyLevel: OccupancyLevel;
  status: VehicleStatus;
  acBus: boolean;
  electric: boolean;
  currentStopSequence: number;
  nextStopId: number | null;
  nextStopName: string;
  etaToNextStopSeconds: number;
  delaySeconds: number;
  routeProgressRatio: number;
  directionForward: boolean;
  timestamp: string;
}

export interface StopEtaPrediction {
  vehicleId: number;
  fleetNumber: string;
  registrationNumber: string;
  routeId: number;
  routeCode: string;
  routeName: string;
  routeColor: string;
  stopId: number;
  stopName: string;
  predictedArrivalSeconds: number;
  minArrivalSeconds: number;
  maxArrivalSeconds: number;
  scheduledArrivalSeconds: number;
  delaySeconds: number;
  distanceRemainingMeters: number;
  historicalPatternSeconds: number;
  liveSpeedSeconds: number;
  dwellSeconds: number;
  disruptionPenaltySeconds: number;
  confidenceScore: number;
  predictionBasis: string;
  occupancyLevel: OccupancyLevel;
  occupancyPercent: number;
  currentSpeedKmh: number;
  acBus: boolean;
  electric: boolean;
  predictedArrivalTime: string;
}

export interface DisruptionEvent {
  id: number;
  routeId: number | null;
  stopId: number | null;
  vehicleId: number | null;
  type: DisruptionType;
  severity: DisruptionSeverity;
  title: string;
  description: string | null;
  delayPenaltySeconds: number;
  autoDetected: boolean;
  active: boolean;
  reportedBy: string;
  createdAt: string;
  resolvedAt: string | null;
}

export interface BusVehicle {
  id: number;
  fleetNumber: string;
  registrationNumber: string;
  depot: string;
  capacity: number;
  acBus: boolean;
  electric: boolean;
  status: VehicleStatus;
  assignedRoute: {
    id: number;
    routeCode: string;
    name: string;
    colorHex: string;
  } | null;
}

export interface PassengerAlertSubscription {
  id: number;
  passengerName: string;
  channel: string;
  routeId: number | null;
  stopId: number | null;
  notifyMinutesBefore: number;
  notifyOnDelay: boolean;
  notifyOnOvercrowding: boolean;
  active: boolean;
  createdAt: string;
}

export interface PassengerNotification {
  id: number;
  subscriptionId: number | null;
  routeId: number | null;
  stopId: number | null;
  vehicleId: number | null;
  title: string;
  message: string;
  severity: string;
  category: string;
  readFlag: boolean;
  createdAt: string;
}

export interface HourlyPatternPoint {
  hourOfDay: number;
  label: string;
  avgDelaySeconds: number;
  avgSpeedKmh: number;
  sampleCount: number;
}

export interface RouteAnalytics {
  routeId: number;
  routeCode: string;
  routeName: string;
  colorHex: string;
  onTimePerformancePercent: number;
  averageDelaySeconds: number;
  averageSpeedKmh: number;
  headwayRegularityPercent: number;
  averageOccupancyPercent: number;
  activeBuses: number;
  activeDisruptions: number;
  totalHistoricalSamples: number;
  hourlyPattern: HourlyPatternPoint[];
}

export interface SystemOverview {
  totalRoutes: number;
  totalStops: number;
  totalBuses: number;
  activeBuses: number;
  delayedBuses: number;
  overcrowdedBuses: number;
  activeDisruptions: number;
  historicalSamplesCount: number;
  networkOtpPercent: number;
  avgNetworkSpeedKmh: number;
  simulatorRunning: boolean;
  simulatorSpeedMultiplier: number;
  routeAnalytics: RouteAnalytics[];
  networkHourlyPattern: HourlyPatternPoint[];
}

export interface GtfsImportResult {
  stopsImported: number;
  routesImported: number;
  routeStopsLinked: number;
  shapesLoaded: number;
  sourceName: string;
}

export interface TripLeg {
  routeId: number;
  routeCode: string;
  routeName: string;
  routeColor: string;
  fromStopId: number;
  fromStopName: string;
  toStopId: number;
  toStopName: string;
  stopCount: number;
  estimatedMinutes: number;
  waitMinutes: number;
  distanceMeters: number;
  nextBusFleet: string | null;
  nextBusEtaMinutes: number | null;
  nextBusOccupancy: string | null;
}

export interface TripPlanOption {
  planType: string;
  totalEstimatedMinutes: number;
  totalDistanceMeters: number;
  transferCount: number;
  summary: string;
  legs: TripLeg[];
}
