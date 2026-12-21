package co.tinode.tinodesdk;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.fail;

public class E2eeSendGateTest {
    @Test
    public void sendingRemainsDisabledWithoutAnE2eeProvider() {
        assertFalse(E2eeSendGate.isReady());
        try {
            E2eeSendGate.requireReady();
            fail("An unavailable E2EE provider must fail closed");
        } catch (E2eeSendGate.E2eeUnavailableException expected) {
            assertNotNull(expected.getMessage());
        }
    }

    @Test
    public void blockedReplyIsRejectedRatherThanResolved() {
        PromisedReply<String> reply = E2eeSendGate.blockedReply();
        assertNotNull(reply);
        try {
            reply.getResult();
            fail("A plaintext send must never resolve successfully");
        } catch (Exception expected) {
            assertNotNull(expected.getMessage());
        }
    }
}
