package co.tinode.tindroid.security;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import androidx.annotation.NonNull;

import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.SecureRandom;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Wraps short-lived application keys with a non-exportable Android Keystore key.
 * Hardware-backed protection is used when the device provides it; StrongBox is
 * intentionally not required. The returned blob contains nonce + ciphertext.
 */
public final class KeystoreKeyWrapper {
    private static final String STORE = "AndroidKeyStore";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    private KeystoreKeyWrapper() {
    }

    @NonNull
    public static byte[] wrap(@NonNull String alias, @NonNull byte[] clearKey)
            throws Exception {
        SecretKey wrappingKey = getOrCreate(alias);
        byte[] nonce = new byte[NONCE_BYTES];
        RANDOM.nextBytes(nonce);
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.ENCRYPT_MODE, wrappingKey, new GCMParameterSpec(TAG_BITS, nonce));
        cipher.updateAAD(alias.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        byte[] encrypted = cipher.doFinal(clearKey);
        byte[] result = new byte[nonce.length + encrypted.length];
        System.arraycopy(nonce, 0, result, 0, nonce.length);
        System.arraycopy(encrypted, 0, result, nonce.length, encrypted.length);
        return result;
    }

    @NonNull
    public static byte[] unwrap(@NonNull String alias, @NonNull byte[] wrapped)
            throws Exception {
        if (wrapped.length <= NONCE_BYTES) {
            throw new IllegalArgumentException("Invalid wrapped key");
        }
        SecretKey wrappingKey = getExisting(alias);
        byte[] nonce = new byte[NONCE_BYTES];
        System.arraycopy(wrapped, 0, nonce, 0, nonce.length);
        byte[] encrypted = new byte[wrapped.length - nonce.length];
        System.arraycopy(wrapped, nonce.length, encrypted, 0, encrypted.length);
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.DECRYPT_MODE, wrappingKey, new GCMParameterSpec(TAG_BITS, nonce));
        cipher.updateAAD(alias.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return cipher.doFinal(encrypted);
    }

    private static SecretKey getExisting(String alias) throws Exception {
        KeyStore keyStore = KeyStore.getInstance(STORE);
        keyStore.load(null);
        if (!keyStore.containsAlias(alias)) {
            throw new KeyStoreException("Wrapping key is unavailable");
        }
        KeyStore.Entry entry = keyStore.getEntry(alias, null);
        if (!(entry instanceof KeyStore.SecretKeyEntry)) {
            throw new KeyStoreException("Wrapping key entry is invalid");
        }
        return ((KeyStore.SecretKeyEntry) entry).getSecretKey();
    }

    private static SecretKey getOrCreate(String alias) throws Exception {
        KeyStore keyStore = KeyStore.getInstance(STORE);
        keyStore.load(null);
        if (keyStore.containsAlias(alias)) {
            KeyStore.Entry entry = keyStore.getEntry(alias, null);
            if (!(entry instanceof KeyStore.SecretKeyEntry)) {
                throw new KeyStoreException("Wrapping key entry is invalid");
            }
            return ((KeyStore.SecretKeyEntry) entry).getSecretKey();
        }
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE);
        generator.init(new KeyGenParameterSpec.Builder(alias,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build());
        return generator.generateKey();
    }
}
