package com.phoneproof.core.adb.model;

import com.phoneproof.core.adb.parser.BatteryHealthReport;
import com.phoneproof.core.adb.parser.ConnectivityAndSensorParser;

/**
 * Immutable snapshot of allowlisted read-only telemetry collected from an authorized ADB device.
 */
public final class AdbDiagnosticSnapshot {
    private final String deviceBanner;
    private final String keyFingerprint;
    private final String manufacturer;
    private final String model;
    private final String codename;
    private final String androidVersion;
    private final String sdkLevel;
    private final String buildDisplay;
    private final String securityPatch;
    private final String cpuAbi;
    private final String ramSummary;
    private final String storageSummary;
    private final String displaySize;
    private final String displayDensity;
    private final BatteryHealthReport batteryHealth;
    private final ConnectivityAndSensorParser.SensorSummary sensorSummary;
    private final ConnectivityAndSensorParser.RadioStatus radioStatus;
    private final long collectedAtMs;
    private final java.util.List<String> commandErrors;

    public AdbDiagnosticSnapshot(
            String deviceBanner,
            String keyFingerprint,
            String manufacturer,
            String model,
            String codename,
            String androidVersion,
            String sdkLevel,
            String buildDisplay,
            String securityPatch,
            String cpuAbi,
            String ramSummary,
            String storageSummary,
            String displaySize,
            String displayDensity,
            BatteryHealthReport batteryHealth,
            ConnectivityAndSensorParser.SensorSummary sensorSummary,
            ConnectivityAndSensorParser.RadioStatus radioStatus,
            long collectedAtMs
    ) {
        this(deviceBanner, keyFingerprint, manufacturer, model, codename, androidVersion, sdkLevel,
                buildDisplay, securityPatch, cpuAbi, ramSummary, storageSummary, displaySize,
                displayDensity, batteryHealth, sensorSummary, radioStatus, collectedAtMs,
                java.util.Collections.emptyList());
    }

    public AdbDiagnosticSnapshot(
            String deviceBanner,
            String keyFingerprint,
            String manufacturer,
            String model,
            String codename,
            String androidVersion,
            String sdkLevel,
            String buildDisplay,
            String securityPatch,
            String cpuAbi,
            String ramSummary,
            String storageSummary,
            String displaySize,
            String displayDensity,
            BatteryHealthReport batteryHealth,
            ConnectivityAndSensorParser.SensorSummary sensorSummary,
            ConnectivityAndSensorParser.RadioStatus radioStatus,
            long collectedAtMs,
            java.util.List<String> commandErrors
    ) {
        this.deviceBanner = nonNull(deviceBanner);
        this.keyFingerprint = nonNull(keyFingerprint);
        this.manufacturer = nonNull(manufacturer);
        this.model = nonNull(model);
        this.codename = nonNull(codename);
        this.androidVersion = nonNull(androidVersion);
        this.sdkLevel = nonNull(sdkLevel);
        this.buildDisplay = nonNull(buildDisplay);
        this.securityPatch = nonNull(securityPatch);
        this.cpuAbi = nonNull(cpuAbi);
        this.ramSummary = nonNull(ramSummary);
        this.storageSummary = nonNull(storageSummary);
        this.displaySize = nonNull(displaySize);
        this.displayDensity = nonNull(displayDensity);
        this.batteryHealth = batteryHealth;
        this.sensorSummary = sensorSummary;
        this.radioStatus = radioStatus;
        this.collectedAtMs = collectedAtMs;
        this.commandErrors = commandErrors == null
                ? java.util.Collections.emptyList()
                : java.util.Collections.unmodifiableList(commandErrors);
    }

    private static String nonNull(String s) {
        return s == null ? "" : s;
    }

    public String getDeviceBanner() {
        return deviceBanner;
    }

    public String getKeyFingerprint() {
        return keyFingerprint;
    }

    public String getManufacturer() {
        return manufacturer;
    }

    public String getModel() {
        return model;
    }

    public String getCodename() {
        return codename;
    }

    public String getAndroidVersion() {
        return androidVersion;
    }

    public String getSdkLevel() {
        return sdkLevel;
    }

    public String getBuildDisplay() {
        return buildDisplay;
    }

    public String getSecurityPatch() {
        return securityPatch;
    }

    public String getCpuAbi() {
        return cpuAbi;
    }

    public String getRamSummary() {
        return ramSummary;
    }

    public String getStorageSummary() {
        return storageSummary;
    }

    public String getDisplaySize() {
        return displaySize;
    }

    public String getDisplayDensity() {
        return displayDensity;
    }

    public BatteryHealthReport getBatteryHealth() {
        return batteryHealth;
    }

    public ConnectivityAndSensorParser.SensorSummary getSensorSummary() {
        return sensorSummary;
    }

    public ConnectivityAndSensorParser.RadioStatus getRadioStatus() {
        return radioStatus;
    }

    public long getCollectedAtMs() {
        return collectedAtMs;
    }

    public java.util.List<String> getCommandErrors() {
        return commandErrors;
    }
}
