package com.phoneproof.core.model;

/**
 * High-level classification of a USB interface exposed by an attached device.
 */
public enum UsbTransportKind {
    ADB("ADB Debugging Interface"),
    MTP("MTP (File Transfer)"),
    PTP("PTP (Photo Transfer)"),
    MASS_STORAGE("USB Mass Storage"),
    ACCESSORY("Android Open Accessory"),
    CDC("USB CDC / Modem / Serial"),
    HID("Human Interface Device (Keyboard/Mouse)"),
    AUDIO("USB Audio Device"),
    HUB("USB Hub"),
    VENDOR_SPECIFIC("Vendor-Specific Interface"),
    NONE("No Usable Data Interface"),
    OTHER("Other USB Interface");

    private final String displayLabel;

    UsbTransportKind(String displayLabel) {
        this.displayLabel = displayLabel;
    }

    public String getDisplayLabel() {
        return displayLabel;
    }
}
