package com.phoneproof.core.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Canonical catalog of diagnostic tests seeded into Room.
 * Clearly distinguishes USB descriptor checks, Phase 3 ADB read-only checks,
 * controller visual references, and guided manual technician inspections.
 */
public final class DiagnosticTestCatalog {
    private static final List<DiagnosticTestDefinition> DEFINITIONS;

    static {
        List<DiagnosticTestDefinition> list = new ArrayList<>();

        // Device
        list.add(def("dev_usb_descriptor", TestCategory.DEVICE, "USB Descriptor Detection",
                TestMethod.USB_DESCRIPTOR, false,
                "Inspect USB Vendor ID, Product ID, classes, interfaces, and endpoints over USB Host API.",
                "Does not verify Android OS model or build unless ADB is authorized."));
        list.add(def("dev_identification", TestCategory.DEVICE, "Device Identification & Model",
                TestMethod.AUTOMATED_ADB, true,
                "Read manufacturer, model, codename via read-only ADB properties.",
                "Requires Phase 3 ADB transport and owner USB debugging authorization."));
        list.add(def("dev_android_build", TestCategory.DEVICE, "Android Version & Build Info",
                TestMethod.AUTOMATED_ADB, true,
                "Read OS release, SDK level, build ID, and security patch level.",
                "Requires Phase 3 ADB transport."));
        list.add(def("dev_cpu_info", TestCategory.DEVICE, "CPU Architecture & Processor",
                TestMethod.AUTOMATED_ADB, true,
                "Read primary CPU ABI and processor metadata where exposed.",
                "Requires Phase 3 ADB transport; some fields vary by OEM."));
        list.add(def("dev_ram_info", TestCategory.DEVICE, "RAM Capacity & Availability",
                TestMethod.AUTOMATED_ADB, true,
                "Read /proc/meminfo for total and available memory.",
                "Requires Phase 3 ADB transport."));
        list.add(def("dev_storage_info", TestCategory.DEVICE, "Internal Storage Summary",
                TestMethod.AUTOMATED_ADB, true,
                "Read df -k /data for user storage capacity and free space.",
                "Requires Phase 3 ADB transport; system partition sizes may differ from advertised capacity."));

        // Battery
        list.add(def("bat_telemetry", TestCategory.BATTERY, "Battery Level, Voltage & Temperature",
                TestMethod.AUTOMATED_ADB, true,
                "Read dumpsys battery snapshot over authorized read-only ADB.",
                "Requires Phase 3 ADB transport. Does not estimate true chemical capacity without reliable OEM data."));
        list.add(def("bat_health_state", TestCategory.BATTERY, "Charging State & Exposed Health",
                TestMethod.AUTOMATED_ADB, true,
                "Check charging status and OS-reported battery health indicator.",
                "Android often reports only coarse health states (e.g., Good/Overheat), not cycle count or exact mAh."));
        list.add(def("bat_charging_obs", TestCategory.BATTERY, "Charging Behaviour Observation",
                TestMethod.GUIDED_MANUAL, false,
                "Observe charging icon, cable fit, unusual heating, and steady charge draw on the inspected phone.",
                "Manual technician observation; record actual wattage only if measured with an external USB power meter."));

        // Display
        list.add(def("dsp_uniformity", TestCategory.DISPLAY, "Black / White / Grey / RGB Uniformity",
                TestMethod.VISUAL_REFERENCE, false,
                "Use solid color reference screens on the target phone's own settings/browser or controller reference guide to check dead pixels and tint.",
                "Controller phone cannot draw pixels directly on the inspected phone without a companion app."));
        list.add(def("dsp_burn_in", TestCategory.DISPLAY, "Burn-In & Image Retention Check",
                TestMethod.GUIDED_MANUAL, false,
                "Inspect white and mid-grey screens on the inspected phone for ghosted icons, keyboard outlines, or OLED wear.",
                "Manual visual verification required on the target display."));
        list.add(def("dsp_brightness", TestCategory.DISPLAY, "Brightness & Auto-Brightness Check",
                TestMethod.GUIDED_MANUAL, false,
                "Sweep brightness slider from minimum to maximum on the inspected phone and verify backlight stability.",
                "Manual observation on target device."));

        // Touchscreen
        list.add(def("tch_zones", TestCategory.TOUCHSCREEN, "Edges, Dead-Zone & Drag Tracking",
                TestMethod.GUIDED_MANUAL, false,
                "Drag an icon or draw across all edges, corners, and center zones on the inspected phone.",
                "Requires direct physical touch interaction on the inspected device."));
        list.add(def("tch_multitouch", TestCategory.TOUCHSCREEN, "Multi-Touch & Gesture Responsiveness",
                TestMethod.GUIDED_MANUAL, false,
                "Test pinch-to-zoom, swipe navigation, and rapid typing on the inspected phone.",
                "Cannot be automated without installing software on the target device."));

        // Audio
        list.add(def("aud_speaker", TestCategory.AUDIO, "Speaker & Earpiece Playback Check",
                TestMethod.GUIDED_MANUAL, false,
                "Play a built-in ringtone or test sound on the inspected phone; listen for crackling, low volume, or imbalance.",
                "No direct programmatic access to target audio hardware from controller."));
        list.add(def("aud_microphone", TestCategory.AUDIO, "Microphone Recording & Distortion Check",
                TestMethod.GUIDED_MANUAL, false,
                "Record a short voice memo on the inspected phone and play it back to verify clarity.",
                "Manual verification using target phone's built-in recorder."));

        // Camera
        list.add(def("cam_rear", TestCategory.CAMERA, "Rear Camera, Autofocus & Flash",
                TestMethod.GUIDED_MANUAL, false,
                "Capture close and distant photos on the inspected phone with flash enabled; inspect focus speed and dust spots.",
                "Manual camera interaction required on target device."));
        list.add(def("cam_front_video", TestCategory.CAMERA, "Front Camera & Video Recording",
                TestMethod.GUIDED_MANUAL, false,
                "Verify front selfie camera sharpness and record a short video with audio on the inspected phone.",
                "Manual camera interaction required on target device."));

        // Sensors
        list.add(def("sns_adb_inventory", TestCategory.SENSORS, "Sensor Hardware Inventory",
                TestMethod.AUTOMATED_ADB, true,
                "Query exposed sensor list via dumpsys sensorservice where permitted by OEM/OS.",
                "Requires Phase 3 ADB transport. Not every sensor reading is exposed over ADB."));
        list.add(def("sns_rotation_proximity", TestCategory.SENSORS, "Proximity & Auto-Rotate Guided Check",
                TestMethod.GUIDED_MANUAL, false,
                "Verify screen rotation on tilt and proximity sensor behavior during a test call or built-in sensor check.",
                "Manual guided check when automated sensor streaming is unavailable."));

        // Connectivity
        list.add(def("con_usb_link", TestCategory.CONNECTIVITY, "USB Data Link & Interface Readiness",
                TestMethod.USB_DESCRIPTOR, false,
                "Verify controller USB Host detection, permission grant, and interface descriptor discovery.",
                "ADB interface appears only when USB debugging is enabled and active on the target device."));
        list.add(def("con_wifi_bt", TestCategory.CONNECTIVITY, "Wi-Fi & Bluetooth Status",
                TestMethod.AUTOMATED_ADB, true,
                "Inspect Wi-Fi and Bluetooth service state where exposed via read-only ADB.",
                "Requires Phase 3 ADB transport; pairing range must still be verified manually."));
        list.add(def("con_network_sim_gps", TestCategory.CONNECTIVITY, "SIM, Cellular & GPS Guided Check",
                TestMethod.GUIDED_MANUAL, false,
                "Confirm SIM tray detection, cellular signal registration, and GPS lock on the inspected phone.",
                "IMEI/SIM identifiers are restricted on modern Android and require owner consent."));

        // Physical
        list.add(def("phy_glass_frame", TestCategory.PHYSICAL, "Display Glass, Back Glass & Frame",
                TestMethod.GUIDED_MANUAL, false,
                "Inspect for cracks, deep scratches, lifting adhesive, bends, or dents under bright light.",
                "Visual technician inspection."));
        list.add(def("phy_ports_lenses_tray", TestCategory.PHYSICAL, "Camera Lenses, Charging Port & SIM Tray",
                TestMethod.GUIDED_MANUAL, false,
                "Inspect lens glass for haze/cracks, port pins for debris/play, and SIM tray alignment.",
                "Visual technician inspection."));
        list.add(def("phy_opening_liquid", TestCategory.PHYSICAL, "Prior Opening & Liquid Damage Indicators",
                TestMethod.GUIDED_MANUAL, false,
                "Check seam gaps, missing screws, and externally visible liquid contact indicator (LCI) in SIM slot.",
                "Internal corrosion cannot be ruled out without opening the device."));

        // Functional
        list.add(def("fnc_buttons_vibe", TestCategory.FUNCTIONAL, "Power, Volume Buttons & Vibration",
                TestMethod.GUIDED_MANUAL, false,
                "Verify crisp tactile clicks for all physical keys and test haptic/vibration motor response.",
                "Requires direct interaction on the inspected phone."));
        list.add(def("fnc_biometrics", TestCategory.FUNCTIONAL, "Fingerprint Sensor & Face Unlock",
                TestMethod.GUIDED_MANUAL, false,
                "Confirm biometric hardware registers/responds cleanly using the owner's test or settings menu.",
                "Never capture or retain customer biometric data."));
        list.add(def("fnc_nfc_wireless", TestCategory.FUNCTIONAL, "NFC & Wireless Charging Check",
                TestMethod.GUIDED_MANUAL, false,
                "If supported by model, test NFC reader toggle/tap and Qi wireless charging pad alignment.",
                "Mark UNAVAILABLE if the specific phone model lacks NFC or wireless charging hardware."));

        DEFINITIONS = Collections.unmodifiableList(list);
    }

    private DiagnosticTestCatalog() {
    }

    private static DiagnosticTestDefinition def(
            String id,
            TestCategory category,
            String name,
            TestMethod method,
            boolean requiresAdbPhase3,
            String guidance,
            String limitation
    ) {
        return new DiagnosticTestDefinition(id, category, name, method, requiresAdbPhase3, guidance, limitation);
    }

    public static List<DiagnosticTestDefinition> getAllDefinitions() {
        return DEFINITIONS;
    }
}
