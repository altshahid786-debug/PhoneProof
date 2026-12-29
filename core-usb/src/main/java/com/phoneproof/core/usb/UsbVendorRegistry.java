package com.phoneproof.core.usb;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Reference table of common Android OEM and chipset USB Vendor IDs.
 * Results are strictly vendor hints — USB VIDs alone never prove device identity or authenticity.
 */
public final class UsbVendorRegistry {
    private static final Map<Integer, String> VENDORS;

    static {
        Map<Integer, String> map = new HashMap<>();
        map.put(0x18D1, "Google");
        map.put(0x04E8, "Samsung");
        map.put(0x2717, "Xiaomi");
        map.put(0x2A70, "OnePlus");
        map.put(0x22D9, "OPPO / Realme / OnePlus");
        map.put(0x2D95, "Vivo");
        map.put(0x22B8, "Motorola");
        map.put(0x0FCE, "Sony");
        map.put(0x1004, "LG");
        map.put(0x0BB4, "HTC");
        map.put(0x12D1, "Huawei / Honor");
        map.put(0x0B05, "ASUS");
        map.put(0x0421, "Nokia / HMD");
        map.put(0x2E04, "HMD Global");
        map.put(0x17EF, "Lenovo");
        map.put(0x2A45, "Meizu");
        map.put(0x19D2, "ZTE");
        map.put(0x05C6, "Qualcomm");
        map.put(0x0E8D, "MediaTek");
        map.put(0x1782, "UNISOC / Spreadtrum");
        map.put(0x3537, "Nothing");
        VENDORS = Collections.unmodifiableMap(map);
    }

    private UsbVendorRegistry() {
    }

    /**
     * Returns a human-readable vendor hint or "Unknown USB vendor" if not in the table.
     */
    public static String lookupVendorHint(int vendorId) {
        if (vendorId == 0x05AC) {
            return "Apple (iPhone/iPad — no ADB)";
        }
        String name = VENDORS.get(vendorId);
        return name != null ? name : "Unknown USB vendor";
    }

    public static boolean isKnownAndroidEcosystemVendor(int vendorId) {
        return VENDORS.containsKey(vendorId);
    }
}
