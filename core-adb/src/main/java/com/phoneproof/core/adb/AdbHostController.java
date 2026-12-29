package com.phoneproof.core.adb;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.phoneproof.core.adb.crypto.AdbKeyManager;
import com.phoneproof.core.adb.model.AdbCommandResult;
import com.phoneproof.core.adb.model.AdbDiagnosticSnapshot;
import com.phoneproof.core.adb.model.AdbException;
import com.phoneproof.core.adb.model.AdbSessionState;
import com.phoneproof.core.adb.parser.BatteryHealthParser;
import com.phoneproof.core.adb.parser.BatteryHealthReport;
import com.phoneproof.core.adb.parser.ConnectivityAndSensorParser;
import com.phoneproof.core.adb.parser.DeviceInfoParser;
import com.phoneproof.core.adb.protocol.AdbProtocolSession;
import com.phoneproof.core.adb.transport.UsbBulkAdbTransport;
import com.phoneproof.core.model.AdbCommandAllowlist;
import com.phoneproof.core.usb.UsbClaimedChannel;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Single-executor ADB Host orchestrator for Phase 3.
 * Performs RSA authorization over a claimed USB interface and executes ONLY
 * strictly allowlisted read-only telemetry commands (including Battery Health).
 */
public final class AdbHostController {
    private static final int IO_TIMEOUT_MS = 5_000;
    private static final int OWNER_APPROVAL_TIMEOUT_MS = 45_000;

    public interface EventLogger {
        void onAdbEvent(String eventType, String summary);
    }

    public static final class Status {
        private final AdbSessionState state;
        private final String message;
        private final String keyFingerprint;
        private final long updatedAtMs;

        public Status(AdbSessionState state, String message, String keyFingerprint, long updatedAtMs) {
            this.state = state;
            this.message = message == null ? "" : message;
            this.keyFingerprint = keyFingerprint == null ? "" : keyFingerprint;
            this.updatedAtMs = updatedAtMs;
        }

        public AdbSessionState getState() {
            return state;
        }

        public String getMessage() {
            return message;
        }

        public String getKeyFingerprint() {
            return keyFingerprint;
        }

        public long getUpdatedAtMs() {
            return updatedAtMs;
        }
    }

    private final AdbKeyManager keyManager;
    private final ExecutorService executor;
    @Nullable
    private final EventLogger logger;
    private final MutableLiveData<Status> statusLiveData = new MutableLiveData<>();
    private final MutableLiveData<AdbDiagnosticSnapshot> snapshotLiveData = new MutableLiveData<>();
    @Nullable
    private volatile AdbProtocolSession activeSession;

