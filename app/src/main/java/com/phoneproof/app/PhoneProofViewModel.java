package com.phoneproof.app;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import com.phoneproof.core.adb.AdbHostController;
import com.phoneproof.core.adb.model.AdbDiagnosticSnapshot;
import com.phoneproof.core.adb.parser.BatteryHealthReport;
import com.phoneproof.core.adb.parser.ConnectivityAndSensorParser;
import com.phoneproof.core.database.PhoneProofDatabase;
import com.phoneproof.core.database.entity.AuditEventEntity;
import com.phoneproof.core.database.entity.DeviceEntity;
import com.phoneproof.core.database.entity.DiagnosticTestEntity;
import com.phoneproof.core.database.entity.InspectionEntity;
import com.phoneproof.core.database.entity.ReportEntity;
import com.phoneproof.core.database.entity.ShopSettingsEntity;
import com.phoneproof.core.database.entity.TestResultEntity;
import com.phoneproof.core.database.export.InspectionBundleExporter;
import com.phoneproof.core.database.repository.InspectionRepository;
import com.phoneproof.core.database.repository.SettingsRepository;
import com.phoneproof.core.model.InspectionStatus;
import com.phoneproof.core.model.TestMethod;
import com.phoneproof.core.model.TestStatus;
import com.phoneproof.core.reporting.PdfReportGenerator;
import com.phoneproof.core.usb.UsbConnectionEngine;
import com.phoneproof.core.usb.UsbConnectionSnapshot;
import com.phoneproof.core.usb.UsbDeviceReport;

import java.util.List;

/**
 * Shared UI state holder connecting fragments to repositories, UsbConnectionEngine, and AdbHostController.
 */
public class PhoneProofViewModel extends AndroidViewModel {
    private final InspectionRepository inspectionRepo;
    private final SettingsRepository settingsRepo;
    private final UsbConnectionEngine usbEngine;
    private final AdbHostController adbController;
    private final AppPreferences prefs;

    private final MutableLiveData<String> activeInspectionId = new MutableLiveData<>();
    private final MutableLiveData<String> historyQuery = new MutableLiveData<>("");
    private final MutableLiveData<InspectionStatus> historyStatusFilter = new MutableLiveData<>(null);
    private final MutableLiveData<FilterParams> filterParams = new MutableLiveData<>(new FilterParams("", null));
    private final MutableLiveData<FullSweepReport> fullSweepReport = new MutableLiveData<>();

    // Deterministic one-tap sweep state (guarded against stale LiveData replays and loops)
    private boolean sweepActive = false;
    private boolean sweepPermRequested = false;
    private boolean sweepMtpRequested = false;
    private boolean sweepClaimRequested = false;
    private boolean sweepAdbRequested = false;
    private long sweepStartedAtMs = 0L;
    private long sweepMtpStartedAtMs = Long.MAX_VALUE;
    private long sweepAdbStartedAtMs = 0L;
    private int sweepPass = 0;
    private int sweepWarn = 0;
    private int sweepFail = 0;
    private final java.util.List<String> sweepLines = new java.util.ArrayList<>();
    private androidx.lifecycle.Observer<UsbConnectionSnapshot> sweepUsbObserver;
    private androidx.lifecycle.Observer<com.phoneproof.core.usb.MtpProbeResult> sweepMtpObserver;
    private androidx.lifecycle.Observer<AdbHostController.Status> sweepAdbStatusObserver;
    private androidx.lifecycle.Observer<AdbDiagnosticSnapshot> sweepAdbSnapshotObserver;
    private boolean sweepObserversAttached = false;

    private static final class FilterParams {
        final String query;
        final InspectionStatus status;

        FilterParams(String query, InspectionStatus status) {
            this.query = query;
            this.status = status;
        }
    }

    public PhoneProofViewModel(@NonNull Application application) {
        super(application);
        AppContainer container = ((PhoneProofApp) application).getAppContainer();
        this.inspectionRepo = container.getInspectionRepository();
        this.settingsRepo = container.getSettingsRepository();
        this.usbEngine = container.getUsbConnectionEngine();
        this.adbController = container.getAdbHostController();
        this.prefs = container.getAppPreferences();
        this.activeInspectionId.setValue(prefs.getActiveInspectionId());
    }

