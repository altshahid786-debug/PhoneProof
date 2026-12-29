package com.phoneproof.core.adb.protocol;

import com.phoneproof.core.adb.model.AdbCommandResult;
import com.phoneproof.core.adb.model.AdbException;
import com.phoneproof.core.adb.model.AdbSessionState;
import com.phoneproof.core.model.AdbCommandAllowlist;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Pure Java implementation of the AOSP ADB host session state machine:
 * CNXN -> AUTH(TOKEN) -> AUTH(SIGNATURE) -> optional AUTH(RSAPUBLICKEY) -> CNXN
 * followed by single-stream OPEN/OKAY/WRTE/CLSE execution of strictly allowlisted read-only commands.
 */
public final class AdbProtocolSession implements Closeable {

    public interface KeySigner {
        byte[] signToken(byte[] twentyByteToken) throws IOException;

        byte[] getEncodedPublicKeyPayload();
    }

    public interface StateListener {
        void onStateChanged(AdbSessionState state, String detail);
    }

    private final AdbTransport transport;
    private final KeySigner keySigner;
    private final StateListener stateListener;
    private final AtomicInteger localIdSeq = new AtomicInteger(1);

    private boolean authorized = false;
    private boolean useLegacyChecksum = false;
    private int remoteMaxData = AdbConstants.MAX_INITIAL_PAYLOAD;
    private String deviceBanner = "";

    public AdbProtocolSession(
            AdbTransport transport,
            KeySigner keySigner,
            StateListener stateListener
    ) {
        this.transport = transport;
        this.keySigner = keySigner;
        this.stateListener = stateListener;
    }

    public boolean isAuthorized() {
        return authorized && transport.isOpen();
    }

    public String getDeviceBanner() {
        return deviceBanner;
    }

    public int getRemoteMaxData() {
        return remoteMaxData;
    }

    /**
     * Performs CNXN + RSA AUTH handshake. Prompts the target phone owner once if key is untrusted.
     */
    public void connect(int ioTimeoutMs, int ownerApprovalTimeoutMs) throws AdbException {
        notifyState(AdbSessionState.CONNECTING, "Sending ADB CNXN handshake...");
        try {
            byte[] bannerBytes = (AdbConstants.HOST_BANNER + "\0").getBytes(StandardCharsets.US_ASCII);
            AdbMessage cnxn = new AdbMessage(
                    AdbConstants.A_CNXN,
                    AdbConstants.A_VERSION_SKIP_CHECKSUM,
                    AdbConstants.MAX_ADVERTISED_DATA,
                    bannerBytes
            );
            // Send with checksum populated for compatibility with both legacy and modern adbd
            transport.writeAll(cnxn.encode(true), ioTimeoutMs);

            boolean signatureSent = false;
            boolean publicKeySent = false;

            while (true) {
                int readTimeout = publicKeySent ? ownerApprovalTimeoutMs : ioTimeoutMs;
                AdbMessage msg = AdbMessage.readFrom(
                        transport,
                        readTimeout,
                        AdbConstants.MAX_ACCEPTED_PAYLOAD,
                        false // Negotiate version before enforcing legacy checksum
                );

                int cmd = msg.getCommand();
                if (cmd == AdbConstants.A_CNXN) {
                    int remoteVersion = msg.getArg0();
                    useLegacyChecksum = Integer.compareUnsigned(
                            remoteVersion, AdbConstants.A_VERSION_SKIP_CHECKSUM) < 0;
                    remoteMaxData = Math.max(
                            AdbConstants.MAX_INITIAL_PAYLOAD,
                            Math.min(msg.getArg1(), AdbConstants.MAX_ACCEPTED_PAYLOAD)
                    );
                    deviceBanner = decodeCString(msg.getPayload());
                    authorized = true;
                    notifyState(AdbSessionState.AUTHORIZED, "Connected: " + deviceBanner);
                    return;
                }

                if (cmd == AdbConstants.A_AUTH && msg.getArg0() == AdbConstants.AUTH_TYPE_TOKEN) {
                    if (!signatureSent) {
                        signatureSent = true;
                        notifyState(AdbSessionState.AUTH_SIGNING, "Signing ADB challenge token...");
                        byte[] sig = keySigner.signToken(msg.getPayload());
                        AdbMessage sigMsg = new AdbMessage(
                                AdbConstants.A_AUTH,
                                AdbConstants.AUTH_TYPE_SIGNATURE,
                                0,
                                sig
                        );
                        transport.writeAll(sigMsg.encode(true), ioTimeoutMs);
                    } else if (!publicKeySent) {
                        publicKeySent = true;
                        notifyState(AdbSessionState.AWAITING_OWNER_APPROVAL,
                                "Tap Allow on the inspected phone's 'Allow USB debugging?' prompt.");
                        byte[] pubKeyPayload = keySigner.getEncodedPublicKeyPayload();
                        AdbMessage keyMsg = new AdbMessage(
                                AdbConstants.A_AUTH,
                                AdbConstants.AUTH_TYPE_RSAPUBLICKEY,
                                0,
                                pubKeyPayload
                        );
                        transport.writeAll(keyMsg.encode(true), ioTimeoutMs);
                    } else {
                        throw new AdbException(AdbSessionState.AUTH_REJECTED,
                                "ADB authorization was rejected by the target device.");
                    }
                    continue;
                }

                if (cmd == AdbConstants.A_CLSE) {
                    throw new AdbException(AdbSessionState.AUTH_REJECTED,
                            "Target device closed the ADB connection during authentication.");
                }
                // Ignore unrelated pre-CNXN frames per AOSP protocol.txt
            }
        } catch (AdbException ex) {
            authorized = false;
            notifyState(ex.getStateHint(), ex.getMessage());
            throw ex;
        } catch (IOException ex) {
            authorized = false;
            String msg = ex.getMessage() == null ? "ADB I/O error" : ex.getMessage();
            AdbSessionState hint = msg.toLowerCase().contains("timeout")
                    ? AdbSessionState.TIMEOUT
                    : AdbSessionState.ERROR;
            notifyState(hint, msg);
            throw new AdbException(hint, msg, ex);
        }
    }