    public AdbHostController(@NonNull Context context, @Nullable EventLogger logger) {
        this.keyManager = new AdbKeyManager(context.getApplicationContext());
        this.logger = logger;
        this.executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "phoneproof-adb-host");
            t.setDaemon(true);
            return t;
        });
        statusLiveData.setValue(new Status(
                AdbSessionState.DISCONNECTED,
                "Claim an ADB USB interface first, then tap Connect ADB & Read Telemetry.",
                "",
                System.currentTimeMillis()
        ));
    }

    public LiveData<Status> observeStatus() {
        return statusLiveData;
    }

    public LiveData<AdbDiagnosticSnapshot> observeLatestSnapshot() {
        return snapshotLiveData;
    }

    public void connectAndCollectTelemetry(@Nullable UsbClaimedChannel channel) {
        if (channel == null) {
            postStatus(AdbSessionState.DISCONNECTED,
                    "No claimed USB ADB interface is available. Complete Phase 2 Interface Claim first.", "");
            return;
        }
        executor.execute(() -> {
            disconnectInternal();
            String fingerprint = "";
            try {
                keyManager.ensureLoaded();
                fingerprint = keyManager.getFingerprint();
                String finalFp = fingerprint;

                UsbBulkAdbTransport transport = new UsbBulkAdbTransport(
                        channel.getConnection(), channel.getBulkIn(), channel.getBulkOut());
                AdbProtocolSession session = new AdbProtocolSession(
                        transport,
                        keyManager,
                        (state, detail) -> postStatus(state, detail, finalFp)
                );
                activeSession = session;

                logEvent("ADB_CONNECT_STARTED", "Starting ADB handshake (key=" + shortFp(finalFp) + ").");
                session.connect(IO_TIMEOUT_MS, OWNER_APPROVAL_TIMEOUT_MS);
                logEvent("ADB_AUTHORIZED", "ADB owner authorization succeeded.");

                postStatus(AdbSessionState.READING_TELEMETRY,
                        "Reading allowlisted device identity and battery health...", finalFp);

                java.util.List<String> cmdErrors = new java.util.ArrayList<>();
                String manufacturer = clean(session, AdbCommandAllowlist.Operation.GET_MANUFACTURER, cmdErrors);
                String model = clean(session, AdbCommandAllowlist.Operation.GET_MODEL, cmdErrors);
                String codename = clean(session, AdbCommandAllowlist.Operation.GET_DEVICE_CODENAME, cmdErrors);
                String release = clean(session, AdbCommandAllowlist.Operation.GET_ANDROID_RELEASE, cmdErrors);
                String sdk = clean(session, AdbCommandAllowlist.Operation.GET_SDK_LEVEL, cmdErrors);
                String build = clean(session, AdbCommandAllowlist.Operation.GET_BUILD_DISPLAY, cmdErrors);
                String patch = clean(session, AdbCommandAllowlist.Operation.GET_SECURITY_PATCH, cmdErrors);
                String abi = clean(session, AdbCommandAllowlist.Operation.GET_CPU_ABI, cmdErrors);

                String memRaw = raw(session, AdbCommandAllowlist.Operation.GET_MEMINFO, cmdErrors);
                String dfRaw = raw(session, AdbCommandAllowlist.Operation.GET_STORAGE_DATA, cmdErrors);
                String wmSizeRaw = raw(session, AdbCommandAllowlist.Operation.GET_DISPLAY_SIZE, cmdErrors);
                String wmDensityRaw = raw(session, AdbCommandAllowlist.Operation.GET_DISPLAY_DENSITY, cmdErrors);

                String batRaw = raw(session, AdbCommandAllowlist.Operation.GET_BATTERY_DUMP, cmdErrors);
                String batPropsRaw = raw(session, AdbCommandAllowlist.Operation.GET_BATTERY_HEALTH_LIMITATIONS, cmdErrors);
                String sensorRaw = raw(session, AdbCommandAllowlist.Operation.GET_SENSOR_SERVICE_LIST, cmdErrors);
                String wifiRaw = raw(session, AdbCommandAllowlist.Operation.GET_WIFI_STATUS, cmdErrors);
                String btRaw = raw(session, AdbCommandAllowlist.Operation.GET_BLUETOOTH_STATUS, cmdErrors);

                long now = System.currentTimeMillis();
                BatteryHealthReport battery = BatteryHealthParser.parse(batRaw, batPropsRaw, now);
                ConnectivityAndSensorParser.SensorSummary sensors =
                        ConnectivityAndSensorParser.parseSensors(sensorRaw);
                ConnectivityAndSensorParser.RadioStatus radios =
                        ConnectivityAndSensorParser.parseRadios(wifiRaw, btRaw);

                AdbDiagnosticSnapshot snapshot = new AdbDiagnosticSnapshot(
                        session.getDeviceBanner(),
                        finalFp,
                        manufacturer,
                        model,
                        codename,
                        release,
                        sdk,
                        build,
                        patch,
                        abi,
                        DeviceInfoParser.parseMemInfoSummary(memRaw),
                        DeviceInfoParser.parseStorageDataSummary(dfRaw),
                        DeviceInfoParser.parseWmValue(wmSizeRaw),
                        DeviceInfoParser.parseWmValue(wmDensityRaw),
                        battery,
                        sensors,
                        radios,
                        now,
                        cmdErrors
                );
                snapshotLiveData.postValue(snapshot);
                logEvent("ADB_TELEMETRY_READ", "Read-only device & battery health snapshot collected (cmdErrors="
                        + cmdErrors.size() + ").");
                postStatus(AdbSessionState.AUTHORIZED,
                        "Telemetry collected (" + (model.isEmpty() ? "Android device" : model)
                                + (cmdErrors.isEmpty() ? "" : ", " + cmdErrors.size() + " cmd error(s)")
                                + "). " + battery.toCompactSummary(),
                        finalFp);
            } catch (AdbException ex) {
                logEvent("ADB_ERROR", ex.getStateHint().name() + ": " + ex.getMessage());
                postStatus(ex.getStateHint(), ex.getMessage(), fingerprint);
                disconnectInternal();
            } catch (IOException | RuntimeException ex) {
                String msg = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
                logEvent("ADB_ERROR", msg);
                postStatus(AdbSessionState.ERROR, msg, fingerprint);
                disconnectInternal();
            }
        });
    }

    public void disconnect() {
        executor.execute(() -> {
            disconnectInternal();
            postStatus(AdbSessionState.DISCONNECTED, "ADB session closed.", "");
        });
    }

    private void disconnectInternal() {
        AdbProtocolSession session = activeSession;
        activeSession = null;
        if (session != null) {
            session.close();
        }
    }

    private String clean(AdbProtocolSession session, AdbCommandAllowlist.Operation op,
                         java.util.List<String> cmdErrors) {
        return DeviceInfoParser.cleanProp(raw(session, op, cmdErrors));
    }

    private String raw(AdbProtocolSession session, AdbCommandAllowlist.Operation op,
                       java.util.List<String> cmdErrors) {
        try {
            AdbCommandResult res = session.executeAllowlisted(op, IO_TIMEOUT_MS);
            if (!res.isSuccess()) {
                String err = op.name() + ": " + res.getErrorMessage();
                cmdErrors.add(err);
                logEvent("ADB_CMD_ERROR", err);
                return "";
            }
            return res.getOutput();
        } catch (AdbException ex) {
            String err = op.name() + ": " + ex.getMessage();
            cmdErrors.add(err);
            logEvent("ADB_CMD_ERROR", err);
            return "";
        }
    }

    private void postStatus(AdbSessionState state, String message, String fp) {
        statusLiveData.postValue(new Status(state, message, fp, System.currentTimeMillis()));
    }

    private void logEvent(String type, String summary) {
        if (logger != null) {
            try {
                logger.onAdbEvent(type, summary);
            } catch (RuntimeException ignored) {
                // Never crash ADB flow due to logging
            }
        }
    }

    private static String shortFp(String fp) {
        return fp.length() > 17 ? fp.substring(0, 17) + "..." : fp;
    }
}
