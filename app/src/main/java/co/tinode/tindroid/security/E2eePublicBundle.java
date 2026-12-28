package co.tinode.tindroid.security;

import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Iterator;
import java.util.Locale;

/**
 * Public, signed per-installation Olm identity bundle.
 *
 * This object contains only public data. The account pickle passed to create()
 * is secret and must remain in Keystore-sealed local storage.
 */
public final class E2eePublicBundle {
    public static final int CURRENT_VERSION = 1;

    public int version;
    public String user_id;
    public String device_id;
    public String curve25519;
    public String ed25519;
    public String fallback_key_id;
    public String fallback_key;
    public String signature;

    public E2eePublicBundle() { }

    public static E2eePublicBundle create(String userId, String deviceId, String accountJson)
            throws JSONException {
        if (userId == null || userId.isEmpty() || deviceId == null || deviceId.isEmpty()
                || accountJson == null || accountJson.isEmpty() || !VodozemacBridge.isAvailable()) {
            throw new IllegalArgumentException("A logged-in user, device ID and Vodozemac account are required");
        }

        JSONObject account = new JSONObject(accountJson);
        String accountPickle = account.getString("account_pickle");
        JSONObject identity = account.getJSONObject("identity_keys");

        E2eePublicBundle bundle = new E2eePublicBundle();
        bundle.version = CURRENT_VERSION;
        bundle.user_id = userId;
        bundle.device_id = deviceId;
        bundle.curve25519 = identity.getString("curve25519");
        bundle.ed25519 = identity.getString("ed25519");

        JSONObject fallback = account.getJSONObject("fallback_key");
        Iterator<String> keyIds = fallback.keys();
        if (!keyIds.hasNext()) {
            throw new IllegalStateException("The Olm account has no published fallback key");
        }
        bundle.fallback_key_id = keyIds.next();
        bundle.fallback_key = fallback.getString(bundle.fallback_key_id);

        JSONObject signed = new JSONObject(VodozemacBridge.nativeSign(
                accountPickle, bundle.canonicalPayload()));
        if (!bundle.ed25519.equals(signed.getString("signing_key"))) {
            throw new SecurityException("Vodozemac returned a signing key which does not match the account identity");
        }
        bundle.signature = signed.getString("signature");
        if (!bundle.isValidFor(userId)) {
            throw new SecurityException("Newly generated identity bundle failed signature verification");
        }
        return bundle;
    }

    /**
     * Returns the explicit, stable public JSON wire representation. Do not use
     * an application-wide ObjectMapper here: its visibility/configuration can
     * omit public identity fields, including the signature.
     */
    public JSONObject toJsonObject() throws JSONException {
        return new JSONObject()
                .put("version", version)
                .put("user_id", user_id)
                .put("device_id", device_id)
                .put("curve25519", curve25519)
                .put("ed25519", ed25519)
                .put("fallback_key_id", fallback_key_id)
                .put("fallback_key", fallback_key)
                .put("signature", signature);
    }

    public boolean isValidFor(String expectedUserId) {
        if (version != CURRENT_VERSION || user_id == null || !user_id.equals(expectedUserId)
                || device_id == null || curve25519 == null || ed25519 == null
                || fallback_key_id == null || fallback_key == null || signature == null
                || !VodozemacBridge.isAvailable()) {
            return false;
        }
        try {
            JSONObject result = new JSONObject(VodozemacBridge.nativeVerify(
                    ed25519, canonicalPayload(), signature));
            return result.optBoolean("valid", false);
        } catch (Exception ignored) {
            return false;
        }
    }

    /** Stable canonical representation: fields are length-prefixed to avoid ambiguity. */
    public String canonicalPayload() {
        requireField(user_id);
        requireField(device_id);
        requireField(curve25519);
        requireField(ed25519);
        requireField(fallback_key_id);
        requireField(fallback_key);
        return "6PIN-E2EE-BUNDLE\n" + version + "\n"
                + field(user_id) + field(device_id) + field(curve25519)
                + field(ed25519) + field(fallback_key_id) + field(fallback_key);
    }

    public String fingerprint() {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(canonicalPayload().getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(String.format(Locale.ROOT, "%02x", b & 0xff));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    /** Full SHA-256 fingerprint grouped for manual comparison across a trusted channel. */
    public String formattedFingerprint() {
        return formatFingerprint(fingerprint());
    }

    public static String formatFingerprint(String value) {
        if (value == null || !value.matches("[0-9a-fA-F]{64}")) {
            throw new IllegalArgumentException("A complete SHA-256 fingerprint is required");
        }
        String hex = value.toUpperCase(Locale.ROOT);
        StringBuilder formatted = new StringBuilder(hex.length() + 15);
        for (int i = 0; i < hex.length(); i += 4) {
            if (i > 0) {
                formatted.append(i % 16 == 0 ? '\n' : ' ');
            }
            formatted.append(hex, i, Math.min(i + 4, hex.length()));
        }
        return formatted.toString();
    }

    /**
     * Returns the same safety number on both devices by hashing both verified
     * account/device fingerprints in deterministic order.
     */
    public static String sharedFingerprint(E2eePublicBundle first, E2eePublicBundle second) {
        if (first == null || second == null
                || !first.isValidFor(first.user_id) || !second.isValidFor(second.user_id)
                || first.user_id.equals(second.user_id) && first.device_id.equals(second.device_id)) {
            throw new IllegalArgumentException("Two valid, distinct 6PIN device identities are required");
        }
        String left = first.user_id + "\n" + first.device_id + "\n" + first.fingerprint();
        String right = second.user_id + "\n" + second.device_id + "\n" + second.fingerprint();
        if (left.compareTo(right) > 0) {
            String swap = left;
            left = right;
            right = swap;
        }
        try {
            byte[] material = ("6PIN-E2EE-SAFETY-NUMBER\n" + field(left) + field(right))
                    .getBytes(StandardCharsets.UTF_8);
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(material);
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(String.format(Locale.ROOT, "%02x", b & 0xff));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    public E2eePublicBundle copy() {
        E2eePublicBundle copy = new E2eePublicBundle();
        copy.version = version;
        copy.user_id = user_id;
        copy.device_id = device_id;
        copy.curve25519 = curve25519;
        copy.ed25519 = ed25519;
        copy.fallback_key_id = fallback_key_id;
        copy.fallback_key = fallback_key;
        copy.signature = signature;
        return copy;
    }

    private static String field(String value) {
        return value.length() + ":" + value + "\n";
    }

    private static void requireField(String value) {
        if (value == null || value.isEmpty()) {
            throw new IllegalStateException("Cannot sign an incomplete public identity bundle");
        }
    }
}
