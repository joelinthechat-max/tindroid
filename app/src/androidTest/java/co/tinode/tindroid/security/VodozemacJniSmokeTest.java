package co.tinode.tindroid.security;

import static org.junit.Assert.assertTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Proves the Android Java-to-JNI-to-Rust-to-Java path executes on-device. */
@RunWith(AndroidJUnit4.class)
public class VodozemacJniSmokeTest {
    @Test
    public void javaCallsRustAndReceivesSuccessfulOlmAndMegolmResults() throws Exception {
        assertTrue("Vodozemac JNI library must be packaged", VodozemacBridge.isAvailable());

        JSONObject result = new JSONObject(VodozemacBridge.nativeSelfTest());
        assertTrue("JNI self-test must report success", result.getBoolean("ok"));
        assertTrue("Olm round trip must execute in Rust", result.getBoolean("olm_round_trip"));
        assertTrue("Megolm round trip must execute in Rust", result.getBoolean("megolm_round_trip"));
    }
}
