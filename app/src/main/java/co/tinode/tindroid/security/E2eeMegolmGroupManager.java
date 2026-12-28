package co.tinode.tindroid.security;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import co.tinode.tindroid.media.VxCard;
import co.tinode.tinodesdk.PromisedReply;
import co.tinode.tinodesdk.Tinode;
import co.tinode.tinodesdk.Topic;
import co.tinode.tinodesdk.model.Drafty;
import co.tinode.tinodesdk.model.MsgGetMeta;
import co.tinode.tinodesdk.model.ServerMessage;
import co.tinode.tinodesdk.model.Subscription;

/**
 * Megolm group-session lifecycle for private Tinode group topics.
 *
 * Each sender owns one outbound Megolm session per group. Its session key is
 * shared separately with every currently verified member using an Olm
 * pre-key message. A changed member/device roster creates a new Megolm epoch;
 * the new key is distributed only to the new roster. Private group traffic
 * remains fail-closed whenever a member identity or key share is unavailable.
 */
public final class E2eeMegolmGroupManager {
    public static final String CONTROL_FORMAT = "6pin-megolm-key-share-v1";
    public static final String ENVELOPE_FORMAT = "6pin-megolm-v1";
    public static final String LOCAL_COPY_HEADER = "_6pin_local_copy";

    private static final String PREFS = "sixpin-e2ee-megolm";
    private static final String OUTBOUND_PREFIX = "outbound.";
    private static final String INBOUND_PREFIX = "inbound.";
    private static final String INBOUND_META_PREFIX = "inbound-meta.";
    private static final String PENDING_PREFIX = "pending.";
    private static final String PROCESSED_PREFIX = "processed.";
    private static final String SEEN_PREFIX = "seen.";

    private final Context context;
    private final Tinode tinode;
    private final E2eeAccountRepository accounts;
    private final E2eeIdentityTrustStore trust;
    private final SharedPreferences prefs;
    private final ObjectMapper mapper;

    public E2eeMegolmGroupManager(Context context, Tinode tinode,
                                  E2eeAccountRepository accounts,
                                  E2eeIdentityTrustStore trust) {
        this.context = context.getApplicationContext();
        this.tinode = tinode;
        this.accounts = accounts;
        this.trust = trust;
        this.prefs = this.context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        this.mapper = Tinode.getJsonMapper();
    }

    public boolean isControlMessage(Drafty content) {
        JSONObject envelope = parseEnvelope(content);
        return envelope != null && CONTROL_FORMAT.equals(envelope.optString("format"));
    }

    public boolean isEncryptedMessage(Drafty content) {
        JSONObject envelope = parseEnvelope(content);
        return envelope != null && ENVELOPE_FORMAT.equals(envelope.optString("format"));
    }

    /** Publish a group message only after the current roster has been refreshed and key-shared. */
    public synchronized PromisedReply<ServerMessage> publish(
            Topic topic, Drafty plaintext, Map<String, Object> headers) throws Exception {
        requireGroupTopic(topic);
        requireNative();
        rejectUnencryptedAttachments(plaintext);
        if (headers == null) {
            throw new IllegalArgumentException("Message headers are required for encrypted group sends");
        }
        if (headers.containsKey("webrtc")) {
            throw new GeneralSecurityException(
                    "Group calls are disabled until call signalling and media are protected end to end");
        }

        // A server refresh is mandatory before deciding whether the group key
        // can be reused. If the roster cannot be refreshed, no group message is sent.
        return topic.refreshSubscriptions().thenApply(new PromisedReply.SuccessListener<ServerMessage>() {
            @Override
            public PromisedReply<ServerMessage> onSuccess(ServerMessage ignored) throws Exception {
                return publishWithFreshRoster(topic, plaintext, headers);
            }
        });
    }

