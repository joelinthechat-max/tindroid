package co.tinode.tindroid.db;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.Closeable;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import co.tinode.tindroid.media.VxCard;
import co.tinode.tinodesdk.ComTopic;
import co.tinode.tinodesdk.Storage;
import co.tinode.tinodesdk.Tinode;
import co.tinode.tinodesdk.User;
import co.tinode.tinodesdk.model.Description;
import co.tinode.tinodesdk.model.Drafty;
import co.tinode.tinodesdk.model.PrivateType;

/**
 * Verifies that the actual SQLite outbox stores only encrypted message content
 * and that an offline retry reads the exact same ciphertext and local sealed
 * rendering metadata. This tests the production SQL store, not a mock.
 */
@RunWith(AndroidJUnit4.class)
public class E2eeSqlOutboxTest {
    @Test
    public void sqliteOutboxAndOfflineRetryPreserveCiphertextExactly() throws Exception {
        String uid = "usr-e2ee-sql-outbox-test";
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

            String plaintext = "THIS MUST NEVER ENTER SQLITE";
            String encryptedText = "{\"format\":\"6pin-olm-v1\",\"ciphertext\":\"BASE64-CIPHERTEXT-ONLY\"}";
            Drafty ciphertext = new Drafty(encryptedText);
            String localCopy = android.util.Base64.encodeToString(
                    "keystore-sealed-local-copy".getBytes(java.nio.charset.StandardCharsets.UTF_8),
                    android.util.Base64.NO_WRAP);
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
                assertTrue("SQLite content must contain the ciphertext envelope",
                        rawContent.contains("BASE64-CIPHERTEXT-ONLY"));
                assertFalse("SQLite headers must not contain message plaintext",
                        rawHead.contains(plaintext));
                assertTrue("SQLite headers must retain only the sealed local copy",
                        rawHead.contains(localCopy));
            }

            // Simulate a network failure: SENDING becomes QUEUED. The sync worker
            // must read the previously stored envelope without re-encrypting it.
            assertTrue(store.msgSyncing(topic, outgoing.getDbId(), false));
            Closeable closeable;
            Iterator<Storage.Message> queued;
            @SuppressWarnings("unchecked")
            Iterator<Storage.Message> typed = (Iterator<Storage.Message>) store.getQueuedMessages(topic);
            queued = typed;
            closeable = (Closeable) queued;
            try {
                assertTrue("offline outbox message must remain queued", queued.hasNext());
                Storage.Message retry = queued.next();
                assertEquals(outgoing.getDbId(), retry.getDbId());
                assertEquals(encryptedText, retry.getContent().txt);
                assertEquals(localCopy, retry.getHead().get("_6pin_local_copy"));
                assertFalse("retry payload must not contain plaintext", retry.getContent().txt.contains(plaintext));
            } finally {
                closeable.close();
            }

            assertTrue(store.msgSyncing(topic, outgoing.getDbId(), true));
            Storage.Message afterRetry = store.getMessageById(outgoing.getDbId());
            assertNotNull(afterRetry);
            assertEquals("retry must use the exact persisted ciphertext",
                    encryptedText, afterRetry.getContent().txt);
            assertEquals("retry must preserve the sealed rendering copy",
                    localCopy, afterRetry.getHead().get("_6pin_local_copy"));
        } finally {
            // The hosted emulator is disposable. Clear its test account and
            // all associated SQL rows so no app data is retained by this test.
            store.logout();
        }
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
