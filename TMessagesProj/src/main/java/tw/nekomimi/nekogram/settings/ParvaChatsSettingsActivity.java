package tw.nekomimi.nekogram.settings;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ThemeActivity;

import tw.nekomimi.nekogram.NekoConfig;
import tw.nekomimi.nekogram.helpers.ParvaTranslate;
import xyz.nextalone.nagram.NaConfig;

/** Parvagram › Chats & messages: everything Parvagram added for messages, the chat list and profiles. */
public class ParvaChatsSettingsActivity extends ParvaPageActivity {

    private static final int[] AVATAR_TAP_NAMES = {R.string.AvatarTapDefault, R.string.AvatarTapChat, R.string.AvatarTapProfile, R.string.AvatarTapPhoto};
    private static final int[] TAB_STYLE_NAMES = {R.string.TabStyleText, R.string.TabStyleIcon, R.string.TabStyleMix};
    private static final int[] ROUNDNESS_VALUES = {50, 30, 16, 0};
    private static final int[] DIM_VALUES = {70, 50, 35};
    private static final int[] DIM_NAMES = {R.string.DeletedDimLight, R.string.DeletedDimMedium, R.string.DeletedDimStrong};
    private static final int[] ICON_COLORS = {0, 0xFFE53935, 0xFFFB8C00, 0xFF8E8E93, 0xFF1E88E5};
    private static final int[] ICON_COLOR_NAMES = {R.string.DeletedIconColorDefault, R.string.DeletedIconColorRed, R.string.DeletedIconColorOrange, R.string.DeletedIconColorGrey, R.string.DeletedIconColorBlue};
    private static final int[] ROUNDNESS_NAMES = {R.string.AvatarShapeCircle, R.string.AvatarShapeRounded, R.string.AvatarShapeSlightlyRounded, R.string.AvatarShapeSquare};

    @Override
    protected String getActionBarTitle() {
        return LocaleController.getString(R.string.ParvaChatsTitle);
    }

