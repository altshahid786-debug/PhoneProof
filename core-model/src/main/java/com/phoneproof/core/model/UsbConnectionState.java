package com.phoneproof.core.model;

/**
 * State machine values for the controller's USB Host connection engine.
 */
public enum UsbConnectionState {
    UNINITIALIZED("Idle"),
    USB_HOST_UNSUPPORTED("USB Host Unsupported"),
    DISCONNECTED("No Device Connected"),
    DEVICE_DETECTED_NEEDS_PERMISSION("Permission Required"),
    PERMISSION_REQUESTED("Awaiting USB Permission"),
    PERMISSION_DENIED("USB Permission Denied"),
    CONNECTED_NO_ADB_INTERFACE("Connected (No ADB Interface)"),
    CONNECTED_ADB_INTERFACE_READY("ADB Interface Detected"),
    OPENING("Opening USB Interface"),
    INTERFACE_CLAIMED("USB Interface Claimed"),
    RECONNECTING("Reconnecting"),
    ERROR("Connection Error");

    private final String displayLabel;

    UsbConnectionState(String displayLabel) {
        this.displayLabel = displayLabel;
    }

    public String getDisplayLabel() {
        return displayLabel;
    }
}
