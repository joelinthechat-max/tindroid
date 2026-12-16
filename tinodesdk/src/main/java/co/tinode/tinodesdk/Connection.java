package co.tinode.tinodesdk;

import android.util.Log;

import org.java_websocket.client.WebSocketClient;
import org.java_websocket.drafts.Draft_6455;
import org.java_websocket.extensions.permessage_deflate.PerMessageDeflateExtension;
import org.java_websocket.handshake.ServerHandshake;

import java.net.URI;
import java.net.SocketTimeoutException;
import java.net.URISyntaxException;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeoutException;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSocket;

/**
 * A thinly wrapped websocket connection.
 */
public class Connection extends WebSocketClient {
    private static final String TAG = "Connection";

    private static final int CONNECTION_TIMEOUT = 10000; // in milliseconds

    // Connection states
    // TODO: consider extending ReadyState
    private enum State {
        // Created. No attempts were made to reconnect.
        NEW,
        // Created, in process of creating or restoring connection.
        CONNECTING,
        // Connected.
        CONNECTED,
        // Disconnected. A thread is waiting to reconnect again.
        WAITING_TO_RECONNECT,
        // Disconnected. Not waiting to reconnect.
        CLOSED
    }

    private final WsListener mListener;

    // Connection status
    private State mStatus;

    // If connection should try to reconnect automatically.
    private boolean mAutoreconnect;

    // This connection is a background connection.
    // The value is reset when the connection is successful.
    private boolean mBackground;

    // Prevent more than one backoff worker from scheduling the same retry.
    private boolean mReconnectScheduled;

    // Error reported by the WebSocket implementation during the current connect attempt.
    private Exception mConnectError;

    // Exponential backoff/reconnecting
    final private ExpBackoff backoff = new ExpBackoff();

    @SuppressWarnings("WeakerAccess")
    protected Connection(URI endpoint, String apikey, WsListener listener) {
        super(normalizeEndpoint(endpoint), new Draft_6455(new PerMessageDeflateExtension()),
                wrapApiKey(apikey), CONNECTION_TIMEOUT);
        setReuseAddr(true);

        mListener = listener;
        mStatus = State.NEW;
        mAutoreconnect = false;
        mBackground = false;
    }

    private static Map<String,String> wrapApiKey(String apikey) {
        Map<String, String> headers = new HashMap<>();
        headers.put("X-Tinode-APIKey",apikey);
        return headers;
    }

    private static URI normalizeEndpoint(URI endpoint) {
        String path = endpoint.getPath();
        if (path.isEmpty()) {
            path = "/";
        } else if (path.lastIndexOf("/") != path.length() - 1) {
            path += "/";
        }
        path += "channels"; // ws://www.example.com:12345/v0/channels

        String scheme = endpoint.getScheme();
        // Normalize scheme to ws or wss.
        scheme = ("wss".equals(scheme) || "https".equals(scheme)) ? "wss" : "ws";

        int port = endpoint.getPort();
        if (port < 0) {
            port = "wss".equals(scheme) ? 443 : 80;
        }
        try {
            endpoint = new URI(scheme,
                    endpoint.getUserInfo(),
                    endpoint.getHost(),
                    port,
                    path,
                    endpoint.getQuery(),
                    endpoint.getFragment());
        } catch (URISyntaxException e) {
            Log.w(TAG, "Invalid endpoint URI", e);
        }

        return endpoint;
    }

