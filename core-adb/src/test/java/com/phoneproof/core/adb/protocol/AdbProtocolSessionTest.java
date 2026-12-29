package com.phoneproof.core.adb.protocol;

import com.phoneproof.core.adb.model.AdbCommandResult;
import com.phoneproof.core.adb.model.AdbException;
import com.phoneproof.core.adb.model.AdbSessionState;
import com.phoneproof.core.model.AdbCommandAllowlist;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AdbProtocolSessionTest {

    private static final AdbProtocolSession.KeySigner FAKE_SIGNER = new AdbProtocolSession.KeySigner() {
        @Override
        public byte[] signToken(byte[] twentyByteToken) {
            return new byte[256];
        }

        @Override
        public byte[] getEncodedPublicKeyPayload() {
            return "BASE64KEY phoneproof@android\0".getBytes(StandardCharsets.US_ASCII);
        }
    };

    @Test
    public void connectsWithKnownKeyAndReadsChunkedAllowlistedOutput() throws Exception {
        ScriptedTransport transport = new ScriptedTransport();
        // Handshake: target sends AUTH(TOKEN), then accepts SIGNATURE with CNXN
        transport.enqueueRead(new AdbMessage(AdbConstants.A_AUTH, AdbConstants.AUTH_TYPE_TOKEN, 0, new byte[20]));
        transport.enqueueRead(new AdbMessage(
                AdbConstants.A_CNXN, AdbConstants.A_VERSION_SKIP_CHECKSUM, 65536,
                "device::ro.product.model=Pixel 8\0".getBytes(StandardCharsets.US_ASCII)
        ));
        // Shell response for localId=1: OKAY, WRTE chunk 1, WRTE chunk 2, CLSE
        transport.enqueueRead(new AdbMessage(AdbConstants.A_OKAY, 99, 1, null));
        transport.enqueueRead(new AdbMessage(AdbConstants.A_WRTE, 99, 1,
                "level: 82\n".getBytes(StandardCharsets.UTF_8)));
        transport.enqueueRead(new AdbMessage(AdbConstants.A_WRTE, 99, 1,
                "health: 2\n".getBytes(StandardCharsets.UTF_8)));
        transport.enqueueRead(new AdbMessage(AdbConstants.A_CLSE, 99, 1, null));

        List<AdbSessionState> states = new ArrayList<>();
        try (AdbProtocolSession session = new AdbProtocolSession(
                transport, FAKE_SIGNER, (state, detail) -> states.add(state))) {
            session.connect(1000, 2000);
            assertTrue(session.isAuthorized());
            assertTrue(states.contains(AdbSessionState.AUTHORIZED));
            assertEquals("device::ro.product.model=Pixel 8", session.getDeviceBanner());

            AdbCommandResult result = session.executeAllowlisted(
                    AdbCommandAllowlist.Operation.GET_BATTERY_DUMP, 1000);
            assertTrue(result.isSuccess());
            assertFalse(result.isTruncated());
            assertEquals("level: 82\nhealth: 2\n", result.getOutput());
        }
    }

    @Test
    public void sendsPublicKeyOnceWhenTokenRejectedAndWaitsForOwnerApproval() throws Exception {
        ScriptedTransport transport = new ScriptedTransport();
        transport.enqueueRead(new AdbMessage(AdbConstants.A_AUTH, AdbConstants.AUTH_TYPE_TOKEN, 0, new byte[20]));
        // Second TOKEN triggers AUTH(RSAPUBLICKEY) prompt
        transport.enqueueRead(new AdbMessage(AdbConstants.A_AUTH, AdbConstants.AUTH_TYPE_TOKEN, 0, new byte[20]));
        transport.enqueueRead(new AdbMessage(
                AdbConstants.A_CNXN, AdbConstants.A_VERSION_SKIP_CHECKSUM, 65536,
                "device::\0".getBytes(StandardCharsets.US_ASCII)
        ));

        List<AdbSessionState> states = new ArrayList<>();
        try (AdbProtocolSession session = new AdbProtocolSession(
                transport, FAKE_SIGNER, (state, detail) -> states.add(state))) {
            session.connect(1000, 2000);
            assertTrue(session.isAuthorized());
            assertTrue(states.contains(AdbSessionState.AWAITING_OWNER_APPROVAL));
            assertEquals(3, transport.writtenCount); // CNXN, SIGNATURE, RSAPUBLICKEY
        }
    }

    @Test(expected = AdbException.class)
    public void abortsWithAuthRejectedIfThirdTokenArrives() throws Exception {
        ScriptedTransport transport = new ScriptedTransport();
        transport.enqueueRead(new AdbMessage(AdbConstants.A_AUTH, AdbConstants.AUTH_TYPE_TOKEN, 0, new byte[20]));
        transport.enqueueRead(new AdbMessage(AdbConstants.A_AUTH, AdbConstants.AUTH_TYPE_TOKEN, 0, new byte[20]));
        transport.enqueueRead(new AdbMessage(AdbConstants.A_AUTH, AdbConstants.AUTH_TYPE_TOKEN, 0, new byte[20]));

        try (AdbProtocolSession session = new AdbProtocolSession(transport, FAKE_SIGNER, null)) {
            session.connect(1000, 2000);
        }
    }

    @Test(expected = SecurityException.class)
    public void blocksNonAllowlistedCommandAtSessionBoundary() throws Exception {
        ScriptedTransport transport = new ScriptedTransport();
        transport.enqueueRead(new AdbMessage(
                AdbConstants.A_CNXN, AdbConstants.A_VERSION_SKIP_CHECKSUM, 65536,
                "device::\0".getBytes(StandardCharsets.US_ASCII)
        ));
        try (AdbProtocolSession session = new AdbProtocolSession(transport, FAKE_SIGNER, null)) {
            session.connect(1000, 2000);
            session.executeRawChecked("rm -rf /sdcard", 1000);
        }
    }

    private static final class ScriptedTransport implements AdbTransport {
        private final Deque<Byte> incoming = new ArrayDeque<>();
        int writtenCount = 0;
        private boolean open = true;

        void enqueueRead(AdbMessage msg) {
            byte[] encoded = msg.encode(true);
            for (byte b : encoded) {
                incoming.addLast(b);
            }
        }

        @Override
        public byte[] readExact(int length, int timeoutMs) throws IOException {
            if (incoming.size() < length) {
                throw new IOException("Scripted transport exhausted");
            }
            byte[] out = new byte[length];
            for (int i = 0; i < length; i++) {
                out[i] = incoming.removeFirst();
            }
            return out;
        }

        @Override
        public void writeAll(byte[] data, int timeoutMs) {
            writtenCount++;
        }

        @Override
        public boolean isOpen() {
            return open;
        }

        @Override
        public void close() {
            open = false;
        }
    }
}
