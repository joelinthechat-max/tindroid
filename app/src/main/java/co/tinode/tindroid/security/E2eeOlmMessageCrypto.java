package co.tinode.tindroid.security;

import android.content.Context;
import android.util.Base64;
import android.util.Log;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Map;
import java.util.Collection;

import co.tinode.tindroid.media.VxCard;
import co.tinode.tinodesdk.MessageCrypto;
import co.tinode.tinodesdk.model.Subscription;
import co.tinode.tinodesdk.Tinode;
import co.tinode.tinodesdk.Topic;
import co.tinode.tinodesdk.model.Drafty;

/**
 * Olm-backed 1:1 text-message transformation for 6PIN.
 *
 * The Tinode payload is always the Olm ciphertext envelope. A separate
 * Android-Keystore-sealed local copy lets the sender and receiver render
 * message history without putting plaintext into SQLite or the server.
 *
 * Media entities are deliberately rejected until attachment encryption is
 * implemented; they are never silently uploaded in plaintext.
 */
public final class E2eeOlmMessageCrypto implements MessageCrypto {
    public static final String ENVELOPE_FORMAT = "6pin-olm-v1";
    public static final String LOCAL_COPY_HEADER = "_6pin_local_copy";
    private static final String TAG = "6PIN-E2EE";

    private final Context context;
    private final Tinode tinode;
    private final E2eeAccountRepository accounts;
    private final E2eeIdentityTrustStore trust;
    private final E2eeMegolmGroupManager megolm;
    private final ObjectMapper mapper;

    public E2eeOlmMessageCrypto(Context context, Tinode tinode) {
        this.context = context.getApplicationContext();
        this.tinode = tinode;
        this.accounts = new E2eeAccountRepository(this.context);
        this.trust = new E2eeIdentityTrustStore(this.context);
        this.megolm = new E2eeMegolmGroupManager(this.context, tinode, accounts, trust);
        this.mapper = Tinode.getJsonMapper();
    }

    @Override
    public synchronized Drafty encrypt(Topic topic, Drafty plaintext, Map<String, Object> headers)
            throws Exception {
        requireTopic(topic);
        requireNative();
        if (headers != null && headers.containsKey("webrtc")) {
            throw new GeneralSecurityException(
                    "Calls are disabled until their signalling and media are protected end to end");
        }
        if (plaintext == null) {
            throw new IllegalArgumentException("Message content is required");
        }
        rejectUnencryptedAttachments(plaintext);

        String ownUid = requireOwnUid();
        String peerUid = resolvePeerUid(topic, ownUid);
        E2eePublicBundle peer = getPeerBundle(topic, peerUid);
        verifyPeerBundle(peer, peerUid);

        String session = accounts.loadSessionPickle(ownUid, peerUid, peer.device_id);
        if (session == null) {
            String accountPickle = accounts.getAccountPickle(ownUid);
            JSONObject created = new JSONObject(VodozemacBridge.nativeCreateOutboundSession(
                    accountPickle, peer.curve25519, peer.fallback_key));
            session = created.getString("session_pickle");
        }

        String clearJson = mapper.writeValueAsString(plaintext);
        E2eePublicBundle own = accounts.getPublicBundle(ownUid);
        JSONObject encrypted = new JSONObject(VodozemacBridge.nativeOlmEncrypt(session, clearJson));
        session = encrypted.getString("session_pickle");

        JSONObject envelope = new JSONObject();
        envelope.put("format", ENVELOPE_FORMAT);
        envelope.put("from", ownUid);
        envelope.put("device", own.device_id);
        envelope.put("bundle", new JSONObject(mapper.writeValueAsString(own)));
        envelope.put("message", encrypted.getJSONObject("message"));
        Drafty ciphertext = new Drafty(envelope.toString());

        // Seal the local copy against this exact envelope before persisting the
        // advanced ratchet. A failure here must not consume an outbound message key.
        String fingerprint = ciphertextFingerprint(topic.getName(), ownUid, own.device_id, ciphertext);
        putLocalCopy(headers, ownUid, topic.getName(), clearJson, fingerprint);
        accounts.saveSessionPickle(ownUid, peerUid, peer.device_id, session);
        headers.put("e2ee", ENVELOPE_FORMAT);
        return ciphertext;
    }

