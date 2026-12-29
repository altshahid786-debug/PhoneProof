package com.phoneproof.core.database.export;

import androidx.annotation.NonNull;

import com.phoneproof.core.database.PhoneProofDatabase;
import com.phoneproof.core.database.entity.AuditEventEntity;
import com.phoneproof.core.database.entity.DiagnosticTestEntity;
import com.phoneproof.core.database.entity.InspectionEntity;
import com.phoneproof.core.database.entity.TestResultEntity;
import com.phoneproof.core.model.InspectionStatus;
import com.phoneproof.core.model.TestCategory;
import com.phoneproof.core.model.TestMethod;
import com.phoneproof.core.model.TestStatus;
import com.phoneproof.core.model.UuidGenerator;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Imports a platform-independent PhoneProof v1.0.0 InspectionBundle JSON (e.g. synced from
 * PhoneProof Windows Desktop) into Android Room without schema changes or duplicate ID crashes.
 */
public final class InspectionBundleImporter {

    private InspectionBundleImporter() {
    }

    @NonNull
    public static String importJson(@NonNull PhoneProofDatabase db, @NonNull String rawJson)
            throws JSONException {
        JSONObject root = new JSONObject(rawJson);
        String ver = root.optString("schemaVersion", "");
        if (!InspectionBundleExporter.SCHEMA_VERSION.equals(ver)) {
            throw new JSONException("Unsupported schemaVersion: " + ver);
        }

        JSONObject insp = root.getJSONObject("inspection");
        String inspectionId = insp.getString("id").trim();
        if (inspectionId.isEmpty()) {
            inspectionId = UuidGenerator.newId();
        }
        String label = insp.optString("deviceLabel", "Synced Device").trim();
        if (label.isEmpty()) {
            label = "Synced Device";
        }
        InspectionStatus status;
        try {
            status = InspectionStatus.valueOf(insp.optString("status", "IN_PROGRESS"));
        } catch (IllegalArgumentException ignored) {
            status = InspectionStatus.IN_PROGRESS;
        }
        boolean consent = insp.optBoolean("consentGranted", false);
        Long consentTs = insp.isNull("consentTimestampEpochMs")
                ? null
                : insp.optLong("consentTimestampEpochMs");
        String connSummary = insp.optString("connectionSummary", "Synced from Windows PC");
        String notes = insp.optString("notes", "");
        long now = System.currentTimeMillis();
        long createdAt = insp.optLong("createdAtEpochMs", now);
        long updatedAt = insp.optLong("updatedAtEpochMs", now);
        Long completedAt = insp.isNull("completedAtEpochMs")
                ? null
                : insp.optLong("completedAtEpochMs");

        InspectionEntity existing = db.inspectionDao().getByIdSync(inspectionId);
        if (existing == null) {
            db.inspectionDao().insert(new InspectionEntity(
                    inspectionId,
                    label,
                    null,
                    null,
                    null,
                    status,
                    consent,
                    consentTs,
                    connSummary,
                    notes,
                    createdAt,
                    updatedAt,
                    completedAt
            ));
        } else {
            existing.deviceLabel = label;
            existing.status = status;
            existing.consentGranted = consent;
            existing.consentTimestampMs = consentTs;
            existing.connectionSummary = connSummary;
            existing.notes = notes;
            existing.updatedAtMs = updatedAt;
            existing.completedAtMs = completedAt;
            db.inspectionDao().update(existing);
        }

        Map<String, DiagnosticTestEntity> catalogById = new HashMap<>();
        for (DiagnosticTestEntity cat : db.diagnosticTestDao().getAllSync()) {
            catalogById.put(cat.id, cat);
        }

        JSONArray resultsArr = root.optJSONArray("results");
        if (resultsArr != null) {
            for (int i = 0; i < resultsArr.length(); i++) {
                JSONObject r = resultsArr.getJSONObject(i);
                String testId = r.optString("testId", "").trim();
                DiagnosticTestEntity cat = catalogById.get(testId);
                if (cat == null) {
                    continue;
                }
                TestCategory category = parseCategory(r.optString("category", ""), cat.category);
                TestStatus tStatus = parseStatus(r.optString("status", ""));
                TestMethod method = parseMethod(r.optString("testMethod", ""), cat.defaultMethod);

                TestResultEntity existingRes = db.testResultDao().getByInspectionAndTestSync(inspectionId, testId);
                String resId = existingRes != null ? existingRes.id : UuidGenerator.newId();
                db.testResultDao().upsert(new TestResultEntity(
                        resId,
                        inspectionId,
                        testId,
                        category,
                        r.optString("testName", cat.name),
                        tStatus,
                        method,
                        r.optString("expectedValue", ""),
                        r.optString("actualValue", ""),
                        r.optString("technicianNotes", ""),
                        r.optString("errorInfo", ""),
                        r.optString("evidenceReference", ""),
                        r.optLong("timestampEpochMs", now)
                ));
            }
        }

        List<AuditEventEntity> currentAudits = db.auditEventDao().getForInspectionSync(inspectionId);
        Set<String> seenAuditIds = new HashSet<>();
        for (AuditEventEntity ae : currentAudits) {
            seenAuditIds.add(ae.id);
        }
        JSONArray auditsArr = root.optJSONArray("auditEvents");
        if (auditsArr != null) {
            for (int i = 0; i < auditsArr.length(); i++) {
                JSONObject a = auditsArr.getJSONObject(i);
                String aid = a.optString("id", "").trim();
                if (aid.isEmpty() || seenAuditIds.contains(aid)) {
                    continue;
                }
                seenAuditIds.add(aid);
                db.auditEventDao().insert(new AuditEventEntity(
                        aid,
                        inspectionId,
                        a.optString("eventType", "PC_SYNC_EVENT"),
                        a.optString("summary", ""),
                        a.optLong("timestampEpochMs", now)
                ));
            }
        }

        JSONObject ctrl = root.optJSONObject("controller");
        String origin = ctrl != null ? ctrl.optString("platform", "WINDOWS") : "WINDOWS";
        db.auditEventDao().insert(new AuditEventEntity(
                UuidGenerator.newId(),
                inspectionId,
                "PC_SYNC_IMPORTED",
                "Imported/updated session from " + origin + " via offline LAN bridge.",
                now
        ));

        return inspectionId;
    }

    private static TestCategory parseCategory(String raw, TestCategory fallback) {
        try {
            return TestCategory.valueOf(raw);
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }

    private static TestStatus parseStatus(String raw) {
        try {
            return TestStatus.valueOf(raw);
        } catch (IllegalArgumentException ignored) {
            return TestStatus.NOT_TESTED;
        }
    }

    private static TestMethod parseMethod(String raw, TestMethod fallback) {
        try {
            return TestMethod.valueOf(raw);
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }
}