    private PromisedReply<ServerMessage> publishWithFreshRoster(
            Topic topic, Drafty plaintext, Map<String, Object> headers) throws Exception {
        String ownUid = requireOwnUid();
        E2eePublicBundle ownBundle = accounts.getPublicBundle(ownUid);
        List<Member> members = buildVerifiedRoster(topic, ownUid);
        String rosterHash = rosterFingerprint(ownUid, ownBundle, members);

        OutboundState state = loadOutbound(ownUid, topic.getName());
        if (state == null || !rosterHash.equals(state.rosterHash)) {
            JSONObject created = nativeObject(VodozemacBridge.nativeMegolmCreate());
            state = new OutboundState();
            state.sessionId = created.getString("session_id");
            state.sessionKey = created.getString("session_key");
            state.sessionPickle = created.getString("session_pickle");
            state.rosterHash = rosterHash;
            state.sharePending = true;
            saveOutbound(ownUid, topic.getName(), state);
        }

        final OutboundState active = state;
        PromisedReply<ServerMessage> shares = new PromisedReply<>((ServerMessage) null);
        if (active.sharePending) {
            String accountPickle = accounts.getAccountPickle(ownUid);
            for (Member member : members) {
                shares = shares.thenApply(new PromisedReply.SuccessListener<>() {
                    @Override
                    public PromisedReply<ServerMessage> onSuccess(ServerMessage ignored)
                            throws Exception {
                        return publishKeyShare(topic, ownUid, ownBundle, accountPickle,
                                member, active);
                    }
                });
            }
        }

        return shares.thenApply(new PromisedReply.SuccessListener<>() {
            @Override
            public PromisedReply<ServerMessage> onSuccess(ServerMessage ignored) throws Exception {
                if (active.sharePending) {
                    active.sharePending = false;
                    saveOutbound(ownUid, topic.getName(), active);
                }
                return encryptAndQueue(topic, plaintext, headers, ownUid, ownBundle, active);
            }
        });
    }

    private PromisedReply<ServerMessage> publishKeyShare(
            Topic topic, String ownUid, E2eePublicBundle ownBundle, String accountPickle,
            Member member, OutboundState state) throws Exception {
        JSONObject keyShare = new JSONObject();
        keyShare.put("format", CONTROL_FORMAT);
        keyShare.put("group", topic.getName());
        keyShare.put("session_id", state.sessionId);
        keyShare.put("session_key", state.sessionKey);
        keyShare.put("roster_hash", state.rosterHash);
        keyShare.put("from", ownUid);
        keyShare.put("from_device", ownBundle.device_id);
        keyShare.put("to", member.uid);
        keyShare.put("to_device", member.bundle.device_id);

        JSONObject outbound = nativeObject(VodozemacBridge.nativeCreateOutboundSession(
                accountPickle, member.bundle.curve25519, member.bundle.fallback_key));
        JSONObject encrypted = nativeObject(VodozemacBridge.nativeOlmEncrypt(
                outbound.getString("session_pickle"), keyShare.toString()));

        JSONObject envelope = new JSONObject();
        envelope.put("format", CONTROL_FORMAT);
        envelope.put("from", ownUid);
        envelope.put("device", ownBundle.device_id);
        envelope.put("to", member.uid);
        envelope.put("to_device", member.bundle.device_id);
        envelope.put("bundle", new JSONObject(mapper.writeValueAsString(ownBundle)));
        envelope.put("message", encrypted.getJSONObject("message"));

        java.util.HashMap<String, Object> controlHeaders = new java.util.HashMap<>();
        controlHeaders.put("e2ee", CONTROL_FORMAT);
        // This message contains no plaintext group key; the key is inside Olm ciphertext.
        return tinode.publish(topic.getName(), new Drafty(envelope.toString()), controlHeaders, null);
    }