    private void connectSocket(final boolean reconnect) {
        new Thread(() -> {
            synchronized (Connection.this) {
                mConnectError = null;
            }
            try {
                final boolean connected;
                if (reconnect) {
                    // reconnectBlocking() has no timeout overload in Java-WebSocket.
                    // Bound it explicitly so a dead network cannot leave this attempt hanging.
                    FutureTask<Boolean> attempt = new FutureTask<>(this::reconnectBlocking);
                    Thread worker = new Thread(attempt, "6PIN-WebSocket-Reconnect");
                    worker.start();
                    try {
                        connected = attempt.get(CONNECTION_TIMEOUT, TimeUnit.MILLISECONDS);
                    } catch (TimeoutException timeout) {
                        attempt.cancel(true);
                        throw new SocketTimeoutException("WebSocket reconnect timed out");
                    }
                } else {
                    connected = connectBlocking(CONNECTION_TIMEOUT, TimeUnit.MILLISECONDS);
                }

                if (!connected || !isOpen()) {
                    throw new SocketTimeoutException("WebSocket connection timed out");
                }

                if ("wss".equals(uri.getScheme())) {
                    // SNI: Verify server host name after the TLS handshake.
                    SSLSession sess = ((SSLSocket) getSocket()).getSession();
                    String hostName = uri.getHost();
                    if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(hostName, sess)) {
                        throw new SSLHandshakeException("SNI verification failed. Expected: '" + uri.getHost() +
                                "', actual: '" + sess.getPeerPrincipal() + "'");
                    }
                }
            } catch (Exception ex) {
                Exception reported;
                synchronized (Connection.this) {
                    reported = mConnectError != null ? mConnectError : ex;
                }
                handleConnectFailure(reported);
            }
        }, "6PIN-WebSocket-Connect").start();
    }

    private void handleConnectFailure(Exception error) {
        final boolean retry;
        synchronized (this) {
            if (mStatus != State.CONNECTING && mStatus != State.CONNECTED) {
                return;
            }
            // Certificate/hostname failures are not transient network failures.
            if (error instanceof SSLHandshakeException) {
                mAutoreconnect = false;
            }
            retry = mAutoreconnect;
            mStatus = retry ? State.WAITING_TO_RECONNECT : State.CLOSED;
        }

        Log.w(TAG, "WS connection failed (" + error.getClass().getSimpleName() + ")");
        if (mListener != null) {
            mListener.onError(this, error);
        }

        // Closing also cancels a timed-out connect/reconnect worker. onClose will
        // observe WAITING_TO_RECONNECT and will not schedule a duplicate retry.
        close();
        if (retry) {
            scheduleReconnect();
        }
    }

    private void scheduleReconnect() {
        final boolean exhausted;
        synchronized (this) {
            if (!mAutoreconnect || mStatus != State.WAITING_TO_RECONNECT || mReconnectScheduled) {
                return;
            }
            exhausted = !backoff.canRetry();
            if (exhausted) {
                mStatus = State.CLOSED;
            } else {
                mReconnectScheduled = true;
            }
        }

        if (exhausted) {
            if (mListener != null) {
                mListener.onError(this, new SocketTimeoutException("WebSocket reconnect limit reached"));
            }
            return;
        }

        new Thread(() -> {
            backoff.doSleep();
            synchronized (Connection.this) {
                mReconnectScheduled = false;
                if (mStatus != State.WAITING_TO_RECONNECT || !mAutoreconnect) {
                    return;
                }
                mStatus = State.CONNECTING;
            }
            connectSocket(true);
        }, "6PIN-WebSocket-Backoff").start();
    }

    /**
     * Establish a connection with the server. It opens or reopens a websocket in a separate
     * thread.
     * <p>
     * This is a non-blocking call.
     *
     * @param autoReconnect if connection is dropped, reconnect automatically
     */
    @SuppressWarnings("WeakerAccess")
    synchronized public void connect(boolean autoReconnect, boolean background) {
        mAutoreconnect = autoReconnect;
        mBackground = background;

        switch (mStatus) {
            case CONNECTED:
            case CONNECTING:
                // Already connected or in process of connecting: do nothing.
                break;
            case WAITING_TO_RECONNECT:
                backoff.wakeUp();
                break;
            case NEW:
                mStatus = State.CONNECTING;
                connectSocket(false);
                break;
            case CLOSED:
                backoff.reset();
                mStatus = State.CONNECTING;
                connectSocket(true);
                break;
            // exhaustive, no default:
        }
    }

    /**
     * Gracefully close websocket connection. The socket will attempt
     * to send a frame to the server.
     * <p>
     * The call is idempotent: if connection is already closed it does nothing.
     * This method is non-blocking.
     */
    @SuppressWarnings("WeakerAccess")
    public void disconnect() {
        boolean wakeUp;
        synchronized (this) {
            wakeUp = mAutoreconnect;
            mAutoreconnect = false;
            mReconnectScheduled = false;
            if (mStatus == State.WAITING_TO_RECONNECT) {
                mStatus = State.CLOSED;
            }
        }

        // Close the socket on a background thread to avoid blocking the main thread.
        // WebSocketClient.close() may block waiting to acquire a lock
        // (even though it's intended to be non-blocking).
        new Thread(this::close).start();

        if (wakeUp) {
            // Make sure we are not waiting to reconnect
            backoff.wakeUp();
        }
    }

    /**
     * Check if the socket is OPEN.
     *
     * @return true if the socket is OPEN, false otherwise;
     */
    @SuppressWarnings("WeakerAccess")
    public boolean isConnected() {
        return isOpen();
    }

    /**
     * Check if the socket is waiting to reconnect.
     *
     * @return true if the socket is OPEN, false otherwise;
     */
    @SuppressWarnings("WeakerAccess")
    public boolean isWaitingToReconnect() {
        return mStatus == State.WAITING_TO_RECONNECT;
    }
    /**
     * Reset exponential backoff counter to zero.
     * If autoreconnect is true and WsListener is provided, then WsListener.onConnect must call
     * this method.
     */
    @SuppressWarnings("WeakerAccess")
    public void backoffReset() {
        backoff.reset();
    }

    @Override
    public void onOpen(ServerHandshake handshakeData) {
        final boolean stale;
        synchronized (this) {
            stale = mStatus != State.CONNECTING;
            if (!stale) {
                mStatus = State.CONNECTED;
                mReconnectScheduled = false;
            }
        }
        if (stale) {
            close();
            return;
        }

        if (mListener != null) {
            boolean bkg = mBackground;
            mBackground = false;
            mListener.onConnect(this, bkg);
        } else {
            backoff.reset();
        }
    }

    @Override
    public void onMessage(String message) {
        if (mListener != null) {
            mListener.onMessage(this, message);
        }
    }

    @Override
    public void onMessage(ByteBuffer blob) {
        // do nothing, server does not send binary frames
        Log.w(TAG, "binary message received (should not happen)");
    }

    @Override
    public void onClose(int code, String reason, boolean remote) {
        // Avoid infinite recursion
        synchronized (this) {
            if (mStatus == State.WAITING_TO_RECONNECT) {
                return;
            } else if (mAutoreconnect) {
                mStatus = State.WAITING_TO_RECONNECT;
            } else {
                mStatus = State.CLOSED;
            }
        }

        if (mListener != null) {
            mListener.onDisconnect(this, remote, code, reason);
        }

        if (mAutoreconnect) {
            scheduleReconnect();
        }
    }

    @Override
    public void onError(Exception ex) {
        Log.w(TAG, "Websocket error (" + ex.getClass().getSimpleName() + ")");
        synchronized (this) {
            if (mStatus == State.CONNECTING) {
                // connectSocket() reports this once the bounded attempt completes.
                mConnectError = ex;
                return;
            }
        }

        if (mListener != null) {
            mListener.onError(this, ex);
        }
    }

    interface WsListener {
        default void onConnect(Connection conn, boolean background) {
        }

        default void onMessage(Connection conn, String message) {
        }

        default void onDisconnect(Connection conn, boolean byServer, int code, String reason) {
        }

        default void onError(Connection conn, Exception err) {
        }
    }
}