    @Override
    public synchronized Drafty decrypt(Topic topic, String senderUid, Drafty ciphertext,
                                        Map<String, Object> headers) throws Exception {
        requireTopic(topic);
        requireNative();
        if (headers != null && headers.containsKey("webrtc")) {
            throw new GeneralSecurityException(
                    "Calls are disabled until their signalling and media are protected end to end");
        }
        if (!isEncrypted(ciphertext)) {
            throw new GeneralSecurityException(
                    "Refusing to accept a plaintext message in a 6PIN private conversation");
        }

        JSONObject envelope = new JSONObject(ciphertext.txt);
        if (!ENVELOPE_FORMAT.equals(envelope.optString("format"))
                || !senderUid.equals(envelope.optString("from"))) {
            throw new GeneralSecurityException("Encrypted message sender or version mismatch");
        }
        E2eePublicBundle peer = mapper.readValue(
                envelope.getJSONObject("bundle").toString(), E2eePublicBundle.class);
        verifyPeerBundle(peer, senderUid);
        if (!peer.device_id.equals(envelope.optString("device"))) {
            throw new GeneralSecurityException("Encrypted message device identity mismatch");
        }

        String ownUid = requireOwnUid();
        if (headers == null) {
            throw new IllegalArgumentException("Message headers are required for inbound encrypted metadata");
        }
        String fingerprint = ciphertextFingerprint(topic.getName(), senderUid, peer.device_id, ciphertext);
        String pendingLocalCopy = accounts.loadPendingInboundLocalCopy(
                ownUid, senderUid, peer.device_id, fingerprint);
        if (pendingLocalCopy != null) {
            headers.put(LOCAL_COPY_HEADER, pendingLocalCopy);
            byte[] sealed = Base64.decode(pendingLocalCopy, Base64.NO_WRAP);
            String clearJson = VodozemacStateStore.open(
                    sealed, localCopyScope(ownUid, topic.getName(), fingerprint));
            Drafty clearContent = mapper.readValue(clearJson, Drafty.class);
            rejectUnencryptedAttachments(clearContent);
            return clearContent;
        }

        JSONObject message = envelope.getJSONObject("message");
        String session = accounts.loadSessionPickle(ownUid, senderUid, peer.device_id);
        String clearJson;
        String updatedAccountPickle = null;
        if (session == null) {
            JSONObject accepted = new JSONObject(VodozemacBridge.nativeAcceptPreKey(
                    accounts.getAccountPickle(ownUid), peer.curve25519, message.toString()));
            session = accepted.getString("session_pickle");
            clearJson = accepted.getString("plaintext");
            updatedAccountPickle = accepted.getString("account_pickle");
        } else {
            JSONObject decrypted = new JSONObject(VodozemacBridge.nativeOlmDecrypt(session, message.toString()));
            session = decrypted.getString("session_pickle");
            clearJson = decrypted.getString("plaintext");
        }

        Drafty clearContent = mapper.readValue(clearJson, Drafty.class);
        rejectUnencryptedAttachments(clearContent);

        byte[] sealed = VodozemacStateStore.seal(
                clearJson, localCopyScope(ownUid, topic.getName(), fingerprint));
        String encodedLocalCopy = Base64.encodeToString(sealed, Base64.NO_WRAP);
        // Write-ahead journal couples the advanced ratchet with the recoverable
        // display copy. It is cleared only after SQLite confirms the ciphertext row.
        accounts.saveInboundProgress(ownUid, senderUid, peer.device_id, updatedAccountPickle,
                session, fingerprint, encodedLocalCopy);
        headers.put(LOCAL_COPY_HEADER, encodedLocalCopy);
        return clearContent;
    }

    @Override
    public synchronized void messagePersisted(Topic topic, String senderUid, Drafty ciphertext)
            throws Exception {
        if (megolm.isEncryptedMessage(ciphertext)) {
            megolm.messagePersisted(topic, senderUid, ciphertext);
            return;
        }
        requireTopic(topic);
        if (!isEncrypted(ciphertext) || senderUid == null || senderUid.isEmpty()) {
            throw new GeneralSecurityException("Cannot commit a non-encrypted inbound message");
        }
        JSONObject envelope = new JSONObject(ciphertext.txt);
        if (!ENVELOPE_FORMAT.equals(envelope.optString("format"))
                || !senderUid.equals(envelope.optString("from"))) {
            throw new GeneralSecurityException("Committed message sender or version mismatch");
        }
        String peerDeviceId = envelope.optString("device");
        if (peerDeviceId.isEmpty()) {
            throw new GeneralSecurityException("Committed message device identity is missing");
        }
        String ownUid = requireOwnUid();
        String fingerprint = ciphertextFingerprint(topic.getName(), senderUid, peerDeviceId, ciphertext);
        accounts.clearPendingInbound(ownUid, senderUid, peerDeviceId, fingerprint);
    }

