package com.phoneproof.core.adb.protocol;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

public class AdbMessageTest {

    @Test
    public void roundTripsHeaderAndPayloadWithChecksum() throws IOException {
        byte[] payload = "host::features=cmd\0".getBytes(StandardCharsets.US_ASCII);
        AdbMessage original = new AdbMessage(
                AdbConstants.A_CNXN,
                AdbConstants.A_VERSION_SKIP_CHECKSUM,
                AdbConstants.MAX_ADVERTISED_DATA,
                payload
        );
        byte[] wire = original.encode(true);
        assertEquals(AdbConstants.HEADER_SIZE + payload.length, wire.length);

        FakeByteTransport transport = new FakeByteTransport(wire);
        AdbMessage decoded = AdbMessage.readFrom(transport, 1000, 4096, true);
        assertEquals(AdbConstants.A_CNXN, decoded.getCommand());
        assertEquals(AdbConstants.A_VERSION_SKIP_CHECKSUM, decoded.getArg0());
        assertEquals(AdbConstants.MAX_ADVERTISED_DATA, decoded.getArg1());
        assertEquals(AdbConstants.A_CNXN ^ 0xFFFFFFFF, decoded.getMagic());
        assertArrayEquals(payload, decoded.getPayload());
    }

    @Test(expected = IOException.class)
    public void rejectsCorruptedMagic() throws IOException {
        AdbMessage original = new AdbMessage(AdbConstants.A_OKAY, 1, 2, null);
        byte[] wire = original.encode(false);
        wire[20] ^= 0x01; // Flip magic byte
        AdbMessage.readFrom(new FakeByteTransport(wire), 1000, 4096, false);
    }

    @Test(expected = IOException.class)
    public void rejectsOversizedPayloadLength() throws IOException {
        AdbMessage original = new AdbMessage(AdbConstants.A_WRTE, 1, 2, new byte[64]);
        byte[] wire = original.encode(false);
        AdbMessage.readFrom(new FakeByteTransport(wire), 1000, 32, false);
    }

    @Test(expected = IOException.class)
    public void rejectsChecksumMismatchWhenVerificationEnabled() throws IOException {
        AdbMessage original = new AdbMessage(AdbConstants.A_WRTE, 1, 2, new byte[]{1, 2, 3, 4});
        byte[] wire = original.encode(true);
        wire[wire.length - 1] = 99;
        AdbMessage.readFrom(new FakeByteTransport(wire), 1000, 4096, true);
    }

    static final class FakeByteTransport implements AdbTransport {
        private final ByteArrayInputStream in;
        private boolean open = true;

        FakeByteTransport(byte[] bytes) {
            this.in = new ByteArrayInputStream(bytes);
        }

        @Override
        public byte[] readExact(int length, int timeoutMs) throws IOException {
            byte[] out = new byte[length];
            int read = in.read(out, 0, length);
            if (read != length) {
                throw new IOException("EOF");
            }
            return out;
        }

        @Override
        public void writeAll(byte[] data, int timeoutMs) {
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
