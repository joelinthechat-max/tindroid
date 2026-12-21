package co.tinode.tindroid.security;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * End-to-end native Olm test using two independently generated account
 * identities in one Android test process. It exercises signed public-key exchange, first-message pre-key
 * delivery, both ratchet directions, and Keystore-sealed offline state.
 */
@RunWith(AndroidJUnit4.class)
public class E2eeTwoInstallationTest {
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
                .put("bundle", new JSONObject(
                        co.tinode.tinodesdk.Tinode.getJsonMapper()
                                .writeValueAsString(aliceBundle)))
                .put("message", first.getJSONObject("message"));

        String wirePayload = wireEnvelope.toString();
        assertFalse("Tinode wire payload must not contain message plaintext", wirePayload.contains(privateText));
        assertTrue("Wire payload must carry signed sender identity",
                wirePayload.contains(aliceBundle.signature));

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
