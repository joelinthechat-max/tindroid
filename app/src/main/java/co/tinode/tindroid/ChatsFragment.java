package co.tinode.tindroid;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Window;
import android.view.WindowManager;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.Gravity;
import android.widget.Toast;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.NoSuchElementException;
import java.util.Collection;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.view.ActionMode;
import androidx.appcompat.widget.Toolbar;
import androidx.appcompat.widget.AppCompatImageView;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.recyclerview.selection.Selection;
import androidx.recyclerview.selection.SelectionTracker;
import androidx.recyclerview.selection.StorageStrategy;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import co.tinode.tindroid.media.VxCard;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.imageview.ShapeableImageView;
import com.google.android.material.shape.ShapeAppearanceModel;
import co.tinode.tindroid.widgets.CircleProgressView;
import co.tinode.tindroid.widgets.HorizontalListDivider;
import co.tinode.tinodesdk.ComTopic;
import co.tinode.tinodesdk.MeTopic;
import co.tinode.tinodesdk.NotConnectedException;
import co.tinode.tinodesdk.PromisedReply;
import co.tinode.tinodesdk.model.ServerMessage;

public class ChatsFragment extends Fragment implements ActionMode.Callback, UiUtils.ProgressIndicator, MenuProvider {
    private static final String TAG = "ChatsFragment";

    private Boolean mIsArchive;
    private Boolean mIsBanned;
    private boolean mSelectionMuted;
    private boolean mSelectionPinned;

    // "Loading..." indicator.
    private CircleProgressView mProgressView;

    private ChatsAdapter mAdapter = null;
    private LinearLayout mQuickContacts;
    private SelectionTracker<String> mSelectionTracker = null;
    private ActionMode mActionMode = null;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        Bundle args = getArguments();
        if (args != null) {
            mIsArchive = args.getBoolean(ChatsActivity.FRAGMENT_ARCHIVE, false);
            mIsBanned = args.getBoolean(ChatsActivity.FRAGMENT_BANNED, false);
        } else {
            mIsArchive = false;
            mIsBanned = false;
        }

        return inflater.inflate(mIsArchive ? R.layout.fragment_archive : R.layout.fragment_chats,
                container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, Bundle savedInstanceState) {
        final AppCompatActivity activity = (AppCompatActivity) requireActivity();

        final ActionBar bar = activity.getSupportActionBar();
        if (mIsArchive || mIsBanned) {
            if (bar != null) {
                bar.setDisplayHomeAsUpEnabled(true);
                bar.setTitle(mIsArchive ? R.string.archived_chats : R.string.blocked_contacts);
                ((Toolbar) activity.findViewById(R.id.toolbar)).setNavigationOnClickListener(v ->
                        activity.getSupportFragmentManager().popBackStack());
            }
        } else {
            if (bar != null) {
                bar.setDisplayHomeAsUpEnabled(false);
                bar.setTitle(R.string.app_name);
            }
            view.findViewById(R.id.startNewChat).setOnClickListener(view1 -> openNewChat());
            view.findViewById(R.id.homeButton).setOnClickListener(view1 -> {
                // The Home tab is already selected.
            });
            view.findViewById(R.id.profileButton).setOnClickListener(view1 ->
                    ((ChatsActivity) activity).showFragment(ChatsActivity.FRAGMENT_ACCOUNT_INFO, null));
            view.findViewById(R.id.chatFilters).setOnClickListener(view1 -> activity.openOptionsMenu());
            mQuickContacts = view.findViewById(R.id.quickContacts);
            populateQuickContacts();
        }

        activity.addMenuProvider(this, getViewLifecycleOwner(), Lifecycle.State.RESUMED);

        RecyclerView rv = view.findViewById(R.id.chat_list);
        rv.setLayoutManager(new LinearLayoutManager(activity));
        rv.setHasFixedSize(true);
        rv.addItemDecoration(new HorizontalListDivider(activity));
        mAdapter = new ChatsAdapter(activity, topicName -> {
            if (mActionMode != null || mIsBanned || activity.isFinishing() || activity.isDestroyed()) {
                return;
            }
            Intent intent = new Intent(activity, MessageActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            intent.putExtra(Const.INTENT_EXTRA_TOPIC, topicName);
            activity.startActivity(intent);
        }, t -> (t.isArchived() == mIsArchive) && (t.isJoiner() != mIsBanned));
        rv.setAdapter(mAdapter);

        // Progress indicator.
        mProgressView = view.findViewById(R.id.progressCircle);

        mSelectionTracker = new SelectionTracker.Builder<>(
                "contacts-selection",
                rv,
                new ChatsAdapter.ContactKeyProvider(mAdapter),
                new ChatsAdapter.ContactDetailsLookup(rv),
                StorageStrategy.createStringStorage())
                .build();

        mSelectionTracker.onRestoreInstanceState(savedInstanceState);

        mAdapter.setSelectionTracker(mSelectionTracker);
        mSelectionTracker.addObserver(new SelectionTracker.SelectionObserver<>() {
            @Override
            public void onSelectionChanged() {
                super.onSelectionChanged();
                if (mSelectionTracker.hasSelection() && mActionMode == null) {
                    mActionMode = activity.startSupportActionMode(ChatsFragment.this);
                } else if (!mSelectionTracker.hasSelection() && mActionMode != null) {
                    mActionMode.finish();
                    mActionMode = null;
                }
                if (mActionMode != null) {
                    mActionMode.setTitle(Integer.toString(mSelectionTracker.getSelection().size()));
                }
            }

            @Override
            public void onItemStateChanged(@NonNull String topicName, boolean selected) {
                int after = mSelectionTracker.getSelection().size();
                int before = selected ? after - 1 : after + 1;
                if (after == 1) {
                    ComTopic topic = (ComTopic) Cache.getTinode().getTopic(topicName);
                    if (topic != null) {
                        mSelectionMuted = topic.isMuted();
                    }
                    mSelectionPinned = Cache.getTinode().getMeTopic().isPinned(topicName);
                }
                if (mActionMode != null) {
                    if ((before > 1) != (after > 1)) {
                        mActionMode.invalidate();
                    }
                }
            }
        });
    }

    @Override
    public void onResume() {
        super.onResume();

        Bundle bundle = getArguments();
        if (bundle != null) {
            mIsArchive = bundle.getBoolean(ChatsActivity.FRAGMENT_ARCHIVE, false);
            mIsBanned = bundle.getBoolean(ChatsActivity.FRAGMENT_BANNED, false);
        } else {
            mIsArchive = false;
            mIsBanned = false;
        }

        mAdapter.resetContent(requireActivity());
        populateQuickContacts();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);

        if (mSelectionTracker != null) {
            mSelectionTracker.onSaveInstanceState(outState);
        }
    }