    private PromisedReply<ServerMessage> encryptAndQueue(
            Topic topic, Drafty plaintext, Map<String, Object> headers,
            String ownUid, E2eePublicBundle ownBundle, OutboundState state) throws Exception {
        String clearJson = mapper.writeValueAsString(plaintext);
        // Bind routing/session metadata inside the authenticated Megolm payload.
        // Outer envelope fields are only lookup hints and must never be trusted alone.
        JSONObject authenticatedPayload = new JSONObject();
        authenticatedPayload.put("format", ENVELOPE_FORMAT);
        authenticatedPayload.put("group", topic.getName());
        authenticatedPayload.put("from", ownUid);
        authenticatedPayload.put("device", ownBundle.device_id);
        authenticatedPayload.put("session_id", state.sessionId);
        authenticatedPayload.put("drafty_json", clearJson);
        JSONObject encrypted = nativeObject(VodozemacBridge.nativeMegolmEncrypt(
                state.sessionPickle, authenticatedPayload.toString()));
        state.sessionPickle = encrypted.getString("session_pickle");
        // Persist the advanced Megolm ratchet before any publish attempt. The
        // local message row and retries always retain the exact ciphertext.
        saveOutbound(ownUid, topic.getName(), state);

        JSONObject envelope = new JSONObject();
        envelope.put("format", ENVELOPE_FORMAT);
        envelope.put("group", topic.getName());
        envelope.put("from", ownUid);
        envelope.put("device", ownBundle.device_id);
        envelope.put("session_id", state.sessionId);
        envelope.put("message", encrypted.getString("message"));

        Drafty ciphertext = new Drafty(envelope.toString());
        String fingerprint = fingerprint(topic.getName(), ownUid, ownBundle.device_id, ciphertext);
        byte[] sealedLocalCopy = VodozemacStateStore.seal(
                clearJson, localCopyScope(ownUid, topic.getName(), fingerprint));
        headers.put(LOCAL_COPY_HEADER, Base64.encodeToString(sealedLocalCopy, Base64.NO_WRAP));
        headers.put("e2ee", ENVELOPE_FORMAT);
        return topic.publishEncryptedGroupMessage(ciphertext, plaintext, headers);
    }

