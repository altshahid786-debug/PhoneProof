package com.phoneproof.core.reporting;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;

/**
 * Hardware/OS-backed ECDSA P-256 report signer stored in AndroidKeyStore.
 * Used for offline local integrity verification of generated PDF reports.
 */
public final class ReportSigner {
    private static final String ANDROID_KEYSTORE = "AndroidKeyStore";
    private static final String KEY_ALIAS = "phoneproof_report_signer_v1";

    public static final class SignatureResult {
        private final String algorithm;
        private final String signatureBase64;
        private final String keyFingerprint;

        public SignatureResult(String algorithm, String signatureBase64, String keyFingerprint) {
            this.algorithm = algorithm;
            this.signatureBase64 = signatureBase64;
            this.keyFingerprint = keyFingerprint;
        }

        public String getAlgorithm() {
            return algorithm;
        }

        public String getSignatureBase64() {
            return signatureBase64;
        }

        public String getKeyFingerprint() {
            return keyFingerprint;
        }
    }

    private ReportSigner() {
    }

    public static SignatureResult sign(byte[] data) throws GeneralSecurityException, IOException {
        KeyStore ks = ensureKeyPair();
        PrivateKey privateKey = (PrivateKey) ks.getKey(KEY_ALIAS, null);
        PublicKey publicKey = ks.getCertificate(KEY_ALIAS).getPublicKey();

        Signature signer = Signature.getInstance("SHA256withECDSA");
        signer.initSign(privateKey);
        signer.update(data);
        byte[] sigBytes = signer.sign();

        String b64 = Base64.getEncoder().encodeToString(sigBytes);
        String fp = sha256Hex(publicKey.getEncoded()).substring(0, 24).toUpperCase();
        return new SignatureResult("ECDSA_P256_SHA256", b64, fp);
    }

    public static boolean verify(byte[] data, String signatureBase64)
            throws GeneralSecurityException, IOException {
        KeyStore ks = ensureKeyPair();
        PublicKey publicKey = ks.getCertificate(KEY_ALIAS).getPublicKey();
        Signature verifier = Signature.getInstance("SHA256withECDSA");
        verifier.initVerify(publicKey);
        verifier.update(data);
        return verifier.verify(Base64.getDecoder().decode(signatureBase64));
    }

    public static String sha256Hex(byte[] data) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b & 0xFF));
            }
            return sb.toString();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private static KeyStore ensureKeyPair() throws GeneralSecurityException, IOException {
        KeyStore ks = KeyStore.getInstance(ANDROID_KEYSTORE);
        ks.load(null);
        if (!ks.containsAlias(KEY_ALIAS)) {
            KeyPairGenerator kpg = KeyPairGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_EC, ANDROID_KEYSTORE);
            kpg.initialize(new KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_SIGN | KeyProperties.PURPOSE_VERIFY
            )
                    .setAlgorithmParameterSpec(new ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .build());
            kpg.generateKeyPair();
        }
        return ks;
    }
}
