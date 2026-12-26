package co.tinode.tindroid.security;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.UUID;

/**
 * Exercises the real Vodozemac Megolm JNI calls and Keystore-protected
 * serialization on an Android runtime. This verifies crypto/session rotation;
 * it does not simulate group membership distribution over a Tinode server.
 */
@RunWith(AndroidJUnit4.class)
public class VodozemacMegolmPersistenceTest {
    @Test
    public void megolmEncryptsRestoresAndRejectsOldSessionAfterRotation() throws Exception {
        assertTrue("Vodozemac JNI library must be packaged", VodozemacBridge.isAvailable());
        String scope = "megolm-instrumentation-" + UUID.randomUUID();

        JSONObject created = nativeObject(VodozemacBridge.nativeMegolmCreate());
        String firstSessionId = created.getString("session_id");
        String outbound = created.getString("session_pickle");
        String groupKey = created.getString("session_key");
        JSONObject inboundCreated = nativeObject(VodozemacBridge.nativeMegolmInboundCreate(groupKey));
        assertEquals("sender and receiver must identify the same Megolm session",
                firstSessionId, inboundCreated.getString("session_id"));
        String inbound = inboundCreated.getString("session_pickle");

        JSONObject firstMessage = nativeObject(
                VodozemacBridge.nativeMegolmEncrypt(outbound, "before app restart"));
        outbound = firstMessage.getString("session_pickle");
        JSONObject firstClear = nativeObject(VodozemacBridge.nativeMegolmDecrypt(
                inbound, firstMessage.getString("message")));
        assertEquals("before app restart", firstClear.getString("plaintext"));
        inbound = firstClear.getString("session_pickle");

        // Serialize the advanced outbound and inbound ratchets through the
        // production Android Keystore wrapper, then restore them as after restart.
        outbound = persistAndReload(outbound, scope + "-outbound");
        inbound = persistAndReload(inbound, scope + "-inbound");

        JSONObject restoredMessage = nativeObject(
                VodozemacBridge.nativeMegolmEncrypt(outbound, "after app restart"));
        outbound = restoredMessage.getString("session_pickle");
        JSONObject restoredClear = nativeObject(VodozemacBridge.nativeMegolmDecrypt(
                inbound, restoredMessage.getString("message")));
        assertEquals("after app restart", restoredClear.getString("plaintext"));

        // Rotation creates a new Megolm session. A member holding only the old
        // inbound session must not be able to decrypt a message from the new epoch.
        JSONObject rotated = nativeObject(VodozemacBridge.nativeMegolmCreate());
        assertNotEquals(firstSessionId, rotated.getString("session_id"));
        JSONObject rotatedInbound = nativeObject(
                VodozemacBridge.nativeMegolmInboundCreate(rotated.getString("session_key")));
        JSONObject rotatedMessage = nativeObject(VodozemacBridge.nativeMegolmEncrypt(
                rotated.getString("session_pickle"), "after membership rotation"));
        JSONObject rotatedClear = nativeObject(VodozemacBridge.nativeMegolmDecrypt(
                rotatedInbound.getString("session_pickle"), rotatedMessage.getString("message")));
        assertEquals("after membership rotation", rotatedClear.getString("plaintext"));

        JSONObject rejected = new JSONObject(VodozemacBridge.nativeMegolmDecrypt(
                inbound, rotatedMessage.getString("message")));
        assertTrue("Old Megolm epoch must reject messages from the rotated epoch",
                rejected.has("error"));
    }

