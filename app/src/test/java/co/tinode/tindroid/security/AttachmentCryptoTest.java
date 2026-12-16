package co.tinode.tindroid.security;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class AttachmentCryptoTest {
    @Test
    public void roundTripUsesMultipleAuthenticatedChunks() throws Exception {
        byte[] source = new byte[8193];
        for (int i = 0; i < source.length; i++) {
            source[i] = (byte) (i * 31);
        }
        byte[] key = AttachmentCrypto.newFileKey();
        byte[] encrypted = encrypt(source, key, 1024);

        ByteArrayOutputStream restored = new ByteArrayOutputStream();
        assertEquals(source.length, AttachmentCrypto.decrypt(
                new ByteArrayInputStream(encrypted), restored, key));
        assertArrayEquals(source, restored.toByteArray());
    }

    @Test
    public void emptyAttachmentHasAuthenticatedManifest() throws Exception {
        byte[] key = AttachmentCrypto.newFileKey();
        byte[] encrypted = encrypt(new byte[0], key, 1024);
        ByteArrayOutputStream restored = new ByteArrayOutputStream();

        assertEquals(0, AttachmentCrypto.decrypt(new ByteArrayInputStream(encrypted), restored, key));
        assertEquals(0, restored.size());
    }

    @Test
    public void encryptionHandlesZeroLengthReadsWithoutStalling() throws Exception {
        byte[] source = "input stream temporarily returned zero".getBytes(StandardCharsets.UTF_8);
        InputStream zeroOnce = new ByteArrayInputStream(source) {
            private boolean zeroReturned;

            @Override
            public synchronized int read(byte[] buffer, int offset, int length) {
                if (!zeroReturned) {
                    zeroReturned = true;
                    return 0;
                }
                return super.read(buffer, offset, length);
            }
        };
        byte[] key = AttachmentCrypto.newFileKey();
        ByteArrayOutputStream encrypted = new ByteArrayOutputStream();

        AttachmentCrypto.encrypt(zeroOnce, encrypted, key, 8);

        ByteArrayOutputStream restored = new ByteArrayOutputStream();
        AttachmentCrypto.decrypt(new ByteArrayInputStream(encrypted.toByteArray()), restored, key);
        assertArrayEquals(source, restored.toByteArray());
    }

    @Test
    public void truncationAtEveryChunkBoundaryIsRejectedWithoutReleasingPlaintext() throws Exception {
        byte[] key = AttachmentCrypto.newFileKey();
        byte[] encrypted = encrypt(new byte[2500], key, 1024);
        List<int[]> frames = chunkFrames(encrypted);

        assertEquals(3, frames.size());
        for (int[] frame : frames) {
            byte[] truncatedAtBoundary = Arrays.copyOf(encrypted, frame[1]);
            assertRejectedWithoutPlaintext(truncatedAtBoundary, key, EOFException.class);
        }
    }

    @Test
    public void missingFinalManifestIsRejected() throws Exception {
        byte[] key = AttachmentCrypto.newFileKey();
        byte[] encrypted = encrypt("attachment".getBytes(StandardCharsets.UTF_8), key, 4);
        int footerStart = footerStart(encrypted);
        byte[] withoutManifest = Arrays.copyOf(encrypted, footerStart);

        assertRejectedWithoutPlaintext(withoutManifest, key, EOFException.class);
    }

    @Test
    public void truncatedManifestIsRejected() throws Exception {
        byte[] key = AttachmentCrypto.newFileKey();
        byte[] encrypted = encrypt("attachment".getBytes(StandardCharsets.UTF_8), key, 4);
        byte[] truncated = Arrays.copyOf(encrypted, encrypted.length - 1);

        assertRejectedWithoutPlaintext(truncated, key, EOFException.class);
    }

    @Test
    public void corruptedChunkCiphertextIsRejected() throws Exception {
        byte[] key = AttachmentCrypto.newFileKey();
        byte[] encrypted = encrypt("secret attachment".getBytes(StandardCharsets.UTF_8), key, 1024);
        int[] first = chunkFrames(encrypted).get(0);
        encrypted[first[0] + 4 + AttachmentCrypto.NONCE_BYTES] ^= 1;

        assertRejectedWithoutPlaintext(encrypted, key, GeneralSecurityException.class);
    }

    @Test
    public void wrongKeyIsRejected() throws Exception {
        byte[] key = AttachmentCrypto.newFileKey();
        byte[] encrypted = encrypt(new byte[] {1, 2, 3}, key, 2);

        assertRejectedWithoutPlaintext(encrypted, AttachmentCrypto.newFileKey(),
                GeneralSecurityException.class);
    }

    @Test
    public void reorderedChunksAreRejected() throws Exception {
        byte[] key = AttachmentCrypto.newFileKey();
        byte[] encrypted = encrypt(new byte[2500], key, 1024);
        List<int[]> frames = chunkFrames(encrypted);
        ByteArrayOutputStream reordered = new ByteArrayOutputStream();

        int headerEnd = frames.get(0)[0];
        reordered.write(encrypted, 0, headerEnd);
        writeRange(reordered, encrypted, frames.get(1));
        writeRange(reordered, encrypted, frames.get(0));
        writeRange(reordered, encrypted, frames.get(2));
        reordered.write(encrypted, footerStart(encrypted), encrypted.length - footerStart(encrypted));

        assertRejectedWithoutPlaintext(reordered.toByteArray(), key, GeneralSecurityException.class);
    }

    @Test
    public void manifestTamperingIsRejected() throws Exception {
        byte[] key = AttachmentCrypto.newFileKey();
        byte[] encrypted = encrypt("secret".getBytes(StandardCharsets.UTF_8), key, 1024);
        encrypted[encrypted.length - 1] ^= 1;

        assertRejectedWithoutPlaintext(encrypted, key, GeneralSecurityException.class);
    }

    @Test
    public void trailingBytesAreRejected() throws Exception {
        byte[] key = AttachmentCrypto.newFileKey();
        byte[] encrypted = encrypt("secret".getBytes(StandardCharsets.UTF_8), key, 1024);
        byte[] withTrailingByte = Arrays.copyOf(encrypted, encrypted.length + 1);
        withTrailingByte[withTrailingByte.length - 1] = 7;

        assertRejectedWithoutPlaintext(withTrailingByte, key, IOException.class);
    }

    @Test
    public void eachEncryptionGetsDifferentCiphertext() throws Exception {
        byte[] key = AttachmentCrypto.newFileKey();
        byte[] plain = "same plaintext".getBytes(StandardCharsets.UTF_8);

        byte[] first = encrypt(plain, key, 1024);
        byte[] second = encrypt(plain, key, 1024);

        assertEquals(false, Arrays.equals(first, second));
    }

    private static byte[] encrypt(byte[] plain, byte[] key, int chunkBytes) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        AttachmentCrypto.encrypt(new ByteArrayInputStream(plain), output, key, chunkBytes);
        return output.toByteArray();
    }

    private static void assertRejectedWithoutPlaintext(byte[] encrypted, byte[] key,
                                                        Class<? extends Throwable> exceptionType) {
        ByteArrayOutputStream restored = new ByteArrayOutputStream();
        assertThrows(exceptionType, () -> AttachmentCrypto.decrypt(
                new ByteArrayInputStream(encrypted), restored, key));
        assertEquals("Unverified plaintext must not be released", 0, restored.size());
    }

    private static List<int[]> chunkFrames(byte[] encrypted) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(encrypted));
        byte[] magic = new byte[7];
        in.readFully(magic);
        in.readInt(); // chunk size
        int position = 11;
        List<int[]> frames = new ArrayList<>();
        while (true) {
            int length = in.readInt();
            if (length == -1) {
                return frames;
            }
            int start = position;
            int frameLength = 4 + AttachmentCrypto.NONCE_BYTES + length + 16;
            position += frameLength;
            frames.add(new int[] {start, position});
            in.skipNBytes(AttachmentCrypto.NONCE_BYTES + length + 16);
        }
    }

    private static int footerStart(byte[] encrypted) throws IOException {
        List<int[]> frames = chunkFrames(encrypted);
        return frames.isEmpty() ? 11 : frames.get(frames.size() - 1)[1];
    }

    private static void writeRange(ByteArrayOutputStream output, byte[] source, int[] range) {
        output.write(source, range[0], range[1] - range[0]);
    }
}
