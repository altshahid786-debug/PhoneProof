package com.phoneproof.core.adb.protocol;

/**
 * Standard AOSP ADB transport protocol constants (platform/packages/modules/adb/adb.h).
 */
public final class AdbConstants {
    // Command identifiers in little-endian ASCII order
    public static final int A_CNXN = 0x4E584E43; // "CNXN"
    public static final int A_AUTH = 0x48545541; // "AUTH"
    public static final int A_OPEN = 0x4E45504F; // "OPEN"
    public static final int A_OKAY = 0x59414B4F; // "OKAY"
    public static final int A_WRTE = 0x45545257; // "WRTE"
    public static final int A_CLSE = 0x45534C43; // "CLSE"
    public static final int A_SYNC = 0x434E5953; // "SYNC"

    // Protocol versions
    public static final int A_VERSION_LEGACY = 0x01000000;
    public static final int A_VERSION_SKIP_CHECKSUM = 0x01000001;

    // AUTH packet arg0 types
    public static final int AUTH_TYPE_TOKEN = 1;
    public static final int AUTH_TYPE_SIGNATURE = 2;
    public static final int AUTH_TYPE_RSAPUBLICKEY = 3;

    // Header size and payload safety bounds
    public static final int HEADER_SIZE = 24;
    public static final int MAX_INITIAL_PAYLOAD = 4096;
    public static final int MAX_ADVERTISED_DATA = 256 * 1024;
    public static final int MAX_ACCEPTED_PAYLOAD = 1024 * 1024;
    public static final int MAX_COMMAND_OUTPUT_BYTES = 512 * 1024;

    // Standard host identity banner advertised during CNXN
    public static final String HOST_BANNER = "host::features=cmd";
    public static final String PUBKEY_IDENTITY = "phoneproof@android";

    private AdbConstants() {
    }
}
