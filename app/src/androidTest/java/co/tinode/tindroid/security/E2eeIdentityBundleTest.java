package co.tinode.tindroid.security;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.UUID;

import co.tinode.tindroid.media.VxCard;

/** Tests signed public identity bundles and fail-closed device identity pinning. */
@RunWith(AndroidJUnit4.class)
public class E2eeIdentityBundleTest {
    @Test
    public void signatureAndIdentityPinningRejectTamperingAndKeyReplacement() throws Exception {
        assertTrue("Vodozemac JNI library must be packaged", VodozemacBridge.isAvailable());

        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String userId = "usr-identity-test";
        String deviceId = "device-" + UUID.randomUUID();
        String prefsName = "sixpin-e2ee-trust-instrumentation";
        SharedPreferences prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE);
        prefs.edit().clear().commit();

        try {
            JSONObject accountJson = new JSONObject(VodozemacBridge.nativeCreateAccount());
            E2eePublicBundle first = E2eePublicBundle.create(userId, deviceId, accountJson.toString());
            assertTrue(first.isValidFor(userId));

            JSONObject secondAccountJson = new JSONObject(VodozemacBridge.nativeCreateAccount());
            E2eePublicBundle second = E2eePublicBundle.create(
                    "usr-second-identity-test", "device-" + UUID.randomUUID(), secondAccountJson.toString());
            String sharedAB = E2eePublicBundle.sharedFingerprint(first, second);
            assertEquals("Both devices must derive the same safety number",
                    sharedAB, E2eePublicBundle.sharedFingerprint(second, first));
            JSONObject replacementAccountJson = new JSONObject(VodozemacBridge.nativeCreateAccount());
            E2eePublicBundle changedSecond = E2eePublicBundle.create(
                    second.user_id, second.device_id, replacementAccountJson.toString());
            assertNotEquals("Changing either identity must change the shared safety number",
                    sharedAB, E2eePublicBundle.sharedFingerprint(first, changedSecond));
            assertFalse(first.isValidFor("usr-another-user"));
            assertEquals(E2eeIdentityTrustStore.State.FIRST_SEEN,
                    new E2eeIdentityTrustStore(context).check(userId, first));
            assertEquals(E2eeIdentityTrustStore.State.TRUSTED_TOFU,
                    new E2eeIdentityTrustStore(context).check(userId, first));

            E2eePublicBundle altered = first.copy();
            altered.fallback_key = altered.fallback_key + "A";
            assertFalse("Changed fallback keys must invalidate the signature", altered.isValidFor(userId));
            assertEquals(E2eeIdentityTrustStore.State.INVALID,
                    new E2eeIdentityTrustStore(context).check(userId, altered));

            E2eePublicBundle changedOwner = first.copy();
            changedOwner.user_id = "usr-another-user";
            assertFalse("A signature must bind the Tinode account UID",
                    changedOwner.isValidFor("usr-another-user"));

            E2eePublicBundle changedDevice = first.copy();
            changedDevice.device_id = deviceId + "-replacement";
            assertFalse("A signature must bind the installation identity",
                    changedDevice.isValidFor(userId));

            E2eeIdentityTrustStore trust = new E2eeIdentityTrustStore(context);
            assertFalse("A different typed fingerprint must not verify the peer",
                    trust.markVerified(userId, deviceId, "00".repeat(32)));
            assertTrue(trust.markVerified(userId, deviceId, first.fingerprint()));
            assertEquals(E2eeIdentityTrustStore.State.VERIFIED, trust.check(userId, first));

            JSONObject replacementAccount = new JSONObject(VodozemacBridge.nativeCreateAccount());
            E2eePublicBundle replacement = E2eePublicBundle.create(
                    userId, deviceId, replacementAccount.toString());
            assertNotEquals(first.fingerprint(), replacement.fingerprint());
            assertEquals("Changed keys must be blocked instead of silently re-pinned",
                    E2eeIdentityTrustStore.State.IDENTITY_CHANGED, trust.check(userId, replacement));

            // Public-card merges must retain a first published bundle and surface
            // a changed signature so the trust store can block the changed identity.
            VxCard cachedCard = new VxCard("peer");
            VxCard fetchedCard = new VxCard("peer");
            fetchedCard.e2ee = first;
            assertTrue(cachedCard.merge(fetchedCard));
            assertNotNull(cachedCard.e2ee);
            assertEquals(first.signature, cachedCard.e2ee.signature);

            VxCard refreshedCard = new VxCard("peer");
            refreshedCard.e2ee = replacement;
            assertTrue(cachedCard.merge(refreshedCard));
            assertEquals("A changed server bundle must replace the cached copy for identity-change detection",
                    replacement.signature, cachedCard.e2ee.signature);
        } finally {
            prefs.edit().clear().commit();
        }
    }
}
