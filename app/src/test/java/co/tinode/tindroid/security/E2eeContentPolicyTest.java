package co.tinode.tindroid.security;

import static org.junit.Assert.fail;

import java.security.GeneralSecurityException;

import org.junit.Test;

import co.tinode.tinodesdk.model.Drafty;

/** Media and call data remain blocked until their payloads are encrypted separately. */
public class E2eeContentPolicyTest {
    @Test
    public void rejectsEveryUnencryptedMediaEntityType() throws Exception {
        for (String type : new String[] {"IM", "EX", "AU", "VD", "VC", "FM"}) {
            Drafty message = new Drafty("media placeholder");
            message.ent = new Drafty.Entity[] {new Drafty.Entity(type)};
            try {
                E2eeOlmMessageCrypto.rejectUnencryptedAttachments(message);
                fail("Unencrypted media entity must be rejected: " + type);
            } catch (GeneralSecurityException expected) {
                // Both inbound and outbound paths use this same fail-closed policy.
            }
        }
    }

    @Test
    public void permitsTextAndNonMediaEntities() throws Exception {
        E2eeOlmMessageCrypto.rejectUnencryptedAttachments(new Drafty("ordinary private text"));

        Drafty mention = new Drafty("hello");
        mention.ent = new Drafty.Entity[] {new Drafty.Entity("MN")};
        E2eeOlmMessageCrypto.rejectUnencryptedAttachments(mention);
    }
}
