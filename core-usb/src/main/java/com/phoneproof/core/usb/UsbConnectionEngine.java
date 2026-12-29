package com.phoneproof.core.usb;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.usb.UsbConstants;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbEndpoint;
import android.hardware.usb.UsbInterface;
import android.hardware.usb.UsbManager;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.content.IntentCompat;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.phoneproof.core.model.UsbConnectionState;
import com.phoneproof.core.model.UsbErrorCode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Dedicated Android USB Host connection engine for PhoneProof Phase 2.
 *
 * Responsibilities:
 * - Detect USB Host capability on controller device.
 * - Register/unregister attach, detach, and permission receivers safely (API 33+/34+ compliant).
 * - Enumerate attached devices and classify descriptors honestly.
 * - Request USB permission using an explicit mutable PendingIntent on API 31+/34+.
 * - Open a UsbDeviceConnection, claim the verified ADB interface (or selected interface) safely,
 *   confirm endpoint readiness, and close cleanly without crashing on disconnects or errors.
 *
 * Note: ADB wire protocol framing and RSA authorization belong to Phase 3 (not invoked here).
 */
public final class UsbConnectionEngine {
    public static final String ACTION_USB_PERMISSION = "com.phoneproof.action.USB_PERMISSION";

    public interface EventLogger {
        void onUsbEvent(String eventType, String summary);
    }

    private final Context appContext;
    private final UsbManager usbManager;
    private final UsbHostCapabilityChecker.CapabilityResult capability;
    private final ExecutorService usbExecutor;
    private final MutableLiveData<UsbConnectionSnapshot> snapshotLiveData = new MutableLiveData<>();
    @Nullable
    private final EventLogger eventLogger;

    private boolean receiverRegistered = false;
    private final Object connectionLock = new Object();
    @Nullable
    private UsbDeviceConnection activeConnection;
    @Nullable
    private UsbInterface claimedInterface;
    @Nullable
    private String activeDeviceName;