    public AppPreferences getPrefs() {
        return prefs;
    }

    public LiveData<UsbConnectionSnapshot> observeUsbSnapshot() {
        return usbEngine.observeSnapshot();
    }

    public LiveData<com.phoneproof.core.usb.MtpProbeResult> observeMtpResult() {
        return usbEngine.observeMtpResult();
    }

    public LiveData<AdbHostController.Status> observeAdbStatus() {
        return adbController.observeStatus();
    }

    public LiveData<AdbDiagnosticSnapshot> observeAdbSnapshot() {
        return adbController.observeLatestSnapshot();
    }

    public LiveData<FullSweepReport> observeFullSweepReport() {
        return fullSweepReport;
    }

    public void scanUsbDevices() {
        usbEngine.scanDevices();
    }

    public void readMtpInfo(@NonNull String deviceName) {
        usbEngine.readMtpInfo(deviceName);
    }

    public void onUsbAttachedIntent(@Nullable android.hardware.usb.UsbDevice device) {
        usbEngine.onAttachedIntent(device);
    }

    public void requestUsbPermission(@NonNull String deviceName) {
        usbEngine.requestPermission(deviceName);
    }

    public void verifyAdbInterfaceClaim(@NonNull String deviceName) {
        usbEngine.verifyAndClaimAdbInterface(deviceName);
    }

    public void releaseUsb() {
        usbEngine.clearPendingAutoClaim();
        adbController.disconnect();
        usbEngine.releaseConnection();
    }

    public void connectAdbAndCollectTelemetry() {
        adbController.connectAndCollectTelemetry(usbEngine.getClaimedAdbChannel());
    }

    public void disconnectAdb() {
        adbController.disconnect();
    }

    /**
     * Runs the entire automated pipeline in one tap:
     * Host check -> USB scan -> Permission prompt ->
     *   If ADB enabled: Interface claim -> ADB RSA auth -> all 17 telemetry checks (incl. Battery Health)
     *   If Developer Mode OFF (no ADB): Auto USB MTP read (Manufacturer, Model, Storage) + QR Web guidance!
     */
    public void startFullDiagnosticSweep() {
        ensureSweepObservers();
        sweepActive = true;
        sweepPermRequested = false;
        sweepMtpRequested = false;
        sweepClaimRequested = false;
        sweepAdbRequested = false;
        sweepStartedAtMs = System.currentTimeMillis();
        sweepMtpStartedAtMs = Long.MAX_VALUE;
        sweepAdbStartedAtMs = Long.MAX_VALUE;
        sweepPass = 0;
        sweepWarn = 0;
        sweepFail = 0;
        sweepLines.clear();
        sweepLines.add("[RUN] 1/5 Checking controller USB Host capability & scanning USB bus...");
        emitSweepReport(true, false, "Scanning USB bus...");
        usbEngine.scanDevices();
    }

    private void ensureSweepObservers() {
        if (sweepObserversAttached) {
            return;
        }
        sweepUsbObserver = this::handleSweepUsbSnapshot;
        sweepMtpObserver = this::handleSweepMtpResult;
        sweepAdbStatusObserver = this::handleSweepAdbStatus;
        sweepAdbSnapshotObserver = this::handleSweepAdbSnapshot;
        usbEngine.observeSnapshot().observeForever(sweepUsbObserver);
        usbEngine.observeMtpResult().observeForever(sweepMtpObserver);
        adbController.observeStatus().observeForever(sweepAdbStatusObserver);
        adbController.observeLatestSnapshot().observeForever(sweepAdbSnapshotObserver);
        sweepObserversAttached = true;
    }

