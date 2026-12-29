package com.phoneproof.core.usb;

import com.phoneproof.core.model.UsbTransportKind;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Classifies USB device descriptors honestly without assuming a connected device
 * is an ADB-enabled smartphone.
 */
public final class UsbDeviceClassifier {

    public static final class Classification {
        private final List<UsbTransportKind> detectedKinds;
        private final boolean adbInterfacePresent;
        private final boolean adbEndpointsValid;
        private final int adbInterfaceId;
        private final int adbAlternateSetting;
        private final boolean likelyAndroidVendor;
        private final String vendorHint;
        private final String summary;
        private final String limitationOrNextStep;

        public Classification(
                List<UsbTransportKind> detectedKinds,
                boolean adbInterfacePresent,
                boolean adbEndpointsValid,
                int adbInterfaceId,
                int adbAlternateSetting,
                boolean likelyAndroidVendor,
                String vendorHint,
                String summary,
                String limitationOrNextStep
        ) {
            this.detectedKinds = Collections.unmodifiableList(detectedKinds);
            this.adbInterfacePresent = adbInterfacePresent;
            this.adbEndpointsValid = adbEndpointsValid;
            this.adbInterfaceId = adbInterfaceId;
            this.adbAlternateSetting = adbAlternateSetting;
            this.likelyAndroidVendor = likelyAndroidVendor;
            this.vendorHint = vendorHint;
            this.summary = summary;
            this.limitationOrNextStep = limitationOrNextStep;
        }

        public List<UsbTransportKind> getDetectedKinds() {
            return detectedKinds;
        }

        public boolean isAdbInterfacePresent() {
            return adbInterfacePresent;
        }

        public boolean isAdbEndpointsValid() {
            return adbEndpointsValid;
        }

        public boolean isAdbReady() {
            return adbInterfacePresent && adbEndpointsValid;
        }

        public int getAdbInterfaceId() {
            return adbInterfaceId;
        }

        public int getAdbAlternateSetting() {
            return adbAlternateSetting;
        }

        public boolean isLikelyAndroidVendor() {
            return likelyAndroidVendor;
        }

        public String getVendorHint() {
            return vendorHint;
        }

        public String getSummary() {
            return summary;
        }

        public String getLimitationOrNextStep() {
            return limitationOrNextStep;
        }
    }

    private UsbDeviceClassifier() {
    }

