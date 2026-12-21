package co.tinode.tinodesdk;

/**
 * Fail-closed boundary for user-authored chat payloads.
 *
 * <p>This branch does not contain an authenticated E2EE session provider or an
 * envelope verifier. Consequently this gate intentionally remains unavailable:
 * accepting arbitrary Drafty as "encrypted" would create a plaintext downgrade
 * path. Replace this policy only together with a verified protocol integration
 * which encrypts before persistence and validates envelopes on retry.</p>
 */
public final class E2eeSendGate {
    private static final String FAILURE_MESSAGE =
            "End-to-end encryption is unavailable; refusing to send an unencrypted message";

    private E2eeSendGate() {
    }

    /** Returns true only when a real E2EE provider has been integrated and verified. */
    public static boolean isReady() {
        return false;
    }

    /** A resolved provider must implement this gate rather than toggling a preference. */
    public static void requireReady() throws E2eeUnavailableException {
        if (!isReady()) {
            throw new E2eeUnavailableException(FAILURE_MESSAGE);
        }
    }

    /** Creates a rejected SDK promise without persisting or transmitting its payload. */
    public static <T> PromisedReply<T> blockedReply() {
        return new PromisedReply<>(new E2eeUnavailableException(FAILURE_MESSAGE));
    }

    public static final class E2eeUnavailableException extends Exception {
        public E2eeUnavailableException(String message) {
            super(message);
        }
    }
}
