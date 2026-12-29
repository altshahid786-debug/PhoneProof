package com.phoneproof.core.adb.parser;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Java parsers for read-only ADB system output (`getprop`, `/proc/meminfo`,
 * `df -k /data`, `wm size`, `wm density`).
 */
public final class DeviceInfoParser {
    private static final Pattern MEM_TOTAL = Pattern.compile("MemTotal:\\s+(\\d+)\\s+kB");
    private static final Pattern MEM_AVAIL = Pattern.compile("MemAvailable:\\s+(\\d+)\\s+kB");
    private static final Pattern WM_PHYS = Pattern.compile("Physical (?:size|density):\\s*(.+)");

    private DeviceInfoParser() {
    }

    public static String cleanProp(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim();
    }

    public static String parseMemInfoSummary(String memInfo) {
        if (memInfo == null || memInfo.trim().isEmpty()) {
            return "";
        }
        Long totalKb = matchLong(MEM_TOTAL, memInfo);
        Long availKb = matchLong(MEM_AVAIL, memInfo);
        if (totalKb == null) {
            return "";
        }
        String totalGb = String.format(Locale.ROOT, "%.2f GB total", totalKb / (1024.0 * 1024.0));
        if (availKb == null) {
            return totalGb;
        }
        String availGb = String.format(Locale.ROOT, "%.2f GB available", availKb / (1024.0 * 1024.0));
        return totalGb + " / " + availGb;
    }

    public static String parseStorageDataSummary(String dfOutput) {
        if (dfOutput == null || dfOutput.trim().isEmpty()) {
            return "";
        }
        String[] lines = dfOutput.trim().split("\\r?\\n");
        if (lines.length < 2) {
            return "";
        }
        // Take last non-empty data row (handles wrapped filesystem names)
        String dataLine = lines[lines.length - 1].trim();
        String[] cols = dataLine.split("\\s+");
        if (cols.length < 4) {
            return "";
        }
        try {
            long totalKb = Long.parseLong(cols[1]);
            long availKb = Long.parseLong(cols[3]);
            return String.format(Locale.ROOT, "%.1f GB total / %.1f GB free (/data)",
                    totalKb / (1024.0 * 1024.0),
                    availKb / (1024.0 * 1024.0));
        } catch (NumberFormatException ex) {
            return "";
        }
    }

    public static String parseWmValue(String output) {
        if (output == null || output.trim().isEmpty()) {
            return "";
        }
        Matcher m = WM_PHYS.matcher(output);
        if (m.find()) {
            return m.group(1).trim();
        }
        return output.trim();
    }

    private static Long matchLong(Pattern p, String input) {
        Matcher m = p.matcher(input);
        if (!m.find()) {
            return null;
        }
        try {
            return Long.parseLong(m.group(1));
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
