package co.tinode.tindroid.security;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import android.util.Log;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.json.JSONObject;

import java.security.GeneralSecurityException;
import java.util.UUID;

import co.tinode.tindroid.media.VxCard;

/**
 * Per-account Olm identity persistence.
 *
 * Private account pickles are sealed with an Android Keystore wrapping key.
 * The public signed bundle is stored separately and may be published in the
 * user's existing Tinode public card.
 */
public final class E2eeAccountRepository {
    private static final String TAG = "6PIN-E2EE";
    private static final String PREFS = "sixpin-e2ee-identities";
    private static final String DEVICE_ID_KEY = "device-id";
    private static final String ACCOUNT_PREFIX = "account.";
    private static final String BUNDLE_PREFIX = "bundle.";

    private final SharedPreferences prefs;
    private final ObjectMapper mapper;

    public E2eeAccountRepository(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        mapper = new ObjectMapper();
    }

    public synchronized String getOrCreateDeviceId() {
        String id = prefs.getString(DEVICE_ID_KEY, null);
        if (id != null && !id.isEmpty()) {
            return id;
        }
        id = UUID.randomUUID().toString();
        if (!prefs.edit().putString(DEVICE_ID_KEY, id).commit()) {
            throw new IllegalStateException("Could not persist this installation's E2EE device ID");
        }
        return id;
    }

    public synchronized String getAccountPickle(String userId) throws Exception {
        requireUser(userId);
        String encoded = prefs.getString(ACCOUNT_PREFIX + userId, null);
        if (encoded != null) {
            byte[] sealed = Base64.decode(encoded, Base64.NO_WRAP);
            return VodozemacStateStore.open(sealed, accountScope(userId));
        }

        requireNativeEngine();
        JSONObject created = new JSONObject(VodozemacBridge.nativeCreateAccount());
        if (created.has("error")) {
            throw new GeneralSecurityException("Vodozemac account creation failed");
        }
        String pickle = created.getString("account_pickle");
        byte[] sealed = VodozemacStateStore.seal(pickle, accountScope(userId));
        E2eePublicBundle bundle = E2eePublicBundle.create(userId, getOrCreateDeviceId(), created.toString());
        String bundleJson = mapper.writeValueAsString(bundle);

        // Persist both values atomically: no account can be left behind without
        // the corresponding signed public identity bundle.
        boolean stored = prefs.edit()
                .putString(ACCOUNT_PREFIX + userId, Base64.encodeToString(sealed, Base64.NO_WRAP))
                .putString(BUNDLE_PREFIX + userId, bundleJson)
                .commit();
        if (!stored) {
            throw new GeneralSecurityException("Could not persist the local E2EE identity");
        }
        return pickle;
    }

    public synchronized void saveAccountPickle(String userId, String accountPickle) throws Exception {
        requireUser(userId);
        if (accountPickle == null || accountPickle.isEmpty()) {
            throw new IllegalArgumentException("Updated Olm account pickle is required");
        }
        byte[] sealed = VodozemacStateStore.seal(accountPickle, accountScope(userId));
        if (!prefs.edit().putString(ACCOUNT_PREFIX + userId,
                Base64.encodeToString(sealed, Base64.NO_WRAP)).commit()) {
            throw new GeneralSecurityException("Could not persist the updated Olm account");
        }
    }

    public synchronized String loadSessionPickle(String userId, String peerUid, String peerDeviceId)
            throws Exception {
        requireUser(userId);
        String key = sessionPreferenceKey(userId, peerUid, peerDeviceId);
        String encoded = prefs.getString(key, null);
        if (encoded == null) {
            return null;
        }
        return VodozemacStateStore.open(Base64.decode(encoded, Base64.NO_WRAP),
                sessionScope(userId, peerUid, peerDeviceId));
    }

