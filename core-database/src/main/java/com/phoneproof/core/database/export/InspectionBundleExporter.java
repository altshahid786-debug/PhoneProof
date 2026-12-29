package com.phoneproof.core.database.export;

import android.content.Context;
import android.os.Build;

import androidx.annotation.NonNull;

import com.phoneproof.core.database.PhoneProofDatabase;
import com.phoneproof.core.database.entity.AttachmentEntity;
import com.phoneproof.core.database.entity.AuditEventEntity;
import com.phoneproof.core.database.entity.DeviceEntity;
import com.phoneproof.core.database.entity.InspectionEntity;
import com.phoneproof.core.database.entity.TestResultEntity;
import com.phoneproof.core.model.TestMethod;
import com.phoneproof.core.model.UuidGenerator;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;

/**
 * Exports a persisted Room inspection session as a platform-independent
 * PhoneProof InspectionBundle conforming to docs/contracts/v1.0.0/inspection-schema.json.
 * Uses Android's built-in org.json APIs (zero extra third-party dependencies).
 */
public final class InspectionBundleExporter {
    public static final String SCHEMA_VERSION = "1.0.0";

    public static final class ExportResult {
        private final File file;
        private final String sha256Hex;
        private final int resultCount;
        private final String jsonPreview;

        public ExportResult(File file, String sha256Hex, int resultCount, String jsonPreview) {
            this.file = file;
            this.sha256Hex = sha256Hex;
            this.resultCount = resultCount;
            this.jsonPreview = jsonPreview;
        }

        public File getFile() {
            return file;
        }

        public String getSha256Hex() {
            return sha256Hex;
        }

        public int getResultCount() {
            return resultCount;
        }

        public String getJsonPreview() {
            return jsonPreview;
        }
    }

    private InspectionBundleExporter() {
    }

    @NonNull
    public static String buildJsonString(
            @NonNull PhoneProofDatabase db,
            @NonNull String inspectionId,
            @NonNull String appVersion,
            boolean usbHostSupported
    ) throws IOException, JSONException {
        InspectionEntity session = db.inspectionDao().getByIdSync(inspectionId);
        if (session == null) {
            throw new IOException("Inspection session not found: " + inspectionId);
        }
        DeviceEntity device = session.deviceId != null ? db.deviceDao().getByIdSync(session.deviceId) : null;
        List<TestResultEntity> results = db.testResultDao().getForInspectionSync(inspectionId);
        List<AttachmentEntity> attachments = db.attachmentDao().getForInspectionSync(inspectionId);
        List<AuditEventEntity> audits = db.auditEventDao().getForInspectionSync(inspectionId);
        return buildJsonObject(session, device, results, attachments, audits, appVersion, usbHostSupported).toString(2);
    }

