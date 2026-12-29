package com.phoneproof.core.database.repository;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;

import com.phoneproof.core.database.PhoneProofDatabase;
import com.phoneproof.core.database.export.InspectionBundleExporter;
import com.phoneproof.core.database.entity.AuditEventEntity;
import com.phoneproof.core.database.entity.CustomerEntity;
import com.phoneproof.core.database.entity.DeviceEntity;
import com.phoneproof.core.database.entity.DiagnosticTestEntity;
import com.phoneproof.core.database.entity.InspectionEntity;
import com.phoneproof.core.database.entity.ReportEntity;
import com.phoneproof.core.database.entity.TechnicianEntity;
import com.phoneproof.core.database.entity.TestResultEntity;
import com.phoneproof.core.model.AvailabilityStatus;
import com.phoneproof.core.model.InspectionStatus;
import com.phoneproof.core.model.TestMethod;
import com.phoneproof.core.model.TestStatus;
import com.phoneproof.core.model.UuidGenerator;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;

/**
 * Coordinates persistence for inspections, devices, test results, reports, and audit events.
 */
public final class InspectionRepository {

    public interface Callback<T> {
        void onComplete(T result);
    }

    private final PhoneProofDatabase db;
    private final ExecutorService executor;

    public InspectionRepository(@NonNull PhoneProofDatabase db) {
        this.db = db;
        this.executor = PhoneProofDatabase.getIoExecutor();
    }

    public LiveData<List<InspectionEntity>> observeRecentInspections(int limit) {
        return db.inspectionDao().observeRecent(limit);
    }

    public LiveData<List<InspectionEntity>> observeAllInspections() {
        return db.inspectionDao().observeAll();
    }

    public LiveData<List<InspectionEntity>> searchInspections(String query, InspectionStatus statusFilter) {
        String safeQuery = query == null ? "" : query.trim();
        if (statusFilter != null && !safeQuery.isEmpty()) {
            return db.inspectionDao().searchByStatus(safeQuery, statusFilter);
        }
        if (statusFilter != null) {
            return db.inspectionDao().observeByStatus(statusFilter);
        }
        if (!safeQuery.isEmpty()) {
            return db.inspectionDao().search(safeQuery);
        }
        return db.inspectionDao().observeAll();
    }

    public LiveData<InspectionEntity> observeInspection(String inspectionId) {
        return db.inspectionDao().observeById(inspectionId);
    }

    public LiveData<DeviceEntity> observeDevice(String deviceId) {
        return db.deviceDao().observeById(deviceId);
    }

    public LiveData<List<DiagnosticTestEntity>> observeCatalog() {
        return db.diagnosticTestDao().observeAll();
    }

    public LiveData<List<TestResultEntity>> observeResultsForInspection(String inspectionId) {
        return db.testResultDao().observeForInspection(inspectionId);
    }

    public LiveData<List<AuditEventEntity>> observeAuditForInspection(String inspectionId) {
        return db.auditEventDao().observeForInspection(inspectionId);
    }

    public LiveData<List<AuditEventEntity>> observeRecentAudit(int limit) {
        return db.auditEventDao().observeRecent(limit);
    }

    public LiveData<List<ReportEntity>> observeRecentReports(int limit) {
        return db.reportDao().observeRecent(limit);
    }

    public LiveData<Integer> observeTotalInspections() {
        return db.inspectionDao().observeTotalCount();
    }

    public LiveData<Integer> observeCompletedInspections() {
        return db.inspectionDao().observeCompletedCount();
    }

    public LiveData<Integer> observeActiveInspections() {
        return db.inspectionDao().observeActiveCount();
    }

    public LiveData<Integer> observeTotalFailedTests() {
        return db.testResultDao().observeTotalFailedCount();
    }

    public LiveData<Integer> observeTotalReports() {
        return db.reportDao().observeTotalCount();
    }

