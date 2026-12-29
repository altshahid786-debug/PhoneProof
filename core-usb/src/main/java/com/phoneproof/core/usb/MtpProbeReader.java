package com.phoneproof.core.usb;

import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbManager;
import android.mtp.MtpDevice;
import android.mtp.MtpDeviceInfo;
import android.mtp.MtpStorageInfo;

import androidx.annotation.NonNull;

/**
 * Reads standard MTP device and storage info using Android's built-in {@link MtpDevice} API.
 * Requires ONLY File Transfer (MTP) mode and USB permission — NO Developer Options,
 * NO USB Debugging, and NO companion app on the target phone.
 *
 * Intentionally does NOT read or persist device serial numbers or personal media files.
 */
public final class MtpProbeReader {

    private MtpProbeReader() {
    }

    @NonNull
    public static MtpProbeResult read(@NonNull UsbManager usbManager, @NonNull UsbDevice device) {
        long now = System.currentTimeMillis();
        if (!usbManager.hasPermission(device)) {
            return MtpProbeResult.failure("USB permission required before opening MTP.", now);
        }

        UsbDeviceConnection connection = null;
        MtpDevice mtpDevice = null;
        boolean mtpOpened = false;
        try {
            connection = usbManager.openDevice(device);
            if (connection == null) {
                return MtpProbeResult.failure("openDevice() returned null for MTP probe.", now);
            }
            mtpDevice = new MtpDevice(device);
            mtpOpened = mtpDevice.open(connection);
            if (!mtpOpened) {
                return MtpProbeResult.failure(
                        "Target device did not accept an MTP session. Unlock the screen and select 'File Transfer (MTP)' on the target phone.",
                        now
                );
            }

            String manufacturer = "";
            String model = "";
            String version = "";
            try {
                MtpDeviceInfo info = mtpDevice.getDeviceInfo();
                if (info != null) {
                    manufacturer = safe(info.getManufacturer());
                    model = safe(info.getModel());
                    version = safe(info.getVersion());
                }
            } catch (RuntimeException ignored) {
                // Continue to try storage info even if DeviceInfo is partially restricted
            }

            long totalBytes = 0L;
            long freeBytes = 0L;
            StringBuilder storageSb = new StringBuilder();
            try {
                int[] storageIds = mtpDevice.getStorageIds();
                if (storageIds != null) {
                    for (int id : storageIds) {
                        MtpStorageInfo storage = mtpDevice.getStorageInfo(id);
                        if (storage == null) {
                            continue;
                        }
                        long max = storage.getMaxCapacity();
                        long free = storage.getFreeSpace();
                        if (max > 0) {
                            totalBytes += max;
                            if (free >= 0) {
                                freeBytes += free;
                            }
                            if (storageSb.length() > 0) {
                                storageSb.append("; ");
                            }
                            String label = safe(storage.getDescription());
                            if (label.isEmpty()) {
                                label = "Storage";
                            }
                            storageSb.append(label)
                                    .append(": ")
                                    .append(MtpProbeResult.formatGiB(max))
                                    .append(" total / ")
                                    .append(MtpProbeResult.formatGiB(Math.max(0L, free)))
                                    .append(" free");
                        }
                    }
                }
            } catch (RuntimeException ignored) {
                // Storage may stay inaccessible while target phone screen is locked
            }

            if (manufacturer.isEmpty() && model.isEmpty() && totalBytes == 0L) {
                return MtpProbeResult.failure(
                        "MTP opened, but target returned empty info/storage (screen may be locked or set to Charging Only).",
                        now
                );
            }

            return new MtpProbeResult(
                    true,
                    manufacturer,
                    model,
                    version,
                    totalBytes,
                    freeBytes,
                    storageSb.toString(),
                    "",
                    now
            );
        } catch (RuntimeException ex) {
            String msg = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            return MtpProbeResult.failure("MTP error: " + msg, now);
        } finally {
            if (mtpOpened && mtpDevice != null) {
                try {
                    mtpDevice.close();
                } catch (RuntimeException ignored) {
                    // Safe shutdown on disconnect
                }
            } else if (connection != null) {
                try {
                    connection.close();
                } catch (RuntimeException ignored) {
                    // Safe shutdown on disconnect
                }
            }
        }
    }

    private static String safe(String value) {
        return value == null ? "" : value.trim();
    }
}
