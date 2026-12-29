package com.phoneproof.core.adb.parser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Java read-only parsers for Phase 4 ADB dumps:
 * - `dumpsys sensorservice` (sensor inventory only; never guesses live values)
 * - `dumpsys wifi` (Wi-Fi enabled/disabled service state only; avoids leaking SSIDs/BSSIDs/PII)
 * - `dumpsys bluetooth_manager` (Bluetooth adapter enabled/state only; avoids leaking paired names/MACs)
 */
public final class ConnectivityAndSensorParser {

    public static final class SensorSummary {
        private final boolean available;
        private final int sensorCount;
        private final List<String> sensorNames;
        private final String summaryText;

        public SensorSummary(boolean available, int sensorCount, List<String> sensorNames, String summaryText) {
            this.available = available;
            this.sensorCount = sensorCount;
            this.sensorNames = Collections.unmodifiableList(sensorNames);
            this.summaryText = summaryText;
        }

        public boolean isAvailable() {
            return available;
        }

        public int getSensorCount() {
            return sensorCount;
        }

        public List<String> getSensorNames() {
            return sensorNames;
        }

        public String getSummaryText() {
            return summaryText;
        }
    }

    public static final class RadioStatus {
        private final String wifiState;
        private final String bluetoothState;
        private final boolean anyAvailable;

        public RadioStatus(String wifiState, String bluetoothState, boolean anyAvailable) {
            this.wifiState = wifiState;
            this.bluetoothState = bluetoothState;
            this.anyAvailable = anyAvailable;
        }

        public String getWifiState() {
            return wifiState;
        }

        public String getBluetoothState() {
            return bluetoothState;
        }

        public boolean isAnyAvailable() {
            return anyAvailable;
        }

        public String toSummary() {
            return "Wi-Fi: " + wifiState + " • Bluetooth: " + bluetoothState;
        }
    }

    // Matches standard AOSP sensorservice list lines like:
    // "0x00000001) LSM6DSO Accelerometer         | STMicro         | ver: 1 | ..."
    private static final Pattern SENSOR_LINE = Pattern.compile(
            "^\\s*(?:0x[0-9a-fA-F]+|\\d+)\\)\\s+([^|\\r\\n]+?)\\s*\\|"
    );
    private static final Pattern SENSOR_TOTAL = Pattern.compile(
            "Total\\s+(\\d+)\\s+(?:h/w\\s+)?sensors"
    );

    private ConnectivityAndSensorParser() {
    }

    public static SensorSummary parseSensors(String sensorServiceDump) {
        if (sensorServiceDump == null || sensorServiceDump.trim().isEmpty()) {
            return new SensorSummary(false, 0, Collections.emptyList(),
                    "UNAVAILABLE (no output from dumpsys sensorservice)");
        }

        List<String> names = new ArrayList<>();
        boolean inSensorList = false;
        for (String line : sensorServiceDump.split("\\r?\\n")) {
            String lower = line.toLowerCase(Locale.ROOT);
            if (lower.contains("sensor list:")) {
                inSensorList = true;
                continue;
            }
            if (inSensorList && (lower.startsWith("fusion states:") || lower.startsWith("recent sensor"))) {
                break;
            }
            Matcher m = SENSOR_LINE.matcher(line);
            if (m.find()) {
                String name = m.group(1).trim();
                if (!name.isEmpty() && !names.contains(name) && names.size() < 40) {
                    names.add(name);
                }
            }
        }

        int count = names.size();
        Matcher totalMatcher = SENSOR_TOTAL.matcher(sensorServiceDump);
        if (totalMatcher.find()) {
            try {
                int reported = Integer.parseInt(totalMatcher.group(1));
                if (reported > count) {
                    count = reported;
                }
            } catch (NumberFormatException ignored) {
                // Keep counted list size
            }
        }

        if (count == 0 && names.isEmpty()) {
            return new SensorSummary(false, 0, Collections.emptyList(),
                    "UNAVAILABLE (sensor list format not exposed on this OS/OEM)");
        }

        StringBuilder sb = new StringBuilder();
        sb.append(count).append(" sensor(s) reported");
        if (!names.isEmpty()) {
            int preview = Math.min(4, names.size());
            sb.append(": ");
            for (int i = 0; i < preview; i++) {
                if (i > 0) {
                    sb.append(", ");
                }
                sb.append(names.get(i));
            }
            if (names.size() > preview) {
                sb.append("…");
            }
        }
        return new SensorSummary(true, count, names, sb.toString());
    }

    /**
     * Parses only high-level adapter states (enabled/disabled) — deliberately discards
     * SSIDs, BSSIDs, IP addresses, MAC addresses, and paired device names for privacy.
     */
    public static RadioStatus parseRadios(String wifiDump, String bluetoothDump) {
        String wifi = parseWifiState(wifiDump);
        String bt = parseBluetoothState(bluetoothDump);
        boolean any = !"UNAVAILABLE".equals(wifi) || !"UNAVAILABLE".equals(bt);
        return new RadioStatus(wifi, bt, any);
    }

    private static String parseWifiState(String wifiDump) {
        if (wifiDump == null || wifiDump.trim().isEmpty()) {
            return "UNAVAILABLE";
        }
        for (String line : wifiDump.split("\\r?\\n")) {
            String trimmed = line.trim().toLowerCase(Locale.ROOT);
            if (trimmed.startsWith("wi-fi is enabled")) {
                return "Enabled";
            }
            if (trimmed.startsWith("wi-fi is disabled")) {
                return "Disabled";
            }
            if (trimmed.startsWith("wi-fi is enabling")) {
                return "Enabling";
            }
            if (trimmed.startsWith("wi-fi is disabling")) {
                return "Disabling";
            }
        }
        return "UNAVAILABLE";
    }

    private static String parseBluetoothState(String btDump) {
        if (btDump == null || btDump.trim().isEmpty()) {
            return "UNAVAILABLE";
        }
        Boolean enabled = null;
        String stateWord = "";
        for (String line : btDump.split("\\r?\\n")) {
            String trimmed = line.trim();
            String lower = trimmed.toLowerCase(Locale.ROOT);
            if (lower.startsWith("enabled:")) {
                String val = trimmed.substring(trimmed.indexOf(':') + 1).trim();
                enabled = Boolean.parseBoolean(val);
            } else if (lower.startsWith("state:")) {
                stateWord = trimmed.substring(trimmed.indexOf(':') + 1).trim();
                if (!stateWord.isEmpty()) {
                    return stateWord;
                }
            }
        }
        if (enabled != null) {
            return enabled ? "Enabled" : "Disabled";
        }
        return "UNAVAILABLE";
    }
}
