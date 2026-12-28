package co.tinode.tindroid.db;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.Closeable;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

import co.tinode.tindroid.media.VxCard;
import co.tinode.tindroid.security.VodozemacBridge;
import co.tinode.tindroid.security.VodozemacStateStore;
import co.tinode.tinodesdk.ComTopic;
import co.tinode.tinodesdk.Storage;
import co.tinode.tinodesdk.Tinode;
import co.tinode.tinodesdk.User;
import co.tinode.tinodesdk.model.Description;
import co.tinode.tinodesdk.model.Drafty;
import co.tinode.tinodesdk.model.PrivateType;

/**
 * Verifies real Vodozemac Olm ciphertext and a Keystore-sealed local rendering
 * copy survive the production SQLite outbox and exact offline retry path.
 */
@RunWith(AndroidJUnit4.class)
public class E2eeSqlOutboxTest {
    @Test
    public void sqliteOutboxAndOfflineRetryPreserveRealOlmCiphertextExactly() throws Exception {
        assertTrue("Vodozemac JNI library must be packaged", VodozemacBridge.isAvailable());

        String uid = "usr-e2ee-sql-outbox-" + UUID.randomUUID();
        BaseDb database = BaseDb.getInstance();
        SqlStore store = database.getStore();

        try {
            store.setMyUid(uid, "https://e2ee-test.invalid");
            assertTrue("test sender record must be inserted", store.userAdd(new User<>(uid)) > 0);

            TestTinode tinode = new TestTinode(uid);
            String peerUid = "usr-e2ee-sql-peer";
            ComTopic<VxCard> topic = new ComTopic<>(
                    tinode, "usr" + peerUid, new Description<VxCard, PrivateType>());
            assertTrue("private topic must be persisted", store.topicAdd(topic) > 0);

            // Create an actual Vodozemac Olm pre-key message. This is the same
            // native ciphertext format used by E2eeOlmMessageCrypto, rather than
            // a placeholder string which merely looks encrypted.
            JSONObject sender = nativeObject(VodozemacBridge.nativeCreateAccount());
            JSONObject recipient = nativeObject(VodozemacBridge.nativeCreateAccount());
            String recipientCurve = recipient.getJSONObject("identity_keys").getString("curve25519");
            Iterator<String> oneTimeKeyIds = recipient.getJSONObject("one_time_keys").keys();
            assertTrue("recipient must have a one-time key", oneTimeKeyIds.hasNext());
            String oneTimeKey = recipient.getJSONObject("one_time_keys").getString(oneTimeKeyIds.next());
            JSONObject outbound = nativeObject(VodozemacBridge.nativeCreateOutboundSession(
                    sender.getString("account_pickle"), recipientCurve, oneTimeKey));

            String plaintext = "THIS MUST NEVER ENTER SQLITE";
            JSONObject encrypted = nativeObject(VodozemacBridge.nativeOlmEncrypt(
                    outbound.getString("session_pickle"), plaintext));
            JSONObject envelope = new JSONObject();
            envelope.put("format", "6pin-olm-v1");
            envelope.put("from", uid);
            envelope.put("device", "outbox-test-device");
            envelope.put("message", encrypted.getJSONObject("message"));
            String encryptedText = envelope.toString();
            Drafty ciphertext = new Drafty(encryptedText);

            // The history rendering copy is genuinely encrypted with the
            // Android Keystore wrapper, then Base64-encoded for the DB header.
            String localCopyScope = "6pin-test-outbox-local:" + uid + ":" + UUID.randomUUID();
            byte[] sealedCopy = VodozemacStateStore.seal(plaintext, localCopyScope);
            String localCopy = android.util.Base64.encodeToString(
                    sealedCopy, android.util.Base64.NO_WRAP);
            assertFalse("sealed local copy must not expose plaintext",
                    localCopy.contains(plaintext));

            Map<String, Object> headers = new HashMap<>();
            headers.put("e2ee", "6pin-olm-v1");
            headers.put("_6pin_local_copy", localCopy);

            Storage.Message outgoing = store.msgSend(topic, ciphertext, headers);
            assertNotNull("encrypted outbox row must be committed before publish", outgoing);
            assertTrue(outgoing.getDbId() > 0);

            SQLiteDatabase sql = database.getReadableDatabase();
            try (Cursor cursor = sql.query(MessageDb.TABLE_NAME,
                    new String[]{"content", "head", "status"},
                    "_id=?", new String[]{Long.toString(outgoing.getDbId())},
                    null, null, null)) {
                assertTrue("outbox row must be readable", cursor.moveToFirst());
                String rawContent = cursor.getString(0);
                String rawHead = cursor.getString(1);
                assertFalse("SQLite content must not contain message plaintext",
                        rawContent.contains(plaintext));
                assertTrue("SQLite must contain the versioned Olm envelope",
                        rawContent.contains("6pin-olm-v1"));
                assertFalse("SQLite headers must not contain message plaintext",
                        rawHead.contains(plaintext));
                assertTrue("SQLite headers must retain the Keystore-sealed local copy",
                        rawHead.contains(localCopy));
            }

            // Simulate a network failure: SENDING becomes QUEUED. The retry
            // path must read the exact stored Olm ciphertext, not encrypt again.
            assertTrue(store.msgSyncing(topic, outgoing.getDbId(), false));
            @SuppressWarnings("unchecked")
            Iterator<Storage.Message> queued =
                    (Iterator<Storage.Message>) store.getQueuedMessages(topic);
            Closeable closeable = (Closeable) queued;
            try {
                assertTrue("offline outbox message must remain queued", queued.hasNext());
                Storage.Message retry = queued.next();
                assertEquals(outgoing.getDbId(), retry.getDbId());
                assertEquals("retry must preserve the exact Olm envelope",
                        encryptedText, retry.getContent().txt);
                assertEquals("retry must preserve the sealed local copy",
                        localCopy, retry.getHead().get("_6pin_local_copy"));
                assertFalse("retry payload must not contain plaintext",
                        retry.getContent().txt.contains(plaintext));
            } finally {
                closeable.close();
            }

            assertTrue(store.msgSyncing(topic, outgoing.getDbId(), true));
            Storage.Message afterRetry = store.getMessageById(outgoing.getDbId());
            assertNotNull(afterRetry);
            assertEquals("retry must use the exact persisted Olm ciphertext",
                    encryptedText, afterRetry.getContent().txt);
            assertEquals("retry must preserve the sealed rendering copy",
                    localCopy, afterRetry.getHead().get("_6pin_local_copy"));
        } finally {
            // The hosted emulator is disposable. Clear its test account and SQL rows.
            store.logout();
        }
    }

    private static JSONObject nativeObject(String raw) throws Exception {
        JSONObject result = new JSONObject(raw);
        if (result.has("error")) {
            throw new AssertionError("Vodozemac operation failed: " + result.getString("error"));
        }
        return result;
    }

    private static final class TestTinode extends Tinode {
        private final String uid;

        TestTinode(String uid) {
            super("6PIN encrypted outbox instrumentation", "test-only-api-key", null, null);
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
    }
}