    /** Process an Olm-encrypted key-share control message without displaying it. */
    public synchronized void handleControl(Topic topic, String senderUid, Drafty control)
            throws Exception {
        requireGroupTopic(topic);
        requireNative();
        JSONObject envelope = parseEnvelope(control);
        if (envelope == null || !CONTROL_FORMAT.equals(envelope.optString("format"))) {
            throw new GeneralSecurityException("Invalid Megolm key-share envelope");
        }
        if (senderUid == null || !senderUid.equals(envelope.optString("from"))) {
            throw new GeneralSecurityException("Megolm key-share sender mismatch");
        }
        String ownUid = requireOwnUid();
        E2eePublicBundle ownBundle = accounts.getPublicBundle(ownUid);
        // The server broadcasts every control envelope to the topic. Only its
        // intended device may attempt Olm decryption.
        if (!ownUid.equals(envelope.optString("to"))
                || !ownBundle.device_id.equals(envelope.optString("to_device"))) {
            return;
        }
        if (ownUid.equals(senderUid)) {
            return;
        }

        Subscription<?, ?> currentMember = topic.getSubscription(senderUid);
        if (currentMember == null || currentMember.deleted != null
                || !(currentMember.pub instanceof VxCard)) {
            throw new GeneralSecurityException(
                    "Megolm key-share sender is not an active member of this group");
        }
        E2eePublicBundle publishedBundle = ((VxCard) currentMember.pub).e2ee;
        E2eePublicBundle peer = mapper.readValue(
                envelope.getJSONObject("bundle").toString(), E2eePublicBundle.class);
        if (publishedBundle == null
                || !publishedBundle.fingerprint().equals(peer.fingerprint())
                || !peer.device_id.equals(envelope.optString("device"))
                || !peer.isValidFor(senderUid)) {
            throw new GeneralSecurityException(
                    "Megolm key-share identity does not match the active group member's signed bundle");
        }
        E2eeIdentityTrustStore.State trustState = trust.check(senderUid, peer);
        if (trustState != E2eeIdentityTrustStore.State.VERIFIED) {
            throw new GeneralSecurityException(
                    "Group member identity is not manually verified or has changed");
        }

        String controlFingerprint = hash(senderUid + "\n" + envelope.optString("device")
                + "\n" + topic.getName() + "\n" + control.txt);
        String processedKey = PROCESSED_PREFIX + controlFingerprint;
        if (prefs.getBoolean(processedKey, false)) {
            return;
        }

        // The journal couples the advanced Olm account with the inbound Megolm
        // session before either is committed. If the process dies after the
        // account pickle is saved but before the replay marker is written, the
        // exact control redelivery can finish the same journal without trying
        // to consume the fallback key a second time.
        String journalKey = PENDING_PREFIX + "control." + controlFingerprint;
        String journalRaw = prefs.getString(journalKey, null);
        if (journalRaw != null) {
            completeControlJournal(ownUid, journalKey, processedKey,
                    new JSONObject(journalRaw));
            return;
        }

        JSONObject accepted = nativeObject(VodozemacBridge.nativeAcceptPreKey(
                accounts.getAccountPickle(ownUid), peer.curve25519,
                envelope.getJSONObject("message").toString()));
        JSONObject keyShare = new JSONObject(accepted.getString("plaintext"));
        if (!CONTROL_FORMAT.equals(keyShare.optString("format"))
                || !topic.getName().equals(keyShare.optString("group"))
                || !senderUid.equals(keyShare.optString("from"))
                || !peer.device_id.equals(keyShare.optString("from_device"))
                || !ownUid.equals(keyShare.optString("to"))
                || !ownBundle.device_id.equals(keyShare.optString("to_device"))) {
            throw new GeneralSecurityException("Megolm key-share recipient or group binding is invalid");
        }

        String sessionId = keyShare.getString("session_id");
        String sessionKey = keyShare.getString("session_key");
        String rosterHash = keyShare.getString("roster_hash");
        if (sessionId.isEmpty() || sessionKey.isEmpty() || rosterHash.isEmpty()) {
            throw new GeneralSecurityException("Megolm key-share is incomplete");
        }

        String inboundKey = inboundKey(ownUid, topic.getName(), senderUid, peer.device_id, sessionId);
        String existingMeta = prefs.getString(INBOUND_META_PREFIX + inboundKey, null);
        JSONObject metadata;
        String sealedInbound = null;
        if (existingMeta != null) {
            metadata = new JSONObject(existingMeta);
            if (!sessionId.equals(metadata.optString("session_id"))
                    || !senderUid.equals(metadata.optString("sender_uid"))
                    || !peer.device_id.equals(metadata.optString("sender_device"))
                    || !hash(sessionKey).equals(metadata.optString("session_key_hash"))) {
                throw new GeneralSecurityException("A different key was presented for an existing Megolm session");
            }
            // Never reset an already-advanced inbound Megolm ratchet when the
            // same session key is re-shared.
        } else {
            JSONObject inbound = nativeObject(VodozemacBridge.nativeMegolmInboundCreate(sessionKey));
            if (!sessionId.equals(inbound.getString("session_id"))) {
                throw new GeneralSecurityException("Megolm session key does not match its advertised session ID");
            }
            String scope = inboundScope(ownUid, topic.getName(), senderUid, peer.device_id, sessionId);
            byte[] sealed = VodozemacStateStore.seal(inbound.getString("session_pickle"), scope);
            sealedInbound = Base64.encodeToString(sealed, Base64.NO_WRAP);
            metadata = new JSONObject();
            metadata.put("session_id", sessionId);
            metadata.put("sender_uid", senderUid);
            metadata.put("sender_device", peer.device_id);
            metadata.put("roster_hash", rosterHash);
            metadata.put("session_key_hash", hash(sessionKey));
        }

        String accountScope = controlAccountScope(ownUid, controlFingerprint);
        byte[] sealedAccount = VodozemacStateStore.seal(
                accepted.getString("account_pickle"), accountScope);
        JSONObject journal = new JSONObject();
        journal.put("fingerprint", controlFingerprint);
        journal.put("account_pickle", Base64.encodeToString(sealedAccount, Base64.NO_WRAP));
        journal.put("inbound_key", inboundKey);
        journal.put("inbound_pickle", sealedInbound != null ? sealedInbound : JSONObject.NULL);
        journal.put("inbound_metadata", existingMeta == null ? metadata.toString() : JSONObject.NULL);
        if (!prefs.edit().putString(journalKey, journal.toString()).commit()) {
            throw new GeneralSecurityException("Could not persist the Megolm key-share recovery journal");
        }
        completeControlJournal(ownUid, journalKey, processedKey, journal);
    }

