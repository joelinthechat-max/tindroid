package co.tinode.tindroid.security;

import android.content.Context;
import android.content.SharedPreferences;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Per-device TOFU pinning for signed 6PIN identity bundles.
 *
 * A changed key is never silently accepted. User verification is a separate
 * action which must confirm the exact displayed fingerprint.
 */
public final class E2eeIdentityTrustStore {
    public enum State {
        INVALID,
        FIRST_SEEN,
        TRUSTED_TOFU,
        VERIFIED,
        IDENTITY_CHANGED
    }

    private static final String PREFS = "sixpin-e2ee-identity-trust";
    private static final String PREFIX = "identity.";
    private static final String VERIFIED_PREFIX = "verified.";
    private final SharedPreferences prefs;

    public E2eeIdentityTrustStore(Context context) {
        this(context, PREFS);
    }

    /**
     * Package-private preference namespace for instrumentation tests which
     * model separate app installations inside one emulator process. Production
     * callers always use the single per-installation default namespace.
     */
    E2eeIdentityTrustStore(Context context, String preferenceName) {
        if (context == null || preferenceName == null || preferenceName.isEmpty()) {
            throw new IllegalArgumentException("Context and trust-store namespace are required");
        }
        prefs = context.getApplicationContext().getSharedPreferences(
                preferenceName, Context.MODE_PRIVATE);
    }

    public synchronized State check(String expectedUserId, E2eePublicBundle bundle) {
        if (bundle == null || !bundle.isValidFor(expectedUserId)) {
            return State.INVALID;
        }
        String key = keyFor(bundle.user_id, bundle.device_id);
        String fingerprint = bundle.fingerprint();
        String pinned = prefs.getString(PREFIX + key, null);
        if (pinned == null) {
            if (!prefs.edit().putString(PREFIX + key, fingerprint).commit()) {
                return State.INVALID;
            }
            return State.FIRST_SEEN;
        }
        if (!pinned.equals(fingerprint)) {
            return State.IDENTITY_CHANGED;
        }
        return fingerprint.equals(prefs.getString(VERIFIED_PREFIX + key, null))
                ? State.VERIFIED : State.TRUSTED_TOFU;
    }

    /** Mark only the exact currently pinned fingerprint as user-verified. */
    public synchronized boolean markVerified(String userId, String deviceId, String fingerprint) {
        if (userId == null || deviceId == null || fingerprint == null) {
            return false;
        }
        String key = keyFor(userId, deviceId);
        String pinned = prefs.getString(PREFIX + key, null);
        return fingerprint.equals(pinned)
                && prefs.edit().putString(VERIFIED_PREFIX + key, fingerprint).commit();
    }

    private static String keyFor(String userId, String deviceId) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(
                    (userId + "\n" + deviceId).getBytes(StandardCharsets.UTF_8));
            StringBuilder out = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                out.append(String.format(java.util.Locale.ROOT, "%02x", b & 0xff));
            }
            return out.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }
}
