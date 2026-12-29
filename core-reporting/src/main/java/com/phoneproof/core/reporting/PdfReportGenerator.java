package com.phoneproof.core.reporting;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.zxing.WriterException;
import com.phoneproof.core.database.PhoneProofDatabase;
import com.phoneproof.core.database.entity.AuditEventEntity;
import com.phoneproof.core.database.entity.InspectionEntity;
import com.phoneproof.core.database.entity.ReportEntity;
import com.phoneproof.core.database.entity.ShopSettingsEntity;
import com.phoneproof.core.database.entity.TestResultEntity;
import com.phoneproof.core.model.TestStatus;
import com.phoneproof.core.model.UuidGenerator;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Generates offline, multi-page A4 inspection PDF reports using Android's PdfDocument API,
 * embeds a ZXing QR verification code, signs canonical content via AndroidKeyStore ECDSA P-256,
 * and persists metadata in Room's `reports` table.
 */
public final class PdfReportGenerator {
    private static final int PAGE_WIDTH = 595;  // A4 pt (72 dpi)
    private static final int PAGE_HEIGHT = 842; // A4 pt (72 dpi)
    private static final int MARGIN = 36;
    private static final int CONTENT_WIDTH = PAGE_WIDTH - (MARGIN * 2);
    private static final int FOOTER_Y = PAGE_HEIGHT - 28;

