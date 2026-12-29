package com.phoneproof.app;

import androidx.annotation.NonNull;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Immutable snapshot of the one-tap All-in-One diagnostic sweep report displayed to the technician
 * and copyable as plain text for rapid hardware troubleshooting.
 */
public final class FullSweepReport {
    private final boolean running;
    private final boolean completed;
    private final int errorCount;
    private final int warningCount;
    private final int passCount;
    private final String headline;
    private final List<String> lines;
    private final String controllerInfo;
    private final String rawUsbLog;
    private final long updatedAtMs;

    public FullSweepReport(
            boolean running,
            boolean completed,
            int passCount,
            int warningCount,
            int errorCount,
            @NonNull String headline,
            @NonNull List<String> lines,
            @NonNull String controllerInfo,
            @NonNull String rawUsbLog,
            long updatedAtMs
    ) {
        this.running = running;
        this.completed = completed;
        this.passCount = passCount;
        this.warningCount = warningCount;
        this.errorCount = errorCount;
        this.headline = headline;
        this.lines = Collections.unmodifiableList(new ArrayList<>(lines));
        this.controllerInfo = controllerInfo;
        this.rawUsbLog = rawUsbLog;
        this.updatedAtMs = updatedAtMs;
    }

    public boolean isRunning() {
        return running;
    }

    public boolean isCompleted() {
        return completed;
    }

    public int getPassCount() {
        return passCount;
    }

    public int getWarningCount() {
        return warningCount;
    }

    public int getErrorCount() {
        return errorCount;
    }

    public String getHeadline() {
        return headline;
    }

    public List<String> getLines() {
        return lines;
    }

    public String getFormattedReport() {
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        StringBuilder sb = new StringBuilder();
        sb.append("=== PhoneProof Full Diagnostic Sweep ===\n");
        sb.append("Time: ").append(fmt.format(new Date(updatedAtMs))).append('\n');
        sb.append("Controller: ").append(controllerInfo).append('\n');
        sb.append("Status: ").append(headline).append('\n');
        sb.append("Summary: PASS=").append(passCount)
                .append("  WARN=").append(warningCount)
                .append("  FAIL=").append(errorCount).append("\n\n");
        for (String line : lines) {
            sb.append(line).append('\n');
        }
        if (!rawUsbLog.isEmpty()) {
            sb.append("\n--- Raw USB Probe Log ---\n");
            sb.append(rawUsbLog).append('\n');
        }
        return sb.toString().trim();
    }
}
