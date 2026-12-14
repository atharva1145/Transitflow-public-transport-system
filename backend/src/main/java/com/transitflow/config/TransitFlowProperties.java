package com.transitflow.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
@ConfigurationProperties(prefix = "transitflow")
public class TransitFlowProperties {

    private Simulator simulator = new Simulator();
    private Eta eta = new Eta();
    private Storage storage = new Storage();
    private Cors cors = new Cors();

    public Simulator getSimulator() {
        return simulator;
    }

    public void setSimulator(Simulator simulator) {
        this.simulator = simulator;
    }

    public Eta getEta() {
        return eta;
    }

    public void setEta(Eta eta) {
        this.eta = eta;
    }

    public Storage getStorage() {
        return storage;
    }

    public void setStorage(Storage storage) {
        this.storage = storage;
    }

    public Cors getCors() {
        return cors;
    }

    public void setCors(Cors cors) {
        this.cors = cors;
    }

    public static class Simulator {
        private boolean enabled = true;
        private long tickMs = 2000;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public long getTickMs() {
            return tickMs;
        }

        public void setTickMs(long tickMs) {
            this.tickMs = tickMs;
        }
    }

    public static class Eta {
        private double historicalWeight = 0.65;
        private double liveWeight = 0.35;
        private int defaultDwellSeconds = 22;
        private int delayAlertThresholdSeconds = 300;

        public double getHistoricalWeight() {
            return historicalWeight;
        }

        public void setHistoricalWeight(double historicalWeight) {
            this.historicalWeight = historicalWeight;
        }

        public double getLiveWeight() {
            return liveWeight;
        }

        public void setLiveWeight(double liveWeight) {
            this.liveWeight = liveWeight;
        }

        public int getDefaultDwellSeconds() {
            return defaultDwellSeconds;
        }

        public void setDefaultDwellSeconds(int defaultDwellSeconds) {
            this.defaultDwellSeconds = defaultDwellSeconds;
        }

        public int getDelayAlertThresholdSeconds() {
            return delayAlertThresholdSeconds;
        }

        public void setDelayAlertThresholdSeconds(int delayAlertThresholdSeconds) {
            this.delayAlertThresholdSeconds = delayAlertThresholdSeconds;
        }
    }

    public static class Storage {
        private String liveStore = "memory";
        private String spatialMode = "haversine";

        public String getLiveStore() {
            return liveStore;
        }

        public void setLiveStore(String liveStore) {
            this.liveStore = liveStore;
        }

        public String getSpatialMode() {
            return spatialMode;
        }

        public void setSpatialMode(String spatialMode) {
            this.spatialMode = spatialMode;
        }
    }

    public static class Cors {
        private List<String> allowedOrigins = List.of("http://localhost:5173", "http://localhost:3000");

        public List<String> getAllowedOrigins() {
            return allowedOrigins;
        }

        public void setAllowedOrigins(List<String> allowedOrigins) {
            this.allowedOrigins = allowedOrigins;
        }
    }
}
