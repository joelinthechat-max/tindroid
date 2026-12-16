package co.tinode.tindroid.security;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class E2eeSendGateTest {
    @Test
    public void establishedSessionAllowsEncryptedSend() {
        assertEquals(E2eeSendGate.Decision.ALLOW_ENCRYPTED,
                E2eeSendGate.decide(true, true));
    }

    @Test
    public void requiredEncryptionBlocksMissingSession() {
        assertEquals(E2eeSendGate.Decision.BLOCK_NO_SESSION,
                E2eeSendGate.decide(true, false));
        assertEquals("This message was not sent because an encrypted session could not be established.",
                E2eeSendGate.explain(E2eeSendGate.Decision.BLOCK_NO_SESSION));
    }

    @Test
    public void legacyModeIsExplicitlyDistinguished() {
        assertEquals(E2eeSendGate.Decision.ALLOW_LEGACY_PLAINTEXT,
                E2eeSendGate.decide(false, false));
    }
}
