package com.phoneproof.core.model;

import java.util.Locale;

/**
 * Evaluates a short unplugged battery load/stress test and age-vs-cycle mismatch heuristics.
 *
 * IMPORTANT: No software test can definitively prove or disprove a BMS reprogram or cell swap
 * welded onto an original BMS board. Results are honest risk signals only.
 */
public final class BatteryStressAnalyzer {

    public enum RiskLevel {
        LOW("LOW RISK SIGNAL"),
        MODERATE("MODERATE — VERIFY"),
        HIGH("HIGH RISK — SUSPECT"),
        INCONCLUSIVE("INCONCLUSIVE");

        private final String label;

        RiskLevel(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    public static final class StressResult {
        private final RiskLevel riskLevel;
        private final TestStatus testStatus;
        private final int percentDrop;
        private final double normalizedDropPer3Min;
        private final int voltageSagMv;
        private final double tempRiseC;
        private final String summary;

        public StressResult(
                RiskLevel riskLevel,
                TestStatus testStatus,
                int percentDrop,
                double normalizedDropPer3Min,
                int voltageSagMv,
                double tempRiseC,
                String summary
        ) {
            this.riskLevel = riskLevel;
            this.testStatus = testStatus;
            this.percentDrop = percentDrop;
            this.normalizedDropPer3Min = normalizedDropPer3Min;
            this.voltageSagMv = voltageSagMv;
            this.tempRiseC = tempRiseC;
            this.summary = summary;
        }

        public RiskLevel getRiskLevel() {
            return riskLevel;
        }

        public TestStatus getTestStatus() {
            return testStatus;
        }

        public int getPercentDrop() {
            return percentDrop;
        }

        public double getNormalizedDropPer3Min() {
            return normalizedDropPer3Min;
        }

        public int getVoltageSagMv() {
            return voltageSagMv;
        }

        public double getTempRiseC() {
            return tempRiseC;
        }

        public String getSummary() {
            return summary;
        }
    }

    public static final class CycleMismatchResult {
        private final RiskLevel riskLevel;
        private final String explanation;

        public CycleMismatchResult(RiskLevel riskLevel, String explanation) {
            this.riskLevel = riskLevel;
            this.explanation = explanation;
        }

        public RiskLevel getRiskLevel() {
            return riskLevel;
        }

        public String getExplanation() {
            return explanation;
        }
    }

    private BatteryStressAnalyzer() {
    }

    public static StressResult evaluateStressTest(
            int startPct,
            int endPct,
            int startMv,
            int endMv,
            double startTempC,
            double endTempC,
            int durationSeconds,
            boolean wasCharging
    ) {
        if (wasCharging) {
            return new StressResult(
                    RiskLevel.INCONCLUSIVE,
                    TestStatus.NOT_TESTED,
                    0, 0.0, 0, 0.0,
                    "Inconclusive: charger was connected. Unplug charger and re-run stress test."
            );
        }
        if (durationSeconds < 60 || startPct < 0 || endPct < 0) {
            return new StressResult(
                    RiskLevel.INCONCLUSIVE,
                    TestStatus.NOT_TESTED,
                    Math.max(0, startPct - endPct),
                    0.0,
                    (startMv > 0 && endMv > 0) ? (startMv - endMv) : 0,
                    endTempC - startTempC,
                    "Inconclusive: run for at least 60 seconds unplugged (ran " + durationSeconds + "s)."
            );
        }

        int pctDrop = Math.max(0, startPct - endPct);
        double dropPer3Min = pctDrop * (180.0 / durationSeconds);
        int mvSag = (startMv > 0 && endMv > 0) ? (startMv - endMv) : 0;
        double tempRise = endTempC - startTempC;

        String metrics = String.format(Locale.US,
                "Duration %ds | Drop %d%% (%.1f%%/3m) | Sag %d mV | Temp %.1f->%.1f°C (+%.1f°C)",
                durationSeconds, pctDrop, dropPer3Min, mvSag, startTempC, endTempC, tempRise);

        if (mvSag >= 250 || dropPer3Min >= 6.0 || tempRise >= 6.0 || endTempC >= 45.0) {
            return new StressResult(
                    RiskLevel.HIGH,
                    TestStatus.WARNING,
                    pctDrop, dropPer3Min, mvSag, tempRise,
                    metrics + " — HIGH RISK: steep voltage sag, fast drain, or heat spike (possible aged/boosted cell)."
            );
        }
        if (mvSag >= 150 || dropPer3Min >= 4.0 || tempRise >= 4.0) {
            return new StressResult(
                    RiskLevel.MODERATE,
                    TestStatus.WARNING,
                    pctDrop, dropPer3Min, mvSag, tempRise,
                    metrics + " — MODERATE: noticeable sag/drain; compare age vs cycles and inspect physically."
            );
        }
        return new StressResult(
                RiskLevel.LOW,
                TestStatus.PASS,
                pctDrop, dropPer3Min, mvSag, tempRise,
                metrics + " — Stable under short load (cannot rule out reprogrammed BMS or quality cell swap)."
        );
    }

    /**
     * Flags suspicious mismatches between phone age, reported battery health %, and cycle count.
     */
    public static CycleMismatchResult evaluateAgeVsCycles(
            int ageMonths,
            int reportedHealthPct,
            int reportedCycles
    ) {
        if (ageMonths <= 0 || reportedHealthPct <= 0 || reportedCycles < 0) {
            return new CycleMismatchResult(
                    RiskLevel.INCONCLUSIVE,
                    "Enter device age (months), reported health %, and cycle count to evaluate mismatch."
            );
        }
        if (ageMonths >= 18 && reportedHealthPct >= 97 && reportedCycles <= 40) {
            return new CycleMismatchResult(
                    RiskLevel.HIGH,
                    "HIGH RISK: " + ageMonths + "-month-old phone showing " + reportedHealthPct
                            + "% / " + reportedCycles + " cycles is unusually fresh — either a genuine recent battery swap OR a BMS boost/tag-on flex reset. Verify service invoice, physical seals, and run a 3-min stress test."
            );
        }
        if (ageMonths >= 12 && reportedHealthPct >= 99 && reportedCycles <= 25) {
            return new CycleMismatchResult(
                    RiskLevel.MODERATE,
                    "MODERATE: Very low cycles (" + reportedCycles + ") and " + reportedHealthPct
                            + "% on a " + ageMonths + "-month-old device. Confirm Manufacture/First-Use date and run a load test."
            );
        }
        if (reportedHealthPct >= 98 && reportedCycles >= 350) {
            return new CycleMismatchResult(
                    RiskLevel.HIGH,
                    "HIGH RISK: " + reportedHealthPct + "% health alongside " + reportedCycles
                            + " cycles is inconsistent with normal lithium wear (possible boosted/edited SOH reading)."
            );
        }
        if (reportedHealthPct < 80) {
            return new CycleMismatchResult(
                    RiskLevel.MODERATE,
                    "Reported health is below 80% (" + reportedHealthPct
                            + "%) — battery replacement cost should be factored into purchase price."
            );
        }
        return new CycleMismatchResult(
                RiskLevel.LOW,
                "Reported age/cycles/health appear plausible (" + ageMonths + " mo, "
                        + reportedCycles + " cycles, " + reportedHealthPct
                        + "%). Still cannot rule out a fresh cell welded onto an original BMS."
        );
    }
}