    public synchronized void saveSessionPickle(String userId, String peerUid, String peerDeviceId,
                                                 String sessionPickle) throws Exception {
        requireUser(userId);
        if (sessionPickle == null || sessionPickle.isEmpty()) {
            throw new IllegalArgumentException("Updated Olm session pickle is required");
        }
        byte[] sealed = VodozemacStateStore.seal(sessionPickle,
                sessionScope(userId, peerUid, peerDeviceId));
        if (!prefs.edit().putString(sessionPreferenceKey(userId, peerUid, peerDeviceId),
                Base64.encodeToString(sealed, Base64.NO_WRAP)).commit()) {
            throw new GeneralSecurityException("Could not persist the updated Olm session");
        }
    }

    /**
     * Atomically persist the advanced inbound ratchet and a Keystore-sealed
     * rendering copy before SQLite commits the received ciphertext row.
     * The pending record makes a redelivered message idempotently recoverable
     * after process death between ratchet advancement and SQLite persistence.
     */
    public synchronized void saveInboundProgress(String userId, String peerUid, String peerDeviceId,
                                                 String updatedAccountPickle, String sessionPickle,
                                                 String messageFingerprint, String localCopy) throws Exception {
        requireUser(userId);
        if (peerUid == null || peerUid.isEmpty() || peerDeviceId == null || peerDeviceId.isEmpty()
                || sessionPickle == null || sessionPickle.isEmpty()
                || messageFingerprint == null || messageFingerprint.isEmpty()
                || localCopy == null || localCopy.isEmpty()) {
            throw new IllegalArgumentException("Complete inbound Olm progress is required");
        }

        SharedPreferences.Editor editor = prefs.edit();
        if (updatedAccountPickle != null) {
            byte[] sealedAccount = VodozemacStateStore.seal(updatedAccountPickle, accountScope(userId));
            editor.putString(ACCOUNT_PREFIX + userId,
                    Base64.encodeToString(sealedAccount, Base64.NO_WRAP));
        }
        byte[] sealedSession = VodozemacStateStore.seal(sessionPickle,
                sessionScope(userId, peerUid, peerDeviceId));
        editor.putString(sessionPreferenceKey(userId, peerUid, peerDeviceId),
                Base64.encodeToString(sealedSession, Base64.NO_WRAP));

        JSONObject pending = new JSONObject();
        pending.put("message_fingerprint", messageFingerprint);
        pending.put("local_copy", localCopy);
        editor.putString(pendingInboundPreferenceKey(userId, peerUid, peerDeviceId), pending.toString());
        if (!editor.commit()) {
            throw new GeneralSecurityException("Could not atomically persist inbound Olm progress");
        }
    }

    /** Return a pending sealed local copy for this exact redelivered ciphertext, or null. */
    public synchronized String loadPendingInboundLocalCopy(String userId, String peerUid,
                                                            String peerDeviceId,
                                                            String messageFingerprint) throws Exception {
        requireUser(userId);
        String raw = prefs.getString(pendingInboundPreferenceKey(userId, peerUid, peerDeviceId), null);
        if (raw == null) {
            return null;
        }
        JSONObject pending = new JSONObject(raw);
        if (!messageFingerprint.equals(pending.optString("message_fingerprint"))) {
            throw new GeneralSecurityException(
                    "A previous inbound encrypted message is not yet committed; refusing to advance the ratchet");
        }
        String localCopy = pending.optString("local_copy", null);
        if (localCopy == null || localCopy.isEmpty()) {
            throw new GeneralSecurityException("Pending inbound encrypted message is incomplete");
        }
        return localCopy;
    }

    /** Clear only the pending record which matches the ciphertext just committed to SQLite. */
    public synchronized void clearPendingInbound(String userId, String peerUid, String peerDeviceId,
                                                 String messageFingerprint) throws Exception {
        requireUser(userId);
        String key = pendingInboundPreferenceKey(userId, peerUid, peerDeviceId);
        String raw = prefs.getString(key, null);
        if (raw == null) {
            return;
        }
        JSONObject pending = new JSONObject(raw);
        if (!messageFingerprint.equals(pending.optString("message_fingerprint"))) {
            throw new GeneralSecurityException("Pending inbound message fingerprint changed unexpectedly");
        }
        if (!prefs.edit().remove(key).commit()) {
            throw new GeneralSecurityException("Could not clear the committed inbound message journal");
        }
    }