    private void handleSweepMtpResult(@Nullable com.phoneproof.core.usb.MtpProbeResult mtp) {
        if (!sweepActive || !sweepMtpRequested || mtp == null
                || mtp.getCollectedAtMs() < sweepMtpStartedAtMs) {
            return;
        }
        if (mtp.isSuccess()) {
            sweepPass++;
            sweepLines.add("[PASS] MTP (No Dev Mode): " + mtp.toCompactSummary());
            String activeId = activeInspectionId.getValue();
            if (activeId != null && !activeId.isEmpty()) {
                inspectionRepo.updateTestResult(activeId, "dev_identification", TestStatus.PASS,
                        TestMethod.USB_DESCRIPTOR, mtp.getDeviceDisplayName(),
                        "Read via USB MTP (no Developer Options).");
                if (!mtp.getStorageSummary().isEmpty()) {
                    inspectionRepo.updateTestResult(activeId, "dev_storage_info", TestStatus.PASS,
                            TestMethod.USB_DESCRIPTOR, mtp.getStorageSummary(),
                            "Read via USB MTP (no Developer Options).");
                }
                sweepLines.add("[PASS] Saved MTP identity/storage to active inspection session.");
            }
            sweepLines.add("[INFO] For live Display, Touch, Multi-Touch, Speaker & Vibration without Developer Mode, tap 'No-Dev QR Web Test (UPI Safe)'.");
            finishSweep("MTP read succeeded (no Developer Mode required): " + mtp.getDeviceDisplayName());
        } else {
            sweepWarn++;
            sweepLines.add("[WARN] MTP probe: " + mtp.getErrorMessage());
            sweepLines.add("[INFO] For live Display, Touch, Multi-Touch, Speaker & Vibration without Developer Mode, tap 'No-Dev QR Web Test (UPI Safe)'.");
            finishSweep("USB detected without Developer Mode — use File Transfer (MTP) or No-Dev QR Web Test.");
        }
    }

