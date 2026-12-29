package com.phoneproof.core.usb;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.usb.UsbAccessory;
import android.hardware.usb.UsbConstants;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbEndpoint;
import android.hardware.usb.UsbInterface;
import android.hardware.usb.UsbManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.content.IntentCompat;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.phoneproof.core.model.UsbConnectionState;
import com.phoneproof.core.model.UsbErrorCode;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Dedicated Android USB Host connection engine for PhoneProof.
 *
 * Responsibilities:
 * - Detect USB Host capability on controller device.
 * - Register/unregister attach, detach, and permission receivers safely (API 33+/34+ compliant).
 * - Enumerate attached devices and accessories honestly, logging raw probe diagnostics and errors.
 * - Request USB permission using an explicit mutable PendingIntent on API 31+/34+.
 * - Open a UsbDeviceConnection, claim the verified ADB interface safely, confirm bulk IN/OUT
 *   endpoint readiness, and close cleanly without crashing on disconnects or OEM exceptions.
 */
public final class UsbConnectionEngine {
    public static final String ACTION_USB_PERMISSION = "com.phoneproof.action.USB_PERMISSION";
    private static final int MAX_DIAGNOSTIC_LOG = 40;
    private static final long ATTACH_SETTLE_DELAY_MS = 700L;

    public interface EventLogger {
        void onUsbEvent(String eventType, String summary);
    }

    private final Context appContext;
    private final UsbManager usbManager;
    private final UsbHostCapabilityChecker.CapabilityResult capability;
    private final ExecutorService usbExecutor;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final MutableLiveData<UsbConnectionSnapshot> snapshotLiveData = new MutableLiveData<>();
    private final MutableLiveData<MtpProbeResult> mtpResultLiveData = new MutableLiveData<>();
    @Nullable
    private final EventLogger eventLogger;

    private final Object logLock = new Object();
    private final Deque<String> diagnosticLog = new ArrayDeque<>();
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm:ss", Locale.US);

