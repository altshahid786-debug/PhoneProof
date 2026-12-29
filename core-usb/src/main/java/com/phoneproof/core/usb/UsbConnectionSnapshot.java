package com.phoneproof.core.usb;

import com.phoneproof.core.model.UsbConnectionState;
import com.phoneproof.core.model.UsbErrorCode;

import java.util.Collections;
import java.util.List;

/**
 * Immutable UI-ready state snapshot emitted by UsbConnectionEngine.
 */
public final class UsbConnectionSnapshot {
    private final boolean hostSupported;
    private final String hostSupportDetail;
    private final UsbConnectionState state;
    private final UsbErrorCode errorCode;
    private final String statusMessage;
    private final List<UsbDeviceReport> detectedDevices;
    private final UsbDeviceReport activeDevice;
    private final boolean interfaceClaimVerified;
    private final String claimDetail;
    private final long updatedAtMs;
    private final int accessoryCount;
    private final String rawProbeSummary;
    private final List<String> diagnosticLog;

    public UsbConnectionSnapshot(
            boolean hostSupported,
            String hostSupportDetail,
            UsbConnectionState state,
            UsbErrorCode errorCode,
            String statusMessage,
            List<UsbDeviceReport> detectedDevices,
            UsbDeviceReport activeDevice,
            boolean interfaceClaimVerified,
            String claimDetail,
            long updatedAtMs
    ) {
        this(hostSupported, hostSupportDetail, state, errorCode, statusMessage,
                detectedDevices, activeDevice, interfaceClaimVerified, claimDetail,
                updatedAtMs, 0, "", Collections.emptyList());
    }

    public UsbConnectionSnapshot(
            boolean hostSupported,
            String hostSupportDetail,
            UsbConnectionState state,
            UsbErrorCode errorCode,
            String statusMessage,
            List<UsbDeviceReport> detectedDevices,
            UsbDeviceReport activeDevice,
            boolean interfaceClaimVerified,
            String claimDetail,
            long updatedAtMs,
            int accessoryCount,
            String rawProbeSummary,
            List<String> diagnosticLog
    ) {
        this.hostSupported = hostSupported;
        this.hostSupportDetail = hostSupportDetail == null ? "" : hostSupportDetail;
        this.state = state;
        this.errorCode = errorCode;
        this.statusMessage = statusMessage == null ? "" : statusMessage;
        this.detectedDevices = detectedDevices == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(detectedDevices);
        this.activeDevice = activeDevice;
        this.interfaceClaimVerified = interfaceClaimVerified;
        this.claimDetail = claimDetail == null ? "" : claimDetail;
        this.updatedAtMs = updatedAtMs;
        this.accessoryCount = accessoryCount;
        this.rawProbeSummary = rawProbeSummary == null ? "" : rawProbeSummary;
        this.diagnosticLog = diagnosticLog == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(diagnosticLog);
    }

    public boolean isHostSupported() {
        return hostSupported;
    }

    public String getHostSupportDetail() {
        return hostSupportDetail;
    }

    public UsbConnectionState getState() {
        return state;
    }

    public UsbErrorCode getErrorCode() {
        return errorCode;
    }

    public String getStatusMessage() {
        return statusMessage;
    }

    public List<UsbDeviceReport> getDetectedDevices() {
        return detectedDevices;
    }

    public UsbDeviceReport getActiveDevice() {
        return activeDevice;
    }

    public boolean isInterfaceClaimVerified() {
        return interfaceClaimVerified;
    }

    public String getClaimDetail() {
        return claimDetail;
    }

    public long getUpdatedAtMs() {
        return updatedAtMs;
    }

    public int getAccessoryCount() {
        return accessoryCount;
    }

    public String getRawProbeSummary() {
        return rawProbeSummary;
    }

    public List<String> getDiagnosticLog() {
        return diagnosticLog;
    }
}
