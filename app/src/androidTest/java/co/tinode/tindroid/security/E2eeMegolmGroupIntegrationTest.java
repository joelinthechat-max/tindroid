package co.tinode.tindroid.security;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import co.tinode.tindroid.media.VxCard;
import co.tinode.tinodesdk.ComTopic;
import co.tinode.tinodesdk.PromisedReply;
import co.tinode.tinodesdk.Storage;
import co.tinode.tinodesdk.Tinode;
import co.tinode.tinodesdk.Topic;
import co.tinode.tinodesdk.model.Description;
import co.tinode.tinodesdk.model.Drafty;
import co.tinode.tinodesdk.model.PrivateType;
import co.tinode.tinodesdk.model.ServerMessage;
import co.tinode.tinodesdk.model.Subscription;

/**
 * Exercises the application Megolm manager, Olm key-share controls, roster
 * rotation, ciphertext envelopes, sealed history copies, and removal behavior.
 * Accounts are isolated protocol identities in one emulator process; this is
 * not a live-server or separate-physical-device test.
 */
@RunWith(AndroidJUnit4.class)
public class E2eeMegolmGroupIntegrationTest {
    @Test
    public void groupKeysAreOlmSharedAndMegolmRotatesWhenRosterChanges() throws Exception {
        assertTrue("Vodozemac JNI library must be packaged", VodozemacBridge.isAvailable());
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String suffix = UUID.randomUUID().toString();
        String aliceUid = "usr-group-alice-" + suffix;
        String bobUid = "usr-group-bob-" + suffix;
        String charlieUid = "usr-group-charlie-" + suffix;
        String group = "grp-e2ee-" + suffix;

        SharedPreferences identities = context.getSharedPreferences(
                "sixpin-e2ee-identities", Context.MODE_PRIVATE);
        // Each simulated installation must own its own trust database.
        // Reusing the production app's one preference namespace made Charlie
        // inherit Bob's already-verified Alice identity.
        String aliceTrustName = "sixpin-e2ee-trust-" + aliceUid;
        String bobTrustName = "sixpin-e2ee-trust-" + bobUid;
        String charlieTrustName = "sixpin-e2ee-trust-" + charlieUid;
        SharedPreferences aliceTrustPrefs = context.getSharedPreferences(
                aliceTrustName, Context.MODE_PRIVATE);
        SharedPreferences bobTrustPrefs = context.getSharedPreferences(
                bobTrustName, Context.MODE_PRIVATE);
        SharedPreferences charlieTrustPrefs = context.getSharedPreferences(
                charlieTrustName, Context.MODE_PRIVATE);
        SharedPreferences groupPrefs = context.getSharedPreferences(
                "sixpin-e2ee-megolm", Context.MODE_PRIVATE);

        try {
            E2eeAccountRepository accounts = new E2eeAccountRepository(context);
            E2eePublicBundle aliceBundle = accounts.getPublicBundle(aliceUid);
            E2eePublicBundle bobBundle = accounts.getPublicBundle(bobUid);
            E2eePublicBundle charlieBundle = accounts.getPublicBundle(charlieUid);

            E2eeIdentityTrustStore aliceTrust =
                    new E2eeIdentityTrustStore(context, aliceTrustName);
            E2eeIdentityTrustStore bobTrust =
                    new E2eeIdentityTrustStore(context, bobTrustName);
            E2eeIdentityTrustStore charlieTrust =
                    new E2eeIdentityTrustStore(context, charlieTrustName);
            pin(aliceTrust, bobUid, bobBundle);
            pin(aliceTrust, charlieUid, charlieBundle);
            pin(bobTrust, aliceUid, aliceBundle);
            pin(charlieTrust, aliceUid, aliceBundle);

            TestTinode aliceTinode = new TestTinode(aliceUid);
            TestTinode bobTinode = new TestTinode(bobUid);
            TestTinode charlieTinode = new TestTinode(charlieUid);
            TestGroupTopic aliceTopic = new TestGroupTopic(aliceTinode, group);
            TestGroupTopic bobTopic = new TestGroupTopic(bobTinode, group);
            TestGroupTopic charlieTopic = new TestGroupTopic(charlieTinode, group);
            aliceTopic.addPeer(bobUid, bobBundle);
            bobTopic.addPeer(aliceUid, aliceBundle);
            charlieTopic.addPeer(aliceUid, aliceBundle);

            E2eeOlmMessageCrypto aliceCrypto = new E2eeOlmMessageCrypto(context, aliceTinode);
            E2eeOlmMessageCrypto bobCrypto = new E2eeOlmMessageCrypto(context, bobTinode);
            E2eeOlmMessageCrypto charlieCrypto = new E2eeOlmMessageCrypto(context, charlieTinode);

            String firstText = "group message before membership change";
            aliceCrypto.publishGroupMessage(aliceTopic, new Drafty(firstText), new HashMap<>()).getResult();
            assertEquals("one Olm key-share control should be published to Bob",
                    1, aliceTinode.published.size());
            Drafty firstControl = (Drafty) aliceTinode.published.get(0);
            assertFalse("group key must not appear in the public control envelope",
                    firstControl.txt.contains(aliceBundle.fallback_key));
            bobCrypto.handleGroupControlMessage(bobTopic, aliceUid, firstControl);

            Drafty firstCiphertext = aliceTopic.lastCiphertext;
            assertTrue(aliceCrypto.isGroupEncrypted(firstCiphertext));
            assertFalse("group wire envelope must not contain plaintext",
                    firstCiphertext.txt.contains(firstText));
            org.json.JSONObject alteredOuter = new org.json.JSONObject(firstCiphertext.txt);
            alteredOuter.put("group", "grp-tampered-" + suffix);
            try {
                bobCrypto.decryptGroupMessage(bobTopic, aliceUid,
                        new Drafty(alteredOuter.toString()), new HashMap<>());
                throw new AssertionError("Unauthenticated outer group metadata was accepted");
            } catch (java.security.GeneralSecurityException expected) {
                // Metadata is repeated inside the Megolm-authenticated payload.
            }
            assertFalse("local rendering copy must be sealed",
                    String.valueOf(aliceTopic.lastHeaders.get(E2eeMegolmGroupManager.LOCAL_COPY_HEADER))
                            .contains(firstText));

            HashMap<String, Object> bobHeaders = new HashMap<>();
            Drafty bobClear = bobCrypto.decryptGroupMessage(
                    bobTopic, aliceUid, firstCiphertext, bobHeaders);
            assertEquals(firstText, bobClear.txt);
            assertEquals(firstText, bobCrypto.restoreForDisplay(
                    bobTopic, firstCiphertext, bobHeaders).txt);

            // The SDK's normal chat-list/history restoration boundary must also
            // restore private-group previews, not just 1:1 conversation previews.
            bobTinode.setMessageCrypto(bobCrypto);
            TestStoredMessage storedGroupMessage =
                    new TestStoredMessage(group, firstCiphertext, bobHeaders);
            bobTinode.restoreMessageForDisplay(bobTopic, storedGroupMessage);
            assertEquals("Tinode must restore a private-group preview through Megolm",
                    firstText, storedGroupMessage.getContent().txt);
            bobCrypto.messagePersisted(bobTopic, aliceUid, firstCiphertext);

            // A fresh provider restores the inbound session from Keystore-sealed
            // preferences and continues decrypting the same sender/group epoch.
            E2eeOlmMessageCrypto restoredBobCrypto = new E2eeOlmMessageCrypto(context, bobTinode);
            String secondText = "group message after session restoration";
            aliceCrypto.publishGroupMessage(aliceTopic, new Drafty(secondText), new HashMap<>()).getResult();
            Drafty secondCiphertext = aliceTopic.lastCiphertext;
            HashMap<String, Object> restoredHeaders = new HashMap<>();
            assertEquals(secondText, restoredBobCrypto.decryptGroupMessage(
                    bobTopic, aliceUid, secondCiphertext, restoredHeaders).txt);
            restoredBobCrypto.messagePersisted(bobTopic, aliceUid, secondCiphertext);

            // Add Charlie. The changed sorted roster must create a new Megolm epoch
            // and share it separately with every currently verified member.
            aliceTopic.addPeer(charlieUid, charlieBundle);
            String beforeRotationSession = sessionId(firstCiphertext);
            int controlsBeforeRotation = aliceTinode.published.size();
            String thirdText = "group message after Charlie joined";
            aliceCrypto.publishGroupMessage(aliceTopic, new Drafty(thirdText), new HashMap<>()).getResult();
            assertEquals(controlsBeforeRotation + 2, aliceTinode.published.size());
            Drafty bobShareAfterJoin = (Drafty) aliceTinode.published.get(controlsBeforeRotation);
            Drafty charlieShareAfterJoin = (Drafty) aliceTinode.published.get(controlsBeforeRotation + 1);
            bobCrypto.handleGroupControlMessage(bobTopic, aliceUid, bobShareAfterJoin);
            charlieCrypto.handleGroupControlMessage(charlieTopic, aliceUid, charlieShareAfterJoin);
            Drafty thirdCiphertext = aliceTopic.lastCiphertext;
            assertNotEquals("membership change must rotate the Megolm session",
                    beforeRotationSession, sessionId(thirdCiphertext));
            assertEquals(thirdText, bobCrypto.decryptGroupMessage(
                    bobTopic, aliceUid, thirdCiphertext, new HashMap<>()).txt);
            assertEquals(thirdText, charlieCrypto.decryptGroupMessage(
                    charlieTopic, aliceUid, thirdCiphertext, new HashMap<>()).txt);

            // Remove Bob. Only Charlie receives the next epoch's key; Bob's old
            // inbound session cannot decrypt ciphertext from the new Megolm session.
            aliceTopic.removePeer(bobUid);
            int controlsBeforeRemoval = aliceTinode.published.size();
            String fourthText = "group message after Bob was removed";
            aliceCrypto.publishGroupMessage(aliceTopic, new Drafty(fourthText), new HashMap<>()).getResult();
            assertEquals("only the remaining member receives the rotated session key",
                    controlsBeforeRemoval + 1, aliceTinode.published.size());
            Drafty charlieShareAfterRemoval = (Drafty) aliceTinode.published.get(controlsBeforeRemoval);
            charlieCrypto.handleGroupControlMessage(charlieTopic, aliceUid, charlieShareAfterRemoval);
            Drafty fourthCiphertext = aliceTopic.lastCiphertext;
            assertEquals(fourthText, charlieCrypto.decryptGroupMessage(
                    charlieTopic, aliceUid, fourthCiphertext, new HashMap<>()).txt);
            try {
                bobCrypto.decryptGroupMessage(bobTopic, aliceUid, fourthCiphertext, new HashMap<>());
                throw new AssertionError("Removed member unexpectedly decrypted the new Megolm epoch");
            } catch (java.security.GeneralSecurityException expected) {
                // The removed member has no Olm-authenticated key share for this epoch.
            }
        } finally {
            identities.edit()
                    .remove("account." + aliceUid).remove("bundle." + aliceUid)
                    .remove("account." + bobUid).remove("bundle." + bobUid)
                    .remove("account." + charlieUid).remove("bundle." + charlieUid)
                    .commit();
            // This instrumentation uses isolated test-only identities, so its
            // trust and group-session preferences can be cleared together.
            aliceTrustPrefs.edit().clear().commit();
            bobTrustPrefs.edit().clear().commit();
            charlieTrustPrefs.edit().clear().commit();
            groupPrefs.edit().clear().commit();
        }
    }