    void completeControlJournal(String ownUid, String journalKey,
                                         String processedKey, JSONObject journal) throws Exception {
        String fingerprint = journal.getString("fingerprint");
        if (fingerprint.isEmpty()
                || !journalKey.equals(PENDING_PREFIX + "control." + fingerprint)
                || !processedKey.equals(PROCESSED_PREFIX + fingerprint)
                || journal.getString("inbound_key").isEmpty()) {
            throw new GeneralSecurityException("Megolm control recovery journal binding is invalid");
        }
        String accountScope = controlAccountScope(ownUid, fingerprint);
        String accountPickle = VodozemacStateStore.open(
                Base64.decode(journal.getString("account_pickle"), Base64.NO_WRAP), accountScope);

        // Separate preference files cannot share one transaction. Re-applying
        // the saved account pickle is idempotent, while the journal remains until
        // the inbound session and replay marker commit together in this file.
        accounts.saveAccountPickle(ownUid, accountPickle);

        SharedPreferences.Editor editor = prefs.edit();
        String inboundKey = journal.getString("inbound_key");
        if (!journal.isNull("inbound_pickle")) {
            editor.putString(INBOUND_PREFIX + inboundKey, journal.getString("inbound_pickle"));
        }
        if (!journal.isNull("inbound_metadata")) {
            editor.putString(INBOUND_META_PREFIX + inboundKey, journal.getString("inbound_metadata"));
        }
        if (!editor.putBoolean(processedKey, true).remove(journalKey).commit()) {
            throw new GeneralSecurityException("Could not commit Megolm control replay protection");
        }
    }

    static String controlAccountScope(String ownUid, String fingerprint) {
        return "6pin-megolm-control-account:" + ownUid + ":" + fingerprint;
    }

    /** Decrypt a group ciphertext and write a recovery journal before SQLite commits it. */
    public synchronized Drafty decrypt(
            Topic topic, String senderUid, Drafty ciphertext, Map<String, Object> headers)
            throws Exception {
        requireGroupTopic(topic);
        requireNative();
        if (headers != null && headers.containsKey("webrtc")) {
            throw new GeneralSecurityException(
                    "Group calls are disabled until call signalling and media are protected end to end");
        }
        if (!isEncryptedMessage(ciphertext)) {
            throw new GeneralSecurityException("Refusing plaintext in a private group conversation");
        }
        if (headers == null) {
            throw new IllegalArgumentException("Message headers are required for Megolm local metadata");
        }

        JSONObject envelope = new JSONObject(ciphertext.txt);
        String ownUid = requireOwnUid();
        String group = envelope.optString("group");
        String from = envelope.optString("from");
        String device = envelope.optString("device");
        String sessionId = envelope.optString("session_id");
        if (!topic.getName().equals(group) || !senderUid.equals(from)
                || device.isEmpty() || sessionId.isEmpty()) {
            throw new GeneralSecurityException("Megolm message context or sender mismatch");
        }

        String fingerprint = fingerprint(topic.getName(), senderUid, device, ciphertext);
        String inboundKey = inboundKey(ownUid, topic.getName(), senderUid, device, sessionId);
        String pendingKey = PENDING_PREFIX + inboundKey;
        String pendingRaw = prefs.getString(pendingKey, null);
        if (pendingRaw != null) {
            JSONObject pending = new JSONObject(pendingRaw);
            if (!fingerprint.equals(pending.optString("fingerprint"))) {
                throw new GeneralSecurityException(
                        "A previous Megolm message is awaiting SQLite commit; refusing to skip it");
            }
            String localCopy = pending.getString("local_copy");
            headers.put(LOCAL_COPY_HEADER, localCopy);
            String clearJson = VodozemacStateStore.open(
                    Base64.decode(localCopy, Base64.NO_WRAP),
                    localCopyScope(ownUid, topic.getName(), fingerprint));
            return mapper.readValue(clearJson, Drafty.class);
        }

        String encodedPickle = prefs.getString(INBOUND_PREFIX + inboundKey, null);
        String metaRaw = prefs.getString(INBOUND_META_PREFIX + inboundKey, null);
        if (encodedPickle == null || metaRaw == null) {
            throw new GeneralSecurityException("No Olm-authenticated Megolm session exists for this sender");
        }
        JSONObject metadata = new JSONObject(metaRaw);
        if (!sessionId.equals(metadata.optString("session_id"))
                || !senderUid.equals(metadata.optString("sender_uid"))
                || !device.equals(metadata.optString("sender_device"))) {
            throw new GeneralSecurityException("Megolm inbound session identity mismatch");
        }

        Set<String> seen = new HashSet<>(prefs.getStringSet(SEEN_PREFIX + inboundKey,
                Collections.emptySet()));
        String pickle = VodozemacStateStore.open(Base64.decode(encodedPickle, Base64.NO_WRAP),
                inboundScope(ownUid, topic.getName(), senderUid, device, sessionId));
        JSONObject decrypted = nativeObject(VodozemacBridge.nativeMegolmDecrypt(
                pickle, envelope.getString("message")));
        String messageIndex = Long.toString(decrypted.getLong("message_index"));
        if (seen.contains(messageIndex)) {
            throw new GeneralSecurityException("Replayed Megolm group message rejected");
        }

        JSONObject authenticatedPayload = new JSONObject(decrypted.getString("plaintext"));
        if (!ENVELOPE_FORMAT.equals(authenticatedPayload.optString("format"))
                || !topic.getName().equals(authenticatedPayload.optString("group"))
                || !senderUid.equals(authenticatedPayload.optString("from"))
                || !device.equals(authenticatedPayload.optString("device"))
                || !sessionId.equals(authenticatedPayload.optString("session_id"))) {
            throw new GeneralSecurityException(
                    "Authenticated Megolm payload metadata does not match the outer envelope");
        }
        String clearJson = authenticatedPayload.getString("drafty_json");
        Drafty clearContent = mapper.readValue(clearJson, Drafty.class);
        E2eeOlmMessageCrypto.rejectUnencryptedAttachments(clearContent);
        String localCopy = Base64.encodeToString(VodozemacStateStore.seal(
                clearJson, localCopyScope(ownUid, topic.getName(), fingerprint)), Base64.NO_WRAP);
        JSONObject pending = new JSONObject();
        pending.put("fingerprint", fingerprint);
        pending.put("message_index", messageIndex);
        pending.put("local_copy", localCopy);
        byte[] updatedSession = VodozemacStateStore.seal(
                decrypted.getString("session_pickle"),
                inboundScope(ownUid, topic.getName(), senderUid, device, sessionId));
        if (!prefs.edit()
                .putString(INBOUND_PREFIX + inboundKey, Base64.encodeToString(updatedSession, Base64.NO_WRAP))
                .putString(pendingKey, pending.toString())
                .commit()) {
            throw new GeneralSecurityException("Could not persist Megolm receive progress");
        }
        headers.put(LOCAL_COPY_HEADER, localCopy);
        return clearContent;
    }