    @Override
    protected void buildRows() {
        header(R.string.ParvaMessagesHeader);
        link("messageButtons", R.string.MessageButtonsTitle, R.string.MessageButtonsInfo, () -> presentFragment(new MessageButtonsActivity()));
        link("favorites", R.string.FavoriteMessagesTitle, R.string.FavoriteMessagesInfo, () -> presentFragment(new FavoriteMessagesActivity()));
        check("longVideoMessages", R.string.LongVideoMessages, R.string.LongVideoMessagesInfo,
                () -> NekoConfig.longVideoMessages, v -> {
                    NekoConfig.longVideoMessages = v;
                    NekoConfig.putBoolean("longVideoMessages", v);
                });
        check("ShowMessageEditHistory", R.string.ShowMessageEditHistory, R.string.ShowMessageEditHistoryNotice,
                () -> NaConfig.INSTANCE.getShowMessageEditHistory().Bool(), v -> NaConfig.INSTANCE.getShowMessageEditHistory().setConfigBool(v));
        check("ShowDeletedMessages", R.string.ShowDeletedMessages, R.string.ShowDeletedMessagesNotice,
                () -> NaConfig.INSTANCE.getShowDeletedMessages().Bool(), v -> NaConfig.INSTANCE.getShowDeletedMessages().setConfigBool(v));
        check("deletedDim", R.string.DeletedDimTitle, R.string.DeletedDimInfo,
                () -> NekoConfig.deletedDim, v -> {
                    NekoConfig.deletedDim = v;
                    NekoConfig.putBoolean("deletedDim", v);
                });
        choice("deletedDimAlpha", R.string.DeletedDimStrength, () -> LocaleController.getString(DIM_NAMES[indexOf(DIM_VALUES, NekoConfig.deletedDimAlpha)]),
                () -> pick(R.string.DeletedDimStrength, DIM_NAMES, indexOf(DIM_VALUES, NekoConfig.deletedDimAlpha), i -> {
                    NekoConfig.deletedDimAlpha = DIM_VALUES[i];
                    NekoConfig.putInt("deletedDimAlpha", DIM_VALUES[i]);
                }));
        choice("deletedIconColor", R.string.DeletedIconColorTitle, () -> LocaleController.getString(ICON_COLOR_NAMES[indexOf(ICON_COLORS, NekoConfig.deletedIconColor)]),
                () -> pick(R.string.DeletedIconColorTitle, ICON_COLOR_NAMES, indexOf(ICON_COLORS, NekoConfig.deletedIconColor), i -> {
                    NekoConfig.deletedIconColor = ICON_COLORS[i];
                    NekoConfig.putInt("deletedIconColor", ICON_COLORS[i]);
                }));
        check("ParvaTypingMenu", R.string.ParvaTypingMenu, R.string.ParvaTypingMenuInfo,
                () -> NekoConfig.useChatAttachMediaMenu.Bool(), v -> NekoConfig.useChatAttachMediaMenu.setConfigBool(v));
        link("MessageHistory", R.string.MessageHistory, R.string.MessageHistoryInfo, () -> presentFragment(new xyz.nextalone.nagram.history.MessageHistoryActivity()));
        check("AllowMediaInChatPreview", R.string.AllowMediaInChatPreview, R.string.AllowMediaInChatPreviewNotice,
                () -> NaConfig.INSTANCE.getAllowMediaInChatPreview().Bool(), v -> NaConfig.INSTANCE.getAllowMediaInChatPreview().setConfigBool(v));
        check("DontSendGreetingSticker", R.string.DontSendGreetingSticker, R.string.DontSendGreetingStickerInfo,
                () -> NekoConfig.dontSendGreetingSticker.Bool(), v -> NekoConfig.dontSendGreetingSticker.setConfigBool(v));
        check("inAppPdfViewer", R.string.PdfViewerSetting, R.string.PdfViewerSettingInfo,
                () -> NekoConfig.inAppPdfViewer, v -> {
                    NekoConfig.inAppPdfViewer = v;
                    NekoConfig.putBoolean("inAppPdfViewer", v);
                });
        check("menuHoldAndDrag", R.string.MenuHoldAndDrag, R.string.MenuHoldAndDragInfo,
                () -> NekoConfig.menuHoldAndDrag, v -> {
                    NekoConfig.menuHoldAndDrag = v;
                    NekoConfig.putBoolean("menuHoldAndDrag", v);
                });
        check("musicLyrics", R.string.LyricsSetting, R.string.LyricsSettingInfo,
                () -> NekoConfig.musicLyrics, v -> {
                    NekoConfig.musicLyrics = v;
                    NekoConfig.putBoolean("musicLyrics", v);
                });
        link("hiddenStickers", R.string.HiddenStickersTitle, R.string.HiddenStickersInfo, () -> presentFragment(new HiddenStickersActivity()));
        shadow();

        header(R.string.ParvaTranslateHeader);
        check("showTranslate", R.string.ParvaTranslateEnable, R.string.ParvaTranslateEnableInfo,
                () -> NekoConfig.showTranslate.Bool(), v -> NekoConfig.showTranslate.setConfigBool(v));
        choice("translateTarget", R.string.ParvaTranslateTarget, () -> targetName(NekoConfig.translateToLang.String()),
                () -> {
                    final String[] targets = ParvaTranslate.TARGETS;
                    final CharSequence[] names = new CharSequence[targets.length];
                    int selected = -1;
                    for (int i = 0; i < targets.length; i++) {
                        names[i] = targetName(targets[i]);
                        if (targets[i].equals(NekoConfig.translateToLang.String() == null ? "" : NekoConfig.translateToLang.String())) {
                            selected = i;
                        }
                    }
                    pickText(R.string.ParvaTranslateTarget, names, selected, i -> NekoConfig.translateToLang.setConfigString(targets[i]));
                });
        choice("translationProvider", R.string.ParvaTranslateProvider, () -> providerName(NekoConfig.translationProvider.Int()),
                () -> {
                    final int[] providers = ParvaTranslate.PROVIDERS;
                    final CharSequence[] names = new CharSequence[providers.length];
                    int selected = -1;
                    for (int i = 0; i < providers.length; i++) {
                        names[i] = providerName(providers[i]);
                        if (providers[i] == NekoConfig.translationProvider.Int()) {
                            selected = i;
                        }
                    }
                    pickText(R.string.ParvaTranslateProvider, names, selected, i -> NekoConfig.translationProvider.setConfigInt(providers[i]));
                });
        info(R.string.ParvaTranslateServiceNote);

        header(R.string.ParvaChatListHeader);
        choice("avatarTap", R.string.AvatarTapTitle, () -> LocaleController.getString(AVATAR_TAP_NAMES[clamp(NekoConfig.avatarTapAction, AVATAR_TAP_NAMES.length)]),
                () -> pick(R.string.AvatarTapTitle, AVATAR_TAP_NAMES, NekoConfig.avatarTapAction, i -> {
                    NekoConfig.avatarTapAction = i;
                    NekoConfig.putInt("avatarTapAction", i);
                }));
        choice("TabTitleType", R.string.TabStyleTitle, () -> LocaleController.getString(TAB_STYLE_NAMES[clamp(NekoConfig.tabsTitleType.Int(), TAB_STYLE_NAMES.length)]),
                () -> pick(R.string.TabStyleTitle, TAB_STYLE_NAMES, NekoConfig.tabsTitleType.Int(), i -> {
                    NekoConfig.tabsTitleType.setConfigInt(i);
                    getNotificationCenter().postNotificationName(NotificationCenter.dialogFiltersUpdated);
                }));
        check("HideAllTab", R.string.ShowAllChatsTabSetting, R.string.ShowAllChatsTabSettingInfo,
                () -> !NekoConfig.hideAllTab.Bool(), v -> {
                    NekoConfig.hideAllTab.setConfigBool(!v);
                    getNotificationCenter().postNotificationName(NotificationCenter.dialogFiltersUpdated);
                });
        check("archiveHidesInFolders", R.string.ArchiveHidesInFolders, R.string.ArchiveHidesInFoldersInfo,
                () -> NekoConfig.archiveHidesInFolders, v -> {
                    NekoConfig.archiveHidesInFolders = v;
                    NekoConfig.putBoolean("archiveHidesInFolders", v);
                    getMessagesController().sortDialogs(null);
                    getMessagesStorage().recalcFolderUnreadCounters();
                    getNotificationCenter().postNotificationName(NotificationCenter.dialogsNeedReload);
                    getNotificationCenter().postNotificationName(NotificationCenter.dialogFiltersUpdated);
                });
        check("OpenArchiveOnPull", R.string.OpenArchiveOnPull, R.string.OpenArchiveOnPullInfo,
                () -> NekoConfig.openArchiveOnPull.Bool(), v -> {
                    NekoConfig.openArchiveOnPull.setConfigBool(v);
                    // Pulling opens the archive only while it is hidden above the list.
                    if (v && !SharedConfig.archiveHidden) {
                        SharedConfig.toggleArchiveHidden();
                        getNotificationCenter().postNotificationName(NotificationCenter.dialogsNeedReload);
                    }
                });
        shadow();

        header(R.string.ParvaAppearanceHeader);
        choice("avatarShape", R.string.AvatarShapeTitle, () -> LocaleController.getString(ROUNDNESS_NAMES[roundnessIndex()]),
                () -> pick(R.string.AvatarShapeTitle, ROUNDNESS_NAMES, roundnessIndex(), i -> {
                    NekoConfig.avatarRoundness = ROUNDNESS_VALUES[i];
                    NekoConfig.putInt("avatarRoundness", ROUNDNESS_VALUES[i]);
                    if (parentLayout != null) {
                        parentLayout.rebuildAllFragmentViews(false, false);
                    }
                }));
        link("bubbleCorners", R.string.BubbleCornersTitle, R.string.BubbleCornersInfo, () -> presentFragment(new ThemeActivity(ThemeActivity.THEME_TYPE_BASIC)));
        check("bubbleSmoothCorners", R.string.BubbleSmoothCorners, R.string.BubbleSmoothCornersInfo,
                () -> NekoConfig.bubbleSmoothCorners, v -> {
                    NekoConfig.bubbleSmoothCorners = v;
                    NekoConfig.putBoolean("bubbleSmoothCorners", v);
                    if (parentLayout != null) {
                        parentLayout.rebuildAllFragmentViews(false, false);
                    }
                });
        link("font", R.string.CustomFontTitle, R.string.CustomFontRowInfo, () -> presentFragment(new xyz.nextalone.nagram.font.FontSettingsActivity()));
        check("keepScreenOn", R.string.KeepScreenOn, R.string.KeepScreenOnInfo,
                () -> NekoConfig.keepScreenOn, v -> {
                    NekoConfig.keepScreenOn = v;
                    NekoConfig.putBoolean("keepScreenOn", v);
                    tw.nekomimi.nekogram.helpers.KeepScreenOn.apply(getParentActivity(), v);
                });
        shadow();

        header(R.string.ParvaProfilesHeader);
        check("ShowIdAndDc", R.string.ShowIdAndDc, R.string.ShowIdAndDcInfo,
                () -> NekoConfig.showIdAndDc.Bool(), v -> NekoConfig.showIdAndDc.setConfigBool(v));
        check("localLastSeen", R.string.LocalLastSeen, R.string.LocalLastSeenInfo,
                tw.nekomimi.nekogram.helpers.LocalLastSeen::isEnabled, tw.nekomimi.nekogram.helpers.LocalLastSeen::setEnabled);
        shadow();
    }