    private static String pendingInboundPreferenceKey(String userId, String peerUid, String peerDeviceId) {
        return "pending-inbound." + sessionPreferenceKey(userId, peerUid, peerDeviceId);
    }

    private static String sessionScope(String userId, String peerUid, String peerDeviceId) {
        return "6pin-olm-session:" + userId + ":" + peerUid + ":" + peerDeviceId;
    }

    private static String sessionPreferenceKey(String userId, String peerUid, String peerDeviceId) {
        try {
            byte[] hash = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(sessionScope(userId, peerUid, peerDeviceId)
                            .getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return "session." + Base64.encodeToString(hash, Base64.URL_SAFE | Base64.NO_WRAP);
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    public synchronized E2eePublicBundle getPublicBundle(String userId) throws Exception {
        requireUser(userId);
        String json = prefs.getString(BUNDLE_PREFIX + userId, null);
        if (json == null) {
            // Do not silently create a new identity if the private account is
            // already present but its public record has been lost.
            if (prefs.contains(ACCOUNT_PREFIX + userId)) {
                throw new GeneralSecurityException("Public identity record is missing; refusing to replace the identity");
            }
            getAccountPickle(userId);
            json = prefs.getString(BUNDLE_PREFIX + userId, null);
        }
        E2eePublicBundle bundle = mapper.readValue(json, E2eePublicBundle.class);
        if (!bundle.isValidFor(userId)) {
            throw new GeneralSecurityException("Stored public identity signature is invalid");
        }
        return bundle;
    }

    public synchronized co.tinode.tinodesdk.PromisedReply<co.tinode.tinodesdk.model.ServerMessage> publishOnMeTopic(
            co.tinode.tinodesdk.MeTopic<VxCard> me, String userId) {
        try {
            if (me == null || userId == null || userId.isEmpty()) {
                throw new IllegalArgumentException("Attached Tinode me topic and authenticated user ID are required");
            }

            E2eePublicBundle localBundle = getPublicBundle(userId);
            VxCard current = me.getPub();
            VxCard updated = current != null ? current.copy() : new VxCard();

            // Never silently rotate an identity which contacts may already have pinned.
            // A reinstall, lost Keystore key, or unexpected server-side replacement
            // requires an explicit recovery process, not an automatic overwrite.
            if (updated.e2ee != null) {
                if (!updated.e2ee.isValidFor(userId)) {
                    throw new GeneralSecurityException(
                            "The published 6PIN identity bundle is invalid; refusing to overwrite it");
                }
                if (!updated.e2ee.fingerprint().equals(localBundle.fingerprint())) {
                    throw new GeneralSecurityException(
                            "A different 6PIN device identity is already published; refusing silent key replacement");
                }
                return new co.tinode.tinodesdk.PromisedReply<>(
                        (co.tinode.tinodesdk.model.ServerMessage) null);
            }

            updated.e2ee = localBundle;
            // Propagate publish errors to the caller. Private messaging remains
            // fail-closed when this public identity could not be published.
            return me.setDescription(updated, me.getPriv(), null);
        } catch (Exception ex) {
            Log.w(TAG, "Could not publish the signed E2EE public identity", ex);
            return new co.tinode.tinodesdk.PromisedReply<>(ex);
        }
    }

    private static String accountScope(String userId) {
        return "6pin-olm-account:" + userId;
    }

    private static void requireUser(String userId) {
        if (userId == null || userId.isEmpty()) {
            throw new IllegalArgumentException("Authenticated Tinode user ID is required");
        }
    }

    private static void requireNativeEngine() {
        if (!VodozemacBridge.isAvailable()) {
            throw new IllegalStateException("Vodozemac native engine is unavailable");
        }
    }
}
