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

    public LiveData<AdbHostController.Status> observeAdbStatus() {
        return adbController.observeStatus();
    }

    public LiveData<AdbDiagnosticSnapshot> observeAdbSnapshot() {
        return adbController.observeLatestSnapshot();
    }

    public void scanUsbDevices() {
        usbEngine.scanDevices();
    }

    public void requestUsbPermission(@NonNull String deviceName) {
        usbEngine.requestPermission(deviceName);
    }

    public void verifyAdbInterfaceClaim(@NonNull String deviceName) {
        usbEngine.verifyAndClaimAdbInterface(deviceName);
    }

    public void releaseUsb() {
        adbController.disconnect();
        usbEngine.releaseConnection();
    }

    public void connectAdbAndCollectTelemetry() {
        adbController.connectAndCollectTelemetry(usbEngine.getClaimedAdbChannel());
    }

    public void disconnectAdb() {
        adbController.disconnect();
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
