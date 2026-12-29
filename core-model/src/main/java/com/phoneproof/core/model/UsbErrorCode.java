package com.phoneproof.core.model;

/**
 * Specific failure or limitation codes surfaced by the USB connection layer.
 */
public enum UsbErrorCode {
    NONE("No error"),
    HOST_MODE_UNSUPPORTED("This controller device does not report USB Host (OTG) support."),
    USB_MANAGER_UNAVAILABLE("Android UsbManager system service is unavailable."),
    PERMISSION_DENIED("USB access permission was denied by the user."),
    OPEN_FAILED("Could not open the USB device connection. Check cable seating and power."),
    INTERFACE_NOT_FOUND("The expected USB interface is no longer present on the device."),
    CLAIM_INTERFACE_FAILED("Could not claim the USB interface. Another app or service may hold it."),
    NO_BULK_ENDPOINTS("The ADB interface is missing required bulk IN/OUT endpoints."),
    CHARGING_ONLY_OR_NON_DATA("No USB data device detected. A charging-only cable, unpowered OTG adapter, or USB role mismatch may be preventing data transfer."),
    NO_ADB_INTERFACE("USB device is attached, but no ADB debugging interface (class 0xFF / subclass 0x42 / protocol 0x01) is exposed. USB debugging may be disabled or set to charging/file transfer only."),
    DEVICE_DETACHED("The USB device was disconnected."),
    SECURITY_EXCEPTION("Android blocked access to a USB descriptor field due to missing permission or OS restrictions."),
    UNEXPECTED_ERROR("An unexpected USB error occurred.");

    private final String defaultMessage;

    UsbErrorCode(String defaultMessage) {
        this.defaultMessage = defaultMessage;
    }

    public String getDefaultMessage() {
        return defaultMessage;
    }
}