    public synchronized void messagePersisted(Topic topic, String senderUid, Drafty ciphertext)
            throws Exception {
        if (!isEncryptedMessage(ciphertext)) {
            throw new GeneralSecurityException("Cannot commit a non-Megolm group message");
        }
        JSONObject envelope = new JSONObject(ciphertext.txt);
        String sessionId = envelope.getString("session_id");
        String device = envelope.getString("device");
        String ownUid = requireOwnUid();
        String inboundKey = inboundKey(ownUid, topic.getName(), senderUid, device, sessionId);
        String pendingKey = PENDING_PREFIX + inboundKey;
        String raw = prefs.getString(pendingKey, null);
        if (raw == null) {
            return;
        }
        String fingerprint = fingerprint(topic.getName(), senderUid, device, ciphertext);
        JSONObject pending = new JSONObject(raw);
        if (!fingerprint.equals(pending.optString("fingerprint"))) {
            throw new GeneralSecurityException("Megolm pending-message fingerprint changed unexpectedly");
        }
        Set<String> seen = new HashSet<>(prefs.getStringSet(SEEN_PREFIX + inboundKey,
                Collections.emptySet()));
        seen.add(pending.getString("message_index"));
        if (!prefs.edit().putStringSet(SEEN_PREFIX + inboundKey, seen).remove(pendingKey).commit()) {
            throw new GeneralSecurityException("Could not commit Megolm replay-protection state");
        }
    }

    public Drafty restoreForDisplay(Topic topic, Drafty storedContent, Map<String, Object> headers)
            throws Exception {
        if (!isEncryptedMessage(storedContent)) {
            throw new GeneralSecurityException("Not a Megolm ciphertext envelope");
        }
        if (headers == null) {
            return new Drafty("Encrypted group message (local copy unavailable)");
        }
        Object local = headers.get(LOCAL_COPY_HEADER);
        if (!(local instanceof String) || ((String) local).isEmpty()) {
            return new Drafty("Encrypted group message (local copy unavailable)");
        }
        JSONObject envelope = new JSONObject(storedContent.txt);
        String sender = envelope.getString("from");
        String device = envelope.getString("device");
        String fingerprint = fingerprint(topic.getName(), sender, device, storedContent);
        String ownUid = requireOwnUid();
        String clearJson = VodozemacStateStore.open(Base64.decode((String) local, Base64.NO_WRAP),
                localCopyScope(ownUid, topic.getName(), fingerprint));
        Drafty clearContent = mapper.readValue(clearJson, Drafty.class);
        E2eeOlmMessageCrypto.rejectUnencryptedAttachments(clearContent);
        return clearContent;
    }

