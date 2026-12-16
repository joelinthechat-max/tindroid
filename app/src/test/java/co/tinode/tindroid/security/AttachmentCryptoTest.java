package co.tinode.tindroid.security;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;

public class AttachmentCryptoTest {
    @Test
    public void roundTripUsesMultipleAuthenticatedChunks() throws Exception {
        byte[] source = new byte[8193];
        for (int i = 0; i < source.length; i++) {
            source[i] = (byte) (i * 31);
        }
        byte[] key = AttachmentCrypto.newFileKey();
        ByteArrayOutputStream encrypted = new ByteArrayOutputStream();
        assertEquals(source.length, AttachmentCrypto.encrypt(new ByteArrayInputStream(source),
                encrypted, key, 1024));

        ByteArrayOutputStream restored = new ByteArrayOutputStream();
        assertEquals(source.length, AttachmentCrypto.decrypt(
                new ByteArrayInputStream(encrypted.toByteArray()), restored, key));
        assertArrayEquals(source, restored.toByteArray());
    }

    @Test
    public void tamperingIsRejected() throws Exception {
        byte[] key = AttachmentCrypto.newFileKey();
        ByteArrayOutputStream encrypted = new ByteArrayOutputStream();
        AttachmentCrypto.encrypt(new ByteArrayInputStream("secret".getBytes(StandardCharsets.UTF_8)),
                encrypted, key, 1024);
        byte[] bytes = encrypted.toByteArray();
        bytes[bytes.length - 1] ^= 1;
        assertThrows(GeneralSecurityException.class, () -> AttachmentCrypto.decrypt(
                new ByteArrayInputStream(bytes), new ByteArrayOutputStream(), key));
    }

    @Test
    public void wrongKeyIsRejected() throws Exception {
        byte[] encrypted;
        byte[] key = AttachmentCrypto.newFileKey();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        AttachmentCrypto.encrypt(new ByteArrayInputStream(new byte[] {1, 2, 3}), output, key, 2);
        encrypted = output.toByteArray();
        assertThrows(GeneralSecurityException.class, () -> AttachmentCrypto.decrypt(
                new ByteArrayInputStream(encrypted), new ByteArrayOutputStream(),
                AttachmentCrypto.newFileKey()));
    }

    @Test
    public void eachEncryptionGetsDifferentCiphertext() throws Exception {
        byte[] key = AttachmentCrypto.newFileKey();
        byte[] plain = "same plaintext".getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream first = new ByteArrayOutputStream();
        ByteArrayOutputStream second = new ByteArrayOutputStream();
        AttachmentCrypto.encrypt(new ByteArrayInputStream(plain), first, key, 1024);
        AttachmentCrypto.encrypt(new ByteArrayInputStream(plain), second, key, 1024);
        assertEquals(false, Arrays.equals(first.toByteArray(), second.toByteArray()));
    }
}