    /**
     * Creates a new UUID-keyed inspection session and initializes every catalog test honestly
     * (NOT_TESTED for manual/USB checks, UNAVAILABLE for Phase 3 ADB-only tests).
     */
    public void createInspection(
            @NonNull String deviceLabel,
            String customerName,
            String customerPhone,
            String technicianName,
            boolean consentGranted,
            String notes,
            @NonNull Callback<String> onCreated
    ) {
        executor.execute(() -> {
            long now = System.currentTimeMillis();
            String inspectionId = UuidGenerator.newId();
            String customerId = null;
            if (customerName != null && !customerName.trim().isEmpty()) {
                customerId = UuidGenerator.newId();
                db.customerDao().upsert(new CustomerEntity(
                        customerId,
                        customerName.trim(),
                        emptyToNull(customerPhone),
                        null,
                        consentGranted,
                        now
                ));
            }

            String technicianId = null;
            if (technicianName != null && !technicianName.trim().isEmpty()) {
                technicianId = UuidGenerator.newId();
                db.technicianDao().upsert(new TechnicianEntity(
                        technicianId,
                        technicianName.trim(),
                        "Technician",
                        true,
                        now
                ));
            }

            InspectionEntity entity = new InspectionEntity(
                    inspectionId,
                    deviceLabel.trim(),
                    null,
                    customerId,
                    technicianId,
                    InspectionStatus.CREATED,
                    consentGranted,
                    consentGranted ? now : null,
                    "No USB device linked yet",
                    notes == null ? "" : notes.trim(),
                    now,
                    now,
                    null
            );
            db.inspectionDao().insert(entity);

            List<DiagnosticTestEntity> catalog = db.diagnosticTestDao().getAllSync();
            List<TestResultEntity> initialResults = new ArrayList<>(catalog.size());
            for (DiagnosticTestEntity test : catalog) {
                TestStatus initialStatus = test.requiresAdbPhase3
                        ? TestStatus.UNAVAILABLE
                        : TestStatus.NOT_TESTED;
                String errorInfo = test.requiresAdbPhase3
                        ? "Phase 3 ADB transport required; not yet executed."
                        : "";
                initialResults.add(new TestResultEntity(
                        UuidGenerator.newId(),
                        inspectionId,
                        test.id,
                        test.category,
                        test.name,
                        initialStatus,
                        test.defaultMethod,
                        "",
                        "",
                        "",
                        errorInfo,
                        "",
                        now
                ));
            }
            if (!initialResults.isEmpty()) {
                db.testResultDao().insertAllIgnore(initialResults);
            }

            db.auditEventDao().insert(new AuditEventEntity(
                    UuidGenerator.newId(),
                    inspectionId,
                    "SESSION_CREATED",
                    "Inspection session created (consent=" + consentGranted + ").",
                    now
            ));

            onCreated.onComplete(inspectionId);
        });
    }

    public void attachUsbDeviceSnapshot(
            @NonNull String inspectionId,
            int vendorId,
            int productId,
            String manufacturerHint,
            String productName,
            boolean adbInterfaceDetected,
            String connectionSummary,
            @NonNull InspectionStatus newStatus
    ) {
        executor.execute(() -> {
            long now = System.currentTimeMillis();
            InspectionEntity current = db.inspectionDao().getByIdSync(inspectionId);
            if (current == null) {
                return;
            }
            String deviceId = current.deviceId != null ? current.deviceId : UuidGenerator.newId();
            DeviceEntity device = new DeviceEntity(
                    deviceId,
                    vendorId,
                    productId,
                    manufacturerHint,
                    productName,
                    adbInterfaceDetected,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    AvailabilityStatus.UNAVAILABLE,
                    null,
                    now
            );
            db.deviceDao().upsert(device);
            db.inspectionDao().attachDevice(inspectionId, deviceId, now);
            db.inspectionDao().updateStatus(inspectionId, newStatus, connectionSummary, now);

            // Record USB descriptor test result honestly
            TestResultEntity descriptorResult = db.testResultDao()
                    .getByInspectionAndTestSync(inspectionId, "dev_usb_descriptor");
            if (descriptorResult != null) {
                descriptorResult.status = TestStatus.PASS;
                descriptorResult.testMethod = TestMethod.USB_DESCRIPTOR;
                descriptorResult.actualValue = String.format(
                        "VID 0x%04X / PID 0x%04X%s",
                        vendorId,
                        productId,
                        adbInterfaceDetected ? " (ADB interface present)" : " (No ADB interface)"
                );
                descriptorResult.errorInfo = "";
                descriptorResult.timestampMs = now;
                db.testResultDao().upsert(descriptorResult);
            }

            TestResultEntity usbLinkResult = db.testResultDao()
                    .getByInspectionAndTestSync(inspectionId, "con_usb_link");
            if (usbLinkResult != null) {
                usbLinkResult.status = adbInterfaceDetected ? TestStatus.PASS : TestStatus.WARNING;
                usbLinkResult.testMethod = TestMethod.USB_DESCRIPTOR;
                usbLinkResult.actualValue = connectionSummary;
                usbLinkResult.errorInfo = adbInterfaceDetected
                        ? ""
                        : "USB data detected, but ADB debugging interface is not exposed.";
                usbLinkResult.timestampMs = now;
                db.testResultDao().upsert(usbLinkResult);
            }

            db.auditEventDao().insert(new AuditEventEntity(
                    UuidGenerator.newId(),
                    inspectionId,
                    "USB_SNAPSHOT_RECORDED",
                    "Recorded USB descriptor VID=" + String.format("0x%04X", vendorId)
                            + " PID=" + String.format("0x%04X", productId)
                            + " adbInterface=" + adbInterfaceDetected,
                    now
            ));
        });
    }