    @Test
    public void groupSessionKeysAreSharedOverOlmAndRotated() throws Exception {
        assertTrue("Vodozemac JNI library must be packaged", VodozemacBridge.isAvailable());

        JSONObject alice = nativeObject(VodozemacBridge.nativeCreateAccount());
        JSONObject bob = nativeObject(VodozemacBridge.nativeCreateAccount());
        String aliceCurve = alice.getJSONObject("identity_keys").getString("curve25519");
        String bobCurve = bob.getJSONObject("identity_keys").getString("curve25519");
        String bobOneTimeKey = firstValue(bob.getJSONObject("one_time_keys"));

        // Alice establishes Olm with Bob and transports the first Megolm
        // session key inside an Olm pre-key message.
        JSONObject olmStart = nativeObject(VodozemacBridge.nativeCreateOutboundSession(
                alice.getString("account_pickle"), bobCurve, bobOneTimeKey));
        JSONObject group = nativeObject(VodozemacBridge.nativeMegolmCreate());
        JSONObject firstShare = nativeObject(VodozemacBridge.nativeOlmEncrypt(
                olmStart.getString("session_pickle"), group.getString("session_key")));
        JSONObject accepted = nativeObject(VodozemacBridge.nativeAcceptPreKey(
                bob.getString("account_pickle"), aliceCurve,
                firstShare.getJSONObject("message").toString()));
        assertEquals("Megolm key must be delivered as Olm plaintext only on Bob's device",
                group.getString("session_key"), accepted.getString("plaintext"));

        String aliceOlm = firstShare.getString("session_pickle");
        String bobOlm = accepted.getString("session_pickle");
        String inboundAccount = accepted.getString("account_pickle");
        JSONObject inboundGroup = nativeObject(VodozemacBridge.nativeMegolmInboundCreate(
                accepted.getString("plaintext")));
        JSONObject groupMessage = nativeObject(VodozemacBridge.nativeMegolmEncrypt(
                group.getString("session_pickle"), "group content protected by Olm-shared Megolm key"));
        JSONObject groupClear = nativeObject(VodozemacBridge.nativeMegolmDecrypt(
                inboundGroup.getString("session_pickle"), groupMessage.getString("message")));
        assertEquals("group content protected by Olm-shared Megolm key",
                groupClear.getString("plaintext"));

        // Simulate a membership change: create a fresh Megolm epoch and send
        // its key over the already-established Olm ratchet.
        JSONObject rotated = nativeObject(VodozemacBridge.nativeMegolmCreate());
        JSONObject rotatedShare = nativeObject(VodozemacBridge.nativeOlmEncrypt(
                aliceOlm, rotated.getString("session_key")));
        JSONObject receivedShare = nativeObject(VodozemacBridge.nativeOlmDecrypt(
                bobOlm, rotatedShare.getJSONObject("message").toString()));
        assertEquals(rotated.getString("session_key"), receivedShare.getString("plaintext"));
        JSONObject rotatedInbound = nativeObject(VodozemacBridge.nativeMegolmInboundCreate(
                receivedShare.getString("plaintext")));
        JSONObject rotatedMessage = nativeObject(VodozemacBridge.nativeMegolmEncrypt(
                rotated.getString("session_pickle"), "group content after key rotation"));
        JSONObject rotatedClear = nativeObject(VodozemacBridge.nativeMegolmDecrypt(
                rotatedInbound.getString("session_pickle"), rotatedMessage.getString("message")));
        assertEquals("group content after key rotation", rotatedClear.getString("plaintext"));

        JSONObject oldEpochResult = new JSONObject(VodozemacBridge.nativeMegolmDecrypt(
                inboundGroup.getString("session_pickle"), rotatedMessage.getString("message")));
        assertTrue("A removed member holding only the old Megolm key must not decrypt the new epoch",
                oldEpochResult.has("error"));

        // Verify the advanced Olm ratchet can be restored after key sharing.
        String restoredAliceOlm = persistAndReload(
                rotatedShare.getString("session_pickle"), "megolm-olm-owner-" + UUID.randomUUID());
        String restoredBobOlm = persistAndReload(
                receivedShare.getString("session_pickle"), "megolm-olm-member-" + UUID.randomUUID());
        JSONObject nextShare = nativeObject(VodozemacBridge.nativeOlmEncrypt(
                restoredAliceOlm, "ratchet-restored"));
        JSONObject nextShareClear = nativeObject(VodozemacBridge.nativeOlmDecrypt(
                restoredBobOlm, nextShare.getJSONObject("message").toString()));
        assertEquals("ratchet-restored", nextShareClear.getString("plaintext"));
    }

    private static String firstValue(JSONObject object) throws Exception {
        java.util.Iterator<String> keys = object.keys();
        if (!keys.hasNext()) {
            throw new AssertionError("Expected at least one generated key");
        }
        return object.getString(keys.next());
    }

    private static JSONObject nativeObject(String raw) throws Exception {
        JSONObject result = new JSONObject(raw);
        if (result.has("error")) {
            throw new AssertionError("Vodozemac Megolm operation failed: " + result.getString("error"));
        }
        return result;
    }

    private static String persistAndReload(String pickle, String scope) throws Exception {
        byte[] sealed = VodozemacStateStore.seal(pickle, scope);
        String restored = VodozemacStateStore.open(sealed, scope);
        assertEquals("Keystore-protected pickle must restore byte-for-byte", pickle, restored);
        return restored;
    }
}