    private void handleSweepUsbSnapshot(@Nullable UsbConnectionSnapshot snap) {
        if (!sweepActive || snap == null || snap.getUpdatedAtMs() < sweepStartedAtMs) {
            return;
        }
        com.phoneproof.core.model.UsbConnectionState state = snap.getState();
        if (state == com.phoneproof.core.model.UsbConnectionState.PERMISSION_REQUESTED
                || state == com.phoneproof.core.model.UsbConnectionState.OPENING
                || state == com.phoneproof.core.model.UsbConnectionState.RECONNECTING) {
            emitSweepReport(true, false, snap.getStatusMessage());
            return;
        }

        if (state == com.phoneproof.core.model.UsbConnectionState.USB_HOST_UNSUPPORTED) {
            sweepFail++;
            sweepLines.add("[FAIL] 1/5 Controller USB Host unsupported: " + snap.getHostSupportDetail());
            sweepLines.add("[INFO] Tap 'No-Dev QR Web Test (UPI Safe)' to test the target phone over hotspot/Wi-Fi.");
            finishSweep("USB Host unsupported on controller phone.");
            return;
        }

        if (!snap.getRawProbeSummary().isEmpty()) {
            addSweepLineOnce("[INFO] Raw USB probe: " + snap.getRawProbeSummary());
        }

        if (snap.getDetectedDevices().isEmpty()) {
            sweepFail++;
            sweepLines.add("[FAIL] 2/5 No target smartphone detected over USB.");
            if (snap.getAccessoryCount() > 0) {
                sweepLines.add("[WARN] USB role inverted (accessories=" + snap.getAccessoryCount()
                        + "). Flip USB-C cable ends or change USB Control to 'This device'.");
                sweepWarn++;
            } else {
                sweepLines.add("[HINT] Check data cable (not charge-only), enable OTG toggle in Settings (OPPO/Realme/OnePlus/Vivo/Xiaomi), unlock target phone, and select File Transfer/PTP.");
            }
            sweepLines.add("[INFO] No cable needed for 'No-Dev QR Web Test (UPI Safe)' — tests screen, touch, speakers & vibration directly on the target phone.");
            finishSweep("No USB device detected — see hints, raw log, or use No-Dev QR Web Test.");
            return;
        }

        UsbDeviceReport active = snap.getActiveDevice();
        if (active == null) {
            active = snap.getDetectedDevices().get(0);
        }
        addSweepLineOnce("[PASS] 1/5 Host OK. Found " + snap.getDetectedDevices().size()
                + " device(s): " + active.getFormattedVidPid()
                + " (" + active.getClassification().getVendorHint() + "), ifaces="
                + active.getDescriptor().getInterfaces().size());

        if (state == com.phoneproof.core.model.UsbConnectionState.PERMISSION_DENIED) {
            sweepFail++;
            sweepLines.add("[FAIL] 3/5 USB permission denied by user on controller phone.");
            sweepLines.add("[SKIP] 4/5–5/5 MTP/ADB checks skipped.");
            finishSweep("USB permission denied.");
            return;
        }

        if (!active.getDescriptor().hasPermission()) {
            if (!sweepPermRequested) {
                sweepPermRequested = true;
                sweepLines.add("[WAIT] 3/5 Requesting USB permission prompt — tap OK/Allow on this phone...");
                emitSweepReport(true, false, "Waiting for USB permission prompt...");
                usbEngine.requestPermissionAndAutoClaim(active.getDescriptor().getDeviceName());
            }
            return;
        }
        addSweepLineOnce("[PASS] 3/5 USB permission granted.");

        if (state == com.phoneproof.core.model.UsbConnectionState.CONNECTED_NO_ADB_INTERFACE) {
            if (!sweepMtpRequested) {
                sweepMtpRequested = true;
                sweepMtpStartedAtMs = System.currentTimeMillis();
                sweepLines.add("[INFO] 4/5 No ADB interface (Developer Mode is OFF — UPI stays safe). Trying USB MTP File Transfer readout...");
                emitSweepReport(true, false, "Reading MTP device & storage info (no Developer Mode)...");
                usbEngine.readMtpInfo(active.getDescriptor().getDeviceName());
            }
            return;
        }

        if (state == com.phoneproof.core.model.UsbConnectionState.ERROR) {
            sweepFail++;
            sweepLines.add("[FAIL] 4/5 USB error (" + snap.getErrorCode().name() + "): " + snap.getStatusMessage());
            finishSweep("USB interface error: " + snap.getErrorCode().name());
            return;
        }

        if (!snap.isInterfaceClaimVerified()) {
            if (!sweepClaimRequested && active.getClassification().isAdbReady()) {
                sweepClaimRequested = true;
                sweepLines.add("[RUN] 4/5 Claiming ADB bulk IN/OUT interface...");
                emitSweepReport(true, false, "Claiming ADB interface...");
                usbEngine.verifyAndClaimAdbInterface(active.getDescriptor().getDeviceName());
            }
            return;
        }

        addSweepLineOnce("[PASS] 4/5 ADB interface claimed (" + active.getFormattedVidPid() + ").");
        if (!sweepAdbRequested) {
            sweepAdbRequested = true;
            sweepAdbStartedAtMs = System.currentTimeMillis();
            sweepLines.add("[RUN] 5/5 Running ADB RSA handshake & reading all 17 read-only checks (approve prompt on target phone if shown)...");
            emitSweepReport(true, false, "Running ADB handshake & reading telemetry...");
            adbController.connectAndCollectTelemetry(usbEngine.getClaimedAdbChannel());
        }
    }

    private void handleSweepAdbStatus(@Nullable AdbHostController.Status status) {
        if (!sweepActive || !sweepAdbRequested || status == null
                || status.getUpdatedAtMs() < sweepAdbStartedAtMs) {
            return;
        }
        com.phoneproof.core.adb.model.AdbSessionState st = status.getState();
        switch (st) {
            case CONNECTING:
            case AUTH_SIGNING:
            case READING_TELEMETRY:
                emitSweepReport(true, false, status.getMessage());
                break;
            case AWAITING_OWNER_APPROVAL:
                addSweepLineOnce("[WAIT] 5/5 Tap 'Allow' on the inspected phone's USB debugging popup...");
                emitSweepReport(true, false, "Tap Allow on the inspected phone...");
                break;
            case AUTH_REJECTED:
            case TIMEOUT:
            case ERROR:
                sweepFail++;
                sweepLines.add("[FAIL] 5/5 ADB " + st.name() + ": " + status.getMessage());
                finishSweep("ADB failed (" + st.name() + ") — see details below.");
                break;
            case AUTHORIZED:
            default:
                break;
        }
    }