    @Override
    public Drafty restoreForDisplay(Topic topic, Drafty storedContent, Map<String, Object> headers)
            throws Exception {
        if (megolm.isEncryptedMessage(storedContent)) {
            return megolm.restoreForDisplay(topic, storedContent, headers);
        }
        if (storedContent == null || headers == null) {
            return storedContent;
        }
        Object local = headers.get(LOCAL_COPY_HEADER);
        if (local instanceof String && !((String) local).isEmpty()) {
            if (!isEncrypted(storedContent) || topic == null) {
                throw new GeneralSecurityException("Local encrypted message copy is not bound to ciphertext");
            }
            JSONObject envelope = new JSONObject(storedContent.txt);
            String senderUid = envelope.optString("from");
            String peerDeviceId = envelope.optString("device");
            String fingerprint = ciphertextFingerprint(
                    topic.getName(), senderUid, peerDeviceId, storedContent);
            String ownUid = requireOwnUid();
            byte[] sealed = Base64.decode((String) local, Base64.NO_WRAP);
            String clearJson = VodozemacStateStore.open(
                    sealed, localCopyScope(ownUid, topic.getName(), fingerprint));
            Drafty clearContent = mapper.readValue(clearJson, Drafty.class);
            rejectUnencryptedAttachments(clearContent);
            return clearContent;
        }
        if (isEncrypted(storedContent)) {
            return new Drafty("Encrypted message (local copy unavailable)");
        }
        return new Drafty("Older message is not end-to-end encrypted");
    }

    @Override
    public synchronized co.tinode.tinodesdk.PromisedReply<co.tinode.tinodesdk.model.ServerMessage>
    publishGroupMessage(Topic topic, Drafty plaintext, Map<String, Object> headers) throws Exception {
        return megolm.publish(topic, plaintext, headers);
    }

    @Override
    public boolean isGroupControlMessage(Drafty content) {
        return megolm.isControlMessage(content);
    }

    @Override
    public synchronized void handleGroupControlMessage(Topic topic, String senderUid, Drafty control)
            throws Exception {
        megolm.handleControl(topic, senderUid, control);
    }

    @Override
    public boolean isGroupEncrypted(Drafty content) {
        return megolm.isEncryptedMessage(content);
    }

    @Override
    public synchronized Drafty decryptGroupMessage(Topic topic, String senderUid, Drafty ciphertext,
                                                    Map<String, Object> headers) throws Exception {
        return megolm.decrypt(topic, senderUid, ciphertext, headers);
    }

    @Override
    public boolean isEncrypted(Drafty content) {
        if (content == null || content.txt == null || !content.txt.startsWith("{")) {
            return false;
        }
        try {
            return ENVELOPE_FORMAT.equals(new JSONObject(content.txt).optString("format"));
        } catch (Exception ignored) {
            return false;
        }
    }

    private String resolvePeerUid(Topic topic, String ownUid) throws GeneralSecurityException {
        Collection<?> subscriptions = topic.getSubscriptions();
        if (subscriptions == null || subscriptions.isEmpty()) {
            throw new GeneralSecurityException("Peer subscription list is not available yet");
        }
        String peerUid = null;
        for (Object value : subscriptions) {
            if (!(value instanceof Subscription)) {
                continue;
            }
            Subscription<?, ?> subscription = (Subscription<?, ?>) value;
            String uid = subscription.user;
            if (uid == null || uid.isEmpty() || uid.equals(ownUid)) {
                continue;
            }
            if (peerUid != null && !peerUid.equals(uid)) {
                throw new GeneralSecurityException(
                        "Expected a single peer in a 1:1 Olm topic; refusing ambiguous routing");
            }
            peerUid = uid;
        }
        if (peerUid == null) {
            throw new GeneralSecurityException("The other participant's Tinode UID is not available yet");
        }
        return peerUid;
    }

