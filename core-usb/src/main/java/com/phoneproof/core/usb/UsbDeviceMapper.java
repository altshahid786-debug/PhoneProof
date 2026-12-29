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
        int interfaceCount = 0;
        try {
            interfaceCount = device.getInterfaceCount();
        } catch (RuntimeException ignored) {
            interfaceCount = 0;
        }
        for (int i = 0; i < interfaceCount; i++) {
            UsbInterface iface;
            try {
                iface = device.getInterface(i);
            } catch (RuntimeException ignored) {
                continue;
            }
            if (iface == null) {
                continue;
            }
            List<UsbEndpointSnapshot> endpoints = new ArrayList<>();
            int epCount = 0;
            try {
                epCount = iface.getEndpointCount();
            } catch (RuntimeException ignored) {
                epCount = 0;
            }
            for (int e = 0; e < epCount; e++) {
                try {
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
                } catch (RuntimeException ignored) {
                    // Skip unreadable endpoint
                }
            }
            String ifaceName = safeRead(iface::getName);
            try {
                interfaces.add(new UsbInterfaceSnapshot(
                        iface.getId(),
                        iface.getAlternateSetting(),
                        iface.getInterfaceClass(),
                        iface.getInterfaceSubclass(),
                        iface.getInterfaceProtocol(),
                        ifaceName,
                        endpoints
                ));
            } catch (RuntimeException ignored) {
                // Skip unreadable interface descriptor
            }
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