    private void handleSweepAdbSnapshot(@Nullable AdbDiagnosticSnapshot snap) {
        if (!sweepActive || !sweepAdbRequested || snap == null
                || snap.getCollectedAtMs() < sweepAdbStartedAtMs) {
            return;
        }
        sweepPass++;
        String model = (snap.getManufacturer() + " " + snap.getModel()).trim();
        sweepLines.add("[PASS] 5/5 Device: " + (model.isEmpty() ? "Android (restricted props)" : model)
                + (snap.getAndroidVersion().isEmpty() ? "" : " • Android " + snap.getAndroidVersion()));
        if (!snap.getRamSummary().isEmpty()) {
            sweepLines.add("[INFO] RAM: " + snap.getRamSummary());
        }
        if (!snap.getStorageSummary().isEmpty()) {
            sweepLines.add("[INFO] Storage: " + snap.getStorageSummary());
        }
        if (!snap.getDisplaySize().isEmpty()) {
            sweepLines.add("[INFO] Display: " + snap.getDisplaySize()
                    + (snap.getDisplayDensity().isEmpty() ? "" : " @ " + snap.getDisplayDensity()));
        }
        if (snap.getBatteryHealth() != null) {
            sweepLines.add("[INFO] Battery: " + snap.getBatteryHealth().toCompactSummary());
        }
        if (snap.getSensorSummary() != null) {
            sweepLines.add("[INFO] Sensors: " + snap.getSensorSummary().getSummaryText());
        }
        if (snap.getRadioStatus() != null) {
            sweepLines.add("[INFO] Radios: " + snap.getRadioStatus().toSummary());
        }
        for (String err : snap.getCommandErrors()) {
            sweepWarn++;
            sweepLines.add("[WARN] Cmd error: " + err);
        }

        String activeId = activeInspectionId.getValue();
        UsbConnectionSnapshot usbSnap = usbEngine.observeSnapshot().getValue();
        if (activeId != null && !activeId.isEmpty()) {
            if (usbSnap != null && usbSnap.getActiveDevice() != null) {
                linkUsbDeviceToActiveInspection(usbSnap.getActiveDevice(),
                        usbSnap.getActiveDevice().getClassification().getSummary());
            }
            saveAdbSnapshotToActiveSession(snap);
            sweepPass++;
            sweepLines.add("[PASS] Saved results into active inspection session.");
        } else {
            sweepLines.add("[INFO] No active session selected — create a New Inspection with owner consent to persist & generate PDF.");
        }

        int warn = snap.getCommandErrors().size();
        finishSweep(warn == 0
                ? "Full sweep complete — all automated checks succeeded!"
                : "Full sweep complete with " + warn + " command warning(s).");
    }

    private void addSweepLineOnce(String line) {
        if (!sweepLines.contains(line)) {
            if (line.startsWith("[PASS]")) {
                sweepPass++;
            }
            sweepLines.add(line);
        }
    }

    private void finishSweep(String headline) {
        sweepActive = false;
        emitSweepReport(false, true, headline);
    }

    private void emitSweepReport(boolean running, boolean completed, String headline) {
        String controllerInfo = android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL
                + " (Android " + android.os.Build.VERSION.RELEASE + ", API " + android.os.Build.VERSION.SDK_INT + ")";
        fullSweepReport.postValue(new FullSweepReport(
                running,
                completed,
                sweepPass,
                sweepWarn,
                sweepFail,
                headline,
                sweepLines,
                controllerInfo,
                usbEngine.getDiagnosticLogText(),
                System.currentTimeMillis()
        ));
    }

    @Override
    protected void onCleared() {
        if (sweepObserversAttached) {
            usbEngine.observeSnapshot().removeObserver(sweepUsbObserver);
            usbEngine.observeMtpResult().removeObserver(sweepMtpObserver);
            adbController.observeStatus().removeObserver(sweepAdbStatusObserver);
            adbController.observeLatestSnapshot().removeObserver(sweepAdbSnapshotObserver);
            sweepObserversAttached = false;
        }
        super.onCleared();
    }

