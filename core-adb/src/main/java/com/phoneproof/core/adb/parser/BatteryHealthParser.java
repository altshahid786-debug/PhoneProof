package com.phoneproof.core.adb.parser;

import com.phoneproof.core.model.TestStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pure Java parser for Android `dumpsys battery` and optional `dumpsys batteryproperties`.
 * Never fabricates missing capacity percentages or cycle counts.
 */
public final class BatteryHealthParser {
    private BatteryHealthParser() {
    }

    public static BatteryHealthReport parse(String batteryDump, String batteryPropertiesDump, long timestampMs) {
        String combined = (batteryDump == null ? "" : batteryDump) + "\n"
                + (batteryPropertiesDump == null ? "" : batteryPropertiesDump);
        if (combined.trim().isEmpty()) {
            return new BatteryHealthReport(
                    null, "Unavailable", "Unknown", "Unavailable",
                    TestStatus.UNAVAILABLE, null, null, "",
                    null, null, null, null, null,
                    "",
                    "No output received from dumpsys battery. Verify ADB authorization and retry.",
                    timestampMs
            );
        }

        Integer rawLevel = null;
        Integer scale = 100;
        Integer statusCode = null;
        Integer healthCode = null;
        Double tempC = null;
        Integer voltageMv = null;
        String technology = "";
        boolean ac = false, usb = false, wireless = false, dock = false;
        Long chargeCounter = null;
        Integer cycleCount = null;
        Long fullCapacity = null;
        Long designCapacity = null;

        for (String line : combined.split("\\r?\\n")) {
            int idx = line.indexOf(':');
            if (idx <= 0) {
                continue;
            }
            String key = line.substring(0, idx).trim().toLowerCase(Locale.ROOT);
            String val = line.substring(idx + 1).trim();
            if (val.isEmpty()) {
                continue;
            }

            switch (key) {
                case "level":
                    rawLevel = parseIntSafe(val);
                    break;
                case "scale":
                    Integer s = parseIntSafe(val);
                    if (s != null && s > 0) {
                        scale = s;
                    }
                    break;
                case "status":
                    statusCode = parseIntSafe(val);
                    break;
                case "health":
                    healthCode = parseIntSafe(val);
                    break;
                case "voltage":
                    Integer v = parseIntSafe(val);
                    if (v != null && v > 0) {
                        voltageMv = v > 100000 ? v / 1000 : v;
                    }
                    break;
                case "temperature":
                    Integer t = parseIntSafe(val);
                    if (t != null) {
                        tempC = t / 10.0;
                    }
                    break;
                case "technology":
                    technology = val;
                    break;
                case "ac powered":
                    ac = Boolean.parseBoolean(val);
                    break;
                case "usb powered":
                    usb = Boolean.parseBoolean(val);
                    break;
                case "wireless powered":
                    wireless = Boolean.parseBoolean(val);
                    break;
                case "dock powered":
                    dock = Boolean.parseBoolean(val);
                    break;
                case "charge counter":
                    chargeCounter = parseLongSafe(val);
                    break;
                case "cycle count":
                case "cycle_count":
                case "mcyclecount":
                    Integer cc = parseIntSafe(val);
                    if (cc != null && cc >= 0) {
                        cycleCount = cc;
                    }
                    break;
                case "charge_full":
                case "maximum_capacity":
                case "full charge capacity":
                    Long fc = parseLongSafe(val);
                    if (fc != null && fc > 0) {
                        fullCapacity = fc;
                    }
                    break;
                case "charge_full_design":
                case "design_capacity":
                case "design capacity":
                    Long dc = parseLongSafe(val);
                    if (dc != null && dc > 0) {
                        designCapacity = dc;
                    }
                    break;
                default:
                    break;
            }
        }

        Integer levelPct = null;
        if (rawLevel != null && rawLevel >= 0) {
            levelPct = (scale == 100) ? rawLevel : (int) Math.round((rawLevel * 100.0) / scale);
        }

        String statusLabel = mapChargingStatus(statusCode);
        String powerSource = buildPowerSource(ac, usb, wireless, dock);
        String healthLabel = mapHealthLabel(healthCode);
        TestStatus evaluation = evaluateHealth(healthCode, tempC);

        Integer estimatedPct = null;
        String capacityNote = "";
        if (fullCapacity != null && designCapacity != null) {
            long pct = Math.round((fullCapacity * 100.0) / designCapacity);
            if (pct > 0 && pct <= 130) {
                estimatedPct = (int) pct;
                capacityNote = "Calculated from OS-reported full/design capacity ("
                        + fullCapacity + " / " + designCapacity + "). Verify with hardware analyzer for retail grading.";
            }
        }

        List<String> notes = new ArrayList<>();
        notes.add("Source: read-only dumpsys battery"
                + ((batteryPropertiesDump != null && !batteryPropertiesDump.trim().isEmpty())
                ? " + batteryproperties." : "."));
        if (estimatedPct == null) {
            notes.add("Exact chemical battery health % is NOT exposed by this device OS; showing coarse OS health state only.");
        }
        if (cycleCount == null) {
            notes.add("Battery cycle count is not exposed by this Android build/OEM.");
        }
        if (evaluation == TestStatus.WARNING && tempC != null && tempC >= 40.0) {
            notes.add("Elevated battery temperature detected (" + String.format(Locale.ROOT, "%.1f°C", tempC) + ").");
        }

        return new BatteryHealthReport(
                levelPct,
                statusLabel,
                powerSource,
                healthLabel,
                evaluation,
                tempC,
                voltageMv,
                technology,
                chargeCounter,
                cycleCount,
                fullCapacity,
                designCapacity,
                estimatedPct,
                capacityNote,
                String.join(" ", notes),
                timestampMs
        );
    }

