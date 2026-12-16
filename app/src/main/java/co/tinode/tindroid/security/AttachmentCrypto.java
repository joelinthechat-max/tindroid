package co.tinode.tindroid.security;

import androidx.annotation.NonNull;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Streaming authenticated attachment container.
 *
 * Version 2 authenticates every chunk and a final manifest containing the
 * total plaintext length and chunk count. Decryption stages verified chunks
 * in an app-private temporary file and copies them to the caller's stream
 * only after the final manifest and end-of-file have both been verified.
 *
 * The caller must deliver the file key only through an established E2EE
 * session. This class does not implement key exchange or key delivery.
 */
public final class AttachmentCrypto {
    public static final int KEY_BYTES = 32;
    public static final int NONCE_BYTES = 12;
    public static final int TAG_BITS = 128;
    public static final int DEFAULT_CHUNK_BYTES = 1024 * 1024;

    private static final byte[] MAGIC = "6PINAE2".getBytes(StandardCharsets.US_ASCII);
    private static final int END_MARKER = -1;
    private static final int MAX_CHUNK_BYTES = 4 * 1024 * 1024;
    private static final SecureRandom RANDOM = new SecureRandom();

    private AttachmentCrypto() {
    }

    @NonNull
    public static byte[] newFileKey() {
        byte[] key = new byte[KEY_BYTES];
        RANDOM.nextBytes(key);
        return key;
    }

    public static long encrypt(@NonNull InputStream plaintext, @NonNull OutputStream ciphertext,
                               @NonNull byte[] fileKey, int chunkBytes)
            throws IOException, GeneralSecurityException {
        validateKey(fileKey);
        validateChunkSize(chunkBytes);

        DataOutputStream out = new DataOutputStream(ciphertext);
        out.write(MAGIC);
        out.writeInt(chunkBytes);

        byte[] buffer = new byte[chunkBytes];
        long total = 0;
        long chunks = 0;
        int read;
        while ((read = readChunk(plaintext, buffer)) != -1) {
            if (chunks == Long.MAX_VALUE || total > Long.MAX_VALUE - read) {
                throw new IOException("Attachment is too large");
            }

            byte[] nonce = randomNonce();
            byte[] encrypted = cipher(Cipher.ENCRYPT_MODE, fileKey, nonce,
                    chunkAad(chunkBytes, chunks)).doFinal(buffer, 0, read);

            out.writeInt(read);
            out.write(nonce);
            out.write(encrypted);

            total += read;
            chunks++;
        }

        // The manifest is authenticated independently and proves that the
        // stream ended intentionally rather than at a chunk boundary.
        byte[] manifestNonce = randomNonce();
        byte[] manifestTag = cipher(Cipher.ENCRYPT_MODE, fileKey, manifestNonce,
                manifestAad(chunkBytes, chunks, total)).doFinal();
        out.writeInt(END_MARKER);
        out.writeLong(chunks);
        out.writeLong(total);
        out.write(manifestNonce);
        out.write(manifestTag);
        out.flush();
        return total;
    }

