package co.tinode.tindroid.security;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.UUID;

import co.tinode.tindroid.media.VxCard;
import co.tinode.tinodesdk.ComTopic;
import co.tinode.tinodesdk.Tinode;
import co.tinode.tinodesdk.model.Drafty;
import co.tinode.tinodesdk.model.Description;
import co.tinode.tinodesdk.model.PrivateType;
import co.tinode.tinodesdk.model.Subscription;

/**
 * End-to-end native Olm test using two independently generated account
 * identities in one Android test process. It exercises signed public-key exchange, first-message pre-key
 * delivery, both ratchet directions, and Keystore-sealed offline state.
 */
@RunWith(AndroidJUnit4.class)
public class E2eeTwoInstallationTest {
    @Test
    public void productionCryptoAdaptersExchangePrivateMessageAndRestoreHistory() throws Exception {
        assertTrue("Vodozemac JNI must be packaged", VodozemacBridge.isAvailable());

        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String suffix = UUID.randomUUID().toString();
        String aliceUid = "usr-crypto-alice-" + suffix;
        String bobUid = "usr-crypto-bob-" + suffix;
        SharedPreferences identityPrefs = context.getSharedPreferences(
                "sixpin-e2ee-identities", Context.MODE_PRIVATE);
        SharedPreferences trustPrefs = context.getSharedPreferences(
                "sixpin-e2ee-identity-trust", Context.MODE_PRIVATE);

        try {
            E2eeAccountRepository accounts = new E2eeAccountRepository(context);
            E2eePublicBundle aliceBundle = accounts.getPublicBundle(aliceUid);
            E2eePublicBundle bobBundle = accounts.getPublicBundle(bobUid);
            assertEquals("shared safety number must be symmetric on both devices",
                    E2eePublicBundle.sharedFingerprint(aliceBundle, bobBundle),
                    E2eePublicBundle.sharedFingerprint(bobBundle, aliceBundle));

            E2eeIdentityTrustStore trust = new E2eeIdentityTrustStore(context);
            assertEquals(E2eeIdentityTrustStore.State.FIRST_SEEN, trust.check(bobUid, bobBundle));
            assertTrue(trust.markVerified(bobUid, bobBundle.device_id, bobBundle.fingerprint()));
            assertEquals(E2eeIdentityTrustStore.State.FIRST_SEEN, trust.check(aliceUid, aliceBundle));
            assertTrue(trust.markVerified(aliceUid, aliceBundle.device_id, aliceBundle.fingerprint()));

            TestTinode aliceTinode = new TestTinode(aliceUid);
            TestTinode bobTinode = new TestTinode(bobUid);
            TestComTopic aliceTopic = new TestComTopic(aliceTinode, "usr" + bobUid);
            TestComTopic bobTopic = new TestComTopic(bobTinode, "usr" + aliceUid);
            aliceTopic.addPeer(bobUid, bobBundle);
            bobTopic.addPeer(aliceUid, aliceBundle);

            E2eeOlmMessageCrypto aliceCrypto = new E2eeOlmMessageCrypto(context, aliceTinode);
            E2eeOlmMessageCrypto bobCrypto = new E2eeOlmMessageCrypto(context, bobTinode);

            String firstText = "Production Olm path: Alice to Bob";
            HashMap<String, Object> aliceHeaders = new HashMap<>();
            Drafty encrypted = aliceCrypto.encrypt(aliceTopic, new Drafty(firstText), aliceHeaders);
            assertTrue("actual message adapter must return a recognized ciphertext envelope",
                    aliceCrypto.isEncrypted(encrypted));
            assertFalse("wire content must not contain the message plaintext", encrypted.txt.contains(firstText));
            assertFalse("local rendering metadata must be encrypted",
                    String.valueOf(aliceHeaders.get(E2eeOlmMessageCrypto.LOCAL_COPY_HEADER)).contains(firstText));

            HashMap<String, Object> bobHeaders = new HashMap<>();
            Drafty received = bobCrypto.decrypt(bobTopic, aliceUid, encrypted, bobHeaders);
            assertEquals(firstText, received.txt);
            Drafty restoredBob = bobCrypto.restoreForDisplay(bobTopic, encrypted, bobHeaders);
            assertEquals("incoming history must restore from the sealed local copy", firstText, restoredBob.txt);

            // Simulate Tinode redelivering the same ciphertext before SQLite
            // acknowledges the row. The adapter must replay its sealed copy
            // without attempting to decrypt with an already-advanced ratchet.
            HashMap<String, Object> replayHeaders = new HashMap<>();
            Drafty replayed = bobCrypto.decrypt(bobTopic, aliceUid, encrypted, replayHeaders);
            assertEquals("same-ciphertext redelivery must recover the pending plaintext",
                    firstText, replayed.txt);
            assertEquals("redelivered local history must still restore",
                    firstText, bobCrypto.restoreForDisplay(bobTopic, encrypted, replayHeaders).txt);
            bobCrypto.messagePersisted(bobTopic, aliceUid, encrypted);

            String replyText = "Production Olm path: Bob to Alice";
            HashMap<String, Object> bobReplyHeaders = new HashMap<>();
            Drafty encryptedReply = bobCrypto.encrypt(bobTopic, new Drafty(replyText), bobReplyHeaders);
            assertFalse("reply wire content must not contain plaintext", encryptedReply.txt.contains(replyText));

            HashMap<String, Object> aliceReceiveHeaders = new HashMap<>();
            Drafty aliceReceivedReply = aliceCrypto.decrypt(
                    aliceTopic, bobUid, encryptedReply, aliceReceiveHeaders);
            assertEquals(replyText, aliceReceivedReply.txt);
            Drafty restoredAlice = aliceCrypto.restoreForDisplay(
                    aliceTopic, encryptedReply, aliceReceiveHeaders);
            assertEquals("sender/receiver history must restore from local encrypted metadata",
                    replyText, restoredAlice.txt);
            aliceCrypto.messagePersisted(aliceTopic, bobUid, encryptedReply);

            // A sealed local rendering copy must not be reusable with a different
            // valid ciphertext from the same peer and topic.
            Drafty laterCiphertext = aliceCrypto.encrypt(
                    aliceTopic, new Drafty("A different private message"), new HashMap<>());
            try {
                bobCrypto.restoreForDisplay(bobTopic, laterCiphertext, bobHeaders);
                throw new AssertionError("A local copy must be bound to the exact stored ciphertext");
            } catch (java.security.GeneralSecurityException expected) {
                // Expected: AES-GCM associated data includes the ciphertext fingerprint.
            }
        } finally {
            String aliceDevice = identityPrefs.getString("device-id", "");
            String bobDevice = aliceDevice;
            String aliceSessionKey = sessionPreferenceKey(aliceUid, bobUid, bobDevice);
            String bobSessionKey = sessionPreferenceKey(bobUid, aliceUid, aliceDevice);
            identityPrefs.edit()
                    .remove("account." + aliceUid)
                    .remove("bundle." + aliceUid)
                    .remove("account." + bobUid)
                    .remove("bundle." + bobUid)
                    .remove(aliceSessionKey)
                    .remove(bobSessionKey)
                    .remove("pending-inbound." + aliceSessionKey)
                    .remove("pending-inbound." + bobSessionKey)
                    .commit();
            trustPrefs.edit()
                    .remove("identity." + trustKey(aliceUid, bobDevice))
                    .remove("verified." + trustKey(aliceUid, bobDevice))
                    .remove("identity." + trustKey(bobUid, aliceDevice))
                    .remove("verified." + trustKey(bobUid, aliceDevice))
                    .commit();
        }
    }

