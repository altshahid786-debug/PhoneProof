package com.phoneproof.core.adb.transport;

import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbEndpoint;

import androidx.annotation.NonNull;

import com.phoneproof.core.adb.protocol.AdbTransport;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;

/**
 * AdbTransport backed by Android UsbDeviceConnection bulk IN/OUT transfers.
 * Buffers partial/coalesced USB packets safely without closing the borrowed connection
 * (connection ownership remains with UsbConnectionEngine).
 */
public final class UsbBulkAdbTransport implements AdbTransport {
    private static final int CHUNK_TIMEOUT_SLICE_MS = 1000;

    private final UsbDeviceConnection connection;
    private final UsbEndpoint bulkIn;
    private final UsbEndpoint bulkOut;
    private final byte[] scratch;
    private final ByteArrayOutputStream readBuffer = new ByteArrayOutputStream();
    private int readOffset = 0;
    private byte[] cachedBytes = new byte[0];
    private volatile boolean open = true;

    public UsbBulkAdbTransport(
            @NonNull UsbDeviceConnection connection,
            @NonNull UsbEndpoint bulkIn,
            @NonNull UsbEndpoint bulkOut
    ) {
        this.connection = connection;
        this.bulkIn = bulkIn;
        this.bulkOut = bulkOut;
        int bufferSize = Math.max(16384, bulkIn.getMaxPacketSize() * 16);
        this.scratch = new byte[bufferSize];
    }

    @Override
    public byte[] readExact(int length, int timeoutMs) throws IOException {
        if (!open) {
            throw new IOException("USB ADB transport is closed.");
        }
        if (length == 0) {
            return new byte[0];
        }
        byte[] result = new byte[length];
        int filled = 0;
        long deadlineMs = System.currentTimeMillis() + Math.max(500, timeoutMs);

        while (filled < length) {
            if (!open) {
                throw new IOException("USB device disconnected during read.");
            }
            if (readOffset < cachedBytes.length) {
                int avail = cachedBytes.length - readOffset;
                int take = Math.min(avail, length - filled);
                System.arraycopy(cachedBytes, readOffset, result, filled, take);
                readOffset += take;
                filled += take;
                continue;
            }
            // Buffer empty: fetch next USB bulk IN packet
            long remainingMs = deadlineMs - System.currentTimeMillis();
            if (remainingMs <= 0) {
                throw new IOException("Timeout waiting for USB ADB response.");
            }
            int sliceTimeout = (int) Math.min(CHUNK_TIMEOUT_SLICE_MS, remainingMs);
            int read = connection.bulkTransfer(bulkIn, scratch, scratch.length, sliceTimeout);
            if (read > 0) {
                readBuffer.reset();
                readBuffer.write(scratch, 0, read);
                cachedBytes = readBuffer.toByteArray();
                readOffset = 0;
            } else if (read < 0) {
                // Android bulkTransfer returns -1 on timeout OR disconnect; retry until deadline
                if (System.currentTimeMillis() >= deadlineMs) {
                    throw new IOException("Timeout or disconnect during USB bulk IN transfer.");
                }
            }
        }
        return result;
    }

    @Override
    public void writeAll(byte[] data, int timeoutMs) throws IOException {
        if (!open) {
            throw new IOException("USB ADB transport is closed.");
        }
        if (data == null || data.length == 0) {
            return;
        }
        int offset = 0;
        int maxChunk = Math.max(1024, bulkOut.getMaxPacketSize() * 16);
        while (offset < data.length) {
            int len = Math.min(maxChunk, data.length - offset);
            byte[] slice = (offset == 0 && len == data.length)
                    ? data
                    : Arrays.copyOfRange(data, offset, offset + len);
            int sent = connection.bulkTransfer(bulkOut, slice, slice.length, Math.max(500, timeoutMs));
            if (sent <= 0) {
                throw new IOException("USB bulk OUT transfer failed (returned " + sent + ").");
            }
            offset += sent;
        }
    }

    @Override
    public boolean isOpen() {
        return open;
    }

    @Override
    public void close() {
        open = false;
        cachedBytes = new byte[0];
        readOffset = 0;
    }
}
