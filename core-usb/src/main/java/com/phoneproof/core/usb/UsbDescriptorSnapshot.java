package com.phoneproof.core.usb;

import java.util.Collections;
import java.util.List;

/**
 * Pure Java snapshot of a connected Android UsbDevice descriptor tree.
 * Safe fields only; restricted serial numbers are handled separately with SecurityException protection.
 */
public final class UsbDescriptorSnapshot {
    private final String deviceName;
    private final int vendorId;
    private final int productId;
    private final int deviceClass;
    private final int deviceSubclass;
    private final int deviceProtocol;
    private final String manufacturerName;
    private final String productName;
    private final boolean serialAccessRestricted;
    private final boolean hasPermission;
    private final List<UsbInterfaceSnapshot> interfaces;

    public UsbDescriptorSnapshot(
            String deviceName,
            int vendorId,
            int productId,
            int deviceClass,
            int deviceSubclass,
            int deviceProtocol,
            String manufacturerName,
            String productName,
            boolean serialAccessRestricted,
            boolean hasPermission,
            List<UsbInterfaceSnapshot> interfaces
    ) {
        this.deviceName = deviceName == null ? "" : deviceName;
        this.vendorId = vendorId;
        this.productId = productId;
        this.deviceClass = deviceClass;
        this.deviceSubclass = deviceSubclass;
        this.deviceProtocol = deviceProtocol;
        this.manufacturerName = manufacturerName == null ? "" : manufacturerName;
        this.productName = productName == null ? "" : productName;
        this.serialAccessRestricted = serialAccessRestricted;
        this.hasPermission = hasPermission;
        this.interfaces = interfaces == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(interfaces);
    }

    public String getDeviceName() {
        return deviceName;
    }

    public int getVendorId() {
        return vendorId;
    }

    public int getProductId() {
        return productId;
    }

    public int getDeviceClass() {
        return deviceClass;
    }

    public int getDeviceSubclass() {
        return deviceSubclass;
    }

    public int getDeviceProtocol() {
        return deviceProtocol;
    }

    public String getManufacturerName() {
        return manufacturerName;
    }

    public String getProductName() {
        return productName;
    }

    public boolean isSerialAccessRestricted() {
        return serialAccessRestricted;
    }

    public boolean hasPermission() {
        return hasPermission;
    }

    public List<UsbInterfaceSnapshot> getInterfaces() {
        return interfaces;
    }
}
