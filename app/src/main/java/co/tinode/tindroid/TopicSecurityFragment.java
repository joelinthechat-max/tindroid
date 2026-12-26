package co.tinode.tindroid;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.text.InputType;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.EditText;
import android.widget.Toast;

import java.util.HashMap;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import co.tinode.tindroid.media.VxCard;
import co.tinode.tindroid.security.E2eeAccountRepository;
import co.tinode.tindroid.security.E2eeIdentityTrustStore;
import co.tinode.tindroid.security.E2eePublicBundle;
import co.tinode.tinodesdk.ComTopic;
import co.tinode.tinodesdk.PromisedReply;
import co.tinode.tinodesdk.Tinode;
import co.tinode.tinodesdk.model.Acs;
import co.tinode.tinodesdk.model.Drafty;
import co.tinode.tinodesdk.model.ServerMessage;
import co.tinode.tinodesdk.model.Subscription;

/**
 * Topic permissions fragment: p2p or a group topic.
 */
public class TopicSecurityFragment extends Fragment implements MessageActivity.DataSetChangeListener {

    private static final String TAG = "TopicPermissionsFrag";

    private static final int ACTION_DELETE = 1;
    private static final int ACTION_LEAVE = 2;
    private static final int ACTION_REPORT = 3;
    private static final int ACTION_BAN_TOPIC = 4;
    private static final int ACTION_DELMSG = 5;