    private static void pin(E2eeIdentityTrustStore trust, String uid, E2eePublicBundle bundle) {
        E2eeIdentityTrustStore.State state = trust.check(uid, bundle);
        assertTrue(state == E2eeIdentityTrustStore.State.FIRST_SEEN
                || state == E2eeIdentityTrustStore.State.TRUSTED_TOFU);
        assertTrue(trust.markVerified(uid, bundle.device_id, bundle.fingerprint()));
        assertEquals(E2eeIdentityTrustStore.State.VERIFIED, trust.check(uid, bundle));
    }

    private static String sessionId(Drafty ciphertext) throws Exception {
        return new org.json.JSONObject(ciphertext.txt).getString("session_id");
    }

    private static final class TestTinode extends Tinode {
        final String uid;
        final List<Object> published = new ArrayList<>();

        TestTinode(String uid) {
            super("6PIN Megolm instrumentation", "test-only-api-key", null, null);
            this.uid = uid;
        }

        @Override
        public String getMyId() {
            return uid;
        }

        @Override
        public boolean isMe(String candidate) {
            return uid.equals(candidate);
        }

        @Override
        public PromisedReply<ServerMessage> publish(
                String topicName, Object data, Map<String, Object> head, String[] attachments) {
            published.add(data);
            return new PromisedReply<>((ServerMessage) null);
        }
    }

