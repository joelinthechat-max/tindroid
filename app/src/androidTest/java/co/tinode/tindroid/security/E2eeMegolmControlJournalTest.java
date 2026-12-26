package co.tinode.tindroid.security;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.UUID;

import co.tinode.tinodesdk.Tinode;

/**
 * Simulates process death after the updated Olm account was committed but
 * before the Megolm control replay marker. Replaying the persisted journal
 * must complete without consuming the Olm pre-key a second time.
 */
@RunWith(AndroidJUnit4.class)
public class E2eeMegolmControlJournalTest {
    @Test
    public void pendingControlJournalCompletesAfterAccountWasAlreadySaved() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String uid = "usr-group-control-journal-" + UUID.randomUUID();
        String fingerprint = UUID.randomUUID().toString().replace("-", "");
        String journalKey = "pending.control." + fingerprint;
        String processedKey = "processed." + fingerprint;

        SharedPreferences groupPrefs = context.getSharedPreferences(
                "sixpin-e2ee-megolm", Context.MODE_PRIVATE);
        SharedPreferences identityPrefs = context.getSharedPreferences(
                "sixpin-e2ee-identities", Context.MODE_PRIVATE);

        E2eeAccountRepository accounts = new E2eeAccountRepository(context);
        E2eeIdentityTrustStore trust = new E2eeIdentityTrustStore(context);
        TestTinode tinode = new TestTinode(uid);
        E2eeMegolmGroupManager manager =
                new E2eeMegolmGroupManager(context, tinode, accounts, trust);

        try {
            String originalAccount = accounts.getAccountPickle(uid);
            JSONObject replacement = new JSONObject(VodozemacBridge.nativeCreateAccount());
            String updatedAccount = replacement.getString("account_pickle");
            assertNotEquals("test must use a changed ratchet/account pickle",
                    originalAccount, updatedAccount);

            String scope = E2eeMegolmGroupManager.controlAccountScope(uid, fingerprint);
            byte[] sealedAccount = VodozemacStateStore.seal(updatedAccount, scope);
            JSONObject journal = new JSONObject();
            journal.put("fingerprint", fingerprint);
            journal.put("account_pickle", Base64.encodeToString(sealedAccount, Base64.NO_WRAP));
            journal.put("inbound_key", "test-inbound-session");
            journal.put("inbound_pickle", JSONObject.NULL);
            journal.put("inbound_metadata", JSONObject.NULL);

            assertTrue(groupPrefs.edit().putString(journalKey, journal.toString()).commit());

            // Simulate the crash window: account data was persisted, but the
            // group-session/replay transaction had not yet completed.
            accounts.saveAccountPickle(uid, updatedAccount);
            assertFalse(groupPrefs.getBoolean(processedKey, false));
            assertTrue(groupPrefs.contains(journalKey));

            manager.completeControlJournal(uid, journalKey, processedKey, journal);

            assertEquals("recovery must be idempotent after the account save",
                    updatedAccount, accounts.getAccountPickle(uid));
            assertTrue("replay marker must commit with the recovery completion",
                    groupPrefs.getBoolean(processedKey, false));
            assertNull("completed journal must be removed",
                    groupPrefs.getString(journalKey, null));
        } finally {
            identityPrefs.edit().remove("account." + uid).remove("bundle." + uid).commit();
            groupPrefs.edit().remove(journalKey).remove(processedKey)
                    .remove("inbound.test-inbound-session")
                    .remove("inbound-meta.test-inbound-session").commit();
        }
    }

    private static final class TestTinode extends Tinode {
        private final String uid;

        TestTinode(String uid) {
            super("6PIN Megolm journal instrumentation", "test-only-api-key", null, null);
            this.uid = uid;
        }

        @Override
        public String getMyId() {
            return uid;
        }
    }
}
