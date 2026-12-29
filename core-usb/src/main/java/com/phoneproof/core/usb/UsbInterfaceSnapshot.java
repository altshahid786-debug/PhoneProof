package com.phoneproof.core.usb;

import java.util.Collections;
import java.util.List;

/**
 * Immutable snapshot of a USB interface descriptor and its endpoints.
 */
public final class UsbInterfaceSnapshot {
    private final int id;
    private final int alternateSetting;
    private final int interfaceClass;
    private final int interfaceSubclass;
    private final int interfaceProtocol;
    private final String name;
    private final List<UsbEndpointSnapshot> endpoints;

    public UsbInterfaceSnapshot(
            int id,
            int alternateSetting,
            int interfaceClass,
            int interfaceSubclass,
            int interfaceProtocol,
            String name,
            List<UsbEndpointSnapshot> endpoints
    ) {
        this.id = id;
        this.alternateSetting = alternateSetting;
        this.interfaceClass = interfaceClass;
        this.interfaceSubclass = interfaceSubclass;
        this.interfaceProtocol = interfaceProtocol;
        this.name = name == null ? "" : name;
        this.endpoints = endpoints == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(endpoints);
    }

    public int getId() {
        return id;
    }

    public int getAlternateSetting() {
        return alternateSetting;
    }

    public int getInterfaceClass() {
        return interfaceClass;
    }

    public int getInterfaceSubclass() {
        return interfaceSubclass;
    }

    public int getInterfaceProtocol() {
        return interfaceProtocol;
    }

    public String getName() {
        return name;
    }

    public List<UsbEndpointSnapshot> getEndpoints() {
        return endpoints;
    }

    public boolean isAdbSignature() {
        return interfaceClass == 0xFF
                && interfaceSubclass == 0x42
                && interfaceProtocol == 0x01;
    }

    public boolean hasBulkInAndOut() {
        boolean hasIn = false;
        boolean hasOut = false;
        for (UsbEndpointSnapshot ep : endpoints) {
            if (ep.isBulkIn()) {
                hasIn = true;
            } else if (ep.isBulkOut()) {
                hasOut = true;
            }
        }
        return hasIn && hasOut;
    }
}