    public LiveData<Integer> observeTotalInspections() {
        return inspectionRepo.observeTotalInspections();
    }

    public LiveData<Integer> observeCompletedInspections() {
        return inspectionRepo.observeCompletedInspections();
    }

    public LiveData<Integer> observeActiveInspections() {
        return inspectionRepo.observeActiveInspections();
    }

    public LiveData<Integer> observeTotalFailedTests() {
        return inspectionRepo.observeTotalFailedTests();
    }

    public LiveData<Integer> observeTotalReports() {
        return inspectionRepo.observeTotalReports();
    }

    public LiveData<List<InspectionEntity>> observeRecentInspections() {
        return inspectionRepo.observeRecentInspections(5);
    }

    public LiveData<List<ReportEntity>> observeRecentReports() {
        return inspectionRepo.observeRecentReports(5);
    }

    public LiveData<List<DiagnosticTestEntity>> observeCatalog() {
        return inspectionRepo.observeCatalog();
    }

    public LiveData<ShopSettingsEntity> observeShopSettings() {
        return settingsRepo.observeShopSettings();
    }

    public LiveData<String> observeActiveInspectionId() {
        return activeInspectionId;
    }

    @Nullable
    public String getActiveInspectionIdValue() {
        return activeInspectionId.getValue();
    }

    public void setActiveInspectionId(@Nullable String id) {
        prefs.setActiveInspectionId(id);
        activeInspectionId.postValue(id);
    }

    public LiveData<InspectionEntity> observeInspection(@NonNull String id) {
        return inspectionRepo.observeInspection(id);
    }

    public LiveData<DeviceEntity> observeDevice(@NonNull String deviceId) {
        return inspectionRepo.observeDevice(deviceId);
    }

    public LiveData<List<TestResultEntity>> observeResultsForInspection(@NonNull String id) {
        return inspectionRepo.observeResultsForInspection(id);
    }

    public LiveData<List<AuditEventEntity>> observeAuditForInspection(@NonNull String id) {
        return inspectionRepo.observeAuditForInspection(id);
    }

    public LiveData<List<InspectionEntity>> observeFilteredHistory() {
        return Transformations.switchMap(filterParams,
                fp -> inspectionRepo.searchInspections(fp.query, fp.status));
    }

    public void updateHistorySearch(String query) {
        String safe = query == null ? "" : query;
        historyQuery.setValue(safe);
        filterParams.setValue(new FilterParams(safe, historyStatusFilter.getValue()));
    }

    public void updateHistoryFilter(@Nullable InspectionStatus status) {
        historyStatusFilter.setValue(status);
        filterParams.setValue(new FilterParams(historyQuery.getValue(), status));
    }

    public void createInspection(
            @NonNull String deviceLabel,
            String customerName,
            String customerPhone,
            String technicianName,
            boolean consentGranted,
            String notes,
            @NonNull InspectionRepository.Callback<String> onCreated
    ) {
        inspectionRepo.createInspection(
                deviceLabel, customerName, customerPhone, technicianName,
                consentGranted, notes,
                id -> {
                    setActiveInspectionId(id);
                    onCreated.onComplete(id);
                }
        );
    }

    public void linkUsbDeviceToActiveInspection(@NonNull UsbDeviceReport report, @NonNull String summary) {
        String id = activeInspectionId.getValue();
        if (id == null || id.isEmpty()) {
            return;
        }
        boolean adbReady = report.getClassification().isAdbReady();
        InspectionStatus nextStatus = adbReady
                ? InspectionStatus.AWAITING_AUTHORIZATION
                : InspectionStatus.IN_PROGRESS;
        inspectionRepo.attachUsbDeviceSnapshot(
                id,
                report.getDescriptor().getVendorId(),
                report.getDescriptor().getProductId(),
                report.getClassification().getVendorHint(),
                report.getDescriptor().getProductName(),
                adbReady,
                summary,
                nextStatus
        );
    }