    private static String mapChargingStatus(Integer code) {
        if (code == null) {
            return "Unknown";
        }
        switch (code) {
            case 2:
                return "Charging";
            case 3:
                return "Discharging";
            case 4:
                return "Not Charging";
            case 5:
                return "Full";
            case 1:
            default:
                return "Unknown";
        }
    }

    private static String mapHealthLabel(Integer code) {
        if (code == null) {
            return "Unavailable";
        }
        switch (code) {
            case 2:
                return "Good";
            case 3:
                return "Overheat";
            case 4:
                return "Dead";
            case 5:
                return "Over Voltage";
            case 6:
                return "Unspecified Failure";
            case 7:
                return "Cold";
            case 1:
            default:
                return "Unknown";
        }
    }

    private static TestStatus evaluateHealth(Integer healthCode, Double tempC) {
        if (healthCode == null || healthCode == 1) {
            return TestStatus.UNAVAILABLE;
        }
        if (healthCode == 3 || healthCode == 4 || healthCode == 5 || healthCode == 6) {
            return TestStatus.FAIL;
        }
        if (healthCode == 7) {
            return TestStatus.WARNING;
        }
        if (tempC != null && (tempC >= 42.0 || tempC <= 0.0)) {
            return TestStatus.WARNING;
        }
        return TestStatus.PASS;
    }

    private static String buildPowerSource(boolean ac, boolean usb, boolean wireless, boolean dock) {
        List<String> sources = new ArrayList<>();
        if (ac) {
            sources.add("AC");
        }
        if (usb) {
            sources.add("USB");
        }
        if (wireless) {
            sources.add("Wireless");
        }
        if (dock) {
            sources.add("Dock");
        }
        return sources.isEmpty() ? "Battery (unplugged)" : String.join(" + ", sources);
    }

    private static Integer parseIntSafe(String raw) {
        try {
            return Integer.parseInt(raw.replaceAll("[^0-9-]", ""));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static Long parseLongSafe(String raw) {
        try {
            return Long.parseLong(raw.replaceAll("[^0-9-]", ""));
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
