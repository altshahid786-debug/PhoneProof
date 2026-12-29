package com.phoneproof.core.adb.crypto;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import androidx.annotation.NonNull;

import com.phoneproof.core.adb.protocol.AdbConstants;
import com.phoneproof.core.adb.protocol.AdbProtocolSession;
import com.phoneproof.core.adb.protocol.AdbPublicKeyEncoder;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Manages PhoneProof's controller RSA-2048 ADB keypair.
 * Private key bytes (PKCS#8) are encrypted at rest with a non-exportable AES-256-GCM
 * master key stored in AndroidKeyStore inside noBackupFilesDir (never synced to cloud backup).
 */
public final class AdbKeyManager implements AdbProtocolSession.KeySigner {
    private static final String ANDROID_KEYSTORE = "AndroidKeyStore";
    private static final String WRAP_KEY_ALIAS = "phoneproof_adb_wrap_key_v1";
    private static final String KEY_FILE_NAME = "phoneproof_adb_key.enc";
    private static final int GCM_IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;

    private final File keyFile;
    private PrivateKey privateKey;
    private RSAPublicKey publicKey;
    private String fingerprint;

    public AdbKeyManager(@NonNull Context context) {
        this.keyFile = new File(context.getApplicationContext().getNoBackupFilesDir(), KEY_FILE_NAME);
    }

    public synchronized void ensureLoaded() throws IOException {
        if (privateKey != null && publicKey != null) {
            return;
        }
        try {
            SecretKey wrapKey = getOrCreateWrapKey();
            if (keyFile.exists()) {
                loadEncryptedKeyPair(wrapKey);
            } else {
                generateAndSaveKeyPair(wrapKey);
            }
            fingerprint = AdbPublicKeyEncoder.computeSha256Fingerprint(publicKey);
        } catch (GeneralSecurityException ex) {
            throw new IOException("Failed to initialize AndroidKeyStore-protected ADB keypair.", ex);
        }
    }

    public synchronized String getFingerprint() throws IOException {
        ensureLoaded();
        return fingerprint;
    }

    @Override
    public synchronized byte[] signToken(byte[] twentyByteToken) throws IOException {
        ensureLoaded();
        try {
            // AOSP adbd verifies raw PKCS#1 v1.5 type-1 padding over SHA-1 DigestInfo + 20-byte token
            byte[] digestInfo = AdbPublicKeyEncoder.wrapTokenForPkcs1Signing(twentyByteToken);
            Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
            cipher.init(Cipher.ENCRYPT_MODE, privateKey);
            return cipher.doFinal(digestInfo);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            throw new IOException("Failed to sign ADB auth challenge token.", ex);
        }
    }

    @Override
    public synchronized byte[] getEncodedPublicKeyPayload() {
        if (publicKey == null) {
            throw new IllegalStateException("AdbKeyManager.ensureLoaded() must be called before auth.");
        }
        return AdbPublicKeyEncoder.encodeAuthPayload(publicKey, AdbConstants.PUBKEY_IDENTITY);
    }

    private SecretKey getOrCreateWrapKey() throws GeneralSecurityException, IOException {
        KeyStore ks = KeyStore.getInstance(ANDROID_KEYSTORE);
        ks.load(null);
        if (ks.containsAlias(WRAP_KEY_ALIAS)) {
            return (SecretKey) ks.getKey(WRAP_KEY_ALIAS, null);
        }
        KeyGenerator keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE);
        keyGen.init(new KeyGenParameterSpec.Builder(
                WRAP_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT
        )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build());
        return keyGen.generateKey();
    }

    private void generateAndSaveKeyPair(SecretKey wrapKey) throws GeneralSecurityException, IOException {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        KeyPair kp = kpg.generateKeyPair();
        this.privateKey = kp.getPrivate();
        this.publicKey = (RSAPublicKey) kp.getPublic();

        byte[] privBytes = privateKey.getEncoded();
        byte[] pubBytes = publicKey.getEncoded();
        ByteBuffer plain = ByteBuffer.allocate(4 + privBytes.length + 4 + pubBytes.length);
        plain.putInt(privBytes.length).put(privBytes);
        plain.putInt(pubBytes.length).put(pubBytes);
        byte[] plainBytes = plain.array();

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, wrapKey);
        byte[] iv = cipher.getIV();
        byte[] ciphertext = cipher.doFinal(plainBytes);
        Arrays.fill(plainBytes, (byte) 0);
        Arrays.fill(privBytes, (byte) 0);

        try (FileOutputStream fos = new FileOutputStream(keyFile)) {
            fos.write(iv);
            fos.write(ciphertext);
            fos.flush();
        }
    }

    private void loadEncryptedKeyPair(SecretKey wrapKey) throws GeneralSecurityException, IOException {
        byte[] all = readAllBytes(keyFile);
        if (all.length <= GCM_IV_BYTES) {
            throw new IOException("Corrupt encrypted ADB key file.");
        }
        byte[] iv = Arrays.copyOfRange(all, 0, GCM_IV_BYTES);
        byte[] ciphertext = Arrays.copyOfRange(all, GCM_IV_BYTES, all.length);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, wrapKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
        byte[] plainBytes = cipher.doFinal(ciphertext);
        try {
            ByteBuffer buf = ByteBuffer.wrap(plainBytes);
            int privLen = buf.getInt();
            if (privLen <= 0 || privLen > buf.remaining()) {
                throw new IOException("Invalid encrypted private key length.");
            }
            byte[] privBytes = new byte[privLen];
            buf.get(privBytes);

            int pubLen = buf.getInt();
            if (pubLen <= 0 || pubLen > buf.remaining()) {
                throw new IOException("Invalid encrypted public key length.");
            }
            byte[] pubBytes = new byte[pubLen];
            buf.get(pubBytes);

            KeyFactory kf = KeyFactory.getInstance("RSA");
            this.privateKey = kf.generatePrivate(new PKCS8EncodedKeySpec(privBytes));
            this.publicKey = (RSAPublicKey) kf.generatePublic(new X509EncodedKeySpec(pubBytes));
            Arrays.fill(privBytes, (byte) 0);
        } finally {
            Arrays.fill(plainBytes, (byte) 0);
        }
    }

    private static byte[] readAllBytes(File file) throws IOException {
        try (FileInputStream fis = new FileInputStream(file)) {
            byte[] buf = new byte[(int) file.length()];
            int offset = 0;
            while (offset < buf.length) {
                int read = fis.read(buf, offset, buf.length - offset);
                if (read < 0) {
                    break;
                }
                offset += read;
            }
            return Arrays.copyOf(buf, offset);
        }
    }
}
