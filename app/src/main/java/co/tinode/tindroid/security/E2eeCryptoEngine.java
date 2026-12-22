package co.tinode.tindroid.security;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Authenticated-encryption primitives for 6PIN's E2EE implementation.
 *
 * Conversation keys passed to encrypt/decrypt MUST come from the authenticated
 * Olm/Megolm session layer; this class deliberately does not invent or exchange
 * those keys. The Android Keystore methods wrap local session state at rest.
 *
 * Envelope format: "6PE1" || 12-byte nonce || AES-256-GCM ciphertext+tag.
 */
public final class E2eeCryptoEngine {
    private static final byte[] MAGIC = new byte[] {'6', 'P', 'E', '1'};
    private static final int KEY_BYTES = 32;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final int HEADER_BYTES = MAGIC.length + NONCE_BYTES;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ANDROID_KEY_STORE = "AndroidKeyStore";
    private static final String WRAP_ALIAS_PREFIX = "6pin.e2ee.wrap.";

    private E2eeCryptoEngine() { }

    /** Encrypts with a 256-bit session key. AAD should bind the topic and message context. */
    public static byte[] encrypt(byte[] plaintext, byte[] sessionKey, byte[] associatedData)
            throws GeneralSecurityException {
        requireKey(sessionKey);
        if (plaintext == null) {
            throw new IllegalArgumentException("plaintext is required");
        }
        byte[] nonce = new byte[NONCE_BYTES];
        RANDOM.nextBytes(nonce);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(sessionKey, "AES"),
                new GCMParameterSpec(TAG_BITS, nonce));
        if (associatedData != null) {
            cipher.updateAAD(associatedData);
        }
        byte[] ciphertext = cipher.doFinal(plaintext);
        ByteBuffer output = ByteBuffer.allocate(HEADER_BYTES + ciphertext.length);
        output.put(MAGIC).put(nonce).put(ciphertext);
        return output.array();
    }

    /** Decrypts an envelope and verifies its GCM authentication tag and AAD. */
    public static byte[] decrypt(byte[] envelope, byte[] sessionKey, byte[] associatedData)
            throws GeneralSecurityException {
        requireKey(sessionKey);
        if (envelope == null || envelope.length < HEADER_BYTES + 16) {
            throw new GeneralSecurityException("Invalid or truncated 6PIN encrypted envelope");
        }
        for (int i = 0; i < MAGIC.length; i++) {
            if (envelope[i] != MAGIC[i]) {
                throw new GeneralSecurityException("Unsupported 6PIN encrypted envelope");
            }
        }

        byte[] nonce = Arrays.copyOfRange(envelope, MAGIC.length, HEADER_BYTES);
        byte[] ciphertext = Arrays.copyOfRange(envelope, HEADER_BYTES, envelope.length);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(sessionKey, "AES"),
                new GCMParameterSpec(TAG_BITS, nonce));
        if (associatedData != null) {
            cipher.updateAAD(associatedData);
        }
        return cipher.doFinal(ciphertext);
    }

    /**
     * Wraps local session/ratchet-state bytes using a non-exportable Android Keystore key.
     * accountScope must be a stable, non-secret account identifier (never an email/password).
     */
    public static byte[] protectLocalState(byte[] state, String accountScope)
            throws GeneralSecurityException {
        if (state == null || accountScope == null || accountScope.trim().isEmpty()) {
            throw new IllegalArgumentException("state and account scope are required");
        }
        String alias = aliasFor(accountScope);
        SecretKey wrappingKey = getOrCreateWrappingKey(alias);
        return encryptWithKey(state, wrappingKey, ("6PIN-state:" + alias).getBytes(StandardCharsets.UTF_8));
    }

    /** Unwraps local state; authentication failure is surfaced and never treated as empty state. */
    public static byte[] unprotectLocalState(byte[] envelope, String accountScope)
            throws GeneralSecurityException {
        if (accountScope == null || accountScope.trim().isEmpty()) {
            throw new IllegalArgumentException("account scope is required");
        }
        String alias = aliasFor(accountScope);
        SecretKey wrappingKey = getExistingWrappingKey(alias);
        return decryptWithKey(envelope, wrappingKey,
                ("6PIN-state:" + alias).getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] encryptWithKey(byte[] plaintext, SecretKey key, byte[] aad)
            throws GeneralSecurityException {
        // Android Keystore keys configured with randomizedEncryptionRequired=true
        // must generate the GCM IV themselves. Supplying a caller-generated IV can
        // be rejected by the Keystore provider even when the IV is otherwise valid.
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key);
        byte[] nonce = cipher.getIV();
        if (nonce == null || nonce.length != NONCE_BYTES) {
            throw new GeneralSecurityException("Android Keystore returned an invalid GCM IV");
        }
        cipher.updateAAD(aad);
        byte[] ciphertext = cipher.doFinal(plaintext);
        // Persist the provider-generated IV with the ciphertext: decryption must
        // use this exact nonce, while the next encryption obtains a fresh one.
        return ByteBuffer.allocate(HEADER_BYTES + ciphertext.length)
                .put(MAGIC).put(nonce).put(ciphertext).array();
    }

    private static byte[] decryptWithKey(byte[] envelope, SecretKey key, byte[] aad)
            throws GeneralSecurityException {
        if (envelope == null || envelope.length < HEADER_BYTES + 16) {
            throw new GeneralSecurityException("Invalid or truncated local-state envelope");
        }
        for (int i = 0; i < MAGIC.length; i++) {
            if (envelope[i] != MAGIC[i]) {
                throw new GeneralSecurityException("Unsupported local-state envelope");
            }
        }
        byte[] nonce = Arrays.copyOfRange(envelope, MAGIC.length, HEADER_BYTES);
        byte[] ciphertext = Arrays.copyOfRange(envelope, HEADER_BYTES, envelope.length);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, nonce));
        cipher.updateAAD(aad);
        return cipher.doFinal(ciphertext);
    }

    private static SecretKey getExistingWrappingKey(String alias) throws GeneralSecurityException {
        try {
            KeyStore keyStore = KeyStore.getInstance(ANDROID_KEY_STORE);
            keyStore.load(null);
            if (!keyStore.containsAlias(alias)) {
                throw new GeneralSecurityException("Local E2EE key is missing; refusing to recreate it");
            }
            return ((KeyStore.SecretKeyEntry) keyStore.getEntry(alias, null)).getSecretKey();
        } catch (java.io.IOException | java.security.cert.CertificateException
                 | java.security.NoSuchAlgorithmException | java.security.UnrecoverableEntryException e) {
            throw new GeneralSecurityException("Android Keystore operation failed", e);
        }
    }

    private static SecretKey getOrCreateWrappingKey(String alias) throws GeneralSecurityException {
        try {
            KeyStore keyStore = KeyStore.getInstance(ANDROID_KEY_STORE);
            keyStore.load(null);
            if (keyStore.containsAlias(alias)) {
                return ((KeyStore.SecretKeyEntry) keyStore.getEntry(alias, null)).getSecretKey();
            }
            KeyGenerator generator = KeyGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE);
            generator.init(new KeyGenParameterSpec.Builder(alias,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setKeySize(256)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .build());
            return generator.generateKey();
        } catch (java.io.IOException | java.security.cert.CertificateException
                 | java.security.NoSuchAlgorithmException | java.security.UnrecoverableEntryException e) {
            throw new GeneralSecurityException("Android Keystore operation failed", e);
        }
    }

    private static String aliasFor(String accountScope) throws GeneralSecurityException {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(accountScope.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < 16; i++) {
                hex.append(String.format(java.util.Locale.US, "%02x", digest[i]));
            }
            return WRAP_ALIAS_PREFIX + hex;
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new GeneralSecurityException("SHA-256 unavailable", e);
        }
    }

    private static void requireKey(byte[] key) {
        if (key == null || key.length != KEY_BYTES) {
            throw new IllegalArgumentException("A 256-bit session key is required");
        }
    }
}