    /**
     * Persists real read-only ADB device & battery health results into the active Room session.
     * Leaves missing fields explicitly UNAVAILABLE — never fabricates passes.
     */
    public boolean saveAdbSnapshotToActiveSession(@NonNull AdbDiagnosticSnapshot snap) {
        String id = activeInspectionId.getValue();
        if (id == null || id.isEmpty()) {
            return false;
        }

        if (!snap.getManufacturer().isEmpty() || !snap.getModel().isEmpty()) {
            String val = (snap.getManufacturer() + " " + snap.getModel()).trim();
            if (!snap.getCodename().isEmpty()) {
                val += " (" + snap.getCodename() + ")";
            }
            inspectionRepo.updateTestResult(id, "dev_identification", TestStatus.PASS,
                    TestMethod.AUTOMATED_ADB, val, "Read via getprop over authorized ADB.");
        }
        if (!snap.getAndroidVersion().isEmpty() || !snap.getSdkLevel().isEmpty()) {
            String val = "Android " + snap.getAndroidVersion()
                    + (snap.getSdkLevel().isEmpty() ? "" : " (API " + snap.getSdkLevel() + ")")
                    + (snap.getSecurityPatch().isEmpty() ? "" : " • Patch " + snap.getSecurityPatch());
            inspectionRepo.updateTestResult(id, "dev_android_build", TestStatus.PASS,
                    TestMethod.AUTOMATED_ADB, val, snap.getBuildDisplay());
        }
        if (!snap.getCpuAbi().isEmpty()) {
            inspectionRepo.updateTestResult(id, "dev_cpu_info", TestStatus.PASS,
                    TestMethod.AUTOMATED_ADB, snap.getCpuAbi(), "");
        }
        if (!snap.getRamSummary().isEmpty()) {
            inspectionRepo.updateTestResult(id, "dev_ram_info", TestStatus.PASS,
                    TestMethod.AUTOMATED_ADB, snap.getRamSummary(), "");
        }
        if (!snap.getStorageSummary().isEmpty()) {
            inspectionRepo.updateTestResult(id, "dev_storage_info", TestStatus.PASS,
                    TestMethod.AUTOMATED_ADB, snap.getStorageSummary(), "");
        }

        BatteryHealthReport bat = snap.getBatteryHealth();
        if (bat != null) {
            boolean hasTelemetry = bat.getLevelPercent() != null
                    || bat.getVoltageMillivolts() != null
                    || bat.getTemperatureCelsius() != null;
            inspectionRepo.updateTestResult(
                    id,
                    "bat_telemetry",
                    hasTelemetry ? TestStatus.PASS : TestStatus.UNAVAILABLE,
                    TestMethod.AUTOMATED_ADB,
                    bat.toCompactSummary(),
                    bat.getLimitations()
            );
            inspectionRepo.updateTestResult(
                    id,
                    "bat_health_state",
                    bat.getHealthEvaluation(),
                    TestMethod.AUTOMATED_ADB,
                    bat.getOsHealthLabel()
                            + (bat.getEstimatedCapacityPercent() != null
                            ? " (Est. " + bat.getEstimatedCapacityPercent() + "%)"
                            : " (Exact % unavailable)"),
                    bat.getLimitations()
            );
        }

        ConnectivityAndSensorParser.SensorSummary sensors = snap.getSensorSummary();
        if (sensors != null) {
            inspectionRepo.updateTestResult(
                    id,
                    "sns_adb_inventory",
                    sensors.isAvailable() ? TestStatus.PASS : TestStatus.UNAVAILABLE,
                    TestMethod.AUTOMATED_ADB,
                    sensors.getSummaryText(),
                    sensors.isAvailable()
                            ? "Inventory only via dumpsys sensorservice; live readings still require manual checks."
                            : "Not exposed by this Android OS/OEM."
            );
        }

        ConnectivityAndSensorParser.RadioStatus radios = snap.getRadioStatus();
        if (radios != null) {
            inspectionRepo.updateTestResult(
                    id,
                    "con_wifi_bt",
                    radios.isAnyAvailable() ? TestStatus.PASS : TestStatus.UNAVAILABLE,
                    TestMethod.AUTOMATED_ADB,
                    radios.toSummary(),
                    "Adapter enabled/disabled state only (SSIDs, BSSIDs, MACs, and paired names omitted for privacy)."
            );
        }
        return true;
    }

