package co.tinode.tindroid;

import android.annotation.SuppressLint;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import java.util.ArrayList;

import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.preference.PreferenceManager;
import co.tinode.tindroid.account.Utils;
import co.tinode.tindroid.media.VxCard;
import co.tinode.tinodesdk.PromisedReply;
import co.tinode.tinodesdk.ServerResponseException;
import co.tinode.tinodesdk.Tinode;
import co.tinode.tinodesdk.model.AuthScheme;
import co.tinode.tinodesdk.model.Credential;
import co.tinode.tinodesdk.model.MetaSetDesc;
import co.tinode.tinodesdk.model.ServerMessage;

/**
 * Fragment for managing registration of a new account.
 */
public class SignUpFragment extends Fragment
        implements View.OnClickListener, MenuProvider {

    private static final String TAG ="SignUpFragment";
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        AppCompatActivity activity = (AppCompatActivity) requireActivity();

        ActionBar bar = activity.getSupportActionBar();
        if (bar != null) {
            bar.setDisplayHomeAsUpEnabled(true);
            bar.setTitle(R.string.sign_up);
        }

        View fragment = inflater.inflate(R.layout.fragment_signup, container, false);

        // 6PIN V1 always requires email registration. Show the field immediately;
        // do not make the form depend on a successful server connection to reveal it.
        fragment.findViewById(R.id.emailWrapper).setVisibility(View.VISIBLE);

        // Handle click on the sign-up button.
        fragment.findViewById(R.id.signUp).setOnClickListener(this);

        return fragment;
    }

    @Override
    public void onViewCreated(@NonNull View view, Bundle savedInstanceState) {
        final LoginActivity parent = (LoginActivity) requireActivity();
        if (parent.isFinishing() || parent.isDestroyed()) {
            return;
        }

        parent.addMenuProvider(this, getViewLifecycleOwner(), Lifecycle.State.RESUMED);

    }

    @Override
    public void onResume() {
        super.onResume();

        final LoginActivity parent = (LoginActivity) requireActivity();

        final SharedPreferences sharedPref = PreferenceManager.getDefaultSharedPreferences(parent);
        @SuppressLint("UnsafeOptInUsageError")
        String hostName = sharedPref.getString(Utils.PREFS_HOST_NAME, TindroidApp.getDefaultHostName());
        @SuppressLint("UnsafeOptInUsageError")
        boolean tls = sharedPref.getBoolean(Utils.PREFS_USE_TLS, TindroidApp.getDefaultTLS());

        final Tinode tinode = Cache.getTinode();
        tinode.connect(hostName, tls, false).thenApply(new PromisedReply.SuccessListener<>() {
            @Override
            public PromisedReply<ServerMessage> onSuccess(ServerMessage result) {
                return null;
            }
        }).thenCatch(new PromisedReply.FailureListener<>() {
            @Override
            public <E extends Exception> PromisedReply<ServerMessage> onFailure(E err) {
                Log.w(TAG, "Failed to connect", err);
                parent.runOnUiThread(() -> {
                    if (parent.isFinishing() || parent.isDestroyed() || !isVisible()) {
                        return;
                    }
                    View view = getView();
                    // Keep registration retryable. The click handler performs its own
                    // connection attempt and reports the actual server error; disabling
                    // the button here would leave the user unable to retry after a
                    // transient startup/network failure.
                    Toast.makeText(parent, R.string.unable_to_use_service, Toast.LENGTH_LONG).show();
                });
                return null;
            }
        });
    }

    /**
     * Create new account.
     */
    @Override
    public void onClick(View v) {
        final LoginActivity parent = (LoginActivity) requireActivity();
        final View fragmentView = getView();
        if (fragmentView == null || parent.isFinishing() || parent.isDestroyed()) {
            return;
        }

        final EditText newLogin = fragmentView.findViewById(R.id.newLogin);
        final String login = newLogin.getText().toString().trim();
        if (login.isEmpty()) {
            newLogin.setError(getText(R.string.login_required));
            return;
        }
        if (login.contains(":")) {
            newLogin.setError(getText(R.string.invalid_login));
            return;
        }

        final EditText newPassword = fragmentView.findViewById(R.id.newPassword);
        final String password = newPassword.getText().toString().trim();
        if (password.isEmpty()) {
            newPassword.setError(getText(R.string.password_required));
            return;
        }

        final ArrayList<Credential> credentials = new ArrayList<>();
        final EditText editEmail = fragmentView.findViewById(R.id.email);
        final String email = editEmail.getText().toString().trim();
        if (email.isEmpty()) {
            editEmail.setError(getText(R.string.email_required));
            return;
        }
        credentials.add(new Credential("email", email));

        // V1 registration collects only username, email and password.
        // Use the username as the initial profile display name.
        final String fullName = login;
        final String description = null;

        final Button signUp = (Button) v;
        signUp.setEnabled(false);

        final SharedPreferences sharedPref = PreferenceManager.getDefaultSharedPreferences(parent);
        @SuppressLint("UnsafeOptInUsageError")
        String hostName = sharedPref.getString(Utils.PREFS_HOST_NAME, TindroidApp.getDefaultHostName());
        @SuppressLint("UnsafeOptInUsageError")
        boolean tls = sharedPref.getBoolean(Utils.PREFS_USE_TLS, TindroidApp.getDefaultTLS());

        final Tinode tinode = Cache.getTinode();
        final VxCard theCard = new VxCard(fullName, description);
        // This is called on the websocket thread.
        tinode.connect(hostName, tls, false)
                .thenApply(new PromisedReply.SuccessListener<>() {
                            @Override
                            public PromisedReply<ServerMessage> onSuccess(ServerMessage ignored_msg) {
                                // Try to create a new account.
                                MetaSetDesc<VxCard, String> meta = new MetaSetDesc<>(theCard, null);
                                return tinode.createAccountBasic(
                                        login, password, true, null, meta,
                                        credentials.toArray(new Credential[]{}));
                            }
                        })
                .thenApply(new PromisedReply.SuccessListener<>() {
                            @Override
                            public PromisedReply<ServerMessage> onSuccess(final ServerMessage msg) {
                                UiUtils.updateAndroidAccount(parent, tinode.getMyId(),
                                        AuthScheme.basicInstance(login, password).toString(),
                                        tinode.getAuthToken(), tinode.getAuthTokenExpiration());

                                // Flip back to log in screen on success;
                                parent.runOnUiThread(() -> {
                                    if (msg.ctrl.code >= 300 && msg.ctrl.text.contains("validate credentials")) {
                                        signUp.setEnabled(true);
                                        parent.showFragment(LoginActivity.FRAGMENT_CREDENTIALS, null);
                                    } else {
                                        // We are requesting immediate login with the new account.
                                        // If the action succeeded, assume we have logged in.
                                        tinode.setAutoLoginToken(tinode.getAuthToken());
                                        UiUtils.onLoginSuccess(parent, signUp, tinode.getMyId());
                                    }
                                });
                                return null;
                            }
                        })
                .thenCatch(new PromisedReply.FailureListener<>() {
                            @Override
                            public PromisedReply<ServerMessage> onFailure(Exception err) {
                                if (!SignUpFragment.this.isVisible() || parent.isFinishing() || parent.isDestroyed()) {
                                    return null;
                                }
                                parent.runOnUiThread(() -> {
                                    signUp.setEnabled(true);
                                    if (err instanceof ServerResponseException) {
                                        final String cause = ((ServerResponseException) err).getReason();
                                        if (cause != null) {
                                            switch (cause) {
                                                case "auth":
                                                    // Invalid login
                                                    newLogin.setError(getText(R.string.login_rejected));
                                                    break;
                                                case "email":
                                                    // Duplicate email:
                                                    editEmail.setError(getText(R.string.email_rejected));
                                                    break;
                                            }
                                        }
                                    } else {
                                        Log.w(TAG, "Failed create account", err);
                                        Toast.makeText(parent, parent.getString(R.string.action_failed),
                                                Toast.LENGTH_SHORT).show();
                                    }
                                });
                                parent.reportError(err, signUp, 0, R.string.error_new_account_failed);
                                return null;
                            }
                        });
    }

    @Override
    public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
        menu.clear();
    }

    @Override
    public boolean onMenuItemSelected(@NonNull MenuItem menuItem) {
        return false;
    }
}
