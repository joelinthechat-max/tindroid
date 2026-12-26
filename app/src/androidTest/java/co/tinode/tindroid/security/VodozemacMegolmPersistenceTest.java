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

        try {
            VodozemacBridge.nativeMegolmDecrypt(inbound, rotatedMessage.getString("message"));
            throw new AssertionError("Old group session unexpectedly accepted rotated-session ciphertext");
        } catch (Exception expected) {
            // The JNI bridge also serializes native errors as JSON; see assertion below.
        }
        JSONObject rejected = new JSONObject(VodozemacBridge.nativeMegolmDecrypt(
                inbound, rotatedMessage.getString("message")));
        assertTrue("Old Megolm epoch must reject messages from the rotated epoch",
                rejected.has("error"));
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