    public void exportInspectionBundleV1(
            @NonNull String inspectionId,
            @NonNull InspectionRepository.Callback<InspectionBundleExporter.ExportResult> onSuccess,
            @NonNull InspectionRepository.Callback<String> onError
    ) {
        UsbConnectionSnapshot usbSnap = usbEngine.observeSnapshot().getValue();
        boolean hostSupported = usbSnap != null && usbSnap.isHostSupported();
        inspectionRepo.exportInspectionBundleV1(
                getApplication(),
                inspectionId,
                BuildConfig.VERSION_NAME,
                hostSupported,
                onSuccess,
                onError
        );
    }

    public void exportInspectionBundleJson(
            @NonNull String inspectionId,
            @NonNull InspectionRepository.Callback<String> onSuccess,
            @NonNull InspectionRepository.Callback<String> onError
    ) {
        UsbConnectionSnapshot usbSnap = usbEngine.observeSnapshot().getValue();
        boolean hostSupported = usbSnap != null && usbSnap.isHostSupported();
        inspectionRepo.exportInspectionBundleJson(
                inspectionId,
                BuildConfig.VERSION_NAME,
                hostSupported,
                onSuccess,
                onError
        );
    }

    public void importInspectionBundleV1(
            @NonNull String rawJson,
            @NonNull InspectionRepository.Callback<String> onSuccess,
            @NonNull InspectionRepository.Callback<String> onError
    ) {
        inspectionRepo.importInspectionBundleV1(rawJson, onSuccess, onError);
    }

    public void generatePdfReport(
            @NonNull String inspectionId,
            @NonNull InspectionRepository.Callback<PdfReportGenerator.GeneratedReport> onSuccess,
            @NonNull InspectionRepository.Callback<String> onError
    ) {
        AdbDiagnosticSnapshot latestSnap = adbController.observeLatestSnapshot().getValue();
        String batteryLine = (latestSnap != null && latestSnap.getBatteryHealth() != null)
                ? latestSnap.getBatteryHealth().toCompactSummary()
                : null;
        PhoneProofDatabase db = ((PhoneProofApp) getApplication()).getAppContainer().getDatabase();
        PhoneProofDatabase.getIoExecutor().execute(() -> {
            try {
                PdfReportGenerator.GeneratedReport report = PdfReportGenerator.generateAndSave(
                        getApplication(), db, inspectionId, batteryLine);
                onSuccess.onComplete(report);
            } catch (Exception ex) {
                onError.onComplete(ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage());
            }
        });
    }

    public void deleteInspection(@NonNull String inspectionId, @NonNull InspectionRepository.Callback<Void> onDeleted) {
        if (inspectionId.equals(activeInspectionId.getValue())) {
            setActiveInspectionId(null);
        }
        inspectionRepo.deleteInspection(inspectionId, onDeleted);
    }

    public void recordTestResult(
            @NonNull String inspectionId,
            @NonNull String testId,
            @NonNull TestStatus status,
            @NonNull TestMethod method,
            String actualValue,
            String notes
    ) {
        inspectionRepo.updateTestResult(inspectionId, testId, status, method, actualValue, notes);
    }

    public void recordAuditEvent(
            @Nullable String inspectionId,
            @NonNull String eventType,
            @NonNull String summary
    ) {
        inspectionRepo.recordSystemAuditEvent(inspectionId, eventType, summary);
    }

    public void updateInspectionStatus(
            @NonNull String inspectionId,
            @NonNull InspectionStatus status,
            @NonNull String summary
    ) {
        inspectionRepo.updateInspectionStatus(inspectionId, status, summary);
    }

    public void saveShopSettings(
            @NonNull String shopName,
            @NonNull String shopAddress,
            @NonNull String shopPhone,
            @NonNull String defaultTech,
            @NonNull String disclaimer,
            boolean requireConsent
    ) {
        settingsRepo.saveShopSettings(
                shopName, shopAddress, shopPhone, defaultTech, disclaimer, requireConsent
        );
    }
}
