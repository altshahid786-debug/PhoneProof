package com.phoneproof.core.model;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Fixed allowlist of strictly read-only ADB diagnostic operations approved for Phase 3+.
 * PhoneProof must never expose an unrestricted shell terminal or run destructive commands.
 */
public final class AdbCommandAllowlist {

    public enum Operation {
        GET_MANUFACTURER("getprop ro.product.manufacturer", "Device manufacturer", TestCategory.DEVICE),
        GET_MODEL("getprop ro.product.model", "Device model name", TestCategory.DEVICE),
        GET_DEVICE_CODENAME("getprop ro.product.device", "Device codename", TestCategory.DEVICE),
        GET_ANDROID_RELEASE("getprop ro.build.version.release", "Android OS version", TestCategory.DEVICE),
        GET_SDK_LEVEL("getprop ro.build.version.sdk", "Android SDK API level", TestCategory.DEVICE),
        GET_BUILD_DISPLAY("getprop ro.build.display.id", "Build display number", TestCategory.DEVICE),
        GET_SECURITY_PATCH("getprop ro.build.version.security_patch", "Security patch level", TestCategory.DEVICE),
        GET_CPU_ABI("getprop ro.product.cpu.abi", "Primary CPU architecture", TestCategory.DEVICE),
        GET_MEMINFO("cat /proc/meminfo", "RAM summary (read-only)", TestCategory.DEVICE),
        GET_STORAGE_DATA("df -k /data", "Internal storage capacity summary", TestCategory.DEVICE),
        GET_DISPLAY_SIZE("wm size", "Logical display resolution", TestCategory.DISPLAY),
        GET_DISPLAY_DENSITY("wm density", "Logical display density", TestCategory.DISPLAY),
        GET_BATTERY_DUMP("dumpsys battery", "Battery telemetry snapshot", TestCategory.BATTERY),
        GET_SENSOR_SERVICE_LIST("dumpsys sensorservice", "Exposed sensor list (when accessible)", TestCategory.SENSORS),
        GET_WIFI_STATUS("dumpsys wifi", "Wi-Fi service status (when accessible)", TestCategory.CONNECTIVITY),
        GET_BLUETOOTH_STATUS("dumpsys bluetooth_manager", "Bluetooth status (when accessible)", TestCategory.CONNECTIVITY),
        GET_BATTERY_HEALTH_LIMITATIONS("dumpsys batteryproperties", "Exposed battery properties (when accessible)", TestCategory.BATTERY);

        private final String command;
        private final String description;
        private final TestCategory category;

        Operation(String command, String description, TestCategory category) {
            this.command = command;
            this.description = description;
            this.category = category;
        }

        public String getCommand() {
            return command;
        }

        public String getDescription() {
            return description;
        }

        public TestCategory getCategory() {
            return category;
        }
    }

    private static final Pattern FORBIDDEN_SHELL_CHARS = Pattern.compile("[;&|`$<>\\r\\n]");
    private static final Map<String, Operation> BY_COMMAND;
    private static final List<Operation> ALL_OPERATIONS;

    static {
        Map<String, Operation> map = new LinkedHashMap<>();
        for (Operation op : Operation.values()) {
            map.put(op.getCommand(), op);
        }
        BY_COMMAND = Collections.unmodifiableMap(map);
        ALL_OPERATIONS = Collections.unmodifiableList(Arrays.asList(Operation.values()));
    }

    private AdbCommandAllowlist() {
    }

    public static List<Operation> getAllOperations() {
        return ALL_OPERATIONS;
    }

    /**
     * Validates that a raw command string exactly matches an approved read-only operation
     * and contains no shell chaining, redirection, substitution, or control characters.
     */
    public static boolean isAllowed(String command) {
        if (command == null || command.isEmpty()) {
            return false;
        }
        if (FORBIDDEN_SHELL_CHARS.matcher(command).find()) {
            return false;
        }
        return BY_COMMAND.containsKey(command);
    }

    /**
     * Returns the allowlisted operation for an exact command string, or throws SecurityException.
     */
    public static Operation requireAllowed(String command) {
        if (!isAllowed(command)) {
            throw new SecurityException("Blocked non-allowlisted ADB command.");
        }
        return BY_COMMAND.get(command);
    }
}
