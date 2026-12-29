package com.phoneproof.core.adb.parser;

import com.phoneproof.core.model.TestStatus;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class BatteryHealthParserTest {

    @Test
    public void parsesHealthyBatteryWithoutFabricatingCapacityPercent() {
        String dump = "Current Battery Service state:\n"
                + "  AC powered: false\n"
                + "  USB powered: true\n"
                + "  Wireless powered: false\n"
                + "  status: 2\n"
                + "  health: 2\n"
                + "  level: 78\n"
                + "  scale: 100\n"
                + "  voltage: 4120\n"
                + "  temperature: 305\n"
                + "  technology: Li-ion\n"
                + "  Charge counter: 3250000\n";

        BatteryHealthReport report = BatteryHealthParser.parse(dump, "", 12345L);
        assertEquals(Integer.valueOf(78), report.getLevelPercent());
        assertEquals("Charging", report.getChargingStatusLabel());
        assertEquals("USB", report.getPowerSource());
        assertEquals("Good", report.getOsHealthLabel());
        assertEquals(TestStatus.PASS, report.getHealthEvaluation());
        assertEquals(30.5, report.getTemperatureCelsius(), 0.01);
        assertEquals(Integer.valueOf(4120), report.getVoltageMillivolts());
        assertEquals("Li-ion", report.getTechnology());
        assertEquals(Long.valueOf(3250000L), report.getChargeCounterMicroAh());
        assertNull(report.getCycleCount());
        assertNull(report.getEstimatedCapacityPercent());
        assertTrue(report.getLimitations().contains("NOT exposed"));
    }

    @Test
    public void computesCapacityEstimateOnlyWhenBothFullAndDesignExist() {
        String dump = "  status: 3\n  health: 2\n  level: 50\n  temperature: 280\n";
        String props = "  cycle_count: 142\n  charge_full: 4100000\n  charge_full_design: 4500000\n";

        BatteryHealthReport report = BatteryHealthParser.parse(dump, props, 12345L);
        assertEquals(Integer.valueOf(142), report.getCycleCount());
        assertEquals(Integer.valueOf(91), report.getEstimatedCapacityPercent());
        assertTrue(report.getCapacitySourceNote().contains("4100000 / 4500000"));
    }

    @Test
    public void flagsOverheatBatteryAsFailAndHighTempAsWarning() {
        BatteryHealthReport overheat = BatteryHealthParser.parse("health: 3\ntemperature: 490\n", "", 1L);
        assertEquals(TestStatus.FAIL, overheat.getHealthEvaluation());
        assertEquals("Overheat", overheat.getOsHealthLabel());

        BatteryHealthReport hot = BatteryHealthParser.parse("health: 2\ntemperature: 435\n", "", 1L);
        assertEquals(TestStatus.WARNING, hot.getHealthEvaluation());
    }

    @Test
    public void returnsUnavailableForEmptyOutput() {
        BatteryHealthReport report = BatteryHealthParser.parse("", null, 1L);
        assertEquals(TestStatus.UNAVAILABLE, report.getHealthEvaluation());
        assertNull(report.getLevelPercent());
        assertNull(report.getEstimatedCapacityPercent());
    }
}
