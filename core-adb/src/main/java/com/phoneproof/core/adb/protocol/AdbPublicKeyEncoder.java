package com.phoneproof.core.adb.protocol;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPublicKey;
import java.util.Base64;

/**
 * Encodes a Java RSA-2048 public key into AOSP's 524-byte RSAPublicKey wire struct
 * (adb/crypto/key.cpp / libcrypto_utils/android_pubkey.cpp) plus Base64 + identity string.
 *
 * Pure Java (uses java.util.Base64, API 26+) so it is 100% JVM unit-testable.
 */
public final class AdbPublicKeyEncoder {
    public static final int RSA_NUM_WORDS = 64; // 2048 bits / 32 bits
    public static final int STRUCT_SIZE = 4 + 4 + (RSA_NUM_WORDS * 4) + (RSA_NUM_WORDS * 4) + 4; // 524 bytes

    // DigestInfo prefix for SHA-1 (RFC 3447) required by AOSP adbd RSAPublicKey token verification
    public static final byte[] SHA1_DIGEST_INFO_PREFIX = new byte[]{
            0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e,
            0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14
    };

    private static final BigInteger TWO_POW_32 = BigInteger.ONE.shiftLeft(32);
    private static final BigInteger TWO_POW_2048 = BigInteger.ONE.shiftLeft(2048);

    private AdbPublicKeyEncoder() {
    }

    /**
     * Produces the 524-byte little-endian AOSP RSAPublicKey struct.
     */
    public static byte[] encodeStruct(RSAPublicKey publicKey) {
        BigInteger n = publicKey.getModulus();
        BigInteger e = publicKey.getPublicExponent();
        if (n.bitLength() != 2048) {
            throw new IllegalArgumentException("AOSP ADB requires a 2048-bit RSA key (got "
                    + n.bitLength() + " bits).");
        }

        // n0inv = -1 / n[0] mod 2^32
        BigInteger n0 = n.mod(TWO_POW_32);
        BigInteger n0inv = n0.modInverse(TWO_POW_32).negate().mod(TWO_POW_32);

        // rr = (2^2048)^2 mod n
        BigInteger r = TWO_POW_2048.mod(n);
        BigInteger rr = r.multiply(r).mod(n);

        ByteBuffer buf = ByteBuffer.allocate(STRUCT_SIZE).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(RSA_NUM_WORDS);
        buf.putInt(n0inv.intValue());
        writeLittleEndianWords(buf, n);
        writeLittleEndianWords(buf, rr);
        buf.putInt(e.intValue());
        return buf.array();
    }

    /**
     * Encodes the public key payload sent in AUTH(RSAPUBLICKEY):
     * Base64(struct) + " " + identity + "\0".
     */
    public static byte[] encodeAuthPayload(RSAPublicKey publicKey, String identity) {
        byte[] struct = encodeStruct(publicKey);
        String b64 = Base64.getEncoder().encodeToString(struct);
        String safeId = (identity == null || identity.trim().isEmpty())
                ? AdbConstants.PUBKEY_IDENTITY
                : identity.trim();
        String full = b64 + " " + safeId + "\0";
        return full.getBytes(StandardCharsets.US_ASCII);
    }

    /**
     * Formats the SHA-256 fingerprint of the AOSP struct so owners can inspect the key identity.
     */
    public static String computeSha256Fingerprint(RSAPublicKey publicKey) {
        byte[] struct = encodeStruct(publicKey);
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(struct);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < digest.length; i++) {
                if (i > 0) {
                    sb.append(':');
                }
                sb.append(String.format("%02X", digest[i] & 0xFF));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    /**
     * Prepends the RFC 3447 SHA-1 DigestInfo ASN.1 header to the 20-byte adbd auth token.
     */
    public static byte[] wrapTokenForPkcs1Signing(byte[] token) {
        if (token == null || token.length != 20) {
            throw new IllegalArgumentException("Expected 20-byte ADB auth token.");
        }
        byte[] out = new byte[SHA1_DIGEST_INFO_PREFIX.length + token.length];
        System.arraycopy(SHA1_DIGEST_INFO_PREFIX, 0, out, 0, SHA1_DIGEST_INFO_PREFIX.length);
        System.arraycopy(token, 0, out, SHA1_DIGEST_INFO_PREFIX.length, token.length);
        return out;
    }

    private static void writeLittleEndianWords(ByteBuffer out, BigInteger value) {
        BigInteger rem = value;
        for (int i = 0; i < RSA_NUM_WORDS; i++) {
            out.putInt(rem.and(BigInteger.valueOf(0xFFFFFFFFL)).intValue());
            rem = rem.shiftRight(32);
        }
    }
}