    private ComTopic<VxCard> mTopic;
    private PromisedReply.FailureListener<ServerMessage> mFailureListener;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_tpc_security, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View fragment, Bundle savedInstance) {
        final Activity activity = requireActivity();

        Toolbar toolbar = activity.findViewById(R.id.toolbar);
        toolbar.setTitle(R.string.topic_settings);
        toolbar.setSubtitle(null);
        toolbar.setLogo(null);

        mFailureListener = new UiUtils.ToastFailureListener(activity);

        // Set up listeners
        fragment.findViewById(R.id.permissionsSingle).setOnClickListener(v ->
                UiUtils.showEditPermissions(activity, mTopic, mTopic.getAccessMode().getWant(), null,
                    Const.ACTION_UPDATE_SELF_SUB,
                    mTopic.getAccessMode().getGivenHelper().isOwner() ? "" : "O"));

        fragment.findViewById(R.id.authPermissions).setOnClickListener(v ->
                UiUtils.showEditPermissions(activity, mTopic, mTopic.getAuthAcsStr(), null,
                        Const.ACTION_UPDATE_AUTH, "O"));

        fragment.findViewById(R.id.anonPermissions).setOnClickListener(v ->
                UiUtils.showEditPermissions(activity, mTopic, mTopic.getAnonAcsStr(), null,
                        Const.ACTION_UPDATE_ANON, "O"));

        fragment.findViewById(R.id.userOne).setOnClickListener(v ->
                UiUtils.showEditPermissions(activity, mTopic,
                        mTopic.getAccessMode().getWant(), null,
                        Const.ACTION_UPDATE_SELF_SUB, "ASDO"));

        fragment.findViewById(R.id.userTwo).setOnClickListener(v ->
                UiUtils.showEditPermissions(activity, mTopic,
                        mTopic.getSubscription(mTopic.getName()).acs.getGiven(),
                        mTopic.getName(),
                        Const.ACTION_UPDATE_SUB, "ASDO"));

        fragment.findViewById(R.id.buttonClearMessages).setOnClickListener(v -> {
            int confirm = mTopic.isDeleter() ? R.string.confirm_delmsg_for_all : R.string.confirm_delmsg_for_self;
            showConfirmationDialog(null, R.string.clear_messages, confirm, ACTION_DELMSG);
        });

        fragment.findViewById(R.id.buttonLeave).setOnClickListener(v ->
                showConfirmationDialog(null, R.string.leave_conversation,
                        R.string.confirm_leave_topic, ACTION_LEAVE));

        fragment.findViewById(R.id.buttonDeleteGroup).setOnClickListener(v ->
                showConfirmationDialog(null, R.string.delete_group,
                        R.string.confirm_delete_topic, ACTION_DELETE));

        fragment.findViewById(R.id.buttonBlock).setOnClickListener(view12 -> {
            VxCard pub = mTopic.getPub();
            String topicTitle = pub != null ? pub.fn : null;
            topicTitle = TextUtils.isEmpty(topicTitle) ?
                    activity.getString(R.string.placeholder_topic_title) : topicTitle;
            showConfirmationDialog(topicTitle, R.string.block_contact,
                    R.string.confirm_contact_ban, ACTION_BAN_TOPIC);
        });

        final View.OnClickListener reportListener = view -> {
            VxCard pub = mTopic.getPub();
            String topicTitle = pub != null ? pub.fn : null;
            topicTitle = TextUtils.isEmpty(topicTitle) ?
                    activity.getString(R.string.placeholder_topic_title) :
                    topicTitle;
            showConfirmationDialog(topicTitle, R.string.block_and_report,
                    R.string.confirm_report, ACTION_REPORT);
        };

        fragment.findViewById(R.id.buttonReportContact).setOnClickListener(reportListener);
        fragment.findViewById(R.id.buttonReportGroup).setOnClickListener(reportListener);
    }

    @Override
    @SuppressWarnings("unchecked")
    // onStart sets up the form with values and views which do not change + sets up listeners.
    public void onStart() {
        final Bundle args = getArguments();
        if (args == null) {
            return;
        }

        final Activity activity = requireActivity();

        final View fragment = getView();
        if (fragment == null) {
            activity.finish();
            return;
        }

        String name = args.getString(Const.INTENT_EXTRA_TOPIC);
        name = Tinode.parseTinodeUrl(name);
        mTopic = (ComTopic<VxCard>) Cache.getTinode().getTopic(name);
        if (mTopic == null) {
            Log.d(TAG, "TopicPermissions resumed with null topic.");
            activity.finish();
            return;
        }

        final View defaultPermissions = fragment.findViewById(R.id.defaultPermissionsWrapper);

        final View deleteGroup = fragment.findViewById(R.id.buttonDeleteGroup);
        final View blockContact = fragment.findViewById(R.id.buttonBlock);
        final View reportGroup = fragment.findViewById(R.id.buttonReportGroup);
        final View reportChannel = fragment.findViewById(R.id.buttonReportChannel);
        final View reportContact = fragment.findViewById(R.id.buttonReportContact);

        if (mTopic.isGrpType()) {
            // Group topic
            final View buttonLeave = fragment.findViewById(R.id.buttonLeave);

            fragment.findViewById(R.id.singleUserPermissionsWrapper).setVisibility(View.VISIBLE);
            fragment.findViewById(R.id.p2pPermissionsWrapper).setVisibility(View.GONE);
            fragment.findViewById(R.id.e2eeIdentityWrapper).setVisibility(View.GONE);
            blockContact.setVisibility(View.GONE);
            reportContact.setVisibility(View.GONE);

            if (mTopic.isOwner()) {
                buttonLeave.setVisibility(View.GONE);
                reportGroup.setVisibility(View.GONE);
                reportChannel.setVisibility(View.GONE);
                deleteGroup.setVisibility(View.VISIBLE);
            } else {
                buttonLeave.setVisibility(View.VISIBLE);
                deleteGroup.setVisibility(View.GONE);
                if (mTopic.isChannel()) {
                    reportGroup.setVisibility(View.GONE);
                    reportChannel.setVisibility(View.VISIBLE);
                } else {
                    reportGroup.setVisibility(View.VISIBLE);
                    reportChannel.setVisibility(View.GONE);
                }
            }
            defaultPermissions.setVisibility(mTopic.isManager() ? View.VISIBLE : View.GONE);

        } else if (mTopic.isP2PType()) {
            // P2P topic
            fragment.findViewById(R.id.singleUserPermissionsWrapper).setVisibility(View.GONE);
            fragment.findViewById(R.id.p2pPermissionsWrapper).setVisibility(View.VISIBLE);

            VxCard two = mTopic.getPub();
            ((TextView) fragment.findViewById(R.id.userTwoLabel)).setText(two != null && two.fn != null ?
                    two.fn : mTopic.getName());

            defaultPermissions.setVisibility(View.GONE);

            deleteGroup.setVisibility(View.GONE);
            reportGroup.setVisibility(View.GONE);
            reportChannel.setVisibility(View.GONE);
            reportContact.setVisibility(View.VISIBLE);
            blockContact.setVisibility(View.VISIBLE);
            updateE2eeIdentity();
        } else {
            // Slf topic
            fragment.findViewById(R.id.singleUserPermissionsWrapper).setVisibility(View.GONE);
            fragment.findViewById(R.id.p2pPermissionsWrapper).setVisibility(View.GONE);
            fragment.findViewById(R.id.e2eeIdentityWrapper).setVisibility(View.GONE);
            defaultPermissions.setVisibility(View.GONE);
            deleteGroup.setVisibility(View.GONE);
            reportGroup.setVisibility(View.GONE);
            reportChannel.setVisibility(View.GONE);
            reportContact.setVisibility(View.GONE);
            blockContact.setVisibility(View.GONE);
        }

        notifyContentChanged();
        notifyDataSetChanged();

        super.onStart();
    }

    public void notifyDataSetChanged() {
        if (mTopic.isGrpType()) {
            return;
        }
        View fragment = getView();
        if (fragment == null) {
            return;
        }
        Acs acs = mTopic.getAccessMode();
        if (acs != null) {
            ((TextView) fragment.findViewById(R.id.userOne)).setText(acs.getWant());
        }
        Subscription sub = mTopic.getSubscription(mTopic.getName());
        if (sub != null && sub.acs != null) {
            ((TextView) fragment.findViewById(R.id.userTwo)).setText(sub.acs.getGiven());
        }
        if (mTopic.isP2PType()) {
            updateE2eeIdentity();
        }
    }

    // Called when topic description is changed.
    private void notifyContentChanged() {
        View fragment = getView();
        if (fragment == null) {
            return;
        }

        Acs acs = mTopic.getAccessMode();
        ((TextView) fragment.findViewById(R.id.permissionsSingle)).setText(acs == null ? "" : acs.getMode());

        ((TextView) fragment.findViewById(R.id.authPermissions)).setText(mTopic.getAuthAcsStr());
        ((TextView) fragment.findViewById(R.id.anonPermissions)).setText(mTopic.getAnonAcsStr());
    }

    /**
     * Displays the peer's signed identity and requires an out-of-band fingerprint
     * comparison before the Olm message path will accept the identity.
     */
    private void updateE2eeIdentity() {
        View fragment = getView();
        if (fragment == null || mTopic == null || !mTopic.isP2PType()) {
            return;
        }

        View wrapper = fragment.findViewById(R.id.e2eeIdentityWrapper);
        TextView status = fragment.findViewById(R.id.e2eeIdentityStatus);
        TextView fingerprint = fragment.findViewById(R.id.e2eeIdentityFingerprint);
        android.widget.Button verify = fragment.findViewById(R.id.e2eeVerifyIdentity);
        wrapper.setVisibility(View.VISIBLE);

        VxCard peerCard = mTopic.getPub();
        E2eePublicBundle bundle = peerCard != null ? peerCard.e2ee : null;
        if (bundle == null) {
            status.setText(R.string.e2ee_identity_missing);
            fingerprint.setText("");
            verify.setVisibility(View.GONE);
            return;
        }

        String peerUid = mTopic.getName();
        if (!bundle.isValidFor(peerUid)) {
            status.setText(R.string.e2ee_identity_invalid);
            fingerprint.setText("");
            verify.setVisibility(View.GONE);
            return;
        }

        final E2eePublicBundle ownBundle;
        try {
            ownBundle = getPublishedLocalBundle();
        } catch (Exception ex) {
            status.setText(R.string.e2ee_identity_local_unpublished);
            fingerprint.setText("");
            verify.setVisibility(View.GONE);
            return;
        }

        final String sharedFingerprint;
        try {
            sharedFingerprint = E2eePublicBundle.sharedFingerprint(ownBundle, bundle);
        } catch (RuntimeException ex) {
            status.setText(R.string.e2ee_identity_invalid);
            fingerprint.setText("");
            verify.setVisibility(View.GONE);
            return;
        }

        E2eeIdentityTrustStore trust = new E2eeIdentityTrustStore(requireContext());
        E2eeIdentityTrustStore.State state = trust.check(peerUid, bundle);
        fingerprint.setText(E2eePublicBundle.formatFingerprint(sharedFingerprint));
        switch (state) {
            case VERIFIED:
                status.setText(R.string.e2ee_identity_verified);
                verify.setVisibility(View.GONE);
                break;
            case FIRST_SEEN:
            case TRUSTED_TOFU:
                status.setText(R.string.e2ee_identity_unverified);
                verify.setVisibility(View.VISIBLE);
                verify.setOnClickListener(v -> showPeerFingerprintVerification(bundle, sharedFingerprint));
                break;
            case IDENTITY_CHANGED:
                status.setText(R.string.e2ee_identity_changed);
                verify.setVisibility(View.GONE);
                break;
            case INVALID:
            default:
                status.setText(R.string.e2ee_identity_invalid);
                verify.setVisibility(View.GONE);
                break;
        }
    }

    private E2eePublicBundle getPublishedLocalBundle() throws Exception {
        String ownUid = Cache.getTinode().getMyId();
        if (ownUid == null || ownUid.isEmpty()) {
            throw new SecurityException("Authenticated local Tinode identity is required");
        }

        E2eePublicBundle local = new E2eeAccountRepository(requireContext()).getPublicBundle(ownUid);
        co.tinode.tinodesdk.MeTopic<VxCard> me = Cache.getTinode().getMeTopic();
        VxCard publishedCard = me != null ? me.getPub() : null;
        E2eePublicBundle published = publishedCard != null ? publishedCard.e2ee : null;
        if (published == null || !published.isValidFor(ownUid)
                || !published.fingerprint().equals(local.fingerprint())) {
            throw new SecurityException("The local signed identity is not the identity published to Tinode");
        }
        return local;
    }

    private void showPeerFingerprintVerification(E2eePublicBundle displayedBundle, String displayedSharedFingerprint) {
        final FragmentActivity activity = getActivity();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }

        final EditText enteredFingerprint = new EditText(activity);
        enteredFingerprint.setSingleLine(true);
        enteredFingerprint.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        enteredFingerprint.setHint(R.string.e2ee_verify_fingerprint_hint);
        enteredFingerprint.setTextSize(14);

        final AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.e2ee_verify_fingerprint_title)
                .setMessage(activity.getString(R.string.e2ee_verify_fingerprint_prompt,
                        E2eePublicBundle.formatFingerprint(displayedSharedFingerprint)))
                .setView(enteredFingerprint)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.e2ee_verify_fingerprint_action, null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(button -> {
                    String typed = enteredFingerprint.getText().toString()
                            .replaceAll("[^0-9A-Fa-f]", "")
                            .toUpperCase(java.util.Locale.ROOT);
                    String expected = displayedSharedFingerprint.toUpperCase(java.util.Locale.ROOT);
                    if (!expected.equals(typed)) {
                        enteredFingerprint.setError(getString(R.string.e2ee_verify_fingerprint_mismatch));
                        return;
                    }

                    // Re-read the current server profile so a key update while the
                    // dialog was open cannot be approved using stale displayed data.
                    VxCard currentCard = mTopic != null ? mTopic.getPub() : null;
                    E2eePublicBundle currentBundle = currentCard != null ? currentCard.e2ee : null;
                    E2eePublicBundle currentOwnBundle = null;
                    try {
                        currentOwnBundle = getPublishedLocalBundle();
                    } catch (Exception localIdentityError) {
                        // A missing or replaced local identity invalidates this verification attempt.
                    }
                    String currentSharedFingerprint = null;
                    if (currentBundle != null && currentOwnBundle != null
                            && currentBundle.isValidFor(mTopic.getName())) {
                        currentSharedFingerprint = E2eePublicBundle.sharedFingerprint(
                                currentOwnBundle, currentBundle);
                    }
                    if (currentBundle == null
                            || !currentBundle.isValidFor(mTopic.getName())
                            || !currentBundle.fingerprint().equals(displayedBundle.fingerprint())
                            || currentSharedFingerprint == null
                            || !currentSharedFingerprint.equals(displayedSharedFingerprint)) {
                        Toast.makeText(activity, R.string.e2ee_identity_changed, Toast.LENGTH_LONG).show();
                        updateE2eeIdentity();
                        dialog.dismiss();
                        return;
                    }

                    E2eeIdentityTrustStore trust = new E2eeIdentityTrustStore(activity);
                    if (!trust.markVerified(mTopic.getName(), currentBundle.device_id,
                            currentBundle.fingerprint())) {
                        Toast.makeText(activity, R.string.e2ee_verify_fingerprint_failed,
                                Toast.LENGTH_LONG).show();
                        updateE2eeIdentity();
                        dialog.dismiss();
                        return;
                    }

                    Toast.makeText(activity, R.string.e2ee_verify_fingerprint_success,
                            Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                    updateE2eeIdentity();
                }));
        dialog.show();
    }

    // Confirmation dialog "Do you really want to do X?"
    //  uid - user to apply action to
    //  message_id - id of the string resource to use as an explanation.
    //  what - action to take on success, ACTION_*
    private void showConfirmationDialog(final String arg1,
                                        int title_id, int message_id,
                                        final int what) {
        final FragmentActivity activity = requireActivity();
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }

        final AlertDialog.Builder confirmBuilder = new AlertDialog.Builder(activity);
        confirmBuilder.setNegativeButton(android.R.string.no, null);
        if (title_id != 0) {
            confirmBuilder.setTitle(title_id);
        }
        String message = activity.getString(message_id, arg1);
        confirmBuilder.setMessage(message);

        confirmBuilder.setPositiveButton(android.R.string.yes, (dialog, which) -> {
            PromisedReply<ServerMessage> response = null;
            switch (what) {
                case ACTION_LEAVE:
                    response = mTopic.delete(true);
                    break;
                case ACTION_REPORT:
                    HashMap<String, Object> json = new HashMap<>();
                    json.put("action", "report");
                    json.put("target", mTopic.getName());
                    Drafty msg = new Drafty().attachJSON(json);
                    HashMap<String,Object> head = new HashMap<>();
                    head.put("mime", Drafty.MIME_TYPE);
                    Cache.getTinode().publish(Tinode.TOPIC_SYS, msg, head, null);
                    response = mTopic.updateMode(null, "-JP");
                    break;
                case ACTION_BAN_TOPIC:
                    response = mTopic.updateMode(null, "-JP");
                    break;
                case ACTION_DELMSG:
                    response = mTopic.delMessages(true);
            }

            if (response != null) {
                response.thenApply(new PromisedReply.SuccessListener<>() {
                    @Override
                    public PromisedReply<ServerMessage> onSuccess(ServerMessage result) {
                        Intent intent = new Intent(activity, ChatsActivity.class);
                        intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
                        startActivity(intent);
                        activity.finish();
                        return null;
                    }
                }).thenCatch(mFailureListener);
            }
        });
        confirmBuilder.show();
    }
}
