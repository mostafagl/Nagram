package tw.nekomimi.nekogram.settings;

import android.content.Context;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextDetailSettingsCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.ProfileActivity;

import java.util.ArrayList;

import tw.nekomimi.nekogram.helpers.ContactChanges;

/** The contact changes log; tap opens the contact, long press removes an entry. */
public class ContactChangesActivity extends BaseFragment {

    private ArrayList<ContactChanges.Event> events = new ArrayList<>();
    private RecyclerListView listView;
    private TextView emptyView;
    private long timelineUserId;
    private int displayTypes = ContactChanges.TYPES_ALL;

    // [Parva] one contact's activity list (from the chat's menu): its tracked changes and online / offline as
    // received, in tabs (tw.nekomimi.nekogram.helpers.ActivityTimeline)
    private static final String ARG_CONTACT = "parva_activity_user_id";
    private static final int[] CONTACT_TAB_NAMES = {R.string.ParvaActivityTabAll, R.string.ParvaActivityTabProfile, R.string.ParvaActivityTabOnline, R.string.ParvaActivityTabOther};
    private static final int[] CONTACT_TAB_ICONS = {R.drawable.msg_list, R.drawable.msg_openprofile, R.drawable.msg_online, R.drawable.msg_block};
    private static final int CONTACT_TAB_STRIP_DP = 48;
    private long contactUserId;
    private int contactTab;
    private final ArrayList<tw.nekomimi.nekogram.helpers.ActivityTimeline.Item> contactItems = new ArrayList<>();
    private java.util.List<tw.nekomimi.nekogram.helpers.ActivityTimeline.Item> tabItems = new ArrayList<>();
    private org.telegram.ui.Components.ScrollSlidingTextTabStrip contactTabs;

    public ContactChangesActivity() {
        super();
    }

    public ContactChangesActivity(Bundle args) {
        super(args);
    }

    /** [Parva] The activity list of one contact (user chats' menu). */
    public static ContactChangesActivity forUser(long userId) {
        final Bundle args = new Bundle();
        args.putLong(ARG_CONTACT, userId);
        return new ContactChangesActivity(args);
    }

    @Override
    public boolean onFragmentCreate() {
        contactUserId = arguments != null ? arguments.getLong(ARG_CONTACT, 0) : 0;
        return super.onFragmentCreate();
    }
    public static int typeName(int type) {
        switch (type) {
            case ContactChanges.TYPE_PHOTO:
                return R.string.ContactChangePhoto;
            case ContactChanges.TYPE_PHOTO_REMOVED:
                return R.string.ContactChangePhotoRemoved;
            case ContactChanges.TYPE_PHONE:
                return R.string.ContactChangePhone;
            case ContactChanges.TYPE_NAME:
                return R.string.ContactChangeName;
            case ContactChanges.TYPE_USERNAME:
                return R.string.ContactChangeUsername;
            case ContactChanges.TYPE_BIO:
                return R.string.ContactChangeBio;
            case ContactChanges.TYPE_BLOCKED:
                return R.string.ContactChangeBlocked;
            default:
                return R.string.ContactChangeUnblocked;
        }
    }