    private static final class TestStoredMessage implements Storage.Message {
        private final String topic;
        private final Map<String, Object> headers;
        private Drafty content;

        TestStoredMessage(String topic, Drafty content, Map<String, Object> headers) {
            this.topic = topic;
            this.content = content;
            this.headers = new HashMap<>(headers);
        }

        @Override public String getTopic() { return topic; }
        @Override public Map<String, Object> getHead() { return headers; }
        @Override public Object getHeader(String key) { return headers.get(key); }
        @Override public String getStringHeader(String key) {
            Object value = headers.get(key);
            return value instanceof String ? (String) value : null;
        }
        @Override public Integer getIntHeader(String key) {
            Object value = headers.get(key);
            return value instanceof Integer ? (Integer) value : null;
        }
        @Override public Drafty getContent() { return content; }
        @Override public void setContent(Drafty value) { content = value; }
        @Override public long getDbId() { return 1; }
        @Override public int getSeqId() { return 1; }
        @Override public int getStatus() { return 0; }
        @Override public boolean isMine() { return false; }
        @Override public boolean isPending() { return false; }
        @Override public boolean isReady() { return false; }
        @Override public boolean isDeleted() { return false; }
        @Override public boolean isDeleted(boolean hard) { return false; }
        @Override public boolean isSynced() { return true; }
    }

    private static final class TestGroupTopic extends ComTopic<VxCard> {
        Drafty lastCiphertext;
        Drafty lastPlaintext;
        Map<String, Object> lastHeaders;

        TestGroupTopic(Tinode tinode, String name) {
            super(tinode, name, new Description<VxCard, PrivateType>());
        }

        @Override
        public PromisedReply<ServerMessage> refreshSubscriptions() {
            return new PromisedReply<>((ServerMessage) null);
        }

        @Override
        public PromisedReply<ServerMessage> publishEncryptedGroupMessage(
                Drafty ciphertext, Drafty plaintext, Map<String, Object> headers) {
            lastCiphertext = ciphertext;
            lastPlaintext = plaintext;
            lastHeaders = new HashMap<>(headers);
            return new PromisedReply<>((ServerMessage) null);
        }

        void addPeer(String uid, E2eePublicBundle bundle) {
            Subscription<VxCard, PrivateType> subscription = new Subscription<>();
            subscription.user = uid;
            VxCard card = new VxCard(uid);
            card.e2ee = bundle;
            subscription.pub = card;
            addSubToCache(subscription);
        }

        void removePeer(String uid) {
            if (mSubs != null) {
                mSubs.remove(uid);
            }
        }
    }
}