    private PromisedReply<ServerMessage> publishKeyShareForMembers(
            Topic topic, String ownUid, E2eePublicBundle ownBundle, String accountPickle,
            List<Member> members, OutboundState state) throws Exception {
        PromisedReply<ServerMessage> chain = new PromisedReply<>((ServerMessage) null);
        for (Member member : members) {
            chain = chain.thenApply(new PromisedReply.SuccessListener<>() {
                @Override
                public PromisedReply<ServerMessage> onSuccess(ServerMessage ignored) throws Exception {
                    return publishKeyShare(topic, ownUid, ownBundle, accountPickle, member, state);
                }
            });
        }
        return chain;
    }

    private List<Member> buildVerifiedRoster(Topic topic, String ownUid) throws Exception {
        Collection<?> subscriptions = topic.getSubscriptions();
        if (subscriptions == null || subscriptions.isEmpty()) {
            throw new GeneralSecurityException("Private group roster is unavailable");
        }
        List<Member> members = new ArrayList<>();
        for (Object value : subscriptions) {
            if (!(value instanceof Subscription)) {
                continue;
            }
            Subscription<?, ?> sub = (Subscription<?, ?>) value;
            if (sub.user == null || sub.user.isEmpty() || sub.user.equals(ownUid) || sub.deleted != null) {
                continue;
            }
            if (!(sub.pub instanceof VxCard)) {
                throw new GeneralSecurityException("A group member's public identity is unavailable");
            }
            E2eePublicBundle bundle = ((VxCard) sub.pub).e2ee;
            if (bundle == null || !bundle.isValidFor(sub.user)) {
                throw new GeneralSecurityException("A group member has no valid signed E2EE identity");
            }
            E2eeIdentityTrustStore.State state = trust.check(sub.user, bundle);
            if (state != E2eeIdentityTrustStore.State.VERIFIED) {
                throw new GeneralSecurityException(
                        "Every private-group member must have a manually verified, unchanged identity");
            }
            Member member = new Member();
            member.uid = sub.user;
            member.bundle = bundle;
            members.add(member);
        }
        members.sort(Comparator.comparing(member -> member.uid));
        if (members.isEmpty()) {
            throw new GeneralSecurityException("Private group has no other verified members");
        }
        return members;
    }

    private static String rosterFingerprint(
            String ownUid, E2eePublicBundle ownBundle, List<Member> members)
            throws GeneralSecurityException {
        StringBuilder material = new StringBuilder();
        material.append(ownUid).append('\n').append(ownBundle.device_id).append('\n')
                .append(ownBundle.fingerprint()).append('\n');
        for (Member member : members) {
            material.append(member.uid).append('\n').append(member.bundle.device_id).append('\n')
                    .append(member.bundle.fingerprint()).append('\n');
        }
        return hash(material.toString());
    }

    private OutboundState loadOutbound(String ownUid, String topic) throws Exception {
        String key = OUTBOUND_PREFIX + hash(ownUid + "\n" + topic);
        String raw = prefs.getString(key, null);
        if (raw == null) {
            return null;
        }
        JSONObject json = new JSONObject(raw);
        String scope = outboundScope(ownUid, topic);
        OutboundState state = new OutboundState();
        state.sessionId = json.getString("session_id");
        state.rosterHash = json.getString("roster_hash");
        state.sharePending = json.getBoolean("share_pending");
        state.sessionPickle = VodozemacStateStore.open(
                Base64.decode(json.getString("pickle"), Base64.NO_WRAP), scope + ":pickle");
        state.sessionKey = VodozemacStateStore.open(
                Base64.decode(json.getString("key"), Base64.NO_WRAP), scope + ":key");
        return state;
    }

