package co.tinode.tindroid.security;

import androidx.annotation.NonNull;

/**
 * Central policy for deciding whether a message may be sent.
 *
 * This deliberately does not implement a protocol. Once E2EE is required for a
 * conversation, a missing session is a hard failure: callers must not publish
 * the original Drafty payload as plaintext.
 */
public final class E2eeSendGate {
    public enum Decision {
        ALLOW_ENCRYPTED,
        ALLOW_LEGACY_PLAINTEXT,
        BLOCK_NO_SESSION
    }

    private E2eeSendGate() {
    }

    @NonNull
    public static Decision decide(boolean encryptionRequired, boolean sessionEstablished) {
        if (sessionEstablished) {
            return Decision.ALLOW_ENCRYPTED;
        }
        return encryptionRequired ? Decision.BLOCK_NO_SESSION : Decision.ALLOW_LEGACY_PLAINTEXT;
    }

    @NonNull
    public static String explain(@NonNull Decision decision) {
        switch (decision) {
            case ALLOW_ENCRYPTED:
                return "Encrypted session is ready.";
            case ALLOW_LEGACY_PLAINTEXT:
                return "This conversation is using legacy transport and is not end-to-end encrypted.";
            case BLOCK_NO_SESSION:
            default:
                return "This message was not sent because an encrypted session could not be established.";
        }
    }
}