    private E2eePublicBundle getPeerBundle(Topic topic, String peerUid) throws Exception {
        Subscription<?, ?> subscription = topic.getSubscription(peerUid);
        if (subscription == null || !(subscription.pub instanceof VxCard)) {
            throw new GeneralSecurityException("Peer public profile is not available yet");
        }
        E2eePublicBundle bundle = ((VxCard) subscription.pub).e2ee;
        if (bundle == null) {
            throw new GeneralSecurityException("Peer has not published a signed 6PIN E2EE identity");
        }
        return bundle;
    }

    private void verifyPeerBundle(E2eePublicBundle bundle, String expectedUid) throws Exception {
        if (bundle == null || !bundle.isValidFor(expectedUid)) {
            throw new GeneralSecurityException("Peer E2EE public identity signature is invalid");
        }
        E2eeIdentityTrustStore.State state = trust.check(expectedUid, bundle);
        if (state != E2eeIdentityTrustStore.State.VERIFIED) {
            if (state == E2eeIdentityTrustStore.State.IDENTITY_CHANGED) {
                throw new GeneralSecurityException(
                        "Peer E2EE identity changed; refusing to encrypt or decrypt");
            }
            throw new GeneralSecurityException(
                    "Peer E2EE identity is not manually verified. Compare both security codes in chat information before messaging.");
        }
        Log.d(TAG, "Peer identity state: " + state);
    }

    private void putLocalCopy(Map<String, Object> headers, String ownUid, String topic,
                              String clearJson, String fingerprint) throws GeneralSecurityException {
        if (headers == null || fingerprint == null || fingerprint.isEmpty()) {
            throw new IllegalArgumentException("Message headers and ciphertext fingerprint are required");
        }
        byte[] sealed = VodozemacStateStore.seal(
                clearJson, localCopyScope(ownUid, topic, fingerprint));
        headers.put(LOCAL_COPY_HEADER, Base64.encodeToString(sealed, Base64.NO_WRAP));
    }

    private static String ciphertextFingerprint(String topicName, String senderUid,
                                              String peerDeviceId, Drafty ciphertext)
            throws GeneralSecurityException {
        if (topicName == null || senderUid == null || peerDeviceId == null
                || ciphertext == null || ciphertext.txt == null) {
            throw new GeneralSecurityException("Cannot fingerprint an incomplete inbound message");
        }
        try {
            String material = senderUid + "\n" + peerDeviceId + "\n" + topicName + "\n" + ciphertext.txt;
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(material.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte value : digest) {
                hex.append(String.format(java.util.Locale.ROOT, "%02x", value & 0xff));
            }
            return hex.toString();
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new GeneralSecurityException("SHA-256 is unavailable", ex);
        }
    }

    private static String localCopyScope(String ownUid, String topic, String fingerprint) {
        return "6pin-local-message:" + ownUid + ":" + topic + ":" + fingerprint;
    }

    private String requireOwnUid() throws GeneralSecurityException {
        String uid = tinode.getMyId();
        if (uid == null || uid.isEmpty()) {
            throw new GeneralSecurityException("Tinode authentication is required for E2EE");
        }
        return uid;
    }

    private static void requireNative() throws GeneralSecurityException {
        if (!VodozemacBridge.isAvailable()) {
            throw new GeneralSecurityException("Vodozemac native engine is unavailable");
        }
    }

    private static void requireTopic(Topic topic) throws GeneralSecurityException {
        if (topic == null || !topic.isP2PType()) {
            throw new GeneralSecurityException("Olm is enabled only for 1:1 private topics");
        }
    }

    static void rejectUnencryptedAttachments(Drafty content) throws GeneralSecurityException {
        Drafty.Entity[] entities = content.getEntities();
        if (entities == null) {
            return;
        }
        for (Drafty.Entity entity : entities) {
            if (entity != null && entity.tp != null
                    && ("IM".equals(entity.tp) || "EX".equals(entity.tp)
                    || "AU".equals(entity.tp) || "VD".equals(entity.tp)
                    || "VC".equals(entity.tp) || "FM".equals(entity.tp))) {
                throw new GeneralSecurityException(
                        "Media and file messages are blocked until attachment encryption is available");
            }
        }
    }
}
