import React from 'react';
import { Activity, AlertTriangle, BarChart3, Clock, Gauge, Sparkles } from 'lucide-react';
import { SystemOverview } from '../types';

interface Props {
  overview: SystemOverview | null;
}

export const AnalyticsView: React.FC<Props> = ({ overview }) => {
  if (!overview) {
    return (
      <div className="page-scroll">
        <div className="page-container">Loading route performance analytics...</div>
      </div>
    );
  }

  const hourly = overview.networkHourlyPattern || [];
  const maxDelay = Math.max(120, ...hourly.map((h) => h.avgDelaySeconds));
  const chartW = 920;
  const chartH = 220;
  const padX = 42;
  const padY = 24;

  const delayPoints = hourly
    .map((pt, i) => {
      const x = padX + (i / Math.max(1, hourly.length - 1)) * (chartW - padX * 2);
      const y = chartH - padY - (Math.max(0, pt.avgDelaySeconds) / maxDelay) * (chartH - padY * 2);
      return `${x},${y}`;
    })
    .join(' ');

  return (
    <div className="page-scroll">
      <div className="page-container">
        <div className="grid-4">
          <div className="card">
            <div className="kpi-label">Network On-Time Performance</div>
            <div style={{ fontSize: 28, fontWeight: 800, color: '#34d399', marginTop: 6 }}>
              {overview.networkOtpPercent.toFixed(1)}%
            </div>
            <div style={{ fontSize: 12, color: '#94a3b8', marginTop: 4 }}>
              Within +90s of pattern baseline
            </div>
          </div>

          <div className="card">
            <div className="kpi-label">Avg Network Speed</div>
            <div style={{ fontSize: 28, fontWeight: 800, color: '#38bdf8', marginTop: 6 }}>
              {overview.avgNetworkSpeedKmh.toFixed(1)} km/h
            </div>
            <div style={{ fontSize: 12, color: '#94a3b8', marginTop: 4 }}>
              Across {overview.activeBuses} live buses
            </div>
          </div>

          <div className="card">
            <div className="kpi-label">Historical Segment Samples</div>
            <div style={{ fontSize: 28, fontWeight: 800, color: '#a78bfa', marginTop: 6 }}>
              {overview.historicalSamplesCount.toLocaleString()}
            </div>
            <div style={{ fontSize: 12, color: '#94a3b8', marginTop: 4 }}>
              Used by Pattern ETA Engine
            </div>
          </div>

          <div className="card">
            <div className="kpi-label">Delayed / Crowded Fleet</div>
            <div style={{ fontSize: 28, fontWeight: 800, color: '#fbbf24', marginTop: 6 }}>
              {overview.delayedBuses} / {overview.overcrowdedBuses}
            </div>
            <div style={{ fontSize: 12, color: '#94a3b8', marginTop: 4 }}>
              {overview.activeDisruptions} active disruptions
            </div>
          </div>
        </div>

        {/* 24-Hour Historical Travel Pattern Chart */}
        <div className="card">
          <div className="card-title">
            <span style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
              <Sparkles size={18} color="#38bdf8" />
              24-Hour Historical Travel Pattern & Congestion Curve (Pune Network)
            </span>
            <span style={{ fontSize: 12, color: '#94a3b8', fontWeight: 500 }}>
              Average segment delay (seconds) learned from historical trips
            </span>
          </div>

          <div style={{ width: '100%', overflowX: 'auto' }}>
            <svg viewBox={`0 0 ${chartW} ${chartH}`} style={{ width: '100%', minWidth: 640, height: 230 }}>
              <defs>
                <linearGradient id="delayFill" x1="0" y1="0" x2="0" y2="1">
                  <stop offset="0%" stopColor="#38bdf8" stopOpacity="0.45" />
                  <stop offset="100%" stopColor="#38bdf8" stopOpacity="0.02" />
                </linearGradient>
              </defs>

              {[0, 0.25, 0.5, 0.75, 1].map((frac) => {
                const y = chartH - padY - frac * (chartH - padY * 2);
                const val = Math.round(frac * maxDelay);
                return (
                  <g key={frac}>
                    <line
                      x1={padX}
                      y1={y}
                      x2={chartW - padX}
                      y2={y}
                      stroke="rgba(148,163,184,0.14)"
                      strokeDasharray="4 4"
                    />
                    <text x={6} y={y + 4} fill="#64748b" fontSize="10">
                      {val}s
                    </text>
                  </g>
                );
              })}

              {hourly.length > 1 && (
                <>
                  <polygon
                    points={`${padX},${chartH - padY} ${delayPoints} ${chartW - padX},${chartH - padY}`}
                    fill="url(#delayFill)"
                  />
                  <polyline
                    fill="none"
                    stroke="#38bdf8"
                    strokeWidth="3"
                    strokeLinejoin="round"
                    points={delayPoints}
                  />
                </>
              )}

              {hourly.map((pt, i) => {
                const x = padX + (i / Math.max(1, hourly.length - 1)) * (chartW - padX * 2);
                const y = chartH - padY - (Math.max(0, pt.avgDelaySeconds) / maxDelay) * (chartH - padY * 2);
                const isPeak = (pt.hourOfDay >= 9 && pt.hourOfDay <= 11) || (pt.hourOfDay >= 17 && pt.hourOfDay <= 20);
                return (
                  <g key={pt.hourOfDay}>
                    <circle
                      cx={x}
                      cy={y}
                      r={isPeak ? 4.5 : 3}
                      fill={isPeak ? '#fbbf24' : '#38bdf8'}
                    >
                      <title>{`${pt.label} — Avg Delay: ${pt.avgDelaySeconds}s, Avg Speed: ${pt.avgSpeedKmh} km/h (${pt.sampleCount} samples)`}</title>
                    </circle>
                    {pt.hourOfDay % 2 === 0 && (
                      <text x={x - 12} y={chartH - 5} fill="#94a3b8" fontSize="10">
                        {pt.label}
                      </text>
                    )}
                  </g>
                );
              })}
            </svg>
          </div>
          <div style={{ fontSize: 12, color: '#94a3b8', marginTop: 6 }}>
            Amber markers highlight Pune morning (09:00–11:00) and evening (17:00–20:00) peak corridors automatically factored into TransitFlow ETAs.
          </div>
        </div>

        {/* Per-Route Reliability Table */}
        <div className="card">
          <div className="card-title">
            <span style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
              <BarChart3 size={18} color="#38bdf8" />
              Route Performance & Reliability Scorecard
            </span>
          </div>
          <div style={{ overflowX: 'auto' }}>
            <table className="data-table">
              <thead>
                <tr>
                  <th>Route</th>
                  <th>On-Time %</th>
                  <th>Avg Delay</th>
                  <th>Avg Speed</th>
                  <th>Headway Regularity</th>
                  <th>Avg Crowding</th>
                  <th>Active Buses</th>
                  <th>Disruptions</th>
                </tr>
              </thead>
              <tbody>
                {overview.routeAnalytics.map((ra) => (
                  <tr key={ra.routeId}>
                    <td>
                      <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                        <span className="route-badge" style={{ background: ra.colorHex }}>
                          {ra.routeCode}
                        </span>
                        <span style={{ fontWeight: 600 }}>{ra.routeName}</span>
                      </div>
                    </td>
                    <td>
                      <strong
                        style={{
                          color:
                            ra.onTimePerformancePercent >= 80
                              ? '#34d399'
                              : ra.onTimePerformancePercent >= 65
                              ? '#fbbf24'
                              : '#f87171'
                        }}
                      >
                        {ra.onTimePerformancePercent.toFixed(1)}%
                      </strong>
                    </td>
                    <td>{Math.round(ra.averageDelaySeconds)}s</td>
                    <td>
                      <span style={{ display: 'inline-flex', alignItems: 'center', gap: 4 }}>
                        <Gauge size={13} color="#38bdf8" />
                        {ra.averageSpeedKmh.toFixed(1)} km/h
                      </span>
                    </td>
                    <td>{ra.headwayRegularityPercent.toFixed(1)}%</td>
                    <td>
                      <span
                        className={`tag ${
                          ra.averageOccupancyPercent >= 75
                            ? 'tag-high'
                            : ra.averageOccupancyPercent >= 45
                            ? 'tag-medium'
                            : 'tag-low'
                        }`}
                      >
                        {ra.averageOccupancyPercent.toFixed(0)}%
                      </span>
                    </td>
                    <td>
                      <Activity size={13} color="#10b981" style={{ verticalAlign: 'middle', marginRight: 4 }} />
                      {ra.activeBuses}
                    </td>
                    <td>
                      {ra.activeDisruptions > 0 ? (
                        <span className="tag tag-critical">
                          <AlertTriangle size={11} /> {ra.activeDisruptions}
                        </span>
                      ) : (
                        <span className="tag tag-low">Clear</span>
                      )}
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