    public static Classification classify(UsbDescriptorSnapshot snapshot) {
        String vendorHint = UsbVendorRegistry.lookupVendorHint(snapshot.getVendorId());
        boolean knownVendor = UsbVendorRegistry.isKnownAndroidEcosystemVendor(snapshot.getVendorId());

        Set<UsbTransportKind> kinds = new LinkedHashSet<>();
        boolean adbPresent = false;
        boolean adbEndpointsValid = false;
        int adbInterfaceId = -1;
        int adbAltSetting = 0;

        // Check Android Open Accessory (AOA) VID/PID range
        if (snapshot.getVendorId() == 0x18D1
                && snapshot.getProductId() >= 0x2D00
                && snapshot.getProductId() <= 0x2D05) {
            kinds.add(UsbTransportKind.ACCESSORY);
        }

        for (UsbInterfaceSnapshot iface : snapshot.getInterfaces()) {
            if (iface.isAdbSignature()) {
                kinds.add(UsbTransportKind.ADB);
                adbPresent = true;
                if (iface.hasBulkInAndOut() && !adbEndpointsValid) {
                    adbEndpointsValid = true;
                    adbInterfaceId = iface.getId();
                    adbAltSetting = iface.getAlternateSetting();
                } else if (adbInterfaceId == -1) {
                    adbInterfaceId = iface.getId();
                    adbAltSetting = iface.getAlternateSetting();
                }
                continue;
            }

            UsbTransportKind kind = classifyNonAdbInterface(iface);
            kinds.add(kind);
        }

        if (kinds.isEmpty()) {
            kinds.add(UsbTransportKind.NONE);
        }

        List<UsbTransportKind> kindList = new ArrayList<>(kinds);
        String summary;
        String nextStep;

        if (adbPresent && adbEndpointsValid) {
            summary = "ADB debugging interface detected with bulk IN/OUT endpoints.";
            nextStep = "Ready for USB permission, interface claim, and owner-authorized read-only ADB inspection.";
        } else if (adbPresent) {
            summary = "ADB interface signature found, but required bulk IN/OUT endpoints are missing.";
            nextStep = "Try another USB data cable, remove passive hubs, or re-toggle USB debugging on the target device.";
        } else if (snapshot.getVendorId() == 0x05AC) {
            summary = "Apple USB device detected (VID 0x05AC). Automated iOS telemetry/ADB is not supported without undocumented protocols.";
            nextStep = "USB descriptor detection succeeded. Continue with Guided Manual Inspection for this iPhone/iPad.";
        } else if (kinds.contains(UsbTransportKind.MTP) || kinds.contains(UsbTransportKind.PTP)) {
            summary = "Phone/media data interface detected (MTP/PTP), but no ADB interface is exposed.";
            nextStep = "USB data link is working! To run automated read-only diagnostics, enable USB debugging in Developer Options on the target phone (or continue with Guided Manual Inspection).";
        } else if (kinds.contains(UsbTransportKind.HUB)) {
            summary = "USB Hub detected.";
            nextStep = "Connect the inspected phone directly using a known-good data cable or powered OTG hub.";
        } else if (kinds.contains(UsbTransportKind.HID) || kinds.contains(UsbTransportKind.AUDIO)
                || kinds.contains(UsbTransportKind.MASS_STORAGE)) {
            summary = "Non-phone USB peripheral detected (" + formatKinds(kindList) + ").";
            nextStep = "Disconnect the peripheral and attach the inspected smartphone.";
        } else if (kinds.contains(UsbTransportKind.NONE)) {
            summary = "USB descriptor reported no usable data interfaces.";
            nextStep = "Device may be in charging-only mode, awaiting USB role negotiation, or connected with a faulty cable.";
        } else {
            summary = "USB device detected (" + formatKinds(kindList) + "), without an ADB debugging interface.";
            nextStep = "Check the target phone's USB Preferences (File Transfer / PTP) and verify whether USB debugging is enabled.";
        }

        return new Classification(
                kindList,
                adbPresent,
                adbEndpointsValid,
                adbInterfaceId,
                adbAltSetting,
                knownVendor,
                vendorHint,
                summary,
                nextStep
        );
    }

    private static UsbTransportKind classifyNonAdbInterface(UsbInterfaceSnapshot iface) {
        int cls = iface.getInterfaceClass();
        int sub = iface.getInterfaceSubclass();
        int proto = iface.getInterfaceProtocol();
        String lowerName = iface.getName().toLowerCase(Locale.ROOT);

        if (cls == 0x06 && sub == 0x01 && proto == 0x01) {
            return lowerName.contains("mtp") ? UsbTransportKind.MTP : UsbTransportKind.PTP;
        }
        if (cls == 0xFF && sub == 0xFF && proto == 0x00 && lowerName.contains("mtp")) {
            return UsbTransportKind.MTP;
        }
        switch (cls) {
            case 0x01:
                return UsbTransportKind.AUDIO;
            case 0x02:
            case 0x0A:
                return UsbTransportKind.CDC;
            case 0x03:
                return UsbTransportKind.HID;
            case 0x08:
                return UsbTransportKind.MASS_STORAGE;
            case 0x09:
                return UsbTransportKind.HUB;
            case 0xFF:
                return UsbTransportKind.VENDOR_SPECIFIC;
            default:
                return UsbTransportKind.OTHER;
        }
    }

    private static String formatKinds(List<UsbTransportKind> kinds) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < kinds.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(kinds.get(i).getDisplayLabel());
        }
        return sb.toString();
    }
}