    @Override
    public View createView(Context context) {
        if (contactUserId != 0) {
            return createContactView(context);
        }
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle(LocaleController.getString(R.string.ContactChangesTitle));
        org.telegram.ui.ActionBar.ActionBarMenuItem actions = actionBar.createMenu().addItem(0, R.drawable.ic_ab_other);
        actions.addSubItem(2, R.drawable.ic_ab_back, LocaleController.getString(R.string.ContactChangesTitle));
        actions.addSubItem(3, R.drawable.msg_photos, LocaleController.getString(R.string.ContactPhotoArchive));
        actions.addSubItem(5, R.drawable.msg_search, LocaleController.getString(R.string.ContactTimelineFilter));
        actions.addSubItem(1, R.drawable.msg_delete, LocaleController.getString(R.string.Delete));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == 2) {
                    timelineUserId = 0;
                    reload();
                } else if (id == 3) {
                    showArchive();
                } else if (id == 5) {
                    CharSequence[] labels = new CharSequence[ContactChanges.TYPES.length + 1];
                    labels[0] = LocaleController.getString(R.string.ContactChangesTitle);
                    for (int i = 0; i < ContactChanges.TYPES.length; i++) labels[i + 1] = LocaleController.getString(typeName(ContactChanges.TYPES[i]));
                    showDialog(new AlertDialog.Builder(getParentActivity()).setTitle(LocaleController.getString(R.string.ContactChangesTitle))
                            .setItems(labels, (d, which) -> {
                                displayTypes = which == 0 ? ContactChanges.TYPES_ALL : ContactChanges.TYPES[which - 1];
                                reload();
                            }).create());
                } else if (id == 1 && getParentActivity() != null) {
                    showClearChoices();
                }
            }
        });

        final FrameLayout frameLayout = new FrameLayout(context);
        frameLayout.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        fragmentView = frameLayout;

        listView = new RecyclerListView(context);
        listView.setLayoutManager(new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
        listView.setAdapter(new Adapter(context));
        listView.setOnItemClickListener((view, position) -> {
            if (position >= 0 && position < events.size()) {
                final long userId = events.get(position).userId;
                if (timelineUserId == 0) {
                    // Reuse the existing change events instead of introducing a parallel timeline store.
                    timelineUserId = userId;
                    reload();
                } else {
                    ContactChanges.Event event = events.get(position);
                    if (event != null && (event.type == ContactChanges.TYPE_PHOTO || event.type == ContactChanges.TYPE_PHOTO_REMOVED)) {
                        try {
                            long photoId = Long.parseLong(event.type == ContactChanges.TYPE_PHOTO_REMOVED ? event.oldValue : event.newValue);
                            java.io.File file = new java.io.File(ContactChanges.getInstance(currentAccount).archiveDirectory(), userId + "_" + photoId + ".jpg");
                            if (file.isFile()) showPhotoComparison(file); else showArchive();
                        } catch (Exception ignored) { showArchive(); }
                        return;
                    }
                    final Bundle args = new Bundle();
                    args.putLong("user_id", userId);
                    presentFragment(new ProfileActivity(args));
                }
            }
        });
        listView.setOnItemLongClickListener((view, position) -> {
            if (position < 0 || position >= events.size()) {
                return false;
            }
            ContactChanges.getInstance(currentAccount).remove(events.get(position));
            reload();
            return true;
        });
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        emptyView = new TextView(context);
        emptyView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        emptyView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setPadding(AndroidUtilities.dp(32), 0, AndroidUtilities.dp(32), 0);
        emptyView.setText(LocaleController.getString(R.string.ContactChangesEmpty));
        frameLayout.addView(emptyView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        ContactChanges.start(currentAccount);
        reload();
        return fragmentView;
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        if (contactUserId == 0) {
            ContactChanges.getInstance(currentAccount).markAllSeen();
        }
    }

    // ---------------------------------------------------------------- [Parva] one contact's activity list

    private View createContactView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        final TLRPC.User user = getMessagesController().getUser(contactUserId);
        actionBar.setTitle(LocaleController.getString(R.string.ParvaActivityList));
        if (user != null) actionBar.setSubtitle(UserObject.getUserName(user));
        final org.telegram.ui.ActionBar.ActionBarMenuItem actions = actionBar.createMenu().addItem(0, R.drawable.ic_ab_other);
        actions.addSubItem(1, R.drawable.msg_openprofile, LocaleController.getString(R.string.ParvaActivityOpenProfile));
        actions.addSubItem(2, R.drawable.msg_photos, LocaleController.getString(R.string.ContactPhotoArchive));
        actions.addSubItem(3, R.drawable.msg_delete, LocaleController.getString(R.string.ParvaActivityClearOnline));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == 1) {
                    final Bundle args = new Bundle();
                    args.putLong("user_id", contactUserId);
                    presentFragment(new ProfileActivity(args));
                } else if (id == 2) {
                    timelineUserId = contactUserId;
                    showArchive();
                } else if (id == 3 && getParentActivity() != null) {
                    showDialog(new AlertDialog.Builder(getParentActivity())
                            .setTitle(LocaleController.getString(R.string.ParvaActivityClearOnline))
                            .setMessage(LocaleController.getString(R.string.ParvaActivityClearOnlineAsk))
                            .setPositiveButton(LocaleController.getString(R.string.Delete), (d, w) ->
                                    tw.nekomimi.nekogram.helpers.LocalLastSeen.clearHistory(currentAccount, contactUserId, () -> {
                                        if (getParentActivity() != null) reloadContact();
                                    }))
                            .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                            .create());
                }
            }
        });

        final FrameLayout frameLayout = new FrameLayout(context);
        frameLayout.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        fragmentView = frameLayout;

        contactTabs = new org.telegram.ui.Components.ScrollSlidingTextTabStrip(context);
        contactTabs.setColors(Theme.key_profile_tabSelectedLine, Theme.key_profile_tabSelectedText, Theme.key_profile_tabText, Theme.key_profile_tabSelector);
        contactTabs.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        for (int t = 0; t < CONTACT_TAB_NAMES.length; t++) {
            final android.text.SpannableStringBuilder title = new android.text.SpannableStringBuilder("\u2003 ");
            final org.telegram.ui.Components.ColoredImageSpan icon = new org.telegram.ui.Components.ColoredImageSpan(CONTACT_TAB_ICONS[t]);
            icon.setSize(AndroidUtilities.dp(18));
            title.setSpan(icon, 0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            title.append(LocaleController.getString(CONTACT_TAB_NAMES[t]));
            contactTabs.addTextTab(t, title);
        }
        contactTabs.finishAddingTabs();
        contactTabs.getTabsContainer().setPadding(AndroidUtilities.dp(12), 0, AndroidUtilities.dp(12), 0);
        contactTabs.setInitialTabId(contactTab);
        contactTabs.setDelegate(new org.telegram.ui.Components.ScrollSlidingTextTabStrip.ScrollSlidingTabStripDelegate() {
            @Override
            public void onPageSelected(int id, boolean forward) {
                selectContactTab(id, false);
            }

            @Override
            public void onPageScrolled(float progress) {
            }
        });

        listView = new RecyclerListView(context);
        listView.setLayoutManager(new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
        listView.setClipToPadding(false);
        listView.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(16));
        listView.setAdapter(new ContactAdapter(context));
        listView.setOnItemClickListener((view, position) -> {
            if (position < 0 || position >= tabItems.size()) return;
            final Object source = tabItems.get(position).source;
            if (source instanceof ContactChanges.Event) {
                final ContactChanges.Event event = (ContactChanges.Event) source;
                if (event.type == ContactChanges.TYPE_PHOTO || event.type == ContactChanges.TYPE_PHOTO_REMOVED) {
                    timelineUserId = contactUserId;
                    try {
                        final long photoId = Long.parseLong(event.type == ContactChanges.TYPE_PHOTO_REMOVED ? event.oldValue : event.newValue);
                        final java.io.File file = new java.io.File(ContactChanges.getInstance(currentAccount).archiveDirectory(), contactUserId + "_" + photoId + ".jpg");
                        if (file.isFile()) showPhotoComparison(file); else showArchive();
                    } catch (Exception ignored) {
                        showArchive();
                    }
                }
            }
        });
        listView.setOnItemLongClickListener((view, position) -> {
            if (position < 0 || position >= tabItems.size() || !(tabItems.get(position).source instanceof ContactChanges.Event)) {
                return false;
            }
            ContactChanges.getInstance(currentAccount).remove((ContactChanges.Event) tabItems.get(position).source);
            reloadContact();
            return true;
        });
        // swiping the list left or right switches the tab, as in Parvagram › Advanced
        final android.view.GestureDetector swipe = new android.view.GestureDetector(context, new android.view.GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onFling(android.view.MotionEvent e1, android.view.MotionEvent e2, float velocityX, float velocityY) {
                if (e1 == null || e2 == null) return false;
                final float dx = e2.getX() - e1.getX(), dy = e2.getY() - e1.getY();
                if (Math.abs(dx) > AndroidUtilities.dp(56) && Math.abs(dx) > Math.abs(dy) * 1.5f && Math.abs(velocityX) > Math.abs(velocityY)) {
                    final boolean next = (dx < 0) != LocaleController.isRTL;
                    selectContactTab(contactTab + (next ? 1 : -1), true);
                    return true;
                }
                return false;
            }
        });
        listView.addOnItemTouchListener(new RecyclerView.SimpleOnItemTouchListener() {
            @Override
            public boolean onInterceptTouchEvent(@NonNull RecyclerView rv, @NonNull android.view.MotionEvent e) {
                swipe.onTouchEvent(e);
                return false;
            }
        });
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP | Gravity.LEFT, 0, CONTACT_TAB_STRIP_DP, 0, 0));

        emptyView = new TextView(context);
        emptyView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        emptyView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setLineSpacing(AndroidUtilities.dp(2), 1f);
        emptyView.setPadding(AndroidUtilities.dp(32), AndroidUtilities.dp(16), AndroidUtilities.dp(32), AndroidUtilities.dp(16));
        frameLayout.addView(emptyView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP | Gravity.LEFT, 0, CONTACT_TAB_STRIP_DP, 0, 0));

        frameLayout.addView(contactTabs, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, CONTACT_TAB_STRIP_DP, Gravity.TOP | Gravity.LEFT));
        final View divider = new View(context);
        divider.setBackgroundColor(Theme.getColor(Theme.key_divider));
        frameLayout.addView(divider, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 1f / AndroidUtilities.density, Gravity.TOP | Gravity.LEFT, 0, CONTACT_TAB_STRIP_DP, 0, 0));

        ContactChanges.start(currentAccount);
        reloadContact();
        return fragmentView;
    }

    private void selectContactTab(int tab, boolean moveStrip) {
        if (tab < 0 || tab >= tw.nekomimi.nekogram.helpers.ActivityTimeline.TAB_COUNT || tab == contactTab) return;
        contactTab = tab;
        if (moveStrip && contactTabs != null) contactTabs.selectTabWithId(tab, 1f);
        applyContactTab();
    }

    @Override
    public boolean isSwipeBackEnabled(android.view.MotionEvent event) {
        return contactUserId == 0 || contactTab == 0; // past the first tab a swipe switches tabs, not closes
    }

    private void reloadContact() {
        contactItems.clear();
        for (ContactChanges.Event e : ContactChanges.getInstance(currentAccount).getEventsForContact(contactUserId)) {
            contactItems.add(tw.nekomimi.nekogram.helpers.ActivityTimeline.Item.change(e.time, e.type, e));
        }
        for (tw.nekomimi.nekogram.helpers.ActivityHistory.Entry e : tw.nekomimi.nekogram.helpers.LocalLastSeen.getHistory(currentAccount, contactUserId)) {
            contactItems.add(tw.nekomimi.nekogram.helpers.ActivityTimeline.Item.activity(e.timeMs(), e.type, e));
        }
        applyContactTab();
    }

    private void applyContactTab() {
        tabItems = tw.nekomimi.nekogram.helpers.ActivityTimeline.forTab(contactItems, contactTab);
        if (listView != null && listView.getAdapter() != null) {
            listView.getAdapter().notifyDataSetChanged();
        }
        if (emptyView != null) {
            emptyView.setText(contactEmptyText());
            emptyView.setVisibility(tabItems.isEmpty() ? View.VISIBLE : View.GONE);
        }
    }

    /** Why the tab is empty: what is recorded, and whether recording is on for this contact — nothing is guessed. */
    private String contactEmptyText() {
        final boolean online = contactTab == tw.nekomimi.nekogram.helpers.ActivityTimeline.TAB_ONLINE;
        if (online || contactTab == tw.nekomimi.nekogram.helpers.ActivityTimeline.TAB_ALL) {
            if (!tw.nekomimi.nekogram.helpers.LocalLastSeen.isEnabled()) {
                if (online) return LocaleController.getString(R.string.ParvaActivityOnlineOff);
            } else if (online) {
                return LocaleController.getString(R.string.ParvaActivityOnlineEmpty);
            }
        }
        if (!ContactChanges.isEnabled()) {
            return LocaleController.getString(R.string.ParvaActivityTrackingOff);
        }
        if (ContactChanges.onlySelected() && !ContactChanges.getSelected(currentAccount).contains(contactUserId)) {
            return LocaleController.getString(R.string.ParvaActivityNotSelected);
        }
        return LocaleController.getString(R.string.ParvaActivityEmpty);
    }

    private class ContactAdapter extends RecyclerListView.SelectionAdapter {
        private final Context context;

        ContactAdapter(Context context) {
            this.context = context;
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            final int p = holder.getAdapterPosition();
            return p >= 0 && p < tabItems.size() && tabItems.get(p).source instanceof ContactChanges.Event;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            final TextDetailSettingsCell cell = new TextDetailSettingsCell(context);
            cell.setMultilineDetail(true);
            cell.setLayoutParams(new RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(cell);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            final tw.nekomimi.nekogram.helpers.ActivityTimeline.Item item = tabItems.get(position);
            final CharSequence title;
            final StringBuilder detail = new StringBuilder();
            if (item.source instanceof ContactChanges.Event) {
                final ContactChanges.Event e = (ContactChanges.Event) item.source;
                title = LocaleController.getString(typeName(e.type));
                if (e.type != ContactChanges.TYPE_PHOTO && e.type != ContactChanges.TYPE_PHOTO_REMOVED
                        && (!TextUtils.isEmpty(e.oldValue) || !TextUtils.isEmpty(e.newValue))) {
                    final String prefix = e.type == ContactChanges.TYPE_USERNAME ? "@" : e.type == ContactChanges.TYPE_PHONE ? "+" : "";
                    detail.append(TextUtils.isEmpty(e.oldValue) ? "—" : prefix + e.oldValue)
                            .append("  →  ")
                            .append(TextUtils.isEmpty(e.newValue) ? "—" : prefix + e.newValue)
                            .append('\n');
                }
                detail.append(LocaleController.formatDateAudio(e.time / 1000, false));
                detail.append('\n').append(LocaleController.getString(R.string.ContactObservedLocally));
            } else {
                final tw.nekomimi.nekogram.helpers.ActivityHistory.Entry e = (tw.nekomimi.nekogram.helpers.ActivityHistory.Entry) item.source;
                if (e.type == tw.nekomimi.nekogram.helpers.ActivityHistory.ONLINE) {
                    title = LocaleController.getString(R.string.ParvaActivityOnline);
                    detail.append(LocaleController.formatDateAudio(e.observedMs / 1000, false));
                } else {
                    title = LocaleController.getString(R.string.ParvaActivityOffline);
                    detail.append(LocaleController.formatString(R.string.ParvaActivityLastOnlineAt, LocaleController.formatDateAudio(e.timeMs() / 1000, false)));
                }
                detail.append('\n').append(LocaleController.getString(R.string.ParvaActivityFromTelegram));
            }
            ((TextDetailSettingsCell) holder.itemView).setTextAndValue(title, detail, position < tabItems.size() - 1);
        }

        @Override
        public int getItemCount() {
            return tabItems.size();
        }
    }

    private void reload() {
        events = timelineUserId == 0
                ? ContactChanges.getInstance(currentAccount).getEvents()
                : ContactChanges.getInstance(currentAccount).getEventsForContact(timelineUserId);
        events.removeIf(event -> (event.type & displayTypes) == 0);
        if (actionBar != null) {
            if (timelineUserId == 0) {
                actionBar.setTitle(LocaleController.getString(R.string.ContactChangesTitle));
            } else {
                final TLRPC.User user = getMessagesController().getUser(timelineUserId);
                actionBar.setTitle(user == null ? String.valueOf(timelineUserId) : UserObject.getUserName(user));
            }
        }
        if (listView != null && listView.getAdapter() != null) {
            listView.getAdapter().notifyDataSetChanged();
        }
        if (emptyView != null) {
            emptyView.setText(LocaleController.getString(R.string.ContactChangesEmpty));
            emptyView.setVisibility(events.isEmpty() ? View.VISIBLE : View.GONE);
        }
    }

    private void showArchive() {
        if (getParentActivity() == null) return;
        final long scope = timelineUserId;
        final ContactChanges changes = ContactChanges.getInstance(currentAccount);
        final java.io.File[] files = changes.getArchivedPhotos(scope);
        if (files != null) java.util.Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity())
                .setTitle(LocaleController.getString(R.string.ContactPhotoArchive));
        if (files == null || files.length == 0) {
            builder.setMessage(LocaleController.getString(R.string.ContactPhotoArchiveEmpty));
        } else {
            CharSequence[] labels = new CharSequence[files.length];
            for (int i = 0; i < files.length; i++) {
                String id = files[i].getName().split("_")[0];
                TLRPC.User user = getMessagesController().getUser(Long.parseLong(id));
                labels[i] = (user == null ? id : UserObject.getUserName(user)) + " · "
                        + LocaleController.formatDateAudio(files[i].lastModified() / 1000, false);
            }
            builder.setItems(labels, (dialog, which) -> showPhotoComparison(files[which]));
        }
        if (scope != 0) {
            boolean excluded = ContactChanges.archiveExcluded(currentAccount).contains(String.valueOf(scope));
            builder.setNeutralButton(LocaleController.getString(excluded
                            ? R.string.ContactPhotoResumeSaving : R.string.ContactPhotoStopSaving),
                    (d, w) -> {
                        ContactChanges.setArchiveExcluded(currentAccount, scope, !excluded);
                        AndroidUtilities.runOnUIThread(() -> {
                            if (scope == timelineUserId) showArchive();
                        });
                    });
        }
        if (files != null && files.length > 0) {
            builder.setPositiveButton(LocaleController.getString(R.string.ContactPhotoDeleteAllLocal),
                    (d, w) -> AndroidUtilities.runOnUIThread(() -> confirmArchiveDelete(scope, null)));
        }
        builder.setNegativeButton(LocaleController.getString(R.string.Close), null);
        showDialog(builder.create());
    }

    /**
     * [Parva] "Delete" on the main screen: what to delete. The changes log, the archived photos and the online
     * history are kept apart, so each is offered on its own (the log alone used to be all it deleted).
     */
    private void showClearChoices() {
        if (getParentActivity() == null) return;
        final CharSequence[] labels = {
                LocaleController.getString(R.string.ParvaClearChangesLog),
                LocaleController.getString(R.string.ParvaClearArchivedPhotos),
                LocaleController.getString(R.string.ParvaClearOnlineHistory),
                LocaleController.getString(R.string.ParvaClearEverything)};
        final int[] icons = {R.drawable.msg_edit, R.drawable.msg_photos, R.drawable.msg_online, R.drawable.msg_delete};
        showDialog(new AlertDialog.Builder(getParentActivity())
                .setTitle(LocaleController.getString(R.string.ParvaClearWhat))
                .setItems(labels, icons, (d, which) -> AndroidUtilities.runOnUIThread(() -> confirmClear(which)))
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .create());
    }

    private void confirmClear(int which) {
        if (getParentActivity() == null) return;
        final int ask = which == 0 ? R.string.ContactChangesClearAsk
                : which == 1 ? R.string.ContactPhotoDeleteAsk
                : which == 2 ? R.string.ParvaClearOnlineHistoryAsk : R.string.ParvaClearEverythingAsk;
        AlertDialog dialog = new AlertDialog.Builder(getParentActivity())
                .setTitle(LocaleController.getString(R.string.ContactChangesTitle))
                .setMessage(LocaleController.getString(ask))
                .setPositiveButton(LocaleController.getString(R.string.Delete), (d, w) -> {
                    if (which == 0 || which == 3) {
                        ContactChanges.getInstance(currentAccount).clear();
                        reload();
                    }
                    if (which == 1 || which == 3) {
                        ContactChanges.getInstance(currentAccount).clearArchive(0, null, success -> {
                            if (!success && getParentActivity() != null) showArchiveMessage(R.string.ContactPhotoDeleteFailed);
                        });
                    }
                    if (which == 2 || which == 3) {
                        tw.nekomimi.nekogram.helpers.LocalLastSeen.clearAllHistory(currentAccount, null);
                    }
                })
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .create();
        showDialog(dialog);
        android.widget.TextView button = (android.widget.TextView) dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE);
        if (button != null) button.setTextColor(Theme.getColor(Theme.key_text_RedBold));
    }

    private void confirmArchiveDelete(long userId, String photoName) {
        if (getParentActivity() == null) return;
        final long archiveScope = timelineUserId;
        showDialog(new AlertDialog.Builder(getParentActivity())
                .setTitle(LocaleController.getString(R.string.ContactPhotoArchive))
                .setMessage(LocaleController.getString(photoName == null
                        ? R.string.ContactPhotoDeleteAsk : R.string.ContactPhotoDeleteOneAsk))
                .setPositiveButton(LocaleController.getString(R.string.Delete), (d, w) ->
                        ContactChanges.getInstance(currentAccount).clearArchive(userId, photoName, success -> {
                            if (getParentActivity() == null || archiveScope != timelineUserId) return;
                            if (success) {
                                showArchive();
                            } else {
                                showArchiveMessage(R.string.ContactPhotoDeleteFailed);
                            }
                        }))
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null).create());
    }

    private void showArchiveMessage(int message) {
        if (getParentActivity() == null) return;
        showDialog(new AlertDialog.Builder(getParentActivity())
                .setTitle(LocaleController.getString(R.string.ContactPhotoArchive))
                .setMessage(LocaleController.getString(message))
                .setPositiveButton(LocaleController.getString(R.string.Close), null).create());
    }

    private void openArchivedPhoto(java.io.File archived) {
        if (getParentActivity() == null) return;
        if (!archived.isFile() || !archived.canRead()) {
            showArchiveMessage(R.string.ContactPhotoOpenUnavailable);
            return;
        }
        // The archive is app-private. Show it here instead of handing its path to ACTION_VIEW.
        org.telegram.ui.Components.BackupImageView image =
                new org.telegram.ui.Components.BackupImageView(getParentActivity());
        image.setAspectFit(true);
        final int side = Math.max(1, Math.min(720, Math.round(AndroidUtilities.displaySize.x / AndroidUtilities.density)));
        image.setImage(archived.getAbsolutePath(), side + "_" + side, (android.graphics.drawable.Drawable) null);
        FrameLayout container = new FrameLayout(getParentActivity());
        final int height = Math.max(1, Math.min(AndroidUtilities.dp(480), AndroidUtilities.displaySize.y * 3 / 5));
        container.addView(image, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height));
        showDialog(new AlertDialog.Builder(getParentActivity())
                .setTitle(LocaleController.getString(R.string.ContactPhotoArchived))
                .setView(container)
                .setPositiveButton(LocaleController.getString(R.string.Close), null).create());
    }

    private void showPhotoComparison(java.io.File archived) {
        if (getParentActivity() == null) return;
        if (!archived.isFile()) {
            showArchiveMessage(R.string.ContactPhotoOpenUnavailable);
            return;
        }
        long userId = Long.parseLong(archived.getName().split("_")[0]);
        TLRPC.User user = getMessagesController().getUser(userId);
        android.widget.LinearLayout layout = new android.widget.LinearLayout(getParentActivity());
        layout.setOrientation(android.widget.LinearLayout.VERTICAL);
        for (int i = 0; i < 2; i++) {
            TextView label = new TextView(getParentActivity());
            label.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
            label.setGravity(Gravity.CENTER);
            label.setText(LocaleController.getString(i == 0 ? R.string.ContactPhotoCurrent : R.string.ContactPhotoArchived));
            layout.addView(label, new android.widget.LinearLayout.LayoutParams(-1, AndroidUtilities.dp(32)));
            org.telegram.ui.Components.BackupImageView image = new org.telegram.ui.Components.BackupImageView(getParentActivity());
            if (i == 0 && user != null && user.photo != null) {
                image.setImage(org.telegram.messenger.ImageLocation.getForUser(currentAccount, user, org.telegram.messenger.ImageLocation.TYPE_BIG),
                        "240_240", (android.graphics.drawable.Drawable) null, user);
            } else if (i == 1) {
                image.setImage(archived.getAbsolutePath(), "240_240", (android.graphics.drawable.Drawable) null);
            }
            layout.addView(image, new android.widget.LinearLayout.LayoutParams(-1, AndroidUtilities.dp(170)));
        }
        showDialog(new AlertDialog.Builder(getParentActivity()).setTitle(LocaleController.getString(R.string.ContactPhotoArchive))
                .setView(layout)
                .setPositiveButton(LocaleController.getString(R.string.Open),
                        (d, w) -> AndroidUtilities.runOnUIThread(() -> openArchivedPhoto(archived)))
                .setNeutralButton(LocaleController.getString(R.string.ContactPhotoDeleteOne),
                        (d, w) -> AndroidUtilities.runOnUIThread(() -> confirmArchiveDelete(userId, archived.getName())))
                .setNegativeButton(LocaleController.getString(R.string.Close), null).create());
    }

    private class Adapter extends RecyclerListView.SelectionAdapter {
        private final Context context;

        Adapter(Context context) {
            this.context = context;
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            return true;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            final TextDetailSettingsCell cell = new TextDetailSettingsCell(context);
            cell.setMultilineDetail(true);
            cell.setLayoutParams(new RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(cell);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            final ContactChanges.Event e = events.get(position);
            final TLRPC.User user = getMessagesController().getUser(e.userId);
            final String name = user != null ? UserObject.getUserName(user) : String.valueOf(e.userId);
            final StringBuilder title = new StringBuilder();
            if (!e.seen) {
                title.append("● ");
            }
            title.append(name).append(" · ").append(LocaleController.getString(typeName(e.type)));
            final StringBuilder detail = new StringBuilder();
            if (e.type != ContactChanges.TYPE_PHOTO && e.type != ContactChanges.TYPE_PHOTO_REMOVED
                    && (!TextUtils.isEmpty(e.oldValue) || !TextUtils.isEmpty(e.newValue))) {
                final String prefix = e.type == ContactChanges.TYPE_USERNAME ? "@" : e.type == ContactChanges.TYPE_PHONE ? "+" : "";
                detail.append(TextUtils.isEmpty(e.oldValue) ? "—" : prefix + e.oldValue)
                        .append("  →  ")
                        .append(TextUtils.isEmpty(e.newValue) ? "—" : prefix + e.newValue)
                        .append('\n');
            }
            detail.append(LocaleController.formatDateAudio(e.time / 1000, false));
            detail.append('\n').append(LocaleController.getString(R.string.ContactObservedLocally));
            ((TextDetailSettingsCell) holder.itemView).setTextAndValue(title, detail, position < events.size() - 1);
        }

        @Override
        public int getItemCount() {
            return events.size();
        }
    }
}
