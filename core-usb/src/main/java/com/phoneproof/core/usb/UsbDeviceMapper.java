package com.phoneproof.core.usb;

import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbEndpoint;
import android.hardware.usb.UsbInterface;
import android.os.Build;

import java.util.ArrayList;
import java.util.List;

/**
 * Safely maps Android UsbDevice descriptors into pure Java snapshots without crashing
 * on SecurityException or restricted fields.
 */
final class UsbDeviceMapper {

    private UsbDeviceMapper() {
    }

    static UsbDescriptorSnapshot toSnapshot(UsbDevice device, boolean hasPermission) {
        String manufacturer = safeRead(() -> device.getManufacturerName());
        String product = safeRead(() -> device.getProductName());
        boolean serialRestricted = !hasPermission;
        if (hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Even with USB permission, some OEM builds restrict serial access.
            try {
                device.getSerialNumber();
                serialRestricted = false;
            } catch (SecurityException ex) {
                serialRestricted = true;
            }
        }

        List<UsbInterfaceSnapshot> interfaces = new ArrayList<>();
        int interfaceCount = device.getInterfaceCount();
        for (int i = 0; i < interfaceCount; i++) {
            UsbInterface iface = device.getInterface(i);
            if (iface == null) {
                continue;
            }
            List<UsbEndpointSnapshot> endpoints = new ArrayList<>();
            int epCount = iface.getEndpointCount();
            for (int e = 0; e < epCount; e++) {
                UsbEndpoint ep = iface.getEndpoint(e);
                if (ep == null) {
                    continue;
                }
                endpoints.add(new UsbEndpointSnapshot(
                        ep.getAddress(),
                        ep.getType(),
                        ep.getDirection(),
                        ep.getMaxPacketSize()
                ));
            }
            String ifaceName = safeRead(iface::getName);
            interfaces.add(new UsbInterfaceSnapshot(
                    iface.getId(),
                    iface.getAlternateSetting(),
                    iface.getInterfaceClass(),
                    iface.getInterfaceSubclass(),
                    iface.getInterfaceProtocol(),
                    ifaceName,
                    endpoints
            ));
        }

        return new UsbDescriptorSnapshot(
                device.getDeviceName(),
                device.getVendorId(),
                device.getProductId(),
                device.getDeviceClass(),
                device.getDeviceSubclass(),
                device.getDeviceProtocol(),
                manufacturer,
                product,
                serialRestricted,
                hasPermission,
                interfaces
        );
    }

    private interface StringSupplier {
        String get();
    }

    private static String safeRead(StringSupplier supplier) {
        try {
            String value = supplier.get();
            return value == null ? "" : value.trim();
        } catch (RuntimeException ex) {
            return "";
        }
    }
}
