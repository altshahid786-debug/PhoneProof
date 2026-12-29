package com.phoneproof.app;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import com.phoneproof.core.database.entity.AuditEventEntity;
import com.phoneproof.core.database.entity.DeviceEntity;
import com.phoneproof.core.database.entity.DiagnosticTestEntity;
import com.phoneproof.core.database.entity.InspectionEntity;
import com.phoneproof.core.database.entity.ReportEntity;
import com.phoneproof.core.database.entity.ShopSettingsEntity;
import com.phoneproof.core.database.entity.TestResultEntity;
import com.phoneproof.core.database.repository.InspectionRepository;
import com.phoneproof.core.database.repository.SettingsRepository;
import com.phoneproof.core.model.InspectionStatus;
import com.phoneproof.core.model.TestMethod;
import com.phoneproof.core.model.TestStatus;
import com.phoneproof.core.usb.UsbConnectionEngine;
import com.phoneproof.core.usb.UsbConnectionSnapshot;
import com.phoneproof.core.usb.UsbDeviceReport;

import java.util.List;

/**
 * Shared UI state holder connecting fragments to repositories and UsbConnectionEngine.
 */
public class PhoneProofViewModel extends AndroidViewModel {
    private final InspectionRepository inspectionRepo;
    private final SettingsRepository settingsRepo;
    private final UsbConnectionEngine usbEngine;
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
        this.prefs = container.getAppPreferences();
        this.activeInspectionId.setValue(prefs.getActiveInspectionId());
    }

    public AppPreferences getPrefs() {
        return prefs;
    }

    public LiveData<UsbConnectionSnapshot> observeUsbSnapshot() {
        return usbEngine.observeSnapshot();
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
        usbEngine.releaseConnection();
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
