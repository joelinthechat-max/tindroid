package co.tinode.tindroid.security;

/**
 * JNI entry point for the pinned Vodozemac 0.12.0 native engine.
 *
 * This bridge currently exposes a native self-test. Production message/session
 * APIs must be added here before the app may claim end-to-end encryption.
 */
public final class VodozemacBridge {
    private static final boolean AVAILABLE;

    static {
        boolean loaded;
        try {
            System.loadLibrary("sixpin_e2ee");
            loaded = true;
        } catch (UnsatisfiedLinkError error) {
            loaded = false;
        }
        AVAILABLE = loaded;
    }

    private VodozemacBridge() { }

    public static boolean isAvailable() {
        return AVAILABLE;
    }

    /** Runs native Olm/Megolm serialization and Megolm round-trip checks. */
    public static native String nativeSelfTest();
}