    public void updateTestResult(
            @NonNull String inspectionId,
            @NonNull String testId,
            @NonNull TestStatus status,
            @NonNull TestMethod method,
            String actualValue,
            String technicianNotes
    ) {
        executor.execute(() -> {
            long now = System.currentTimeMillis();
            TestResultEntity existing = db.testResultDao()
                    .getByInspectionAndTestSync(inspectionId, testId);
            if (existing == null) {
                return;
            }
            existing.status = status;
            existing.testMethod = method;
            existing.actualValue = actualValue == null ? "" : actualValue.trim();
            existing.technicianNotes = technicianNotes == null ? "" : technicianNotes.trim();
            existing.errorInfo = status == TestStatus.UNAVAILABLE
                    ? existing.errorInfo
                    : "";
            existing.timestampMs = now;
            db.testResultDao().upsert(existing);

            InspectionEntity session = db.inspectionDao().getByIdSync(inspectionId);
            if (session != null && !session.status.isTerminal()) {
                db.inspectionDao().updateStatus(
                        inspectionId,
                        InspectionStatus.IN_PROGRESS,
                        session.connectionSummary,
                        now
                );
            }

            db.auditEventDao().insert(new AuditEventEntity(
                    UuidGenerator.newId(),
                    inspectionId,
                    "TEST_RESULT_UPDATED",
                    "Test " + testId + " marked " + status.name() + " (" + method.name() + ").",
                    now
            ));
        });
    }

    public void updateInspectionStatus(
            @NonNull String inspectionId,
            @NonNull InspectionStatus status,
            @NonNull String connectionSummary
    ) {
        executor.execute(() -> {
            long now = System.currentTimeMillis();
            if (status == InspectionStatus.COMPLETED) {
                db.inspectionDao().markCompleted(inspectionId, now);
            } else {
                db.inspectionDao().updateStatus(inspectionId, status, connectionSummary, now);
            }
            db.auditEventDao().insert(new AuditEventEntity(
                    UuidGenerator.newId(),
                    inspectionId,
                    "SESSION_STATUS_CHANGED",
                    "Inspection status changed to " + status.name() + ".",
                    now
            ));
        });
    }

    public void recordSystemAuditEvent(String inspectionId, @NonNull String eventType, @NonNull String summary) {
        executor.execute(() -> db.auditEventDao().insert(new AuditEventEntity(
                UuidGenerator.newId(),
                inspectionId,
                eventType,
                summary,
                System.currentTimeMillis()
        )));
    }

    public void pauseSessionIfActiveOnDisconnect(@NonNull String inspectionId) {
        executor.execute(() -> {
            InspectionEntity current = db.inspectionDao().getByIdSync(inspectionId);
            if (current == null || current.status.isTerminal()
                    || current.status == InspectionStatus.PAUSED_DISCONNECTED) {
                return;
            }
            long now = System.currentTimeMillis();
            db.inspectionDao().updateStatus(
                    inspectionId,
                    InspectionStatus.PAUSED_DISCONNECTED,
                    "USB disconnected — saved test results preserved. Reconnect or resume manually.",
                    now
            );
            db.auditEventDao().insert(new AuditEventEntity(
                    UuidGenerator.newId(),
                    inspectionId,
                    "SESSION_PAUSED_DISCONNECT",
                    "Auto-paused active session on USB disconnect; prior results retained.",
                    now
            ));
        });
    }

    public void deleteInspection(@NonNull String inspectionId, @NonNull Callback<Void> onDeleted) {
        executor.execute(() -> {
            db.inspectionDao().deleteById(inspectionId);
            db.auditEventDao().insert(new AuditEventEntity(
                    UuidGenerator.newId(),
                    null,
                    "SESSION_DELETED",
                    "Deleted inspection session " + (inspectionId.length() >= 8 ? inspectionId.substring(0, 8) : inspectionId) + ".",
                    System.currentTimeMillis()
            ));
            onDeleted.onComplete(null);
        });
    }

    public void exportInspectionBundleV1(
            @NonNull Context context,
            @NonNull String inspectionId,
            @NonNull String appVersion,
            boolean usbHostSupported,
            @NonNull Callback<InspectionBundleExporter.ExportResult> onSuccess,
            @NonNull Callback<String> onError
    ) {
        executor.execute(() -> {
            try {
                InspectionBundleExporter.ExportResult result = InspectionBundleExporter.exportToFile(
                        context, db, inspectionId, appVersion, usbHostSupported);
                onSuccess.onComplete(result);
            } catch (Exception ex) {
                onError.onComplete(ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage());
            }
        });
    }

    public void exportInspectionBundleJson(
            @NonNull String inspectionId,
            @NonNull String appVersion,
            boolean usbHostSupported,
            @NonNull Callback<String> onSuccess,
            @NonNull Callback<String> onError
    ) {
        executor.execute(() -> {
            try {
                String json = InspectionBundleExporter.buildJsonString(
                        db, inspectionId, appVersion, usbHostSupported);
                onSuccess.onComplete(json);
            } catch (Exception ex) {
                onError.onComplete(ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage());
            }
        });
    }

    public void importInspectionBundleV1(
            @NonNull String rawJson,
            @NonNull Callback<String> onSuccess,
            @NonNull Callback<String> onError
    ) {
        executor.execute(() -> {
            try {
                String id = com.phoneproof.core.database.export.InspectionBundleImporter.importJson(db, rawJson);
                onSuccess.onComplete(id);
            } catch (Exception ex) {
                onError.onComplete(ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage());
            }
        });
    }

    private static String emptyToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
