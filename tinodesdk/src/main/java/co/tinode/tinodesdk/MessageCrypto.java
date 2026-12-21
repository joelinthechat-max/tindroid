package co.tinode.tinodesdk;

import java.util.Map;

import co.tinode.tinodesdk.model.Drafty;

/**
 * Message transformation boundary for end-to-end encryption.
 *
 * Implementations must persist ciphertext envelopes and local-only encrypted
 * rendering copies; they must never return plaintext to the transport/storage
 * path. Implementations are responsible for authenticated key exchange and
 * ratchet-state persistence.
 */
public interface MessageCrypto {
    /** Encrypt a new P2P message and add any device-local encrypted metadata to headers. */
    Drafty encrypt(Topic topic, Drafty plaintext, Map<String, Object> headers) throws Exception;

    /** Decrypt a newly received P2P envelope and add a device-local encrypted rendering copy. */
    Drafty decrypt(Topic topic, String senderUid, Drafty ciphertext,
                   Map<String, Object> headers) throws Exception;

    /** Restore content for display from a stored ciphertext row without changing the row. */
    Drafty restoreForDisplay(Topic topic, Drafty storedContent,
                             Map<String, Object> headers) throws Exception;

    /** Return true only for a recognized, versioned encrypted envelope. */
    boolean isEncrypted(Drafty content);
}