    private static String sessionPreferenceKey(String userId, String peerUid, String peerDeviceId)
            throws Exception {
        String scope = "6pin-olm-session:" + userId + ":" + peerUid + ":" + peerDeviceId;
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(scope.getBytes(StandardCharsets.UTF_8));
        return "session." + Base64.encodeToString(hash, Base64.URL_SAFE | Base64.NO_WRAP);
    }

    private static String trustKey(String userId, String deviceId) throws Exception {
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(
                (userId + "\n" + deviceId).getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder(hash.length * 2);
        for (byte value : hash) {
            hex.append(String.format(java.util.Locale.ROOT, "%02x", value & 0xff));
        }
        return hex.toString();
    }

    private static final class TestTinode extends Tinode {
        private final String userId;

        TestTinode(String userId) {
            super("6PIN E2EE instrumentation", "test-only-api-key", null, null);
            this.userId = userId;
        }

        @Override
        public String getMyId() {
            return userId;
        }

        @Override
        public boolean isMe(String candidate) {
            return userId.equals(candidate);
        }
    }

    private static final class TestComTopic extends ComTopic<VxCard> {
        TestComTopic(Tinode tinode, String name) {
            super(tinode, name, new Description<VxCard, PrivateType>());
        }

        void addPeer(String peerUid, E2eePublicBundle bundle) {
            Subscription<VxCard, PrivateType> peer = new Subscription<>();
            peer.user = peerUid;
            VxCard card = new VxCard(peerUid);
            card.e2ee = bundle;
            peer.pub = card;
            addSubToCache(peer);
        }
    }

    @Test
    public void twoIndependentOlmIdentitiesExchangeCiphertextAndRestoreRatchets() throws Exception {
        assertTrue("Vodozemac JNI must be packaged", VodozemacBridge.isAvailable());

        String aliceUid = "usr-alice-" + UUID.randomUUID();
        String bobUid = "usr-bob-" + UUID.randomUUID();
        String aliceDevice = UUID.randomUUID().toString();
        String bobDevice = UUID.randomUUID().toString();

        JSONObject aliceCreated = new JSONObject(VodozemacBridge.nativeCreateAccount());
        JSONObject bobCreated = new JSONObject(VodozemacBridge.nativeCreateAccount());
        String aliceAccount = aliceCreated.getString("account_pickle");
        String bobAccount = bobCreated.getString("account_pickle");

        E2eePublicBundle aliceBundle = E2eePublicBundle.create(aliceUid, aliceDevice, aliceCreated.toString());
        E2eePublicBundle bobBundle = E2eePublicBundle.create(bobUid, bobDevice, bobCreated.toString());
        assertTrue(aliceBundle.isValidFor(aliceUid));
        assertTrue(bobBundle.isValidFor(bobUid));
        assertFalse(bobBundle.isValidFor(aliceUid));

        // A modified peer key must be rejected before any Olm session is established.
        E2eePublicBundle tamperedBob = bobBundle.copy();
        tamperedBob.fallback_key = tamperedBob.fallback_key + "A";
        assertFalse("Tampered public key material must fail signature verification",
                tamperedBob.isValidFor(bobUid));

        // Installation A starts a fresh Olm session using B's signed public key bundle.
        JSONObject outbound = new JSONObject(VodozemacBridge.nativeCreateOutboundSession(
                aliceAccount, bobBundle.curve25519, bobBundle.fallback_key));
        String aliceSession = outbound.getString("session_pickle");

        String privateText = "6PIN two-installation secret " + UUID.randomUUID();
        String draftyJson = new JSONObject()
                .put("txt", privateText)
                .toString();
        JSONObject first = new JSONObject(VodozemacBridge.nativeOlmEncrypt(aliceSession, draftyJson));
        aliceSession = first.getString("session_pickle");
        JSONObject wireEnvelope = new JSONObject()
                .put("format", E2eeOlmMessageCrypto.ENVELOPE_FORMAT)
                .put("from", aliceUid)
                .put("device", aliceDevice)
                .put("bundle", aliceBundle.toJsonObject())
                .put("message", first.getJSONObject("message"));

        String wirePayload = wireEnvelope.toString();
        assertFalse("Tinode wire payload must not contain message plaintext", wirePayload.contains(privateText));
        assertFalse("Sender bundle must contain a non-empty signature",
                aliceBundle.signature == null || aliceBundle.signature.isEmpty());
        assertEquals("Wire envelope must preserve the exact signed sender identity",
                aliceBundle.signature,
                wireEnvelope.getJSONObject("bundle").getString("signature"));

        // Installation B validates A's bundle before accepting its first Olm pre-key message.
        JSONObject parsedEnvelope = new JSONObject(wirePayload);
        E2eePublicBundle receivedAlice = co.tinode.tinodesdk.Tinode.getJsonMapper()
                .readValue(parsedEnvelope.getJSONObject("bundle").toString(), E2eePublicBundle.class);
        assertTrue(receivedAlice.isValidFor(aliceUid));
        JSONObject accepted = new JSONObject(VodozemacBridge.nativeAcceptPreKey(
                bobAccount, receivedAlice.curve25519, parsedEnvelope.getJSONObject("message").toString()));
        String bobSession = accepted.getString("session_pickle");
        bobAccount = accepted.getString("account_pickle");
        assertTrue(accepted.getString("plaintext").contains(privateText));

        // Simulate offline persistence on both installations: only sealed pickles are stored.
        String aliceScope = "test-two-installations-alice:" + aliceUid + ":" + bobUid;
        String bobScope = "test-two-installations-bob:" + bobUid + ":" + aliceUid;
        byte[] sealedAlice = VodozemacStateStore.seal(aliceSession, aliceScope);
        byte[] sealedBob = VodozemacStateStore.seal(bobSession, bobScope);
        String persistedAlice = new String(sealedAlice, StandardCharsets.ISO_8859_1);
        assertFalse("Stored Alice ratchet must not be plaintext", persistedAlice.contains(aliceSession));
        aliceSession = VodozemacStateStore.open(sealedAlice, aliceScope);
        bobSession = VodozemacStateStore.open(sealedBob, bobScope);

        String replyText = "6PIN reply from installation B";
        JSONObject reply = new JSONObject(VodozemacBridge.nativeOlmEncrypt(bobSession,
                new JSONObject().put("txt", replyText).toString()));
        bobSession = reply.getString("session_pickle");
        JSONObject decrypted = new JSONObject(VodozemacBridge.nativeOlmDecrypt(
                aliceSession, reply.getJSONObject("message").toString()));
        aliceSession = decrypted.getString("session_pickle");
        assertTrue(decrypted.getString("plaintext").contains(replyText));

        // Persist the post-reply ratchets and continue the conversation after restore.
        sealedAlice = VodozemacStateStore.seal(aliceSession, aliceScope);
        sealedBob = VodozemacStateStore.seal(bobSession, bobScope);
        aliceSession = VodozemacStateStore.open(sealedAlice, aliceScope);
        bobSession = VodozemacStateStore.open(sealedBob, bobScope);

        String nextText = "6PIN message after offline restore";
        JSONObject next = new JSONObject(VodozemacBridge.nativeOlmEncrypt(aliceSession,
                new JSONObject().put("txt", nextText).toString()));
        JSONObject nextClear = new JSONObject(VodozemacBridge.nativeOlmDecrypt(
                bobSession, next.getJSONObject("message").toString()));
        assertTrue(nextClear.getString("plaintext").contains(nextText));
    }
}