    @Override
    public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
        menu.clear();

        if (!mIsBanned) {
            menuInflater.inflate(R.menu.menu_chats, menu);
            menu.setGroupVisible(R.id.not_archive, !mIsArchive);
        }
    }

    /**
     * This menu is shown when no items are selected
     */
    @Override
    public boolean onMenuItemSelected(@NonNull MenuItem menuItem) {
        final ChatsActivity activity = (ChatsActivity) getActivity();
        if (activity == null) {
            return true;
        }
        int id = menuItem.getItemId();
        if (id == R.id.action_show_archive) {
            activity.showFragment(ChatsActivity.FRAGMENT_ARCHIVE, null);
            return true;
        } else if (id == R.id.action_search) {
            startActivity(new Intent(activity, StartChatActivity.class));
            return true;
        } else if (id == R.id.action_settings) {
            activity.showFragment(ChatsActivity.FRAGMENT_ACCOUNT_INFO, null);
            return true;
        } else if (id == R.id.action_offline) {
            Cache.getTinode().reconnectNow(true, false, false);
        }
        return false;
    }

    @Override
    public boolean onCreateActionMode(ActionMode mode, Menu menu) {
        mode.getMenuInflater().inflate(R.menu.menu_chats_selected, menu);
        return true;
    }

    @Override
    public void onDestroyActionMode(ActionMode mode) {
        mSelectionTracker.clearSelection();
    }

    @Override
    public boolean onPrepareActionMode(ActionMode mode, Menu menu) {
        final Selection<String> selection = mSelectionTracker.getSelection();

        if (mIsBanned) {
            menu.setGroupVisible(R.id.single_selection, false);
            menu.findItem(R.id.action_unblock).setVisible(selection.size() == 1);
            return true;
        }

        boolean deleted = false;
        if (selection.size() == 1) {
            try {
                //noinspection unchecked
                ComTopic<VxCard> topic = (ComTopic<VxCard>) Cache.getTinode().getTopic(selection.iterator().next());
                deleted = topic != null && topic.isDeleted();
            } catch (NoSuchElementException ignored) {
                // Selection cleared.
                return false;
            }
        }

        if (deleted) {
            menu.setGroupVisible(R.id.single_selection, false);
            menu.findItem(R.id.action_unblock).setVisible(false);
        } else {
            menu.setGroupVisible(R.id.single_selection, selection.size() == 1);

            if (selection.size() == 1) {
                menu.findItem(R.id.action_mute).setVisible(!mSelectionMuted);
                menu.findItem(R.id.action_unmute).setVisible(mSelectionMuted);

                menu.findItem(R.id.action_archive).setVisible(!mIsArchive);
                menu.findItem(R.id.action_unarchive).setVisible(mIsArchive);

                menu.findItem(R.id.action_pin).setVisible(!mSelectionPinned);
                menu.findItem(R.id.action_unpin).setVisible(mSelectionPinned);
            }
        }

        return true;
    }

    /**
     * This menu is shown when one or more items are selected from the list
     */
    //@Override
    @SuppressWarnings("unchecked")
    public boolean onActionItemClicked(final ActionMode mode, final MenuItem item) {
        final ChatsActivity activity = (ChatsActivity) getActivity();
        if (activity == null) {
            return false;
        }

        final Selection<String> selection = mSelectionTracker.getSelection();
        int id = item.getItemId();
        if (id == R.id.action_delete) {
            String[] topicNames = new String[selection.size()];
            int i = 0;
            for (String name : selection) {
                topicNames[i++] = name;
            }
            showDeleteTopicsConfirmationDialog(topicNames);
            // Close CAB
            mode.finish();
            return true;
        } else if (id == R.id.action_mute || id == R.id.action_unmute) {
            // Muting is possible regardless of subscription status.
            if (!selection.isEmpty()) {
                final ComTopic<VxCard> topic =
                        (ComTopic<VxCard>) Cache.getTinode().getTopic(selection.iterator().next());
                topic.updateMuted(!topic.isMuted())
                        .thenApply(new PromisedReply.SuccessListener<>() {
                            @Override
                            public PromisedReply<ServerMessage> onSuccess(ServerMessage result) {
                                notifyItemChanged(topic.getName());
                                return null;
                            }
                        })
                        .thenCatch(new PromisedReply.FailureListener<>() {
                            @Override
                            public PromisedReply<ServerMessage> onFailure(final Exception err) {
                                activity.runOnUiThread(() -> {
                                    Toast.makeText(activity, R.string.action_failed, Toast.LENGTH_SHORT).show();
                                    Log.w(TAG, "Muting failed", err);
                                });
                                return null;
                            }
                        });
            }
            mode.finish();
            return true;
        } else if (id == R.id.action_archive || id == R.id.action_unarchive) {
            // Archiving is possible regardless of subscription status.
            final ComTopic<VxCard> topic =
                    (ComTopic<VxCard>) Cache.getTinode().getTopic(selection.iterator().next());
            topic.updateArchived(!topic.isArchived())
                    .thenApply(new PromisedReply.SuccessListener<>() {
                        @Override
                        public PromisedReply<ServerMessage> onSuccess(ServerMessage result) {
                            mAdapter.resetContent(activity);
                            return null;
                        }
                    })
                    .thenCatch(new PromisedReply.FailureListener<>() {
                        @Override
                        public PromisedReply<ServerMessage> onFailure(final Exception err) {
                            activity.runOnUiThread(() -> {
                                Toast.makeText(activity, R.string.action_failed, Toast.LENGTH_SHORT).show();
                                Log.w(TAG, "Archiving failed", err);
                            });
                            return null;
                        }
                    });

            mode.finish();
            return true;
        } else if (id == R.id.action_pin || id == R.id.action_unpin) {
            final String topicName = selection.iterator().next();
            final MeTopic me = Cache.getTinode().getMeTopic();
            me.pinTopic(topicName, id == R.id.action_pin)
                    .thenApply(new PromisedReply.SuccessListener<ServerMessage>() {
                        @Override
                        public PromisedReply<ServerMessage> onSuccess(ServerMessage result) {
                            // Must use datasetChanged instead of notifyItemChanged
                            // because pinning changes order of items.
                            datasetChanged();
                            return null;
                        }
                    })
                    .thenCatch(new PromisedReply.FailureListener<>() {
                        @Override
                        public PromisedReply<ServerMessage> onFailure(final Exception err) {
                            activity.runOnUiThread(() -> {
                                Toast.makeText(activity, R.string.action_failed, Toast.LENGTH_SHORT).show();
                                Log.w(TAG, "Pinning failed", err);
                            });
                            return null;
                        }
                    });
            mode.finish();
            return true;
        } else if (id == R.id.action_unblock) {
            final ComTopic<VxCard> topic =
                    (ComTopic<VxCard>) Cache.getTinode().getTopic(selection.iterator().next());
            topic.subscribe().thenApply(new PromisedReply.SuccessListener<>() {
                @Override
                public PromisedReply<ServerMessage> onSuccess(ServerMessage result) {
                    mAdapter.resetContent(activity);
                    return null;
                }
            }).thenCatch(new PromisedReply.FailureListener<>() {
                @Override
                public PromisedReply<ServerMessage> onFailure(final Exception err) {
                    activity.runOnUiThread(() -> {
                        Toast.makeText(activity, R.string.action_failed, Toast.LENGTH_SHORT).show();
                        Log.w(TAG, "Failed to unban", err);
                    });
                    return null;
                }
            });
            topic.leave();
            mode.finish();
            return true;
        }

        Log.e(TAG, "Unknown menu action");
        return false;
    }

    // Confirmation dialog "Do you really want to do X?"
    private void showDeleteTopicsConfirmationDialog(final String[] topicNames) {
        final ChatsActivity activity = (ChatsActivity) getActivity();
        if (activity == null) {
            return;
        }

        final AlertDialog.Builder confirmBuilder = new AlertDialog.Builder(activity);
        confirmBuilder.setNegativeButton(android.R.string.cancel, null);
        confirmBuilder.setMessage(R.string.confirm_delete_multiple_topics);
        confirmBuilder.setPositiveButton(android.R.string.ok,
                (dialog, which) -> {
                    PromisedReply<ServerMessage> reply = null;
                    for (String name : topicNames) {
                        @SuppressWarnings("unchecked")
                        ComTopic<VxCard> t = (ComTopic<VxCard>) Cache.getTinode().getTopic(name);
                        try {
                            reply = t.delete(true).thenCatch(new PromisedReply.FailureListener<>() {
                                @Override
                                public PromisedReply<ServerMessage> onFailure(final Exception err) {
                                    activity.runOnUiThread(() -> {
                                        Toast.makeText(activity, R.string.action_failed, Toast.LENGTH_SHORT).show();
                                        Log.w(TAG, "Delete failed", err);
                                    });
                                    return null;
                                }
                            });
                        } catch (NotConnectedException ignored) {
                            Toast.makeText(activity, R.string.no_connection, Toast.LENGTH_SHORT).show();
                        } catch (Exception err) {
                            Toast.makeText(activity, R.string.action_failed, Toast.LENGTH_SHORT).show();
                            Log.w(TAG, "Delete failed", err);
                        }
                    }
                    // Wait for the last reply to resolve then update dataset.
                    if (reply != null) {
                        reply.thenApply(new PromisedReply.SuccessListener<>() {
                            @Override
                            public PromisedReply<ServerMessage> onSuccess(ServerMessage result) {
                                datasetChanged();
                                return null;
                            }
                        });
                    }
                });
        confirmBuilder.show();
    }


    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void openNewChat() {
        Activity activity = getActivity();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }

        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        View sheet = LayoutInflater.from(activity).inflate(R.layout.dialog_new_chat, null, false);
        dialog.setContentView(sheet);

        sheet.findViewById(R.id.newChatAction).setOnClickListener(v -> {
            dialog.dismiss();
            openStartChatAtTab(0);
        });
        sheet.findViewById(R.id.newContactAction).setOnClickListener(v -> {
            dialog.dismiss();
            openStartChatAtTab(2);
        });
        sheet.findViewById(R.id.newGroupAction).setOnClickListener(v -> {
            dialog.dismiss();
            openStartChatAtTab(1);
        });
        sheet.findViewById(R.id.cancelNewChat).setOnClickListener(v -> dialog.dismiss());

        dialog.setOnShowListener(ignored -> {
            Window window = dialog.getWindow();
            if (window != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                window.setBackgroundBlurRadius(dp(18));
            }
        });
        dialog.show();
    }

    private void openStartChatAtTab(int tab) {
        Activity activity = getActivity();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        Intent intent = new Intent(activity, StartChatActivity.class);
        intent.putExtra(StartChatActivity.EXTRA_INITIAL_TAB, tab);
        startActivity(intent);
    }

    private void openTopic(String topicName) {
        Activity activity = getActivity();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        Intent intent = new Intent(activity, MessageActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        intent.putExtra(Const.INTENT_EXTRA_TOPIC, topicName);
        startActivity(intent);
    }

    /**
     * The horizontal avatar rail is a quick-access view of existing Tinode contacts.
     * It deliberately does not create a Stories feature or store additional profile data.
     */
    private void populateQuickContacts() {
        final Activity activity = getActivity();
        if (activity == null || mQuickContacts == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        activity.runOnUiThread(() -> {
            if (mQuickContacts == null || !isAdded()) {
                return;
            }
            final LinearLayout rail = mQuickContacts;
            rail.removeAllViews();
            addQuickContact(rail, null);

            final Collection<ComTopic<VxCard>> topics = Cache.getTinode().getFilteredTopics(t ->
                    t.getTopicType().match(ComTopic.TopicType.USER) &&
                            !t.isGrpType() && !t.isSlfType() && !t.isDeleted() && t.isJoiner());

            int shown = 0;
            for (ComTopic<VxCard> topic : topics) {
                if (shown >= 8) {
                    break;
                }
                addQuickContact(rail, topic);
                shown++;
            }
        });
    }

    private void addQuickContact(LinearLayout rail, @Nullable ComTopic<VxCard> topic) {
        final android.content.Context context = rail.getContext();
        LinearLayout item = new LinearLayout(context);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams itemParams = new LinearLayout.LayoutParams(dp(72), ViewGroup.LayoutParams.WRAP_CONTENT);
        itemParams.setMargins(dp(3), 0, dp(3), 0);
        item.setLayoutParams(itemParams);

        FrameLayout avatarFrame = new FrameLayout(context);
        avatarFrame.setLayoutParams(new LinearLayout.LayoutParams(dp(58), dp(58)));

        if (topic == null) {
            TextView add = new TextView(context);
            add.setLayoutParams(new FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER));
            add.setGravity(Gravity.CENTER);
            add.setText("+");
            add.setTextSize(32);
            add.setTextColor(0xFF1769D2);
            GradientDrawable addBackground = new GradientDrawable();
            addBackground.setShape(GradientDrawable.OVAL);
            addBackground.setColor(0xFFE8F1FF);
            addBackground.setStroke(dp(1), 0xFFB9CDE8, dp(4), dp(3));
            add.setBackground(addBackground);
            avatarFrame.addView(add);
            item.setOnClickListener(v -> openNewChat());
            add.setContentDescription(getString(R.string.button_hint_start_new_chat));
        } else {
            ShapeableImageView avatar = new ShapeableImageView(context);
            avatar.setLayoutParams(new FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER));
            avatar.setShapeAppearanceModel(ShapeAppearanceModel.builder()
                    .setAllCornerSizes(dp(28)).build());
            UiUtils.setAvatar(avatar, topic.getPub(), topic.getName(), topic.isDeleted());
            avatarFrame.addView(avatar);

            if (topic.getOnline()) {
                View online = new View(context);
                GradientDrawable dot = new GradientDrawable();
                dot.setShape(GradientDrawable.OVAL);
                dot.setColor(0xFF22C55E);
                dot.setStroke(dp(2), Color.WHITE);
                online.setBackground(dot);
                FrameLayout.LayoutParams dotParams = new FrameLayout.LayoutParams(dp(15), dp(15),
                        Gravity.BOTTOM | Gravity.END);
                online.setLayoutParams(dotParams);
                avatarFrame.addView(online);
            }
            item.setOnClickListener(v -> openTopic(topic.getName()));
        }

        item.addView(avatarFrame);
        TextView name = new TextView(context);
        name.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        name.setGravity(Gravity.CENTER);
        name.setTextSize(12);
        name.setTextColor(0xFF414653);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setPadding(0, dp(5), 0, 0);
        if (topic == null) {
            name.setText(R.string.new_chat);
        } else {
            VxCard pub = topic.getPub();
            name.setText(pub != null && pub.fn != null && !pub.fn.isEmpty() ? pub.fn : getString(R.string.placeholder_contact_title));
        }
        item.addView(name);
        item.setContentDescription(topic == null ? getString(R.string.button_hint_start_new_chat) : name.getText());
        rail.addView(item);
    }

    void datasetChanged() {
        toggleProgressIndicator(false);
        mAdapter.resetContent(getActivity());
        populateQuickContacts();
    }

    void notifyItemChanged(String topicName) {
        int position = mAdapter.getItemPosition(topicName);
        if (position >= 0) {
            mAdapter.notifyItemChanged(position);
        }
    }

    @Override
    public void toggleProgressIndicator(final boolean on) {
        Activity activity = getActivity();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }

        activity.runOnUiThread(() -> {
            if (on) {
                mProgressView.show();
            } else {
                mProgressView.hide();
            }
        });
    }
}
