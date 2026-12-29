package com.phoneproof.core.adb.parser;

import com.phoneproof.core.model.TestStatus;

/**
 * Honest battery health & telemetry report parsed from read-only dumpsys output.
 * Null fields indicate data not exposed by the target Android OS or OEM.
 */
public final class BatteryHealthReport {
    private final Integer levelPercent;
    private final String chargingStatusLabel;
    private final String powerSource;
    private final String osHealthLabel;
    private final TestStatus healthEvaluation;
    private final Double temperatureCelsius;
    private final Integer voltageMillivolts;
    private final String technology;
    private final Long chargeCounterMicroAh;
    private final Integer cycleCount;
    private final Long fullCapacityMicroAh;
    private final Long designCapacityMicroAh;
    private final Integer estimatedCapacityPercent;
    private final String capacitySourceNote;
    private final String limitations;
    private final long collectedAtMs;

    public BatteryHealthReport(
            Integer levelPercent,
            String chargingStatusLabel,
            String powerSource,
            String osHealthLabel,
            TestStatus healthEvaluation,
            Double temperatureCelsius,
            Integer voltageMillivolts,
            String technology,
            Long chargeCounterMicroAh,
            Integer cycleCount,
            Long fullCapacityMicroAh,
            Long designCapacityMicroAh,
            Integer estimatedCapacityPercent,
            String capacitySourceNote,
            String limitations,
            long collectedAtMs
    ) {
        this.levelPercent = levelPercent;
        this.chargingStatusLabel = chargingStatusLabel == null ? "Unknown" : chargingStatusLabel;
        this.powerSource = powerSource == null ? "Unknown" : powerSource;
        this.osHealthLabel = osHealthLabel == null ? "Unavailable" : osHealthLabel;
        this.healthEvaluation = healthEvaluation == null ? TestStatus.UNAVAILABLE : healthEvaluation;
        this.temperatureCelsius = temperatureCelsius;
        this.voltageMillivolts = voltageMillivolts;
        this.technology = technology == null ? "" : technology;
        this.chargeCounterMicroAh = chargeCounterMicroAh;
        this.cycleCount = cycleCount;
        this.fullCapacityMicroAh = fullCapacityMicroAh;
        this.designCapacityMicroAh = designCapacityMicroAh;
        this.estimatedCapacityPercent = estimatedCapacityPercent;
        this.capacitySourceNote = capacitySourceNote == null ? "" : capacitySourceNote;
        this.limitations = limitations == null ? "" : limitations;
        this.collectedAtMs = collectedAtMs;
    }

    public Integer getLevelPercent() {
        return levelPercent;
    }

    public String getChargingStatusLabel() {
        return chargingStatusLabel;
    }

    public String getPowerSource() {
        return powerSource;
    }

    public String getOsHealthLabel() {
        return osHealthLabel;
    }

    public TestStatus getHealthEvaluation() {
        return healthEvaluation;
    }

    public Double getTemperatureCelsius() {
        return temperatureCelsius;
    }

    public Integer getVoltageMillivolts() {
        return voltageMillivolts;
    }

    public String getTechnology() {
        return technology;
    }

    public Long getChargeCounterMicroAh() {
        return chargeCounterMicroAh;
    }

    public Integer getCycleCount() {
        return cycleCount;
    }

    public Long getFullCapacityMicroAh() {
        return fullCapacityMicroAh;
    }

    public Long getDesignCapacityMicroAh() {
        return designCapacityMicroAh;
    }

    public Integer getEstimatedCapacityPercent() {
        return estimatedCapacityPercent;
    }

    public String getCapacitySourceNote() {
        return capacitySourceNote;
    }

    public String getLimitations() {
        return limitations;
    }

    public long getCollectedAtMs() {
        return collectedAtMs;
    }

    public String toCompactSummary() {
        StringBuilder sb = new StringBuilder();
        sb.append("Health: ").append(osHealthLabel);
        if (estimatedCapacityPercent != null) {
            sb.append(" (Est. ").append(estimatedCapacityPercent).append("% capacity)");
        }
        if (levelPercent != null) {
            sb.append(" • Level: ").append(levelPercent).append("%");
        }
        sb.append(" • ").append(chargingStatusLabel);
        if (temperatureCelsius != null) {
            sb.append(" • ").append(String.format("%.1f°C", temperatureCelsius));
        }
        if (voltageMillivolts != null) {
            sb.append(" • ").append(voltageMillivolts).append(" mV");
        }
        if (cycleCount != null) {
            sb.append(" • Cycles: ").append(cycleCount);
        }
        return sb.toString();
    }
}