    /**
     * Executes one strictly allowlisted read-only shell command and returns bounded UTF-8 output.
     */
    public AdbCommandResult executeAllowlisted(
            AdbCommandAllowlist.Operation operation,
            int timeoutMs
    ) throws AdbException {
        if (!isAuthorized()) {
            throw new AdbException(AdbSessionState.DISCONNECTED,
                    "ADB session is not authorized.");
        }
        // Enforce allowlist validation at the wire boundary even if caller bypassed enum checks
        AdbCommandAllowlist.requireAllowed(operation.getCommand());
        return executeValidatedShell(operation, timeoutMs);
    }

    /**
     * Defense-in-depth entry point accepting raw strings only to verify allowlist rejection in tests.
     */
    AdbCommandResult executeRawChecked(String rawCommand, int timeoutMs) throws AdbException {
        AdbCommandAllowlist.Operation op = AdbCommandAllowlist.requireAllowed(rawCommand);
        return executeAllowlisted(op, timeoutMs);
    }

    private AdbCommandResult executeValidatedShell(
            AdbCommandAllowlist.Operation operation,
            int timeoutMs
    ) throws AdbException {
        long startMs = System.currentTimeMillis();
        int localId = localIdSeq.getAndIncrement();
        if (localId == 0) {
            localId = localIdSeq.getAndIncrement();
        }
        int remoteId = 0;
        boolean truncated = false;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();

        try {
            byte[] serviceBytes = ("shell:" + operation.getCommand() + "\0")
                    .getBytes(StandardCharsets.UTF_8);
            if (serviceBytes.length > AdbConstants.MAX_INITIAL_PAYLOAD) {
                throw new AdbException(AdbSessionState.ERROR, "Command exceeds safe ADB OPEN limit.");
            }
            AdbMessage open = new AdbMessage(AdbConstants.A_OPEN, localId, 0, serviceBytes);
            transport.writeAll(open.encode(!useLegacyChecksum ? false : true), timeoutMs);

            boolean streamOpen = true;
            while (streamOpen) {
                AdbMessage msg = AdbMessage.readFrom(
                        transport,
                        timeoutMs,
                        Math.max(remoteMaxData, AdbConstants.MAX_ADVERTISED_DATA),
                        useLegacyChecksum
                );

                int cmd = msg.getCommand();
                if (msg.getArg1() != localId) {
                    // Skip frames unrelated to this stream
                    continue;
                }

                if (cmd == AdbConstants.A_OKAY) {
                    if (remoteId == 0) {
                        remoteId = msg.getArg0();
                    }
                } else if (cmd == AdbConstants.A_WRTE) {
                    if (remoteId == 0) {
                        remoteId = msg.getArg0();
                    }
                    byte[] chunk = msg.getPayload();
                    int remaining = AdbConstants.MAX_COMMAND_OUTPUT_BYTES - buffer.size();
                    if (remaining > 0) {
                        int toWrite = Math.min(remaining, chunk.length);
                        buffer.write(chunk, 0, toWrite);
                        if (toWrite < chunk.length) {
                            truncated = true;
                        }
                    } else {
                        truncated = true;
                    }
                    // Acknowledge every WRTE with OKAY per ADB flow control
                    AdbMessage okay = new AdbMessage(AdbConstants.A_OKAY, localId, remoteId, null);
                    transport.writeAll(okay.encode(useLegacyChecksum), timeoutMs);
                } else if (cmd == AdbConstants.A_CLSE) {
                    if (remoteId == 0) {
                        remoteId = msg.getArg0();
                    }
                    AdbMessage close = new AdbMessage(AdbConstants.A_CLSE, localId, remoteId, null);
                    try {
                        transport.writeAll(close.encode(useLegacyChecksum), timeoutMs);
                    } catch (IOException ignored) {
                        // Peer already closing
                    }
                    streamOpen = false;
                }
            }

            long durationMs = System.currentTimeMillis() - startMs;
            String text = new String(buffer.toByteArray(), StandardCharsets.UTF_8);
            return new AdbCommandResult(operation, text, truncated, durationMs, "");
        } catch (IOException ex) {
            long durationMs = System.currentTimeMillis() - startMs;
            String err = ex.getMessage() == null ? "ADB stream read/write failed." : ex.getMessage();
            return new AdbCommandResult(operation, "", truncated, durationMs, err);
        }
    }

    @Override
    public void close() {
        authorized = false;
        try {
            transport.close();
        } catch (IOException ignored) {
            // Safe shutdown
        }
    }

    private void notifyState(AdbSessionState state, String detail) {
        if (stateListener != null) {
            stateListener.onStateChanged(state, detail);
        }
    }

    private static String decodeCString(byte[] payload) {
        if (payload == null || payload.length == 0) {
            return "";
        }
        int end = payload.length;
        for (int i = 0; i < payload.length; i++) {
            if (payload[i] == 0) {
                end = i;
                break;
            }
        }
        return new String(payload, 0, end, StandardCharsets.UTF_8).trim();
    }
}
