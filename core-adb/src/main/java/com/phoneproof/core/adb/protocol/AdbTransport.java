package com.phoneproof.core.adb.protocol;

import java.io.Closeable;
import java.io.IOException;

/**
 * Byte-oriented transport abstraction enabling both Android USB bulk transfers
 * and deterministic in-memory JVM unit testing.
 */
public interface AdbTransport extends Closeable {
    /**
     * Reads exactly {@code length} bytes or throws IOException on timeout/EOF/detach.
     */
    byte[] readExact(int length, int timeoutMs) throws IOException;

    /**
     * Writes all bytes in {@code data} or throws IOException on timeout/error/detach.
     */
    void writeAll(byte[] data, int timeoutMs) throws IOException;

    /**
     * Returns true while the underlying transport handle remains open.
     */
    boolean isOpen();
}
