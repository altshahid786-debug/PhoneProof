package com.phoneproof.core.adb.protocol;

import org.junit.Test;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class AdbPublicKeyEncoderTest {

    @Test
    public void encodesValid524ByteAospStructWithExactMontgomeryMath() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        KeyPair kp = kpg.generateKeyPair();
        RSAPublicKey pub = (RSAPublicKey) kp.getPublic();

        byte[] struct = AdbPublicKeyEncoder.encodeStruct(pub);
        assertEquals(AdbPublicKeyEncoder.STRUCT_SIZE, struct.length);
        assertEquals(524, struct.length);

        ByteBuffer buf = ByteBuffer.wrap(struct).order(ByteOrder.LITTLE_ENDIAN);
        int words = buf.getInt();
        long n0invUnsigned = buf.getInt() & 0xFFFFFFFFL;
        long n0Unsigned = buf.getInt() & 0xFFFFFFFFL;
        assertEquals(64, words);

        // Verify n[0] * n0inv ≡ -1 (mod 2^32)
        long product = (n0Unsigned * n0invUnsigned) & 0xFFFFFFFFL;
        assertEquals(0xFFFFFFFFL, product);

        // Exponent at last 4 bytes
        buf.position(520);
        assertEquals(pub.getPublicExponent().intValue(), buf.getInt());

        // Check Base64 auth payload ends with identity and NUL byte
        byte[] authPayload = AdbPublicKeyEncoder.encodeAuthPayload(pub, "phoneproof@android");
        assertEquals(0, authPayload[authPayload.length - 1]);
        String text = new String(authPayload, 0, authPayload.length - 1, StandardCharsets.US_ASCII);
        assertTrue(text.endsWith(" phoneproof@android"));

        String fp = AdbPublicKeyEncoder.computeSha256Fingerprint(pub);
        assertEquals(32 * 2 + 31, fp.length());
    }

    @Test
    public void wraps20ByteTokenWithSha1DigestInfoPrefix() {
        byte[] token = new byte[20];
        for (int i = 0; i < 20; i++) {
            token[i] = (byte) (i + 1);
        }
        byte[] wrapped = AdbPublicKeyEncoder.wrapTokenForPkcs1Signing(token);
        assertEquals(35, wrapped.length);
        assertEquals(0x30, wrapped[0] & 0xFF);
        assertEquals(1, wrapped[15]);
        assertEquals(20, wrapped[34]);
    }
}
