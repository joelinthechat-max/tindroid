package co.tinode.tinodesdk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ExpBackoffTest {
    @Test
    public void automaticReconnectAttemptsAreBoundedAndCanBeReset() {
        ExpBackoff backoff = new ExpBackoff();

        for (int i = 0; i < 8; i++) {
            assertTrue(backoff.canRetry());
            assertTrue(backoff.getNextDelay() >= 1000);
        }

        assertEquals(8, backoff.getAttemptCount());
        assertFalse(backoff.canRetry());
        assertEquals(-1, backoff.getNextDelay());

        backoff.reset();
        assertEquals(0, backoff.getAttemptCount());
        assertTrue(backoff.canRetry());
        assertTrue(backoff.getNextDelay() >= 1000);
    }
}
