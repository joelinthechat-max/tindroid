package co.tinode.tindroid.security;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.fail;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;

import org.junit.Test;

public class E2eeCryptoEngineTest {
    private static final byte[] KEY = new byte[32];
    private static final byte[] AAD = "topic:grp123|message:42".getBytes(StandardCharsets.UTF_8);
    private static final byte[] PLAINTEXT = "private test message".getBytes(StandardCharsets.UTF_8);

    @Test
    public void encryptDecryptRoundTrip() throws Exception {
        byte[] envelope = E2eeCryptoEngine.encrypt(PLAINTEXT, KEY, AAD);
        assertArrayEquals(PLAINTEXT, E2eeCryptoEngine.decrypt(envelope, KEY, AAD));
    }

    @Test
    public void eachEncryptionUsesFreshNonce() throws Exception {
        byte[] first = E2eeCryptoEngine.encrypt(PLAINTEXT, KEY, AAD);
        byte[] second = E2eeCryptoEngine.encrypt(PLAINTEXT, KEY, AAD);
        assertNotEquals(Arrays.toString(first), Arrays.toString(second));
    }

    @Test
    public void wrongAssociatedDataIsRejected() throws Exception {
        byte[] envelope = E2eeCryptoEngine.encrypt(PLAINTEXT, KEY, AAD);
        try {
            E2eeCryptoEngine.decrypt(envelope, KEY,
                    "different-topic".getBytes(StandardCharsets.UTF_8));
            fail("Expected authentication failure");
        } catch (GeneralSecurityException expected) {
            // Expected: context binding prevents moving ciphertext to another topic/message.
        }
    }

    @Test
    public void tamperingIsRejected() throws Exception {
        byte[] envelope = E2eeCryptoEngine.encrypt(PLAINTEXT, KEY, AAD);
        envelope[envelope.length - 1] ^= 1;
        try {
            E2eeCryptoEngine.decrypt(envelope, KEY, AAD);
            fail("Expected authentication failure");
        } catch (GeneralSecurityException expected) {
            // Expected: GCM authentication tag detects modification.
        }
    }

    @Test
    public void truncatedEnvelopeIsRejected() throws Exception {
        try {
            E2eeCryptoEngine.decrypt(new byte[] {'6', 'P'}, KEY, AAD);
            fail("Expected malformed-envelope failure");
        } catch (GeneralSecurityException expected) {
            // Expected.
        }
    }

    @Test
    public void wrongKeyLengthIsRejected() throws Exception {
        try {
            E2eeCryptoEngine.encrypt(PLAINTEXT, new byte[16], AAD);
            fail("Expected key-length failure");
        } catch (IllegalArgumentException expected) {
            // Expected: only 256-bit session keys are accepted.
        }
    }
}