    public static long decrypt(@NonNull InputStream ciphertext, @NonNull OutputStream plaintext,
                               @NonNull byte[] fileKey)
            throws IOException, GeneralSecurityException {
        validateKey(fileKey);

        DataInputStream in = new DataInputStream(ciphertext);
        byte[] magic = new byte[MAGIC.length];
        in.readFully(magic);
        if (!Arrays.equals(MAGIC, magic)) {
            throw new IOException("Unsupported 6PIN encrypted attachment format");
        }

        int chunkBytes = in.readInt();
        validateChunkSize(chunkBytes);

        // Do not expose even individually authenticated chunks until the
        // complete attachment manifest has been authenticated.
        File staged = File.createTempFile("6pin-attachment-", ".verified");
        try {
            if (!staged.setReadable(false, false) || !staged.setWritable(false, false)
                    || !staged.setReadable(true, true) || !staged.setWritable(true, true)) {
                throw new IOException("Unable to protect temporary attachment");
            }

            long total = 0;
            long chunks = 0;
            try (FileOutputStream stagedOut = new FileOutputStream(staged)) {
                byte[] encryptedBuffer = new byte[chunkBytes + 16];
                while (true) {
                    int plainLength = in.readInt();
                    if (plainLength == END_MARKER) {
                        break;
                    }
                    if (plainLength <= 0 || plainLength > chunkBytes) {
                        throw new IOException("Invalid encrypted attachment chunk length");
                    }
                    if (chunks == Long.MAX_VALUE || total > Long.MAX_VALUE - plainLength) {
                        throw new IOException("Attachment is too large");
                    }

                    byte[] nonce = new byte[NONCE_BYTES];
                    in.readFully(nonce);
                    int encryptedLength = plainLength + 16;
                    in.readFully(encryptedBuffer, 0, encryptedLength);

                    byte[] decoded = cipher(Cipher.DECRYPT_MODE, fileKey, nonce,
                            chunkAad(chunkBytes, chunks)).doFinal(encryptedBuffer, 0, encryptedLength);
                    if (decoded.length != plainLength) {
                        throw new IOException("Encrypted attachment length mismatch");
                    }

                    stagedOut.write(decoded);
                    total += decoded.length;
                    chunks++;
                }
                stagedOut.flush();
            }

            // readLong/readFully deliberately fail on a missing or truncated
            // manifest. EOF is never treated as successful completion.
            long manifestChunks = in.readLong();
            long manifestTotal = in.readLong();
            byte[] manifestNonce = new byte[NONCE_BYTES];
            byte[] manifestTag = new byte[16];
            in.readFully(manifestNonce);
            in.readFully(manifestTag);

            if (manifestChunks != chunks || manifestTotal != total) {
                throw new IOException("Encrypted attachment manifest mismatch");
            }

            byte[] verified = cipher(Cipher.DECRYPT_MODE, fileKey, manifestNonce,
                    manifestAad(chunkBytes, manifestChunks, manifestTotal)).doFinal(manifestTag);
            if (verified.length != 0) {
                throw new IOException("Invalid encrypted attachment manifest");
            }
            if (in.read() != -1) {
                throw new IOException("Unexpected data after encrypted attachment manifest");
            }

            try (FileInputStream stagedIn = new FileInputStream(staged)) {
                byte[] copyBuffer = new byte[64 * 1024];
                int count;
                while ((count = stagedIn.read(copyBuffer)) != -1) {
                    plaintext.write(copyBuffer, 0, count);
                }
                plaintext.flush();
            }
            return total;
        } finally {
            // Best-effort deletion on success and every failure path.
            if (!staged.delete() && staged.exists()) {
                staged.deleteOnExit();
            }
        }
    }

    private static byte[] randomNonce() {
        byte[] nonce = new byte[NONCE_BYTES];
        RANDOM.nextBytes(nonce);
        return nonce;
    }

    private static int readChunk(InputStream in, byte[] buffer) throws IOException {
        int offset = 0;
        while (offset < buffer.length) {
            int count = in.read(buffer, offset, buffer.length - offset);
            if (count == -1) {
                return offset == 0 ? -1 : offset;
            }
            if (count == 0) {
                // InputStream implementations may legally make a zero-length
                // read without reaching EOF. Fall back to a single-byte read
                // so a broken or unusual stream cannot make encryption spin.
                int value = in.read();
                if (value == -1) {
                    return offset == 0 ? -1 : offset;
                }
                buffer[offset++] = (byte) value;
                continue;
            }
            offset += count;
        }
        return offset;
    }

    private static Cipher cipher(int mode, byte[] key, byte[] nonce, byte[] aad)
            throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_BITS, nonce));
        cipher.updateAAD(aad);
        return cipher;
    }

    private static byte[] chunkAad(int chunkBytes, long index) {
        return ByteBuffer.allocate(MAGIC.length + 4 + 8)
                .put(MAGIC).putInt(chunkBytes).putLong(index).array();
    }

    private static byte[] manifestAad(int chunkBytes, long chunks, long total) {
        return ByteBuffer.allocate(MAGIC.length + 4 + 8 + 8)
                .put(MAGIC).putInt(chunkBytes).putLong(chunks).putLong(total).array();
    }

    private static void validateKey(byte[] key) {
        if (key.length != KEY_BYTES) {
            throw new IllegalArgumentException("Attachment keys must be 256 bits");
        }
    }

    private static void validateChunkSize(int chunkBytes) {
        if (chunkBytes < 1 || chunkBytes > MAX_CHUNK_BYTES) {
            throw new IllegalArgumentException("Invalid attachment chunk size");
        }
    }
}
