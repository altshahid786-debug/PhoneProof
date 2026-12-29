package com.phoneproof.core.usb;

import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbEndpoint;
import android.hardware.usb.UsbInterface;

import androidx.annotation.NonNull;

/**
 * Borrowed handle to the claimed ADB USB interface and its bulk IN/OUT endpoints.
 * Connection lifecycle remains owned by UsbConnectionEngine.
 */
public final class UsbClaimedChannel {
    private final String deviceName;
    private final UsbDeviceConnection connection;
    private final UsbInterface usbInterface;
    private final UsbEndpoint bulkIn;
    private final UsbEndpoint bulkOut;

    public UsbClaimedChannel(
            @NonNull String deviceName,
            @NonNull UsbDeviceConnection connection,
            @NonNull UsbInterface usbInterface,
            @NonNull UsbEndpoint bulkIn,
            @NonNull UsbEndpoint bulkOut
    ) {
        this.deviceName = deviceName;
        this.connection = connection;
        this.usbInterface = usbInterface;
        this.bulkIn = bulkIn;
        this.bulkOut = bulkOut;
    }

    @NonNull
    public String getDeviceName() {
        return deviceName;
    }

    @NonNull
    public UsbDeviceConnection getConnection() {
        return connection;
    }

    @NonNull
    public UsbInterface getUsbInterface() {
        return usbInterface;
    }

    @NonNull
    public UsbEndpoint getBulkIn() {
        return bulkIn;
    }

    @NonNull
    public UsbEndpoint getBulkOut() {
        return bulkOut;
    }
}