    private static final SimpleDateFormat DATE_FMT =
            new SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault());

    public static final class GeneratedReport {
        private final ReportEntity entity;
        private final File pdfFile;
        private final String verificationPayload;
        private final String signatureFingerprint;

        public GeneratedReport(
                ReportEntity entity,
                File pdfFile,
                String verificationPayload,
                String signatureFingerprint
        ) {
            this.entity = entity;
            this.pdfFile = pdfFile;
            this.verificationPayload = verificationPayload;
            this.signatureFingerprint = signatureFingerprint;
        }

        public ReportEntity getEntity() {
            return entity;
        }

        public File getPdfFile() {
            return pdfFile;
        }

        public String getVerificationPayload() {
            return verificationPayload;
        }

        public String getSignatureFingerprint() {
            return signatureFingerprint;
        }
    }

    private PdfReportGenerator() {
    }

    public static GeneratedReport generateAndSave(
            @NonNull Context context,
            @NonNull PhoneProofDatabase db,
            @NonNull String inspectionId,
            @Nullable String batterySummaryLine
    ) throws IOException {
        InspectionEntity session = db.inspectionDao().getByIdSync(inspectionId);
        if (session == null) {
            throw new IOException("Inspection session not found: " + inspectionId);
        }
        ShopSettingsEntity shop = db.shopSettingsDao().getByIdSync(ShopSettingsEntity.DEFAULT_ID);
        List<TestResultEntity> results = db.testResultDao().getForInspectionSync(inspectionId);

        long now = System.currentTimeMillis();
        String reportId = UuidGenerator.newId();
        String verificationId = "PP-" + inspectionId.substring(0, 8).toUpperCase(Locale.ROOT)
                + "-" + Long.toString(now % 1_000_000L, 36).toUpperCase(Locale.ROOT);

        // Compute canonical digest & optional Keystore signature before rendering QR
        String canonicalPayload = buildCanonicalDigestSource(session, results, verificationId, now);
        byte[] canonicalBytes = canonicalPayload.getBytes(StandardCharsets.UTF_8);
        String canonicalSha256 = ReportSigner.sha256Hex(canonicalBytes);

        boolean signedLocally = false;
        String sigAlgorithm = "NONE";
        String sigFingerprint = "Unavailable";
        String sigPreview = "";
        try {
            ReportSigner.SignatureResult sig = ReportSigner.sign(canonicalBytes);
            signedLocally = true;
            sigAlgorithm = sig.getAlgorithm();
            sigFingerprint = sig.getKeyFingerprint();
            sigPreview = sig.getSignatureBase64().length() > 36
                    ? sig.getSignatureBase64().substring(0, 36) + "…"
                    : sig.getSignatureBase64();
        } catch (GeneralSecurityException | IOException ignored) {
            signedLocally = false;
        }

        String qrPayload = QrCodeRenderer.buildVerificationPayload(verificationId, canonicalSha256);
        Bitmap qrBitmap = null;
        try {
            qrBitmap = QrCodeRenderer.renderBitmap(qrPayload, 160);
        } catch (WriterException ignored) {
            // Render fallback text verification ID if QR encoding fails
        }

        PdfDocument pdf = new PdfDocument();
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        int pageNum = 1;
        PdfDocument.Page page = pdf.startPage(new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create());
        Canvas canvas = page.getCanvas();
        int y = MARGIN;

        // Top header banner
        paint.setColor(Color.rgb(15, 23, 42));
        canvas.drawRect(0, 0, PAGE_WIDTH, 88, paint);

        paint.setColor(Color.rgb(45, 212, 191));
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paint.setTextSize(20);
        canvas.drawText("PhoneProof", MARGIN, 38, paint);

        paint.setColor(Color.WHITE);
        paint.setTextSize(11);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
        String shopName = (shop != null && !shop.shopName.isEmpty()) ? shop.shopName : "PhoneProof Inspection Desk";
        canvas.drawText(shopName, MARGIN, 56, paint);
        if (shop != null && (!shop.shopAddress.isEmpty() || !shop.shopPhone.isEmpty())) {
            String contact = (shop.shopAddress + "  " + shop.shopPhone).trim();
            canvas.drawText(truncate(contact, 75), MARGIN, 72, paint);
        }

        paint.setTextAlign(Paint.Align.RIGHT);
        paint.setColor(Color.rgb(148, 163, 184));
        paint.setTextSize(9);
        canvas.drawText("INSPECTION REPORT", PAGE_WIDTH - MARGIN, 36, paint);
        canvas.drawText("ID: " + verificationId, PAGE_WIDTH - MARGIN, 52, paint);
        canvas.drawText(formatDate(now), PAGE_WIDTH - MARGIN, 68, paint);
        paint.setTextAlign(Paint.Align.LEFT);

        y = 112;

        // Session summary box
        paint.setColor(Color.rgb(241, 245, 249));
        canvas.drawRoundRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 76, 8, 8, paint);
        paint.setColor(Color.rgb(15, 23, 42));
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paint.setTextSize(13);
        canvas.drawText("Device: " + truncate(session.deviceLabel, 55), MARGIN + 12, y + 22, paint);

        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
        paint.setTextSize(9.5f);
        paint.setColor(Color.rgb(51, 65, 85));
        canvas.drawText("Session UUID: " + session.id, MARGIN + 12, y + 39, paint);
        canvas.drawText("Status: " + session.status.getDisplayLabel()
                + "   •   Owner Consent: " + (session.consentGranted ? "Recorded" : "Not Recorded"), MARGIN + 12, y + 53, paint);
        String linkText = "Link: " + truncate(session.connectionSummary, 72);
        canvas.drawText(linkText, MARGIN + 12, y + 67, paint);
        y += 92;

        // Summary counts
        int pass = 0, warn = 0, fail = 0, unavail = 0, pending = 0;
        for (TestResultEntity r : results) {
            switch (r.status) {
                case PASS: pass++; break;
                case WARNING: warn++; break;
                case FAIL: fail++; break;
                case UNAVAILABLE: unavail++; break;
                default: pending++; break;
            }
        }
        paint.setColor(Color.rgb(15, 23, 42));
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paint.setTextSize(10.5f);
        canvas.drawText("Summary:  PASS " + pass + "   |   WARNING " + warn + "   |   FAIL " + fail
                + "   |   UNAVAILABLE " + unavail + "   |   NOT TESTED " + pending, MARGIN, y, paint);
        y += 18;

        if (batterySummaryLine != null && !batterySummaryLine.trim().isEmpty()) {
            paint.setColor(Color.rgb(13, 148, 136));
            paint.setTextSize(9.5f);
            canvas.drawText("Battery: " + truncate(batterySummaryLine, 88), MARGIN, y, paint);
            y += 18;
        }

        // Table header
        y = drawTableHeader(canvas, paint, y);

        // Diagnostic rows with safe pagination
        for (TestResultEntity r : results) {
            if (y > FOOTER_Y - 40) {
                drawPageFooter(canvas, paint, pageNum, verificationId);
                pdf.finishPage(page);
                pageNum++;
                page = pdf.startPage(new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create());
                canvas = page.getCanvas();
                y = MARGIN;
                y = drawTableHeader(canvas, paint, y);
            }

            paint.setColor(colorForStatus(r.status));
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            paint.setTextSize(8.2f);
            canvas.drawText(r.status.name(), MARGIN, y, paint);

            paint.setColor(Color.rgb(15, 23, 42));
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
            canvas.drawText(truncate(r.testName, 36), MARGIN + 74, y, paint);

            paint.setColor(Color.rgb(71, 85, 105));
            canvas.drawText(truncate(r.testMethod.getDisplayLabel(), 18), MARGIN + 275, y, paint);

            String obs = !r.actualValue.isEmpty() ? r.actualValue : (!r.technicianNotes.isEmpty() ? r.technicianNotes : r.errorInfo);
            canvas.drawText(truncate(obs.replace('\n', ' '), 30), MARGIN + 380, y, paint);

            y += 13;
            paint.setColor(Color.rgb(226, 232, 240));
            canvas.drawLine(MARGIN, y - 9, PAGE_WIDTH - MARGIN, y - 9, paint);
            y += 3;
        }

        // Disclaimer + Verification block (new page if tight)
        if (y > FOOTER_Y - 170) {
            drawPageFooter(canvas, paint, pageNum, verificationId);
            pdf.finishPage(page);
            pageNum++;
            page = pdf.startPage(new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create());
            canvas = page.getCanvas();
            y = MARGIN;
        }

        y += 14;
        String disclaimer = (shop != null && !shop.reportDisclaimer.isEmpty())
                ? shop.reportDisclaimer
                : "This report reflects read-only USB checks and technician observations at the time of inspection. It does not certify hidden internal hardware condition or device authenticity.";
        paint.setColor(Color.rgb(100, 116, 139));
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.ITALIC));
        paint.setTextSize(8.2f);
        canvas.drawText("Limitations:", MARGIN, y, paint);
        y += 12;
        y = drawWrappedText(canvas, paint, disclaimer, MARGIN, y, CONTENT_WIDTH, 11);

        y += 14;
        paint.setColor(Color.rgb(241, 245, 249));
        canvas.drawRoundRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 106, 8, 8, paint);

        if (qrBitmap != null) {
            canvas.drawBitmap(qrBitmap, MARGIN + 10, y + 10, null);
        }
        int textX = MARGIN + (qrBitmap != null ? 100 : 14);
        paint.setColor(Color.rgb(15, 23, 42));
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paint.setTextSize(10);
        canvas.drawText("Offline Report Integrity Verification", textX, y + 24, paint);

        paint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL));
        paint.setTextSize(7.5f);
        paint.setColor(Color.rgb(51, 65, 85));
        canvas.drawText("Verify ID : " + verificationId, textX, y + 40, paint);
        canvas.drawText("SHA-256   : " + canonicalSha256.substring(0, 32) + "…", textX, y + 54, paint);
        canvas.drawText("Signature : " + (signedLocally ? sigAlgorithm + " (" + sigFingerprint + ")" : "Not signed"), textX, y + 68, paint);
        if (signedLocally) {
            canvas.drawText("Sig Bytes : " + sigPreview, textX, y + 82, paint);
        }
        canvas.drawText("QR Data   : " + truncate(qrPayload, 44), textX, y + 96, paint);

        drawPageFooter(canvas, paint, pageNum, verificationId);
        pdf.finishPage(page);

        File reportDir = new File(context.getApplicationContext().getNoBackupFilesDir(), "reports");
        if (!reportDir.exists() && !reportDir.mkdirs()) {
            pdf.close();
            throw new IOException("Could not create local reports directory.");
        }
        String shortId = inspectionId.length() >= 8 ? inspectionId.substring(0, 8) : inspectionId;
        File pdfFile = new File(reportDir, "PhoneProof-" + shortId + "-" + now + ".pdf");
        try (FileOutputStream fos = new FileOutputStream(pdfFile)) {
            pdf.writeTo(fos);
            fos.flush();
        } finally {
            pdf.close();
            if (qrBitmap != null) {
                qrBitmap.recycle();
            }
        }

        // Compute file SHA-256 for local file tamper detection
        String fileSha256 = ReportSigner.sha256Hex(readFileBytes(pdfFile));

        ReportEntity entity = new ReportEntity(
                reportId,
                inspectionId,
                verificationId,
                pdfFile.getAbsolutePath(),
                fileSha256,
                signedLocally,
                now
        );
        db.reportDao().insert(entity);
        db.auditEventDao().insert(new AuditEventEntity(
                UuidGenerator.newId(),
                inspectionId,
                "PDF_REPORT_GENERATED",
                "Generated PDF report " + verificationId + " (signed=" + signedLocally + ").",
                now
        ));

        return new GeneratedReport(entity, pdfFile, qrPayload, sigFingerprint);
    }

    public static boolean verifyPdfFileIntegrity(ReportEntity report) {
        if (report == null) {
            return false;
        }
        File f = new File(report.filePath);
        if (!f.exists() || !f.isFile()) {
            return false;
        }
        try {
            String actualHash = ReportSigner.sha256Hex(readFileBytes(f));
            return actualHash.equalsIgnoreCase(report.sha256Hash);
        } catch (IOException ex) {
            return false;
        }
    }

    private static int drawTableHeader(Canvas canvas, Paint paint, int y) {
        paint.setColor(Color.rgb(30, 41, 59));
        canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 18, paint);
        paint.setColor(Color.WHITE);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paint.setTextSize(8.5f);
        canvas.drawText("STATUS", MARGIN + 4, y + 12, paint);
        canvas.drawText("DIAGNOSTIC CHECK", MARGIN + 74, y + 12, paint);
        canvas.drawText("METHOD", MARGIN + 275, y + 12, paint);
        canvas.drawText("OBSERVED / NOTE", MARGIN + 380, y + 12, paint);
        return y + 32;
    }

    private static void drawPageFooter(Canvas canvas, Paint paint, int pageNum, String verificationId) {
        paint.setColor(Color.rgb(148, 163, 184));
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
        paint.setTextSize(8);
        canvas.drawText("PhoneProof Offline Diagnostic Report  •  " + verificationId, MARGIN, FOOTER_Y, paint);
        paint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText("Page " + pageNum, PAGE_WIDTH - MARGIN, FOOTER_Y, paint);
        paint.setTextAlign(Paint.Align.LEFT);
    }

    private static int drawWrappedText(Canvas canvas, Paint paint, String text, int x, int y, int maxWidth, int lineHeight) {
        String[] words = text.split("\\s+");
        StringBuilder line = new StringBuilder();
        for (String word : words) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (paint.measureText(candidate) > maxWidth && line.length() > 0) {
                canvas.drawText(line.toString(), x, y, paint);
                y += lineHeight;
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(candidate);
            }
        }
        if (line.length() > 0) {
            canvas.drawText(line.toString(), x, y, paint);
            y += lineHeight;
        }
        return y;
    }

    private static int colorForStatus(TestStatus status) {
        switch (status) {
            case PASS: return Color.rgb(22, 163, 74);
            case FAIL: return Color.rgb(220, 38, 38);
            case WARNING: return Color.rgb(217, 119, 6);
            default: return Color.rgb(100, 116, 139);
        }
    }

    private static String buildCanonicalDigestSource(
            InspectionEntity session,
            List<TestResultEntity> results,
            String verificationId,
            long timestampMs
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append("v1|").append(verificationId).append('|').append(session.id)
                .append('|').append(session.status.name())
                .append('|').append(timestampMs).append('\n');
        for (TestResultEntity r : results) {
            sb.append(r.testId).append('=').append(r.status.name())
                    .append(':').append(r.testMethod.name())
                    .append(':').append(r.actualValue.replace('\n', ' '))
                    .append('\n');
        }
        return sb.toString();
    }

    private static byte[] readFileBytes(File file) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (FileInputStream fis = new FileInputStream(file)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = fis.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
        }
        return out.toByteArray();
    }

    private static String formatDate(long epochMs) {
        synchronized (DATE_FMT) {
            return DATE_FMT.format(new Date(epochMs));
        }
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
