package co.tinode.tindroid.security;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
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
import java.util.Iterator;
import java.util.UUID;

/**
 * Runs the real Vodozemac JNI library and Android Keystore on an emulator.
 *
 * The test creates two independent Olm accounts, completes the pre-key
 * handshake in both directions, persists the encrypted account/session pickles,
 * reloads them from app-private preferences, and continues the ratchet.
 */
@RunWith(AndroidJUnit4.class)
public class VodozemacOlmPersistenceTest {
    @Test
    public void twoIndependentOlmAccountsExchangeAndRestoreEncryptedState() throws Exception {
        assertTrue("Vodozemac JNI library must be packaged", VodozemacBridge.isAvailable());

        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String scope = "e2ee-instrumentation-" + UUID.randomUUID();
        String prefFile = "sixpin-e2ee-instrumentation";
        SharedPreferences prefs = context.getSharedPreferences(prefFile, Context.MODE_PRIVATE);
        SharedPreferences identityPrefs = context.getSharedPreferences(
                "sixpin-e2ee-identities", Context.MODE_PRIVATE);
        String aliceUid = "usr-journal-alice-" + scope;
        String bobUid = "usr-journal-bob-" + scope;
        String aliceDevice = "device-alice-" + scope;

        try {
            JSONObject alice = nativeObject(VodozemacBridge.nativeCreateAccount());
            JSONObject bob = nativeObject(VodozemacBridge.nativeCreateAccount());

            String aliceAccount = alice.getString("account_pickle");
            String bobAccount = bob.getString("account_pickle");
            String aliceCurve = alice.getJSONObject("identity_keys").getString("curve25519");
            String bobCurve = bob.getJSONObject("identity_keys").getString("curve25519");
            assertNotEquals("independent accounts must have different identity keys", aliceCurve, bobCurve);

            JSONObject bobOneTimeKeys = bob.getJSONObject("one_time_keys");
            Iterator<String> keyIds = bobOneTimeKeys.keys();
            assertTrue("Bob must publish at least one one-time key", keyIds.hasNext());
            String bobOneTimeKey = bobOneTimeKeys.getString(keyIds.next());

            // Alice creates the outbound session and sends its first pre-key message.
            JSONObject aliceOutbound = nativeObject(VodozemacBridge.nativeCreateOutboundSession(
                    aliceAccount, bobCurve, bobOneTimeKey));
            JSONObject firstFromAlice = nativeObject(VodozemacBridge.nativeOlmEncrypt(
                    aliceOutbound.getString("session_pickle"), "alice-to-bob-1"));
            String aliceSession = firstFromAlice.getString("session_pickle");

            // Bob accepts the pre-key message and obtains the matching inbound session.
            JSONObject bobInbound = nativeObject(VodozemacBridge.nativeAcceptPreKey(
                    bobAccount, aliceCurve, firstFromAlice.getJSONObject("message").toString()));
            assertEquals("alice-to-bob-1", bobInbound.getString("plaintext"));
            bobAccount = bobInbound.getString("account_pickle");
            String bobSession = bobInbound.getString("session_pickle");

            // Exercise the production inbound write-ahead journal. It must keep
            // the advanced ratchet and sealed rendering copy together until the
            // exact ciphertext is committed to SQLite.
            String pendingFingerprint = "fingerprint-" + scope;
            String localScope = "6pin-test-local-copy:" + bobUid + ":" + aliceUid;
            String sealedLocalCopy = Base64.encodeToString(
                    VodozemacStateStore.seal("test local rendering copy", localScope), Base64.NO_WRAP);
            E2eeAccountRepository repository = new E2eeAccountRepository(context);
            repository.saveInboundProgress(bobUid, aliceUid, aliceDevice, bobAccount,
                    bobSession, pendingFingerprint, sealedLocalCopy);
            assertEquals("advanced Olm ratchet must be durable",
                    bobSession, repository.loadSessionPickle(bobUid, aliceUid, aliceDevice));
            assertEquals("the exact pending ciphertext must be recoverable",
                    sealedLocalCopy, repository.loadPendingInboundLocalCopy(
                            bobUid, aliceUid, aliceDevice, pendingFingerprint));
            assertEquals("updated Olm account must be durable",
                    bobAccount, repository.getAccountPickle(bobUid));
            try {
                repository.loadPendingInboundLocalCopy(
                        bobUid, aliceUid, aliceDevice, pendingFingerprint + "-different");
                throw new AssertionError("A different message must not advance past the pending journal");
            } catch (java.security.GeneralSecurityException expected) {
                // Expected: the ratchet stays blocked until the pending message is stored.
            }
            repository.clearPendingInbound(bobUid, aliceUid, aliceDevice, pendingFingerprint);
            assertEquals(null, repository.loadPendingInboundLocalCopy(
                    bobUid, aliceUid, aliceDevice, pendingFingerprint));

            // Bob's reply proves both sides now hold matching ratchet state.
            JSONObject firstFromBob = nativeObject(VodozemacBridge.nativeOlmEncrypt(
                    bobSession, "bob-to-alice-1"));
            bobSession = firstFromBob.getString("session_pickle");
            JSONObject aliceReceived = nativeObject(VodozemacBridge.nativeOlmDecrypt(
                    aliceSession, firstFromBob.getJSONObject("message").toString()));
            assertEquals("bob-to-alice-1", aliceReceived.getString("plaintext"));
            aliceSession = aliceReceived.getString("session_pickle");

            // Simulate durable app storage: only Keystore-sealed pickle bytes are
            // written to preferences. Reload and unseal them as a fresh store would.
            aliceAccount = persistAndReload(prefs, scope + "-alice-account", aliceAccount);
            bobAccount = persistAndReload(prefs, scope + "-bob-account", bobAccount);
            aliceSession = persistAndReload(prefs, scope + "-alice-session", aliceSession);
            bobSession = persistAndReload(prefs, scope + "-bob-session", bobSession);

            // Continue in both directions after restoring the ratchets.
            JSONObject secondFromAlice = nativeObject(VodozemacBridge.nativeOlmEncrypt(
                    aliceSession, "alice-to-bob-after-restore"));
            aliceSession = secondFromAlice.getString("session_pickle");
            JSONObject bobReceived = nativeObject(VodozemacBridge.nativeOlmDecrypt(
                    bobSession, secondFromAlice.getJSONObject("message").toString()));
            assertEquals("alice-to-bob-after-restore", bobReceived.getString("plaintext"));
            bobSession = bobReceived.getString("session_pickle");

            JSONObject secondFromBob = nativeObject(VodozemacBridge.nativeOlmEncrypt(
                    bobSession, "bob-to-alice-after-restore"));
            bobSession = secondFromBob.getString("session_pickle");
            JSONObject aliceReceivedAgain = nativeObject(VodozemacBridge.nativeOlmDecrypt(
                    aliceSession, secondFromBob.getJSONObject("message").toString()));
            assertEquals("bob-to-alice-after-restore", aliceReceivedAgain.getString("plaintext"));

            assertFalse("persisted values must not expose the original account pickle",
                    prefs.getString(scope + "-alice-account", "").contains(aliceAccount));
        } finally {
            SharedPreferences.Editor editor = prefs.edit();
            for (String suffix : new String[] {
                    "-alice-account", "-bob-account", "-alice-session", "-bob-session"
            }) {
                editor.remove(scope + suffix);
            }
            editor.commit();
            String sessionKey = sessionPreferenceKey(bobUid, aliceUid, aliceDevice);
            identityPrefs.edit()
                    .remove("account." + bobUid)
                    .remove("bundle." + bobUid)
                    .remove(sessionKey)
                    .remove("pending-inbound." + sessionKey)
                    .commit();
        }
    }

    private static String sessionPreferenceKey(String userId, String peerUid, String peerDeviceId)
            throws Exception {
        String scope = "6pin-olm-session:" + userId + ":" + peerUid + ":" + peerDeviceId;
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(scope.getBytes(StandardCharsets.UTF_8));
        return "session." + Base64.encodeToString(hash, Base64.URL_SAFE | Base64.NO_WRAP);
    }

    private static JSONObject nativeObject(String raw) throws Exception {
        JSONObject value = new JSONObject(raw);
        if (value.has("error")) {
            throw new AssertionError("Vodozemac operation failed: " + value.getString("error"));
        }
        return value;
    }

    private static String persistAndReload(SharedPreferences prefs, String key, String pickle)
            throws Exception {
        byte[] sealed = VodozemacStateStore.seal(pickle, key);
        String encoded = Base64.encodeToString(sealed, Base64.NO_WRAP);
        assertTrue("encrypted pickle must be persisted", prefs.edit().putString(key, encoded).commit());
        String stored = prefs.getString(key, null);
        assertTrue("stored representation must be present", stored != null && !stored.isEmpty());
        byte[] reloaded = Base64.decode(stored, Base64.NO_WRAP);
        return VodozemacStateStore.open(reloaded, key);
    }
}
