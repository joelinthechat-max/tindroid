package co.tinode.tindroid.security;

/**
 * JNI entry point for the pinned Vodozemac 0.12.0 Olm/Megolm engine.
 *
 * Native methods return JSON. Session/account pickle values contain secret
 * material: callers must immediately wrap them with E2eeCryptoEngine's
 * Android-Keystore-backed protectLocalState() before writing to persistent
 * storage, and must never log or upload unwrapped pickle strings.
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

    /** Returns a new Olm account, public identity keys, unpublished one-time keys and fallback key. */
    public static native String nativeCreateAccount();

    /** Creates an outbound Olm session from a remote Curve25519 identity and one-time key (base64). */
    public static native String nativeCreateOutboundSession(String accountPickleJson,
            String remoteIdentityKeyBase64, String remoteOneTimeKeyBase64);

    /** Accepts an inbound Olm pre-key message and returns the session plus its first plaintext. */
    public static native String nativeAcceptPreKey(String accountPickleJson,
            String remoteIdentityKeyBase64, String preKeyMessageJson);

    /** Signs a canonical public-key bundle with the account's permanent Ed25519 identity key. */
    public static native String nativeSign(String accountPickleJson, String message);

    /** Verifies a signed public-key bundle using the advertised Ed25519 fingerprint key. */
    public static native String nativeVerify(String signingKeyBase64, String message, String signatureBase64);

    /** Encrypts one private-chat message; persist the returned updated session pickle. */
    public static native String nativeOlmEncrypt(String sessionPickleJson, String plaintext);

    /** Decrypts one private-chat message; persist the returned updated session pickle. */
    public static native String nativeOlmDecrypt(String sessionPickleJson, String olmMessageJson);

    /** Creates an outbound Megolm group session and exports its authenticated session key. */
    public static native String nativeMegolmCreate();

    /** Encrypts one group message; persist the returned updated outbound session pickle. */
    public static native String nativeMegolmEncrypt(String sessionPickleJson, String plaintext);

    /** Creates an inbound Megolm session from a session key delivered over authenticated Olm. */
    public static native String nativeMegolmInboundCreate(String sessionKeyBase64);

    /** Decrypts one group message; persist the returned updated inbound session pickle. */
    public static native String nativeMegolmDecrypt(String sessionPickleJson, String megolmMessageBase64);

    /** Runs native serialization and cryptographic round-trip checks. */
    public static native String nativeSelfTest();
}
