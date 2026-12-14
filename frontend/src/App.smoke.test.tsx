import React from 'react';
import { describe, expect, it, vi, beforeEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import '@testing-library/jest-dom';
import { formatEtaWindow, getOperatorToken, setOperatorToken } from './api';
import { AnalyticsView } from './components/AnalyticsView';
import { SystemOverview } from './types';

describe('TransitFlow Frontend Smoke Tests', () => {
  beforeEach(() => {
    setOperatorToken(null);
  });

  it('formats single and range ETA arrival windows cleanly', () => {
    expect(
      formatEtaWindow({
        predictedArrivalSeconds: 240,
        minArrivalSeconds: 230,
        maxArrivalSeconds: 255
      })
    ).toBe('4 min');

    expect(
      formatEtaWindow({
        predictedArrivalSeconds: 360,
        minArrivalSeconds: 300,
        maxArrivalSeconds: 480
      })
    ).toBe('5–8 min');
  });

  it('persists and clears operator JWT token', () => {
    expect(getOperatorToken()).toBeNull();
    setOperatorToken('demo-jwt-token');
    expect(getOperatorToken()).toBe('demo-jwt-token');
    setOperatorToken(null);
    expect(getOperatorToken()).toBeNull();
  });

  it('renders AnalyticsView KPIs and 24-hour pattern chart', () => {
    const mockOverview: SystemOverview = {
      totalRoutes: 8,
      totalStops: 49,
      totalBuses: 21,
      activeBuses: 21,
      delayedBuses: 2,
      overcrowdedBuses: 3,
      activeDisruptions: 2,
      historicalSamplesCount: 1968,
      networkOtpPercent: 86.4,
      avgNetworkSpeedKmh: 22.3,
      simulatorRunning: true,
      simulatorSpeedMultiplier: 1,
      routeAnalytics: [
        {
          routeId: 1,
          routeCode: '103',
          routeName: 'Katraj - Swargate - Shivajinagar',
          colorHex: '#0ea5e9',
          onTimePerformancePercent: 88.5,
          averageDelaySeconds: 42,
          averageSpeedKmh: 21.4,
          headwayRegularityPercent: 91.2,
          averageOccupancyPercent: 58,
          activeBuses: 3,
          activeDisruptions: 1,
          totalHistoricalSamples: 384,
          hourlyPattern: []
        }
      ],
      networkHourlyPattern: [
        { hourOfDay: 9, label: '09:00', avgDelaySeconds: 110, avgSpeedKmh: 16.2, sampleCount: 82 },
        { hourOfDay: 18, label: '18:00', avgDelaySeconds: 145, avgSpeedKmh: 14.5, sampleCount: 82 }
      ]
    };

    vi.stubGlobal('fetch', vi.fn());
    render(<AnalyticsView overview={mockOverview} />);
    expect(screen.getByText('86.4%')).toBeInTheDocument();
    expect(screen.getByText('22.3 km/h')).toBeInTheDocument();
    expect(screen.getByText('Katraj - Swargate - Shivajinagar')).toBeInTheDocument();
    expect(screen.getByText(/24-Hour Historical Travel Pattern/i)).toBeInTheDocument();
  });
});