    private static int clamp(int i, int n) {
        return i < 0 || i >= n ? 0 : i;
    }

    private static int indexOf(int[] values, int value) {
        for (int i = 0; i < values.length; i++) {
            if (values[i] == value) {
                return i;
            }
        }
        return 1 < values.length && values[0] == 0 ? 0 : Math.min(1, values.length - 1);
    }

    private static int roundnessIndex() {
        for (int i = 0; i < ROUNDNESS_VALUES.length; i++) {
            if (NekoConfig.avatarRoundness >= ROUNDNESS_VALUES[i]) {
                return i;
            }
        }
        return ROUNDNESS_VALUES.length - 1;
    }

    interface IntSetter {
        void set(int value);
    }

    private static CharSequence targetName(String code) {
        if (ParvaTranslate.isBlank(code)) {
            return LocaleController.getString(R.string.ParvaTranslateAppLanguage);
        }
        final java.util.Locale current = LocaleController.getInstance().getCurrentLocale();
        return new java.util.Locale(code).getDisplayLanguage(current != null ? current : java.util.Locale.getDefault());
    }

    private static CharSequence providerName(int provider) {
        switch (provider) {
            case 1:
                return LocaleController.getString(R.string.ProviderGoogleTranslate);
            case 5:
                return LocaleController.getString(R.string.ProviderMicrosoftTranslator);
            default:
                return "#" + provider;
        }
    }

    private void pickText(int title, CharSequence[] names, int selected, IntSetter setter) {
        if (getParentActivity() == null) {
            return;
        }
        final CharSequence[] items = new CharSequence[names.length];
        for (int i = 0; i < names.length; i++) {
            items[i] = (i == selected ? "✓ " : "") + names[i];
        }
        showDialog(new AlertDialog.Builder(getParentActivity())
                .setTitle(LocaleController.getString(title))
                .setItems(items, (d, which) -> {
                    setter.set(which);
                    refresh();
                })
                .create());
    }

    private void pick(int title, int[] names, int selected, IntSetter setter) {
        if (getParentActivity() == null) {
            return;
        }
        final CharSequence[] items = new CharSequence[names.length];
        for (int i = 0; i < names.length; i++) {
            items[i] = (i == selected ? "✓ " : "") + LocaleController.getString(names[i]);
        }
        showDialog(new AlertDialog.Builder(getParentActivity())
                .setTitle(LocaleController.getString(title))
                .setItems(items, (d, which) -> {
                    setter.set(which);
                    refresh();
                })
                .create());
    }
}
