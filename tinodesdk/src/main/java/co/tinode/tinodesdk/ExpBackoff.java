package co.tinode.tinodesdk;

import java.util.Random;

/**
 * Bounded exponential backoff for reconnects.
 */
public class ExpBackoff {
    private static final int BASE_SLEEP_MS = 1000;
    private static final int MAX_SHIFT = 6;
    private static final int MAX_ATTEMPTS = 8;

    private final Random random = new Random();
    private int attempt;
    private volatile Thread currentThread = null;

    public ExpBackoff() {
        this.attempt = 0;
    }

    /**
     * Whether another automatic reconnect delay/attempt is permitted.
     */
    public synchronized boolean canRetry() {
        return attempt < MAX_ATTEMPTS;
    }

    /**
     * Increment the attempt counter and return the bounded delay in milliseconds.
     * Returns -1 after the retry limit has been reached.
     */
    public synchronized long getNextDelay() {
        if (attempt >= MAX_ATTEMPTS) {
            return -1;
        }
        int shift = Math.min(attempt, MAX_SHIFT);
        long window = (long) BASE_SLEEP_MS * (1L << shift);
        long delay = window + (long) (random.nextDouble() * window);
        attempt++;
        return delay;
    }

    /**
     * Pause the current thread for the next backoff interval.
     *
     * @return false if interrupted or the retry limit has been reached.
     */
    public boolean doSleep() {
        long delay = getNextDelay();
        if (delay < 0) {
            return false;
        }

        try {
            currentThread = Thread.currentThread();
            Thread.sleep(delay);
            return true;
        } catch (InterruptedException e) {
            return false;
        } finally {
            currentThread = null;
        }
    }

    public synchronized void reset() {
        attempt = 0;
    }

    public synchronized int getAttemptCount() {
        return attempt;
    }

    public synchronized boolean wakeUp() {
        reset();
        Thread thread = currentThread;
        if (thread != null) {
            thread.interrupt();
            return true;
        }
        return false;
    }
}
