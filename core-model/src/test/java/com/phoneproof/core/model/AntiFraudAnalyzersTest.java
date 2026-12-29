package com.phoneproof.core.model;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AntiFraudAnalyzersTest {

    @Test
    public void stressAnalyzerDetectsHighVoltageSagAndBlocksChargingRun() {
        BatteryStressAnalyzer.StressResult charging = BatteryStressAnalyzer.evaluateStressTest(
                80, 81, 4050, 4100, 31.0, 32.0, 180, true);
        assertEquals(BatteryStressAnalyzer.RiskLevel.INCONCLUSIVE, charging.getRiskLevel());
        assertEquals(TestStatus.NOT_TESTED, charging.getTestStatus());

        BatteryStressAnalyzer.StressResult highSag = BatteryStressAnalyzer.evaluateStressTest(
                80, 72, 4100, 3780, 30.0, 37.0, 180, false);
        assertEquals(BatteryStressAnalyzer.RiskLevel.HIGH, highSag.getRiskLevel());
        assertEquals(TestStatus.WARNING, highSag.getTestStatus());
        assertEquals(320, highSag.getVoltageSagMv());

        BatteryStressAnalyzer.StressResult stable = BatteryStressAnalyzer.evaluateStressTest(
                80, 79, 4100, 4040, 30.0, 32.0, 180, false);
        assertEquals(BatteryStressAnalyzer.RiskLevel.LOW, stable.getRiskLevel());
        assertEquals(TestStatus.PASS, stable.getTestStatus());
        assertTrue(stable.getSummary().contains("cannot rule out"));
    }

    @Test
    public void cycleMismatchFlagsSuspiciouslyFreshAgedBattery() {
        BatteryStressAnalyzer.CycleMismatchResult suspect =
                BatteryStressAnalyzer.evaluateAgeVsCycles(30, 100, 15);
        assertEquals(BatteryStressAnalyzer.RiskLevel.HIGH, suspect.getRiskLevel());

        BatteryStressAnalyzer.CycleMismatchResult editedSoh =
                BatteryStressAnalyzer.evaluateAgeVsCycles(24, 99, 520);
        assertEquals(BatteryStressAnalyzer.RiskLevel.HIGH, editedSoh.getRiskLevel());

        BatteryStressAnalyzer.CycleMismatchResult plausible =
                BatteryStressAnalyzer.evaluateAgeVsCycles(24, 86, 420);
        assertEquals(BatteryStressAnalyzer.RiskLevel.LOW, plausible.getRiskLevel());
    }

    @Test
    public void iphonePanicAnalyzerFlagsChargingPortAndBatteryClues() {
        String sample = "{\"bug_type\":\"210\",\"os_version\":\"iPhone OS 18.2\"}\n"
                + "{\"panicString\":\"panic(cpu 0): userspace watchdog timeout: thermalmonitord "
                + "Missing sensor(s): prs0 mic1\"}";
        IphonePanicAnalyzer.AnalysisReport report = IphonePanicAnalyzer.analyze(sample);
        assertTrue(report.isPanicDetected());
        assertEquals("210 (panic-full)", report.getBugType());
        assertTrue(report.formatText().contains("Charging-Port / Lower Flex"));
        assertTrue(report.formatText().contains("Watchdog Timeout"));

        IphonePanicAnalyzer.AnalysisReport clean = IphonePanicAnalyzer.analyze("normal diagnostic notes");
        assertFalse(clean.isPanicDetected());
    }

    @Test
    public void antiTamperEvaluatorScoresIcSwapAndLockFlagsHonestly() {
        AntiTamperEvaluator.IntakeInput in = new AntiTamperEvaluator.IntakeInput();
        in.oledShowsGreyGlow = true;
        in.applePartsHistory = "UNKNOWN";
        in.activationOrCarrierLocked = true;
        in.batteryStressRisk = BatteryStressAnalyzer.RiskLevel.HIGH;
        AntiTamperEvaluator.Assessment a = AntiTamperEvaluator.evaluate(in);
        assertEquals(AntiTamperEvaluator.OverallRisk.HIGH_RISK, a.getRisk());
        assertTrue(a.getScore() >= 10);
        assertTrue(a.formatSummary().contains("cannot definitively detect"));
    }
}