    private void saveOutbound(String ownUid, String topic, OutboundState state) throws Exception {
        String key = OUTBOUND_PREFIX + hash(ownUid + "\n" + topic);
        String scope = outboundScope(ownUid, topic);
        JSONObject json = new JSONObject();
        json.put("session_id", state.sessionId);
        json.put("roster_hash", state.rosterHash);
        json.put("share_pending", state.sharePending);
        json.put("pickle", Base64.encodeToString(
                VodozemacStateStore.seal(state.sessionPickle, scope + ":pickle"), Base64.NO_WRAP));
        json.put("key", Base64.encodeToString(
                VodozemacStateStore.seal(state.sessionKey, scope + ":key"), Base64.NO_WRAP));
        if (!prefs.edit().putString(key, json.toString()).commit()) {
            throw new GeneralSecurityException("Could not persist the Megolm outbound session");
        }
    }

    private static String outboundScope(String ownUid, String topic) {
        return "6pin-megolm-outbound:" + ownUid + ":" + topic;
    }

    private static String inboundKey(
            String ownUid, String topic, String sender, String device, String sessionId)
            throws GeneralSecurityException {
        // Inbound session/replay state belongs to the receiving account.
        // Include it even though one production installation normally has one
        // active account: it prevents cross-account collisions in shared app
        // storage and keeps local recovery records correctly separated.
        return hash(ownUid + "\n" + topic + "\n" + sender + "\n" + device + "\n" + sessionId);
    }

    private static String inboundScope(
            String ownUid, String topic, String sender, String device, String sessionId) {
        return "6pin-megolm-inbound:" + ownUid + ":" + topic + ":" + sender + ":" + device + ":" + sessionId;
    }

    private static String localCopyScope(String ownUid, String topic, String fingerprint) {
        return "6pin-megolm-local:" + ownUid + ":" + topic + ":" + fingerprint;
    }

    private String requireOwnUid() throws GeneralSecurityException {
        String uid = tinode.getMyId();
        if (uid == null || uid.isEmpty()) {
            throw new GeneralSecurityException("Tinode authentication is required for Megolm");
        }
        return uid;
    }

    private static void requireGroupTopic(Topic topic) throws GeneralSecurityException {
        if (topic == null || !topic.isGrpType() || Topic.isChannel(topic.getName())) {
            throw new GeneralSecurityException("Megolm is enabled only for private Tinode group topics");
        }
    }

    private static void requireNative() throws GeneralSecurityException {
        if (!VodozemacBridge.isAvailable()) {
            throw new GeneralSecurityException("Vodozemac native engine is unavailable");
        }
    }

    private static void rejectUnencryptedAttachments(Drafty content) throws GeneralSecurityException {
        if (content == null) {
            throw new IllegalArgumentException("Message content is required");
        }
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

    private static JSONObject parseEnvelope(Drafty content) {
        if (content == null || content.txt == null || !content.txt.startsWith("{")) {
            return null;
        }
        try {
            return new JSONObject(content.txt);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static JSONObject nativeObject(String raw) throws Exception {
        JSONObject result = new JSONObject(raw);
        if (result.has("error")) {
            throw new GeneralSecurityException("Vodozemac operation failed: " + result.getString("error"));
        }
        return result;
    }

    private static String fingerprint(String topic, String sender, String device, Drafty ciphertext)
            throws GeneralSecurityException {
        if (topic == null || sender == null || device == null || ciphertext == null || ciphertext.txt == null) {
            throw new GeneralSecurityException("Cannot fingerprint an incomplete Megolm message");
        }
        return hash(sender + "\n" + device + "\n" + topic + "\n" + ciphertext.txt);
    }

    private static String hash(String material) throws GeneralSecurityException {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(material.getBytes(StandardCharsets.UTF_8));
            StringBuilder out = new StringBuilder(digest.length * 2);
            for (byte value : digest) {
                out.append(String.format(Locale.ROOT, "%02x", value & 0xff));
            }
            return out.toString();
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new GeneralSecurityException("SHA-256 is unavailable", ex);
        }
    }

    private static final class Member {
        String uid;
        E2eePublicBundle bundle;
    }

    private static final class OutboundState {
        String sessionId;
        String sessionKey;
        String sessionPickle;
        String rosterHash;
        boolean sharePending;
    }
}
