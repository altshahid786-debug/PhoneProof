package com.phoneproof.core.adb.protocol;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

/**
 * Immutable 24-byte header + payload frame for the AOSP ADB transport protocol.
 */
public final class AdbMessage {
    private static final byte[] EMPTY = new byte[0];

    private final int command;
    private final int arg0;
    private final int arg1;
    private final int checksum;
    private final int magic;
    private final byte[] payload;

    public AdbMessage(int command, int arg0, int arg1, byte[] payload) {
        this(command, arg0, arg1, computeChecksum(payload), command ^ 0xFFFFFFFF,
                payload == null ? EMPTY : payload.clone());
    }

    public AdbMessage(int command, int arg0, int arg1, int checksum, int magic, byte[] payload) {
        this.command = command;
        this.arg0 = arg0;
        this.arg1 = arg1;
        this.checksum = checksum;
        this.magic = magic;
        this.payload = payload == null ? EMPTY : payload;
    }

    public int getCommand() {
        return command;
    }

    public int getArg0() {
        return arg0;
    }

    public int getArg1() {
        return arg1;
    }

    public int getChecksum() {
        return checksum;
    }

    public int getMagic() {
        return magic;
    }

    public byte[] getPayload() {
        return payload.clone();
    }

    public int getPayloadLength() {
        return payload.length;
    }

    public byte[] encodeHeader(boolean includeChecksum) {
        ByteBuffer buf = ByteBuffer.allocate(AdbConstants.HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(command);
        buf.putInt(arg0);
        buf.putInt(arg1);
        buf.putInt(payload.length);
        buf.putInt(includeChecksum ? checksum : 0);
        buf.putInt(command ^ 0xFFFFFFFF);
        return buf.array();
    }

    public byte[] encode(boolean includeChecksum) {
        byte[] header = encodeHeader(includeChecksum);
        if (payload.length == 0) {
            return header;
        }
        byte[] full = Arrays.copyOf(header, header.length + payload.length);
        System.arraycopy(payload, 0, full, header.length, payload.length);
        return full;
    }

    public static AdbMessage readFrom(
            AdbTransport transport,
            int timeoutMs,
            int maxAllowedPayload,
            boolean verifyChecksum
    ) throws IOException {
        byte[] headerBytes = transport.readExact(AdbConstants.HEADER_SIZE, timeoutMs);
        ByteBuffer buf = ByteBuffer.wrap(headerBytes).order(ByteOrder.LITTLE_ENDIAN);
        int command = buf.getInt();
        int arg0 = buf.getInt();
        int arg1 = buf.getInt();
        int length = buf.getInt();
        int checksum = buf.getInt();
        int magic = buf.getInt();

        if ((command ^ 0xFFFFFFFF) != magic) {
            throw new IOException(String.format(
                    "Invalid ADB frame magic for command 0x%08X (got 0x%08X).", command, magic));
        }
        if (length < 0 || length > maxAllowedPayload) {
            throw new IOException("Invalid ADB payload length: " + length
                    + " (limit " + maxAllowedPayload + ").");
        }

        byte[] payload = length == 0 ? EMPTY : transport.readExact(length, timeoutMs);
        if (verifyChecksum && computeChecksum(payload) != checksum) {
            throw new IOException("ADB payload checksum mismatch for command 0x"
                    + Integer.toHexString(command) + ".");
        }
        return new AdbMessage(command, arg0, arg1, checksum, magic, payload);
    }

    /**
     * Legacy AOSP ADB checksum: unsigned 32-bit sum of all payload bytes.
     */
    public static int computeChecksum(byte[] data) {
        if (data == null || data.length == 0) {
            return 0;
        }
        int sum = 0;
        for (byte b : data) {
            sum += (b & 0xFF);
        }
        return sum;
    }

    public static String commandName(int cmd) {
        switch (cmd) {
            case AdbConstants.A_CNXN:
                return "CNXN";
            case AdbConstants.A_AUTH:
                return "AUTH";
            case AdbConstants.A_OPEN:
                return "OPEN";
            case AdbConstants.A_OKAY:
                return "OKAY";
            case AdbConstants.A_WRTE:
                return "WRTE";
            case AdbConstants.A_CLSE:
                return "CLSE";
            default:
                return String.format("0x%08X", cmd);
        }
    }
}