    private final BroadcastReceiver usbReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) {
                return;
            }
            String action = intent.getAction();
            UsbDevice device = IntentCompat.getParcelableExtra(
                    intent, UsbManager.EXTRA_DEVICE, UsbDevice.class);

            if (UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(action)) {
                logEvent("USB_ATTACHED", device != null
                        ? "USB device attached: " + formatVidPid(device)
                        : "USB device attached.");
                usbExecutor.execute(() -> scanDevicesInternal(
                        device != null ? device.getDeviceName() : null,
                        UsbConnectionState.RECONNECTING
                ));
            } else if (UsbManager.ACTION_USB_DEVICE_DETACHED.equals(action)) {
                logEvent("USB_DETACHED", device != null
                        ? "USB device detached: " + formatVidPid(device)
                        : "USB device detached.");
                usbExecutor.execute(() -> handleDetachedInternal(device));
            } else if (ACTION_USB_PERMISSION.equals(action)) {
                boolean granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false);
                handlePermissionResult(device, granted);
            }
        }
    };

    public UsbConnectionEngine(@NonNull Context context, @Nullable EventLogger eventLogger) {
        this.appContext = context.getApplicationContext();
        this.eventLogger = eventLogger;
        this.capability = UsbHostCapabilityChecker.check(appContext);
        this.usbManager = (UsbManager) appContext.getSystemService(Context.USB_SERVICE);
        this.usbExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "phoneproof-usb-host");
            t.setDaemon(true);
            return t;
        });

        emitInitialState();
    }

    public LiveData<UsbConnectionSnapshot> observeSnapshot() {
        return snapshotLiveData;
    }

    public void start() {
        synchronized (this) {
            if (receiverRegistered) {
                return;
            }
            IntentFilter filter = new IntentFilter();
            filter.addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED);
            filter.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
            filter.addAction(ACTION_USB_PERMISSION);
            ContextCompat.registerReceiver(
                    appContext,
                    usbReceiver,
                    filter,
                    ContextCompat.RECEIVER_NOT_EXPORTED
            );
            receiverRegistered = true;
        }
        scanDevices();
    }

    public void stop() {
        synchronized (this) {
            if (receiverRegistered) {
                try {
                    appContext.unregisterReceiver(usbReceiver);
                } catch (IllegalArgumentException ignored) {
                    // Already unregistered by system
                }
                receiverRegistered = false;
            }
        }
        usbExecutor.execute(this::closeActiveConnectionSafely);
    }

    public void scanDevices() {
        usbExecutor.execute(() -> scanDevicesInternal(activeDeviceName, UsbConnectionState.DISCONNECTED));
    }

    public void requestPermission(@NonNull String deviceName) {
        usbExecutor.execute(() -> {
            if (!capability.isSupported() || usbManager == null) {
                emitUnsupported();
                return;
            }
            UsbDevice device = findDeviceByName(deviceName);
            if (device == null) {
                emitState(UsbConnectionState.DISCONNECTED, UsbErrorCode.DEVICE_DETACHED,
                        "Selected USB device is no longer connected. Reconnect and scan again.",
                        scanReportsInternal(), null, false, "");
                return;
            }
            if (usbManager.hasPermission(device)) {
                logEvent("USB_PERMISSION_ALREADY_GRANTED", "USB permission already granted for " + formatVidPid(device));
                scanDevicesInternal(deviceName, UsbConnectionState.CONNECTED_ADB_INTERFACE_READY);
                return;
            }

            try {
                Intent permissionIntent = new Intent(ACTION_USB_PERMISSION);
                permissionIntent.setPackage(appContext.getPackageName());
                int flags = PendingIntent.FLAG_UPDATE_CURRENT;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    // Required so Android UsbManager can attach EXTRA_DEVICE & EXTRA_PERMISSION_GRANTED
                    flags |= PendingIntent.FLAG_MUTABLE;
                }
                PendingIntent pendingIntent = PendingIntent.getBroadcast(
                        appContext,
                        device.getDeviceId(),
                        permissionIntent,
                        flags
                );
                activeDeviceName = deviceName;
                List<UsbDeviceReport> reports = scanReportsInternal();
                UsbDeviceReport selected = findReportByName(reports, deviceName);
                logEvent("USB_PERMISSION_REQUESTED", "Requested USB permission for " + formatVidPid(device));
                emitState(UsbConnectionState.PERMISSION_REQUESTED, UsbErrorCode.NONE,
                        "Waiting for USB permission prompt confirmation on the controller device.",
                        reports, selected, false, "");
                usbManager.requestPermission(device, pendingIntent);
            } catch (SecurityException | IllegalArgumentException ex) {
                logEvent("USB_PERMISSION_ERROR", "Permission request failed: " + ex.getMessage());
                emitState(UsbConnectionState.ERROR, UsbErrorCode.SECURITY_EXCEPTION,
                        "Could not request USB permission: " + safeMessage(ex),
                        scanReportsInternal(), null, false, "");
            }
        });
    }

    /**
     * Phase 2 verification action: safely opens the authorized USB device, locates the ADB
     * interface (with bulk IN/OUT endpoints), claims and releases/retains verification cleanly.
     */
    public void verifyAndClaimAdbInterface(@NonNull String deviceName) {
        usbExecutor.execute(() -> {
            if (!capability.isSupported() || usbManager == null) {
                emitUnsupported();
                return;
            }
            closeActiveConnectionSafely();
            UsbDevice device = findDeviceByName(deviceName);
            List<UsbDeviceReport> reports = scanReportsInternal();
            if (device == null) {
                emitState(UsbConnectionState.DISCONNECTED, UsbErrorCode.DEVICE_DETACHED,
                        UsbErrorCode.DEVICE_DETACHED.getDefaultMessage(),
                        reports, null, false, "");
                return;
            }

            UsbDeviceReport report = findReportByName(reports, deviceName);
            if (!usbManager.hasPermission(device)) {
                emitState(UsbConnectionState.DEVICE_DETECTED_NEEDS_PERMISSION, UsbErrorCode.PERMISSION_DENIED,
                        "USB permission is required before opening the device interface.",
                        reports, report, false, "");
                return;
            }
            if (report == null || !report.getClassification().isAdbInterfacePresent()) {
                emitState(UsbConnectionState.CONNECTED_NO_ADB_INTERFACE, UsbErrorCode.NO_ADB_INTERFACE,
                        UsbErrorCode.NO_ADB_INTERFACE.getDefaultMessage(),
                        reports, report, false, "");
                return;
            }
            if (!report.getClassification().isAdbEndpointsValid()) {
                emitState(UsbConnectionState.ERROR, UsbErrorCode.NO_BULK_ENDPOINTS,
                        UsbErrorCode.NO_BULK_ENDPOINTS.getDefaultMessage(),
                        reports, report, false, "");
                return;
            }

            emitState(UsbConnectionState.OPENING, UsbErrorCode.NONE,
                    "Opening USB device connection and verifying ADB interface claim...",
                    reports, report, false, "");

            UsbInterface targetInterface = findAdbInterface(device, report.getClassification().getAdbInterfaceId());
            if (targetInterface == null) {
                emitState(UsbConnectionState.ERROR, UsbErrorCode.INTERFACE_NOT_FOUND,
                        UsbErrorCode.INTERFACE_NOT_FOUND.getDefaultMessage(),
                        reports, report, false, "");
                return;
            }

            UsbDeviceConnection connection = null;
            try {
                connection = usbManager.openDevice(device);
                if (connection == null) {
                    logEvent("USB_OPEN_FAILED", "openDevice returned null for " + formatVidPid(device));
                    emitState(UsbConnectionState.ERROR, UsbErrorCode.OPEN_FAILED,
                            UsbErrorCode.OPEN_FAILED.getDefaultMessage(),
                            reports, report, false, "");
                    return;
                }

                boolean claimed = connection.claimInterface(targetInterface, true);
                if (!claimed) {
                    connection.close();
                    logEvent("USB_CLAIM_FAILED", "claimInterface returned false for " + formatVidPid(device));
                    emitState(UsbConnectionState.ERROR, UsbErrorCode.CLAIM_INTERFACE_FAILED,
                            UsbErrorCode.CLAIM_INTERFACE_FAILED.getDefaultMessage(),
                            reports, report, false, "");
                    return;
                }

                synchronized (connectionLock) {
                    activeConnection = connection;
                    claimedInterface = targetInterface;
                    activeDeviceName = deviceName;
                }

                String claimDetail = "Opened " + report.getFormattedVidPid()
                        + ", claimed interface #" + targetInterface.getId()
                        + " (class 0xFF / subclass 0x42 / protocol 0x01, bulk IN+OUT verified). "
                        + "No ADB commands were sent (Phase 3 transport pending hardware validation).";
                logEvent("USB_INTERFACE_CLAIMED", claimDetail);
                emitState(UsbConnectionState.INTERFACE_CLAIMED, UsbErrorCode.NONE,
                        "Phase 2 USB interface claim verified. Ready to proceed to Phase 3 ADB transport.",
                        reports, report, true, claimDetail);
            } catch (SecurityException ex) {
                closeQuietly(connection);
                logEvent("USB_SECURITY_ERROR", "SecurityException opening device: " + ex.getMessage());
                emitState(UsbConnectionState.ERROR, UsbErrorCode.SECURITY_EXCEPTION,
                        UsbErrorCode.SECURITY_EXCEPTION.getDefaultMessage(),
                        reports, report, false, "");
            } catch (RuntimeException ex) {
                closeQuietly(connection);
                logEvent("USB_UNEXPECTED_ERROR", "Unexpected USB error: " + safeMessage(ex));
                emitState(UsbConnectionState.ERROR, UsbErrorCode.UNEXPECTED_ERROR,
                        "USB error: " + safeMessage(ex),
                        reports, report, false, "");
            }
        });
    }

    public void releaseConnection() {
        usbExecutor.execute(() -> {
            closeActiveConnectionSafely();
            scanDevicesInternal(activeDeviceName, UsbConnectionState.DISCONNECTED);
        });
    }

    /**
     * Returns a borrowed handle to the currently claimed ADB interface and bulk IN/OUT endpoints,
     * or null if no ADB interface is claimed.
     */
    @Nullable
    public UsbClaimedChannel getClaimedAdbChannel() {
        synchronized (connectionLock) {
            if (activeConnection == null || claimedInterface == null || activeDeviceName == null) {
                return null;
            }
            UsbEndpoint bulkIn = null;
            UsbEndpoint bulkOut = null;
            int epCount = claimedInterface.getEndpointCount();
            for (int i = 0; i < epCount; i++) {
                UsbEndpoint ep = claimedInterface.getEndpoint(i);
                if (ep != null && ep.getType() == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                    if (ep.getDirection() == UsbConstants.USB_DIR_IN && bulkIn == null) {
                        bulkIn = ep;
                    } else if (ep.getDirection() == UsbConstants.USB_DIR_OUT && bulkOut == null) {
                        bulkOut = ep;
                    }
                }
            }
            if (bulkIn == null || bulkOut == null) {
                return null;
            }
            return new UsbClaimedChannel(
                    activeDeviceName,
                    activeConnection,
                    claimedInterface,
                    bulkIn,
                    bulkOut
            );
        }
    }

    public void shutdown() {
        stop();
        usbExecutor.shutdown();
    }

    private void handlePermissionResult(@Nullable UsbDevice device, boolean granted) {
        usbExecutor.execute(() -> {
            String targetName = device != null ? device.getDeviceName() : activeDeviceName;
            List<UsbDeviceReport> reports = scanReportsInternal();
            UsbDeviceReport report = targetName != null ? findReportByName(reports, targetName) : null;

            if (!granted) {
                logEvent("USB_PERMISSION_DENIED", device != null
                        ? "USB permission denied for " + formatVidPid(device)
                        : "USB permission denied.");
                emitState(UsbConnectionState.PERMISSION_DENIED, UsbErrorCode.PERMISSION_DENIED,
                        UsbErrorCode.PERMISSION_DENIED.getDefaultMessage(),
                        reports, report, false, "");
                return;
            }

            logEvent("USB_PERMISSION_GRANTED", device != null
                    ? "USB permission granted for " + formatVidPid(device)
                    : "USB permission granted.");
            scanDevicesInternal(targetName, UsbConnectionState.CONNECTED_ADB_INTERFACE_READY);
        });
    }

    private void handleDetachedInternal(@Nullable UsbDevice detachedDevice) {
        boolean wasActive = detachedDevice == null
                || (activeDeviceName != null && activeDeviceName.equals(detachedDevice.getDeviceName()));
        if (wasActive) {
            closeActiveConnectionSafely();
            activeDeviceName = null;
        }
        List<UsbDeviceReport> remaining = scanReportsInternal();
        if (remaining.isEmpty()) {
            emitState(UsbConnectionState.DISCONNECTED, UsbErrorCode.DEVICE_DETACHED,
                    "USB device disconnected. Previously saved inspection results remain safe in local storage.",
                    remaining, null, false, "");
        } else {
            scanDevicesInternal(remaining.get(0).getDescriptor().getDeviceName(), UsbConnectionState.RECONNECTING);
        }
    }

    private void scanDevicesInternal(@Nullable String preferredDeviceName, UsbConnectionState fallbackState) {
        if (!capability.isSupported() || usbManager == null) {
            emitUnsupported();
            return;
        }

        List<UsbDeviceReport> reports = scanReportsInternal();
        if (reports.isEmpty()) {
            closeActiveConnectionSafely();
            activeDeviceName = null;
            emitState(UsbConnectionState.DISCONNECTED, UsbErrorCode.CHARGING_ONLY_OR_NON_DATA,
                    UsbErrorCode.CHARGING_ONLY_OR_NON_DATA.getDefaultMessage(),
                    reports, null, false, "");
            return;
        }

        UsbDeviceReport selected = preferredDeviceName != null
                ? findReportByName(reports, preferredDeviceName)
                : null;
        if (selected == null) {
            // Prefer a device exposing an ADB interface when multiple USB devices exist (e.g., hub + phone)
            for (UsbDeviceReport r : reports) {
                if (r.getClassification().isAdbInterfacePresent()) {
                    selected = r;
                    break;
                }
            }
        }
        if (selected == null) {
            selected = reports.get(0);
        }
        activeDeviceName = selected.getDescriptor().getDeviceName();

        boolean currentlyClaimed;
        synchronized (connectionLock) {
            currentlyClaimed = activeConnection != null
                    && claimedInterface != null
                    && activeDeviceName.equals(selected.getDescriptor().getDeviceName());
        }

        if (currentlyClaimed) {
            UsbConnectionSnapshot prev = snapshotLiveData.getValue();
            String detail = prev != null ? prev.getClaimDetail() : "";
            emitState(UsbConnectionState.INTERFACE_CLAIMED, UsbErrorCode.NONE,
                    "USB ADB interface remains open and verified.",
                    reports, selected, true, detail);
            return;
        }

        if (!selected.getDescriptor().hasPermission()) {
            emitState(UsbConnectionState.DEVICE_DETECTED_NEEDS_PERMISSION, UsbErrorCode.NONE,
                    "USB device detected. Grant USB permission to inspect interfaces and run connection checks.",
                    reports, selected, false, "");
        } else if (selected.getClassification().isAdbReady()) {
            emitState(UsbConnectionState.CONNECTED_ADB_INTERFACE_READY, UsbErrorCode.NONE,
                    "Permission granted and ADB interface detected. Tap Verify Interface Claim to complete Phase 2 check.",
                    reports, selected, false, "");
        } else if (selected.getClassification().isAdbInterfacePresent()) {
            emitState(UsbConnectionState.ERROR, UsbErrorCode.NO_BULK_ENDPOINTS,
                    UsbErrorCode.NO_BULK_ENDPOINTS.getDefaultMessage(),
                    reports, selected, false, "");
        } else {
            emitState(UsbConnectionState.CONNECTED_NO_ADB_INTERFACE, UsbErrorCode.NO_ADB_INTERFACE,
                    selected.getClassification().getSummary(),
                    reports, selected, false, "");
        }
    }

    private List<UsbDeviceReport> scanReportsInternal() {
        List<UsbDeviceReport> list = new ArrayList<>();
        if (usbManager == null) {
            return list;
        }
        Map<String, UsbDevice> devices;
        try {
            devices = usbManager.getDeviceList();
        } catch (RuntimeException ex) {
            return list;
        }
        if (devices == null || devices.isEmpty()) {
            return list;
        }
        for (UsbDevice device : new HashMap<>(devices).values()) {
            if (device == null) {
                continue;
            }
            boolean hasPerm = false;
            try {
                hasPerm = usbManager.hasPermission(device);
            } catch (RuntimeException ignored) {
                hasPerm = false;
            }
            UsbDescriptorSnapshot snapshot = UsbDeviceMapper.toSnapshot(device, hasPerm);
            UsbDeviceClassifier.Classification classification = UsbDeviceClassifier.classify(snapshot);
            list.add(new UsbDeviceReport(snapshot, classification));
        }
        return list;
    }

    @Nullable
    private UsbDevice findDeviceByName(String deviceName) {
        if (usbManager == null || deviceName == null) {
            return null;
        }
        Map<String, UsbDevice> devices = usbManager.getDeviceList();
        return devices == null ? null : devices.get(deviceName);
    }

    @Nullable
    private UsbDeviceReport findReportByName(List<UsbDeviceReport> reports, String name) {
        for (UsbDeviceReport report : reports) {
            if (report.getDescriptor().getDeviceName().equals(name)) {
                return report;
            }
        }
        return null;
    }

    @Nullable
    private UsbInterface findAdbInterface(UsbDevice device, int expectedId) {
        int count = device.getInterfaceCount();
        for (int i = 0; i < count; i++) {
            UsbInterface iface = device.getInterface(i);
            if (iface == null) {
                continue;
            }
            if (iface.getInterfaceClass() == 0xFF
                    && iface.getInterfaceSubclass() == 0x42
                    && iface.getInterfaceProtocol() == 0x01
                    && (expectedId < 0 || iface.getId() == expectedId)) {
                return iface;
            }
        }
        return null;
    }

    private void closeActiveConnectionSafely() {
        UsbDeviceConnection conn;
        UsbInterface iface;
        synchronized (connectionLock) {
            conn = activeConnection;
            iface = claimedInterface;
            activeConnection = null;
            claimedInterface = null;
        }
        if (conn != null) {
            if (iface != null) {
                try {
                    conn.releaseInterface(iface);
                } catch (RuntimeException ignored) {
                    // Device may already be physically detached
                }
            }
            closeQuietly(conn);
        }
    }

    private void closeQuietly(@Nullable UsbDeviceConnection conn) {
        if (conn != null) {
            try {
                conn.close();
            } catch (RuntimeException ignored) {
                // Safe shutdown on disconnect
            }
        }
    }

    private void emitInitialState() {
        if (!capability.isSupported() || usbManager == null) {
            emitUnsupported();
        } else {
            emitState(UsbConnectionState.DISCONNECTED, UsbErrorCode.NONE,
                    "Tap Scan USB Devices or attach a smartphone via a data-capable USB cable / OTG adapter.",
                    new ArrayList<>(), null, false, "");
        }
    }

    private void emitUnsupported() {
        UsbErrorCode code = usbManager == null
                ? UsbErrorCode.USB_MANAGER_UNAVAILABLE
                : UsbErrorCode.HOST_MODE_UNSUPPORTED;
        emitState(UsbConnectionState.USB_HOST_UNSUPPORTED, code,
                capability.getDetail(), new ArrayList<>(), null, false, "");
    }

    private void emitState(
            UsbConnectionState state,
            UsbErrorCode errorCode,
            String message,
            List<UsbDeviceReport> devices,
            @Nullable UsbDeviceReport active,
            boolean claimVerified,
            String claimDetail
    ) {
        snapshotLiveData.postValue(new UsbConnectionSnapshot(
                capability.isSupported(),
                capability.getDetail(),
                state,
                errorCode,
                message,
                devices,
                active,
                claimVerified,
                claimDetail,
                System.currentTimeMillis()
        ));
    }

    private void logEvent(String type, String summary) {
        if (eventLogger != null) {
            try {
                eventLogger.onUsbEvent(type, summary);
            } catch (RuntimeException ignored) {
                // Logging must never crash USB handling
            }
        }
    }

    private static String formatVidPid(UsbDevice device) {
        return String.format("0x%04X:0x%04X", device.getVendorId(), device.getProductId());
    }

    private static String safeMessage(Throwable t) {
        String msg = t.getMessage();
        return (msg == null || msg.trim().isEmpty()) ? t.getClass().getSimpleName() : msg;
    }
}
