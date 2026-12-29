package com.phoneproof.core.model;

/**
 * Diagnostic categories supported by PhoneProof.
 */
public enum TestCategory {
    DEVICE("Device", "Identification, OS build, CPU, RAM, and storage"),
    BATTERY("Battery", "Level, charging state, voltage, temperature, and exposed health"),
    DISPLAY("Display", "Reference patterns, uniformity, burn-in, and physical glass checks"),
    TOUCHSCREEN("Touchscreen", "Guided edge, dead-zone, multi-touch, and drag verification"),
    AUDIO("Audio", "Guided speaker playback, microphone, and distortion checks"),
    CAMERA("Camera", "Guided front/rear camera, focus, flash, video, and lens checks"),
    SENSORS("Sensors", "Hardware sensors where exposed, plus guided checks"),
    CONNECTIVITY("Connectivity", "USB link, Wi-Fi, Bluetooth, cellular, GPS, and SIM status"),
    PHYSICAL("Physical", "Chassis, glass, lenses, port, buttons, and liquid indicators"),
    FUNCTIONAL("Functional", "Biometrics, hardware buttons, vibration, NFC, and charging");

    private final String displayName;
    private final String description;

    TestCategory(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getDescription() {
        return description;
    }
}