    private boolean receiverRegistered = false;
    private final Object connectionLock = new Object();
    @Nullable
    private UsbDeviceConnection activeConnection;
    @Nullable
    private UsbInterface claimedInterface;
    @Nullable
    private String activeDeviceName;
    private volatile boolean pendingAutoClaim = false;
    @Nullable
    private volatile UsbDevice lastAttachedExtra;
    private volatile int lastAccessoryCount = 0;
    private volatile String lastRawProbeSummary = "";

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
                appendLog("BROADCAST: USB_DEVICE_ATTACHED "
                        + (device != null ? formatVidPid(device) + " (" + device.getDeviceName() + ")" : "(no EXTRA_DEVICE)"));
                logEvent("USB_ATTACHED", device != null
                        ? "USB device attached: " + formatVidPid(device)
                        : "USB device attached.");
                onAttachedIntent(device);
            } else if (UsbManager.ACTION_USB_DEVICE_DETACHED.equals(action)) {
                appendLog("BROADCAST: USB_DEVICE_DETACHED "
                        + (device != null ? formatVidPid(device) : "(no EXTRA_DEVICE)"));
                logEvent("USB_DETACHED", device != null
                        ? "USB device detached: " + formatVidPid(device)
                        : "USB device detached.");
                lastAttachedExtra = null;
                pendingAutoClaim = false;
                usbExecutor.execute(() -> handleDetachedInternal(device));
            } else if (ACTION_USB_PERMISSION.equals(action)) {
                boolean granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false);
                appendLog("BROADCAST: ACTION_USB_PERMISSION granted=" + granted
                        + (device != null ? " device=" + formatVidPid(device) : " (no EXTRA_DEVICE)"));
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

        appendLog("INIT: Controller " + Build.MANUFACTURER + " " + Build.MODEL
                + " (Android " + Build.VERSION.RELEASE + ", API " + Build.VERSION.SDK_INT + ")");
        appendLog("INIT: FEATURE_USB_HOST=" + capability.isSupported()
                + ", UsbManager=" + (usbManager != null ? "OK" : "NULL"));
        emitInitialState();
    }

    public LiveData<UsbConnectionSnapshot> observeSnapshot() {
        return snapshotLiveData;
    }

    public LiveData<MtpProbeResult> observeMtpResult() {
        return mtpResultLiveData;
    }

    /**
     * Reads standard MTP device & storage info without Developer Options or USB Debugging.
     * Opens a dedicated connection (never steals an active ADB claim) and closes it immediately.
     */
    public void readMtpInfo(@NonNull String deviceName) {
        usbExecutor.execute(() -> {
            if (!capability.isSupported() || usbManager == null) {
                mtpResultLiveData.postValue(MtpProbeResult.failure(
                        "USB Host unsupported on controller device.", System.currentTimeMillis()));
                return;
            }
            UsbDevice device = findDeviceByName(deviceName);
            if (device == null) {
                mtpResultLiveData.postValue(MtpProbeResult.failure(
                        "USB device is no longer attached.", System.currentTimeMillis()));
                return;
            }
            appendLog("MTP: Reading standard File Transfer info from " + formatVidPid(device) + "...");
            MtpProbeResult result = MtpProbeReader.read(usbManager, device);
            if (result.isSuccess()) {
                appendLog("MTP: OK — " + result.toCompactSummary());
                logEvent("MTP_INFO_READ", result.toCompactSummary());
            } else {
                appendLog("MTP: WARN — " + result.getErrorMessage());
                logEvent("MTP_INFO_UNAVAILABLE", result.getErrorMessage());
            }
            mtpResultLiveData.postValue(result);
        });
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
            try {
                ContextCompat.registerReceiver(
                        appContext,
                        usbReceiver,
                        filter,
                        ContextCompat.RECEIVER_NOT_EXPORTED
                );
                receiverRegistered = true;
                appendLog("RECEIVER: Registered USB attach/detach/permission receiver.");
            } catch (RuntimeException ex) {
                receiverRegistered = false;
                appendLog("ERROR: Failed to register USB receiver: " + safeMessage(ex));
                logEvent("USB_RECEIVER_ERROR", "Receiver registration failed: " + safeMessage(ex));
            }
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

    /**
     * Handles an ACTION_USB_DEVICE_ATTACHED launch/newIntent, keeping EXTRA_DEVICE as a short-lived
     * fallback when OEM UsbManager.getDeviceList() lags behind the attach broadcast, and scheduling
     * one follow-up re-scan after USB enumeration settles.
     */
    public void onAttachedIntent(@Nullable UsbDevice device) {
        if (device != null) {
            lastAttachedExtra = device;
            appendLog("INTENT: Received EXTRA_DEVICE " + formatVidPid(device) + " path=" + device.getDeviceName());
        }
        usbExecutor.execute(() -> scanDevicesInternal(
                device != null ? device.getDeviceName() : null,
                UsbConnectionState.RECONNECTING
        ));
        mainHandler.postDelayed(this::scanDevices, ATTACH_SETTLE_DELAY_MS);
    }

    public void requestPermission(@NonNull String deviceName) {
        requestPermissionInternal(deviceName, false);
    }

    public void requestPermissionAndAutoClaim(@NonNull String deviceName) {
        requestPermissionInternal(deviceName, true);
    }

    private void requestPermissionInternal(@NonNull String deviceName, boolean autoClaimAfterGrant) {
        usbExecutor.execute(() -> {
            if (!capability.isSupported() || usbManager == null) {
                emitUnsupported();
                return;
            }
            UsbDevice device = findDeviceByName(deviceName);
            if (device == null) {
                pendingAutoClaim = false;
                appendLog("ERROR: requestPermission could not find device " + deviceName);
                emitState(UsbConnectionState.DISCONNECTED, UsbErrorCode.DEVICE_DETACHED,
                        "Selected USB device is no longer connected. Reconnect and scan again.",
                        scanReportsInternal(), null, false, "");
                return;
            }
            if (usbManager.hasPermission(device)) {
                appendLog("PERM: Already granted for " + formatVidPid(device));
                logEvent("USB_PERMISSION_ALREADY_GRANTED", "USB permission already granted for " + formatVidPid(device));
                if (autoClaimAfterGrant) {
                    verifyAndClaimAdbInterfaceInternal(deviceName);
                } else {
                    scanDevicesInternal(deviceName, UsbConnectionState.CONNECTED_ADB_INTERFACE_READY);
                }
                return;
            }

            try {
                pendingAutoClaim = autoClaimAfterGrant;
                Intent permissionIntent = new Intent(ACTION_USB_PERMISSION);
                permissionIntent.setPackage(appContext.getPackageName());
                int flags = PendingIntent.FLAG_UPDATE_CURRENT;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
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
                appendLog("PERM: Requesting USB permission for " + formatVidPid(device) + " autoClaim=" + autoClaimAfterGrant);
                logEvent("USB_PERMISSION_REQUESTED", "Requested USB permission for " + formatVidPid(device));
                emitState(UsbConnectionState.PERMISSION_REQUESTED, UsbErrorCode.NONE,
                        "Waiting for USB permission prompt confirmation on the controller device.",
                        reports, selected, false, "");
                usbManager.requestPermission(device, pendingIntent);
            } catch (SecurityException | IllegalArgumentException ex) {
                pendingAutoClaim = false;
                appendLog("ERROR: Permission request threw " + ex.getClass().getSimpleName() + ": " + safeMessage(ex));
                logEvent("USB_PERMISSION_ERROR", "Permission request failed: " + safeMessage(ex));
                emitState(UsbConnectionState.ERROR, UsbErrorCode.SECURITY_EXCEPTION,
                        "Could not request USB permission: " + safeMessage(ex),
                        scanReportsInternal(), null, false, "");
            }
        });
    }

    /**
     * Safely opens the authorized USB device, locates the ADB interface (with bulk IN/OUT endpoints),
     * claims it, and verifies endpoint readiness.
     */
    public void verifyAndClaimAdbInterface(@NonNull String deviceName) {
        usbExecutor.execute(() -> verifyAndClaimAdbInterfaceInternal(deviceName));
    }

    private void verifyAndClaimAdbInterfaceInternal(@NonNull String deviceName) {
        if (!capability.isSupported() || usbManager == null) {
            emitUnsupported();
            return;
        }
        closeActiveConnectionSafely();
        UsbDevice device = findDeviceByName(deviceName);
        List<UsbDeviceReport> reports = scanReportsInternal();
        if (device == null) {
            appendLog("ERROR: verifyAndClaim could not find device " + deviceName);
            emitState(UsbConnectionState.DISCONNECTED, UsbErrorCode.DEVICE_DETACHED,
                    UsbErrorCode.DEVICE_DETACHED.getDefaultMessage(),
                    reports, null, false, "");
            return;
        }

        UsbDeviceReport report = findReportByName(reports, deviceName);
        if (!usbManager.hasPermission(device)) {
            appendLog("PERM: Missing permission before claiming " + formatVidPid(device));
            emitState(UsbConnectionState.DEVICE_DETECTED_NEEDS_PERMISSION, UsbErrorCode.PERMISSION_DENIED,
                    "USB permission is required before opening the device interface.",
                    reports, report, false, "");
            return;
        }
        if (report == null || !report.getClassification().isAdbInterfacePresent()) {
            appendLog("WARN: No ADB interface (0xFF/0x42/0x01) on " + formatVidPid(device));
            emitState(UsbConnectionState.CONNECTED_NO_ADB_INTERFACE, UsbErrorCode.NO_ADB_INTERFACE,
                    report != null ? report.getClassification().getSummary()
                            : UsbErrorCode.NO_ADB_INTERFACE.getDefaultMessage(),
                    reports, report, false, "");
            return;
        }
        if (!report.getClassification().isAdbEndpointsValid()) {
            appendLog("ERROR: ADB interface missing bulk IN/OUT endpoints on " + formatVidPid(device));
            emitState(UsbConnectionState.ERROR, UsbErrorCode.NO_BULK_ENDPOINTS,
                    UsbErrorCode.NO_BULK_ENDPOINTS.getDefaultMessage(),
                    reports, report, false, "");
            return;
        }

        emitState(UsbConnectionState.OPENING, UsbErrorCode.NONE,
                "Opening USB device connection and claiming ADB interface...",
                reports, report, false, "");

        UsbInterface targetInterface = findAdbInterface(device, report.getClassification().getAdbInterfaceId());
        if (targetInterface == null) {
            appendLog("ERROR: findAdbInterface returned null for " + formatVidPid(device));
            emitState(UsbConnectionState.ERROR, UsbErrorCode.INTERFACE_NOT_FOUND,
                    UsbErrorCode.INTERFACE_NOT_FOUND.getDefaultMessage(),
                    reports, report, false, "");
            return;
        }

        UsbDeviceConnection connection = null;
        try {
            connection = usbManager.openDevice(device);
            if (connection == null) {
                appendLog("ERROR: usbManager.openDevice returned null for " + formatVidPid(device));
                logEvent("USB_OPEN_FAILED", "openDevice returned null for " + formatVidPid(device));
                emitState(UsbConnectionState.ERROR, UsbErrorCode.OPEN_FAILED,
                        UsbErrorCode.OPEN_FAILED.getDefaultMessage(),
                        reports, report, false, "");
                return;
            }

            boolean claimed = connection.claimInterface(targetInterface, true);
            if (!claimed) {
                connection.close();
                appendLog("ERROR: claimInterface returned false for IF #" + targetInterface.getId());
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
                    + " (0xFF/0x42/0x01, bulk IN+OUT verified). Ready for ADB handshake.";
            appendLog("CLAIM: OK — " + claimDetail);
            logEvent("USB_INTERFACE_CLAIMED", claimDetail);
            emitState(UsbConnectionState.INTERFACE_CLAIMED, UsbErrorCode.NONE,
                    "USB ADB interface claimed and ready for read-only ADB handshake.",
                    reports, report, true, claimDetail);
        } catch (SecurityException ex) {
            closeQuietly(connection);
            appendLog("ERROR: SecurityException opening device: " + safeMessage(ex));
            logEvent("USB_SECURITY_ERROR", "SecurityException opening device: " + safeMessage(ex));
            emitState(UsbConnectionState.ERROR, UsbErrorCode.SECURITY_EXCEPTION,
                    UsbErrorCode.SECURITY_EXCEPTION.getDefaultMessage(),
                    reports, report, false, "");
        } catch (RuntimeException ex) {
            closeQuietly(connection);
            appendLog("ERROR: Unexpected error claiming device: " + safeMessage(ex));
            logEvent("USB_UNEXPECTED_ERROR", "Unexpected USB error: " + safeMessage(ex));
            emitState(UsbConnectionState.ERROR, UsbErrorCode.UNEXPECTED_ERROR,
                    "USB error: " + safeMessage(ex),
                    reports, report, false, "");
        }
    }

    public void releaseConnection() {
        usbExecutor.execute(() -> {
            pendingAutoClaim = false;
            closeActiveConnectionSafely();
            appendLog("RELEASE: Released active USB connection.");
            scanDevicesInternal(activeDeviceName, UsbConnectionState.DISCONNECTED);
        });
    }

    public void clearPendingAutoClaim() {
        pendingAutoClaim = false;
    }

    public String getDiagnosticLogText() {
        synchronized (logLock) {
            StringBuilder sb = new StringBuilder();
            for (String line : diagnosticLog) {
                if (sb.length() > 0) {
                    sb.append('\n');
                }
                sb.append(line);
            }
            return sb.toString();
        }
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
            boolean shouldAutoClaim = pendingAutoClaim;
            pendingAutoClaim = false;

            List<UsbDeviceReport> reports = scanReportsInternal();
            UsbDeviceReport report = targetName != null ? findReportByName(reports, targetName) : null;

            if (!granted) {
                appendLog("PERM: User DENIED USB permission.");
                logEvent("USB_PERMISSION_DENIED", device != null
                        ? "USB permission denied for " + formatVidPid(device)
                        : "USB permission denied.");
                emitState(UsbConnectionState.PERMISSION_DENIED, UsbErrorCode.PERMISSION_DENIED,
                        UsbErrorCode.PERMISSION_DENIED.getDefaultMessage(),
                        reports, report, false, "");
                return;
            }

            appendLog("PERM: User GRANTED USB permission.");
            logEvent("USB_PERMISSION_GRANTED", device != null
                    ? "USB permission granted for " + formatVidPid(device)
                    : "USB permission granted.");
            if (shouldAutoClaim && targetName != null
                    && report != null && report.getClassification().isAdbReady()) {
                verifyAndClaimAdbInterfaceInternal(targetName);
            } else {
                scanDevicesInternal(targetName, UsbConnectionState.CONNECTED_ADB_INTERFACE_READY);
            }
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
            if (lastAccessoryCount > 0) {
                emitState(UsbConnectionState.DISCONNECTED, UsbErrorCode.CHARGING_ONLY_OR_NON_DATA,
                        "USB role appears inverted: getDeviceList()=0 but getAccessoryList()="
                                + lastAccessoryCount
                                + ". The other phone may be acting as Host. Re-plug the USB-C cable flipped or change USB Control to 'This device'.",
                        reports, null, false, "");
            } else {
                emitState(UsbConnectionState.DISCONNECTED, UsbErrorCode.CHARGING_ONLY_OR_NON_DATA,
                        "No USB host devices found (devices=0, accessories=0). Check: (1) cable supports data (D+/D-), (2) enable OTG toggle in Settings on OPPO/Realme/OnePlus/Vivo/Xiaomi, (3) swap USB-C cable ends if the other phone is acting as Host, (4) unlock target phone & select File Transfer/PTP.",
                        reports, null, false, "");
            }
            return;
        }

        UsbDeviceReport selected = preferredDeviceName != null
                ? findReportByName(reports, preferredDeviceName)
                : null;
        if (selected == null) {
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
                    "USB device detected (" + selected.getFormattedVidPid()
                            + "). Grant USB permission to inspect interfaces and run diagnostics.",
                    reports, selected, false, "");
        } else if (selected.getClassification().isAdbReady()) {
            emitState(UsbConnectionState.CONNECTED_ADB_INTERFACE_READY, UsbErrorCode.NONE,
                    "Permission granted and ADB interface ready (" + selected.getFormattedVidPid() + ").",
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
            lastAccessoryCount = 0;
            lastRawProbeSummary = "UsbManager=null";
            return list;
        }

        int deviceMapSize = 0;
        Map<String, UsbDevice> devices = new HashMap<>();
        String deviceListErr = "";
        try {
            Map<String, UsbDevice> raw = usbManager.getDeviceList();
            if (raw != null) {
                devices.putAll(raw);
                deviceMapSize = devices.size();
            }
        } catch (RuntimeException ex) {
            deviceListErr = ex.getClass().getSimpleName() + ": " + safeMessage(ex);
            appendLog("ERROR: getDeviceList() threw " + deviceListErr);
        }

        int accCount = 0;
        String accErr = "";
        try {
            UsbAccessory[] acc = usbManager.getAccessoryList();
            accCount = acc == null ? 0 : acc.length;
        } catch (RuntimeException ex) {
            accErr = ex.getClass().getSimpleName() + ": " + safeMessage(ex);
            appendLog("WARN: getAccessoryList() threw " + accErr);
        }
        lastAccessoryCount = accCount;

        // If getDeviceList() lagged behind USB_DEVICE_ATTACHED, check fallback EXTRA_DEVICE briefly
        UsbDevice attached = lastAttachedExtra;
        if (devices.isEmpty() && attached != null) {
            appendLog("FALLBACK: Using EXTRA_DEVICE " + formatVidPid(attached) + " (getDeviceList was empty)");
            devices.put(attached.getDeviceName(), attached);
        }

        lastRawProbeSummary = "devices=" + deviceMapSize + ", accessories=" + accCount
                + (deviceListErr.isEmpty() ? "" : ", devErr=" + deviceListErr)
                + (accErr.isEmpty() ? "" : ", accErr=" + accErr);
        appendLog("SCAN: " + lastRawProbeSummary);

        for (UsbDevice device : devices.values()) {
            if (device == null) {
                continue;
            }
            try {
                boolean hasPerm = false;
                try {
                    hasPerm = usbManager.hasPermission(device);
                } catch (RuntimeException ex) {
                    appendLog("WARN: hasPermission failed for " + formatVidPid(device) + ": " + safeMessage(ex));
                }
                UsbDescriptorSnapshot snapshot = UsbDeviceMapper.toSnapshot(device, hasPerm);
                UsbDeviceClassifier.Classification classification = UsbDeviceClassifier.classify(snapshot);
                UsbDeviceReport report = new UsbDeviceReport(snapshot, classification);
                list.add(report);
                appendLog("FOUND: " + report.getFormattedVidPid() + " " + classification.getVendorHint()
                        + " ifaces=" + snapshot.getInterfaces().size()
                        + " perm=" + hasPerm
                        + " adbReady=" + classification.isAdbReady());
            } catch (RuntimeException ex) {
                appendLog("ERROR: Failed to inspect USB device: " + safeMessage(ex));
            }
        }
        return list;
    }

    @Nullable
    private UsbDevice findDeviceByName(String deviceName) {
        if (usbManager == null || deviceName == null) {
            return null;
        }
        try {
            Map<String, UsbDevice> devices = usbManager.getDeviceList();
            if (devices != null && devices.containsKey(deviceName)) {
                return devices.get(deviceName);
            }
        } catch (RuntimeException ex) {
            appendLog("ERROR: findDeviceByName threw " + safeMessage(ex));
        }
        UsbDevice fallback = lastAttachedExtra;
        if (fallback != null && deviceName.equals(fallback.getDeviceName())) {
            return fallback;
        }
        return null;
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
        UsbInterface fallback = null;
        for (int i = 0; i < count; i++) {
            UsbInterface iface = device.getInterface(i);
            if (iface == null) {
                continue;
            }
            if (iface.getInterfaceClass() == 0xFF
                    && iface.getInterfaceSubclass() == 0x42
                    && iface.getInterfaceProtocol() == 0x01) {
                boolean hasIn = false;
                boolean hasOut = false;
                for (int e = 0; e < iface.getEndpointCount(); e++) {
                    UsbEndpoint ep = iface.getEndpoint(e);
                    if (ep != null && ep.getType() == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                        if (ep.getDirection() == UsbConstants.USB_DIR_IN) {
                            hasIn = true;
                        } else if (ep.getDirection() == UsbConstants.USB_DIR_OUT) {
                            hasOut = true;
                        }
                    }
                }
                if (hasIn && hasOut) {
                    if (expectedId < 0 || iface.getId() == expectedId) {
                        return iface;
                    }
                    if (fallback == null) {
                        fallback = iface;
                    }
                }
            }
        }
        return fallback;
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
                    "Tap Run Full Sweep or attach a smartphone via a data-capable USB cable / OTG adapter.",
                    new ArrayList<>(), null, false, "");
        }
    }

    private void emitUnsupported() {
        UsbErrorCode code = usbManager == null
                ? UsbErrorCode.USB_MANAGER_UNAVAILABLE
                : UsbErrorCode.HOST_MODE_UNSUPPORTED;
        appendLog("ERROR: USB Host unsupported (" + code.name() + "): " + capability.getDetail());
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
        List<String> logCopy;
        synchronized (logLock) {
            logCopy = new ArrayList<>(diagnosticLog);
        }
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
                System.currentTimeMillis(),
                lastAccessoryCount,
                lastRawProbeSummary,
                logCopy
        ));
    }

    private void appendLog(String message) {
        String stamp;
        synchronized (timeFmt) {
            stamp = timeFmt.format(new Date());
        }
        String line = "[" + stamp + "] " + message;
        synchronized (logLock) {
            while (diagnosticLog.size() >= MAX_DIAGNOSTIC_LOG) {
                diagnosticLog.pollFirst();
            }
            diagnosticLog.addLast(line);
        }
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
