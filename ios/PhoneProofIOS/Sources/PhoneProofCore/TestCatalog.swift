import Foundation

/// Canonical 29-test diagnostic catalog mirroring
/// `docs/contracts/v1.0.0/test-catalog-v1.json` and Android `DiagnosticTestCatalog.java` 1:1.
public enum DiagnosticTestCatalog {
    public static let all: [DiagnosticTestDefinition] = [
        // DEVICE (6)
        .init(id: "dev_usb_descriptor", category: .device, name: "USB Descriptor Detection", defaultMethod: .usbDescriptor, requiresAdb: false,
              guidance: "Check USB Vendor ID, Product ID, classes, and endpoints.",
              limitationNote: "UNAVAILABLE on iPhone controllers (no generic USB Host API)."),
        .init(id: "dev_identification", category: .device, name: "Device Identification & Model", defaultMethod: .automatedAdb, requiresAdb: true,
              guidance: "Read manufacturer, model, and codename via authorized Android ADB.",
              limitationNote: "UNAVAILABLE from iOS controller without undocumented protocols or MFi hardware."),
        .init(id: "dev_android_build", category: .device, name: "Android Version & Build Info", defaultMethod: .automatedAdb, requiresAdb: true,
              guidance: "Read OS release, SDK level, build ID, and security patch level.",
              limitationNote: "UNAVAILABLE automatically on iOS controller."),
        .init(id: "dev_cpu_info", category: .device, name: "CPU Architecture & Processor", defaultMethod: .automatedAdb, requiresAdb: true,
              guidance: "Read CPU ABI where exposed over authorized ADB.",
              limitationNote: "UNAVAILABLE automatically on iOS controller."),
        .init(id: "dev_ram_info", category: .device, name: "RAM Capacity & Availability", defaultMethod: .automatedAdb, requiresAdb: true,
              guidance: "Read memory summary where exposed over authorized ADB.",
              limitationNote: "UNAVAILABLE automatically on iOS controller."),
        .init(id: "dev_storage_info", category: .device, name: "Internal Storage Summary", defaultMethod: .automatedAdb, requiresAdb: true,
              guidance: "Read internal storage capacity where exposed over authorized ADB.",
              limitationNote: "UNAVAILABLE automatically on iOS controller."),

        // BATTERY (3)
        .init(id: "bat_telemetry", category: .battery, name: "Battery Level, Voltage & Temperature", defaultMethod: .automatedAdb, requiresAdb: true,
              guidance: "Read battery level, voltage, and temperature over authorized ADB.",
              limitationNote: "UNAVAILABLE automatically on iOS controller."),
        .init(id: "bat_health_state", category: .battery, name: "Charging State & Exposed Health", defaultMethod: .automatedAdb, requiresAdb: true,
              guidance: "Check OS battery health indicator; never fabricate chemical capacity %.",
              limitationNote: "UNAVAILABLE automatically on iOS controller. Visually check Settings > Battery Health on target device if permitted."),
        .init(id: "bat_charging_obs", category: .battery, name: "Charging Behaviour Observation", defaultMethod: .guidedManual, requiresAdb: false,
              guidance: "Observe charging indicator, cable fit, and unusual heat on the inspected phone.",
              limitationNote: "Manual technician observation."),

        // DISPLAY (3)
        .init(id: "dsp_uniformity", category: .display, name: "Black / White / Grey / RGB Uniformity", defaultMethod: .visualReference, requiresAdb: false,
              guidance: "Compare target display against controller visual reference screens for dead pixels or tint.",
              limitationNote: "Controller reference only; does not draw directly on target panel."),
        .init(id: "dsp_burn_in", category: .display, name: "Burn-In & Image Retention Check", defaultMethod: .guidedManual, requiresAdb: false,
              guidance: "Inspect grey and white surfaces on target phone for ghosted icons or OLED wear.",
              limitationNote: "Manual visual inspection."),
        .init(id: "dsp_brightness", category: .display, name: "Brightness & Auto-Brightness Check", defaultMethod: .guidedManual, requiresAdb: false,
              guidance: "Sweep brightness slider from min to max on the target phone.",
              limitationNote: "Manual observation."),

        // TOUCHSCREEN (2)
        .init(id: "tch_zones", category: .touchscreen, name: "Edges, Dead-Zone & Drag Tracking", defaultMethod: .guidedManual, requiresAdb: false,
              guidance: "Drag an icon across all edges, corners, and center zones on target phone.",
              limitationNote: "Requires direct physical touch on the inspected device."),
        .init(id: "tch_multitouch", category: .touchscreen, name: "Multi-Touch & Gesture Responsiveness", defaultMethod: .guidedManual, requiresAdb: false,
              guidance: "Verify pinch-to-zoom, swipe navigation, and rapid typing on target phone.",
              limitationNote: "Requires direct physical touch on target phone."),

        // AUDIO (2)
        .init(id: "aud_speaker", category: .audio, name: "Speaker & Earpiece Playback Check", defaultMethod: .guidedManual, requiresAdb: false,
              guidance: "Play built-in audio on the target phone; listen for crackling or imbalance.",
              limitationNote: "No programmatic access to target audio hardware."),
        .init(id: "aud_microphone", category: .audio, name: "Microphone Recording & Distortion Check", defaultMethod: .guidedManual, requiresAdb: false,
              guidance: "Record and play back a short voice memo on the target phone.",
              limitationNote: "Manual verification using target phone recorder."),

        // CAMERA (2)
        .init(id: "cam_rear", category: .camera, name: "Rear Camera, Autofocus & Flash", defaultMethod: .guidedManual, requiresAdb: false,
              guidance: "Capture close and distant shots with flash; check focus speed and dust spots.",
              limitationNote: "Manual interaction on target device."),
        .init(id: "cam_front_video", category: .camera, name: "Front Camera & Video Recording", defaultMethod: .guidedManual, requiresAdb: false,
              guidance: "Check front selfie sharpness and short video capture with audio.",
              limitationNote: "Manual interaction on target device."),

        // SENSORS (2)
        .init(id: "sns_adb_inventory", category: .sensors, name: "Sensor Hardware Inventory", defaultMethod: .automatedAdb, requiresAdb: true,
              guidance: "Query exposed sensor list via authorized ADB.",
              limitationNote: "UNAVAILABLE automatically on iOS controller."),
        .init(id: "sns_rotation_proximity", category: .sensors, name: "Proximity & Auto-Rotate Guided Check", defaultMethod: .guidedManual, requiresAdb: false,
              guidance: "Verify screen auto-rotation and proximity sensor behavior on target phone.",
              limitationNote: "Manual guided check."),

        // CONNECTIVITY (3)
        .init(id: "con_usb_link", category: .connectivity, name: "USB Data Link & Interface Readiness", defaultMethod: .usbDescriptor, requiresAdb: false,
              guidance: "Verify USB Host detection and interface descriptor discovery.",
              limitationNote: "UNAVAILABLE on iPhone controllers (no generic USB Host API)."),
        .init(id: "con_wifi_bt", category: .connectivity, name: "Wi-Fi & Bluetooth Status", defaultMethod: .automatedAdb, requiresAdb: true,
              guidance: "Read enabled/disabled adapter status over authorized ADB.",
              limitationNote: "UNAVAILABLE automatically on iOS controller."),
        .init(id: "con_network_sim_gps", category: .connectivity, name: "SIM, Cellular & GPS Guided Check", defaultMethod: .guidedManual, requiresAdb: false,
              guidance: "Confirm SIM detection, cellular signal, and GPS lock on target phone.",
              limitationNote: "IMEI/SIM identifiers are restricted and require owner consent."),

        // PHYSICAL (3)
        .init(id: "phy_glass_frame", category: .physical, name: "Display Glass, Back Glass & Frame", defaultMethod: .guidedManual, requiresAdb: false,
              guidance: "Inspect for cracks, deep scratches, lifting adhesive, bends, or dents.",
              limitationNote: "Visual technician inspection."),
        .init(id: "phy_ports_lenses_tray", category: .physical, name: "Camera Lenses, Charging Port & SIM Tray", defaultMethod: .guidedManual, requiresAdb: false,
              guidance: "Check lens haze, port debris/play, and SIM tray alignment.",
              limitationNote: "Visual technician inspection."),
        .init(id: "phy_opening_liquid", category: .physical, name: "Prior Opening & Liquid Damage Indicators", defaultMethod: .guidedManual, requiresAdb: false,
              guidance: "Check seams, screws, and visible liquid contact indicator (LCI).",
              limitationNote: "Internal corrosion cannot be ruled out externally."),

        // FUNCTIONAL (3)
        .init(id: "fnc_buttons_vibe", category: .functional, name: "Power, Volume Buttons & Vibration", defaultMethod: .guidedManual, requiresAdb: false,
              guidance: "Verify tactile clicks on all buttons and haptic/vibration motor response.",
              limitationNote: "Requires direct interaction on target phone."),
        .init(id: "fnc_biometrics", category: .functional, name: "Fingerprint Sensor & Face Unlock", defaultMethod: .guidedManual, requiresAdb: false,
              guidance: "Verify biometric hardware responds using the owner's test/settings screen.",
              limitationNote: "Never capture or retain customer biometric data."),
        .init(id: "fnc_nfc_wireless", category: .functional, name: "NFC & Wireless Charging Check", defaultMethod: .guidedManual, requiresAdb: false,
              guidance: "If supported by target model, check NFC toggle/tap and Qi charging alignment.",
              limitationNote: "Mark UNAVAILABLE if model lacks NFC or wireless charging.")
    ]
}