    private static JSONObject buildJsonObject(
            InspectionEntity session,
            DeviceEntity device,
            List<TestResultEntity> results,
            List<AttachmentEntity> attachments,
            List<AuditEventEntity> audits,
            String appVersion,
            boolean usbHostSupported
    ) throws JSONException {
        long now = System.currentTimeMillis();
        boolean adbAuthorized = hasAdbResult(results);
        boolean usbDescriptorSeen = device != null;

        JSONObject root = new JSONObject();
        root.put("schemaVersion", SCHEMA_VERSION);
        root.put("exportedAtEpochMs", now);

        JSONObject inspectionJson = new JSONObject();
        inspectionJson.put("id", session.id);
        inspectionJson.put("deviceLabel", session.deviceLabel);
        inspectionJson.put("status", session.status.name());
        inspectionJson.put("consentGranted", session.consentGranted);
        inspectionJson.put("consentTimestampEpochMs",
                session.consentTimestampMs != null ? session.consentTimestampMs : JSONObject.NULL);
        inspectionJson.put("connectionSummary", session.connectionSummary);
        inspectionJson.put("notes", session.notes);
        inspectionJson.put("createdAtEpochMs", session.createdAtMs);
        inspectionJson.put("updatedAtEpochMs", session.updatedAtMs);
        inspectionJson.put("completedAtEpochMs",
                session.completedAtMs != null ? session.completedAtMs : JSONObject.NULL);
        root.put("inspection", inspectionJson);

        JSONObject controllerJson = new JSONObject();
        controllerJson.put("platform", "ANDROID");
        controllerJson.put("osVersion", "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        controllerJson.put("appVersion", appVersion);
        controllerJson.put("usbHostSupported", usbHostSupported);
        root.put("controller", controllerJson);

        JSONObject caps = new JSONObject();
        caps.put("usbDescriptorRead", usbHostSupported);
        caps.put("adbReadOnlyShell", adbAuthorized);
        caps.put("guidedManual", true);

        JSONObject targetJson = new JSONObject();
        targetJson.put("platform", adbAuthorized ? "ANDROID" : "UNKNOWN");
        targetJson.put("transportMode", adbAuthorized
                ? "USB_ADB_AUTHORIZED"
                : (usbDescriptorSeen ? "USB_DESCRIPTOR_ONLY" : "GUIDED_MANUAL"));
        targetJson.put("capabilities", caps);

        JSONObject collected = new JSONObject();
        if (device != null && device.usbVendorId != null && device.usbProductId != null) {
            JSONObject usbField = new JSONObject();
            usbField.put("value", String.format("0x%04X:0x%04X", device.usbVendorId, device.usbProductId));
            usbField.put("collectionMethod", TestMethod.USB_DESCRIPTOR.name());
            usbField.put("availabilityStatus", "AVAILABLE");
            usbField.put("collectedAtEpochMs", device.capturedAtMs);
            usbField.put("limitations", "USB VID/PID hint only; does not prove authenticity.");
            collected.put("usbVidPid", usbField);
        }
        targetJson.put("collectedFields", collected);
        root.put("target", targetJson);

        JSONArray resultsArr = new JSONArray();
        for (TestResultEntity r : results) {
            JSONObject obj = new JSONObject();
            obj.put("resultId", r.id);
            obj.put("testId", r.testId);
            obj.put("category", r.category.name());
            obj.put("testName", r.testName);
            obj.put("status", r.status.name());
            obj.put("testMethod", r.testMethod.name());
            obj.put("expectedValue", r.expectedValue);
            obj.put("actualValue", r.actualValue);
            obj.put("technicianNotes", r.technicianNotes);
            obj.put("errorInfo", r.errorInfo);
            obj.put("evidenceReference", r.evidenceReference);
            obj.put("timestampEpochMs", r.timestampMs);
            resultsArr.put(obj);
        }
        root.put("results", resultsArr);

        JSONArray evidenceArr = new JSONArray();
        for (AttachmentEntity a : attachments) {
            JSONObject obj = new JSONObject();
            obj.put("id", a.id);
            obj.put("inspectionId", a.inspectionId);
            obj.put("testId", a.testResultId != null ? a.testResultId : JSONObject.NULL);
            obj.put("mimeType", a.mimeType);
            obj.put("relativeFileName", a.localUri);
            obj.put("sha256Hash", "");
            obj.put("caption", a.caption);
            obj.put("createdAtEpochMs", a.createdAtMs);
            evidenceArr.put(obj);
        }
        root.put("evidence", evidenceArr);

        JSONArray auditArr = new JSONArray();
        for (AuditEventEntity e : audits) {
            JSONObject obj = new JSONObject();
            obj.put("id", e.id);
            obj.put("inspectionId", e.inspectionId != null ? e.inspectionId : JSONObject.NULL);
            obj.put("eventType", e.eventType);
            obj.put("summary", e.summary);
            obj.put("timestampEpochMs", e.timestampMs);
            auditArr.put(obj);
        }
        root.put("auditEvents", auditArr);

        root.put("report", JSONObject.NULL);
        return root;
    }

    public static ExportResult exportToFile(
            @NonNull Context context,
            @NonNull PhoneProofDatabase db,
            @NonNull String inspectionId,
            @NonNull String appVersion,
            boolean usbHostSupported
    ) throws IOException, JSONException {
        InspectionEntity session = db.inspectionDao().getByIdSync(inspectionId);
        if (session == null) {
            throw new IOException("Inspection session not found: " + inspectionId);
        }
        DeviceEntity device = session.deviceId != null ? db.deviceDao().getByIdSync(session.deviceId) : null;
        List<TestResultEntity> results = db.testResultDao().getForInspectionSync(inspectionId);
        List<AttachmentEntity> attachments = db.attachmentDao().getForInspectionSync(inspectionId);
        List<AuditEventEntity> audits = db.auditEventDao().getForInspectionSync(inspectionId);

        long now = System.currentTimeMillis();
        String formattedJson = buildJsonObject(session, device, results, attachments, audits, appVersion, usbHostSupported).toString(2);
        byte[] bytes = formattedJson.getBytes(StandardCharsets.UTF_8);
        String sha256 = sha256Hex(bytes);

        File exportDir = new File(context.getApplicationContext().getNoBackupFilesDir(), "exports");
        if (!exportDir.exists() && !exportDir.mkdirs()) {
            throw new IOException("Could not create local export directory.");
        }
        String shortId = inspectionId.length() >= 8 ? inspectionId.substring(0, 8) : inspectionId;
        File outFile = new File(exportDir, "phoneproof-" + shortId + "-v1.0.0.json");
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            fos.write(bytes);
            fos.flush();
        }

        db.auditEventDao().insert(new AuditEventEntity(
                UuidGenerator.newId(),
                inspectionId,
                "BUNDLE_EXPORTED_V1",
                "Exported v1.0.0 JSON InspectionBundle (" + results.size() + " tests, sha256="
                        + sha256.substring(0, 12) + "...).",
                now
        ));

        String preview = formattedJson.length() > 600
                ? formattedJson.substring(0, 600) + "\n..."
                : formattedJson;
        return new ExportResult(outFile, sha256, results.size(), preview);
    }

    private static boolean hasAdbResult(List<TestResultEntity> results) {
        for (TestResultEntity r : results) {
            if (r.testMethod == TestMethod.AUTOMATED_ADB && !r.actualValue.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static String sha256Hex(byte[] data) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b & 0xFF));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
