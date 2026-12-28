package co.tinode.tinodesdk;

import java.util.Map;

import co.tinode.tinodesdk.model.Drafty;
import co.tinode.tinodesdk.model.ServerMessage;

/**
 * Message transformation boundary for end-to-end encryption.
 *
 * Implementations must persist ciphertext envelopes and local-only encrypted
 * rendering copies; they must never return plaintext to the transport/storage
 * path. They are responsible for authenticated key exchange and ratchet state.
 */
public interface MessageCrypto {
    /** Encrypt a new P2P message and add device-local encrypted metadata to headers. */
    Drafty encrypt(Topic topic, Drafty plaintext, Map<String, Object> headers) throws Exception;

    /** Decrypt a newly received P2P envelope and add a device-local encrypted rendering copy. */
    Drafty decrypt(Topic topic, String senderUid, Drafty ciphertext,
                   Map<String, Object> headers) throws Exception;

    /** Publish a private group message using Megolm and Olm-protected session-key shares. */
    default PromisedReply<ServerMessage> publishGroupMessage(
            Topic topic, Drafty plaintext, Map<String, Object> headers) throws Exception {
        return new PromisedReply<>(new IllegalStateException(
                "Private group encryption is unavailable; refusing plaintext publication"));
    }

    /** Identify a hidden, Olm-encrypted Megolm session-key control message. */
    default boolean isGroupControlMessage(Drafty content) {
        return false;
    }

    /** Process a group key-share control message; it must never be rendered as chat content. */
    default void handleGroupControlMessage(Topic topic, String senderUid, Drafty control)
            throws Exception {
        throw new IllegalStateException("Private group key exchange is unavailable");
    }

    /** Return true only for a recognized, versioned Megolm ciphertext envelope. */
    default boolean isGroupEncrypted(Drafty content) {
        return false;
    }

    /** Decrypt an incoming Megolm message and attach a sealed device-local rendering copy. */
    default Drafty decryptGroupMessage(Topic topic, String senderUid, Drafty ciphertext,
                                       Map<String, Object> headers) throws Exception {
        throw new IllegalStateException("Private group decryption is unavailable");
    }

    /**
     * Called only after the ciphertext and sealed rendering copy are durably committed
     * by the local message store. Implementations may then clear a recovery journal.
     */
    default void messagePersisted(Topic topic, String senderUid, Drafty ciphertext) throws Exception {
        // Stateless crypto providers do not need a commit acknowledgement.
    }

    /** Restore content for display from a stored ciphertext row without changing the row. */
    Drafty restoreForDisplay(Topic topic, Drafty storedContent,
                             Map<String, Object> headers) throws Exception;

    /** Return true only for a recognized, versioned Olm ciphertext envelope. */
    boolean isEncrypted(Drafty content);
}
