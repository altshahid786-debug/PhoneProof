package com.phoneproof.core.usb;

import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.usb.UsbManager;
import android.os.Build;

/**
 * Checks whether the controller smartphone reports USB Host (OTG) hardware support.
 */
public final class UsbHostCapabilityChecker {

    public static final class CapabilityResult {
        private final boolean supported;
        private final String detail;

        public CapabilityResult(boolean supported, String detail) {
            this.supported = supported;
            this.detail = detail;
        }

        public boolean isSupported() {
            return supported;
        }

        public String getDetail() {
            return detail;
        }
    }

    private UsbHostCapabilityChecker() {
    }

    public static CapabilityResult check(Context context) {
        if (context == null) {
            return new CapabilityResult(false, "Application context unavailable.");
        }
        PackageManager pm = context.getPackageManager();
        boolean hasFeature = pm != null && pm.hasSystemFeature(PackageManager.FEATURE_USB_HOST);
        UsbManager usbManager = (UsbManager) context.getSystemService(Context.USB_SERVICE);

        if (usbManager == null) {
            return new CapabilityResult(false,
                    "Android UsbManager system service is unavailable on this device.");
        }
        if (!hasFeature) {
            return new CapabilityResult(false,
                    "Controller does not advertise android.hardware.usb.host. Automated USB inspection is unavailable; use Guided Manual Inspection instead.");
        }
        return new CapabilityResult(true,
                "USB Host feature reported (Android API " + Build.VERSION.SDK_INT
                        + "). Physical cable data lines, OTG power budget, and role negotiation must still be verified with a real target phone.");
    }
}
