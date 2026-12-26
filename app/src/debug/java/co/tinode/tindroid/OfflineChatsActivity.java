package co.tinode.tindroid;

/**
 * Debug-only host for navigation instrumentation tests. It uses the real ChatsActivity
 * UI and navigation handlers, but deliberately avoids an unauthenticated Tinode reconnect.
 */
public final class OfflineChatsActivity extends ChatsActivity {
    @Override
    protected boolean shouldAttachToTinode() {
        return false;
    }
}
