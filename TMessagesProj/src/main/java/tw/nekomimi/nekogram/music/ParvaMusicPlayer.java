package tw.nekomimi.nekogram.music;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.audioinfo.AudioInfo;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBarMenuSubItem;
import org.telegram.ui.ActionBar.ActionBarPopupWindow;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.AudioPlayerAlert;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.LaunchActivity;

import java.io.File;
import java.util.ArrayList;
import java.util.Locale;

import tw.nekomimi.nekogram.NekoConfig;
import tw.nekomimi.nekogram.helpers.MusicBubbleState;
import tw.nekomimi.nekogram.helpers.MusicTransferInfo;

/**
 * [Parva] The redesigned music player from the approved design: the background takes its colour from the cover,
 * a large cover, a thick seek bar that also shows how much of the file is downloaded, big controls, speed, sleep
 * timer and "go to message", and the play queue below with its state per track and filters.
 *
 * <p>Why a new sheet rather than restyling {@link AudioPlayerAlert}: the "Telegram's default music view" option
 * must give back Telegram's player unchanged, and its layout (queue on top, player at the bottom) is the opposite
 * of this one. Everything that plays, seeks, loads or opens a chat calls the same MediaController, FileLoader and
 * ChatActivity paths Telegram's player calls; features this sheet does not have (lyrics, saving to the profile,
 * forwarding, casting, search) stay one tap away in Telegram's player from the menu.
 */
public class ParvaMusicPlayer extends BottomSheet implements NotificationCenter.NotificationCenterDelegate {

    /** The player to open: Telegram's when the user chose it or when the playing item is not music. */
    public static BottomSheet create(Context context, Theme.ResourcesProvider resourcesProvider) {
        final MessageObject playing = MediaController.getInstance().getPlayingMessageObject();
        if (!NekoConfig.parvaRedesign() || playing == null || !playing.isMusic() || !(context instanceof LaunchActivity)) {
            return new AudioPlayerAlert(context, resourcesProvider);
        }
        return new ParvaMusicPlayer(context, resourcesProvider);
    }

    private static final int[][] COVERS = {
            {0xffffb36b, 0xffe2456f, 0xff5a1f6b}, {0xff7ef0d0, 0xff2a8bd6, 0xff1a2a6b}, {0xfff7e27a, 0xff6bbf59, 0xff1d4d3a},
            {0xffc3a6ff, 0xff6a4bd8, 0xff22164d}, {0xffff8a8a, 0xffb33a3a, 0xff3b1111}, {0xff9be7ff, 0xff3b7dd8, 0xff121f45}};
    private static final int BASE = 0xff0d1119;
    private static final int ACCENT = 0xff5eb5f7;
    private static final int ACCENT_TEXT = 0xff8fd0ff;
    private static final int WARN = 0xffffb547;
    private static final int OK = 0xff4cd07d;
    private static final int SUB = 0xff8a9bb0;
    private static final float[] SPEEDS = {1f, 1.25f, 1.5f, 1.75f, 2f, 0.75f};

    private final int currentAccount;
    private final LaunchActivity parentActivity;
    private final FrameLayout content;
    private final TextView fromView;
    private final TextView chatView;
    private final BackupImageView coverView;
    private final TextView titleView;
    private final TextView authorView;
    private final TextView savedView;
    private final SeekView seekView;
    private final TextView timeView;
    private final TextView remainView;
    private final TextView transferView;
    private final IconButton shuffleButton, prevButton, playButton, nextButton, repeatButton;
    private final TextView speedPill, timerPill, goPill;
    private final QueuePanel queue;

    private MessageObject currentMessage;
    private int coverColor;
    private int shownColor;
    private ValueAnimator colorAnimator;
    private long lastTransferUpdate;
    private final MusicTransferInfo.SpeedMeter speedMeter = new MusicTransferInfo.SpeedMeter();

    @SuppressLint("ClickableViewAccessibility")
    private ParvaMusicPlayer(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context, true, resourcesProvider);
        parentActivity = (LaunchActivity) context;
        final MessageObject playing = MediaController.getInstance().getPlayingMessageObject();
        currentAccount = playing != null ? playing.currentAccount : UserConfig.selectedAccount;
        fixNavigationBar(BASE);
        setApplyTopPadding(false);
        setApplyBottomPadding(false);

        content = new FrameLayout(context) {
            private final Paint background = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF rect = new RectF();
            private int shaderColor = 1;
            private int shaderHeight;

            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                final int height = MeasureSpec.getSize(heightMeasureSpec);
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
            }

            @Override
            protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
                super.onLayout(changed, left, top, right, bottom);
                if (queue != null) {
                    layoutChildren(right - left - getPaddingLeft() - getPaddingRight(), bottom - top);
                }
            }

            @Override
            protected void onDraw(Canvas canvas) {
                final int w = getMeasuredWidth(), h = getMeasuredHeight();
                if (shaderColor != shownColor || shaderHeight != h) {
                    shaderColor = shownColor;
                    shaderHeight = h;
                    final int top = ColorUtils.blendARGB(shownColor, 0xff000000, 0.72f);
                    background.setShader(new LinearGradient(0, 0, 0, h, new int[]{top, ColorUtils.blendARGB(top, BASE, 0.6f), BASE},
                            new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
                    glow.setShader(new RadialGradient(w / 2f, h * 0.2f, Math.max(w, 1) * 0.75f,
                            new int[]{ColorUtils.setAlphaComponent(shownColor, 0x8c), ColorUtils.setAlphaComponent(shownColor, 0)},
                            null, Shader.TileMode.CLAMP));
                }
                rect.set(0, 0, w, h + dp(28));
                canvas.drawRoundRect(rect, dp(20), dp(20), background);
                canvas.drawRoundRect(rect, dp(20), dp(20), glow);
            }
        };
        content.setWillNotDraw(false);
        containerView = content;
        containerView.setPadding(backgroundPaddingLeft, 0, backgroundPaddingLeft, 0);
        // The queue list must not drag the whole player: its nested scroll would otherwise reach the
        // sheet when the list is at its top. Dragging down there closes only the queue (QueuePanel).
        setAllowNestedScroll(false);

        // top bar: close, "playing from", menu
        final FrameLayout top = new FrameLayout(context);
        final ImageView close = new ImageView(context);
        close.setImageResource(R.drawable.arrow_more);
        close.setColorFilter(0xffffffff);
        close.setScaleType(ImageView.ScaleType.CENTER);
        close.setBackground(Theme.createSelectorDrawable(0x22ffffff, 1, dp(20)));
        close.setOnClickListener(v -> dismiss());
        close.setContentDescription(LocaleController.getString(R.string.Close));
        top.addView(close, LayoutHelper.createFrame(44, 44, Gravity.CENTER_VERTICAL | Gravity.LEFT, 6, 0, 0, 0));
        final LinearLayout titles = new LinearLayout(context);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setGravity(Gravity.CENTER);
        fromView = text(context, 12, 0xa6ffffff, false);
        fromView.setText(LocaleController.getString(R.string.ParvaPlayerPlayingFrom));
        chatView = text(context, 14.5f, 0xffffffff, true);
        titles.addView(fromView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));
        titles.addView(chatView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));
        top.addView(titles, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 56, 0, 56, 0));
        final ImageView menu = new ImageView(context);
        menu.setImageResource(R.drawable.ic_ab_other);
        menu.setColorFilter(0xffffffff);
        menu.setScaleType(ImageView.ScaleType.CENTER);
        menu.setBackground(Theme.createSelectorDrawable(0x22ffffff, 1, dp(20)));
        menu.setOnClickListener(this::showMenu);
        menu.setContentDescription(LocaleController.getString(R.string.AccDescrMoreOptions));
        top.addView(menu, LayoutHelper.createFrame(44, 44, Gravity.CENTER_VERTICAL | Gravity.RIGHT, 0, 0, 6, 0));
        content.addView(top, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 56, Gravity.TOP, 0, 8, 0, 0));

        // cover
        coverView = new BackupImageView(context) {
            private final Paint placeholder = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF rect = new RectF();
            private int placeholderFor = -1;

            @Override
            protected void onDraw(Canvas canvas) {
                final int index = currentMessage != null && currentMessage.getDocument() != null
                        ? (int) (Math.abs(currentMessage.getDocument().id) % COVERS.length) : 0;
                if (placeholderFor != index || placeholder.getShader() == null) {
                    placeholderFor = index;
                    placeholder.setShader(new RadialGradient(getWidth() * 0.3f, getHeight() * 0.28f, Math.max(1, getWidth()) * 1.1f,
                            COVERS[index], new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
                }
                rect.set(0, 0, getWidth(), getHeight());
                canvas.drawRoundRect(rect, dp(28), dp(28), placeholder);
                super.onDraw(canvas);
            }
        };
        coverView.setRoundRadius(dp(28));
        coverView.getImageReceiver().setDelegate((imageReceiver, set, thumb, memCache) -> {
            final Bitmap bitmap = imageReceiver.getBitmap();
            if (set && bitmap != null && !bitmap.isRecycled()) {
                setCoverColor(AndroidUtilities.calcBitmapColor(bitmap));
            }
        });
        content.addView(coverView);

        // title, author, saved
        titleView = text(context, 21, 0xffffffff, true);
        authorView = text(context, 14.5f, 0xb3ffffff, false);
        savedView = text(context, 12, OK, true);
        savedView.setText("✓ " + LocaleController.getString(R.string.ParvaPlayerSaved));
        savedView.setPadding(dp(10), dp(4), dp(10), dp(4));
        savedView.setBackground(pill(ColorUtils.setAlphaComponent(OK, 0x1f)));
        content.addView(titleView);
        content.addView(authorView);
        content.addView(savedView);

        // seek bar and times
        seekView = new SeekView(context);
        content.addView(seekView);
        timeView = text(context, 12, 0xa6ffffff, false);
        remainView = text(context, 12, 0xa6ffffff, false);
        transferView = text(context, 12, ACCENT_TEXT, false);
        transferView.setGravity(Gravity.CENTER);
        content.addView(timeView);
        content.addView(remainView);
        content.addView(transferView);

        // controls
        shuffleButton = new IconButton(context, IconButton.SHUFFLE);
        prevButton = new IconButton(context, IconButton.PREV);
        playButton = new IconButton(context, IconButton.PLAY);
        nextButton = new IconButton(context, IconButton.NEXT);
        repeatButton = new IconButton(context, IconButton.REPEAT);
        shuffleButton.setOnClickListener(v -> {
            MediaController.getInstance().setPlaybackOrderType(SharedConfig.shuffleMusic ? 0 : 2);
            updateControls();
            updateQueue();
        });
        prevButton.setOnClickListener(v -> MediaController.getInstance().playPreviousMessage());
        nextButton.setOnClickListener(v -> MediaController.getInstance().playNextMessage());
        playButton.setOnClickListener(v -> {
            final MessageObject message = MediaController.getInstance().getPlayingMessageObject();
            if (message == null) return;
            if (MediaController.getInstance().isMessagePaused()) {
                MediaController.getInstance().playMessage(message);
            } else {
                MediaController.getInstance().pauseMessage(message);
            }
        });
        repeatButton.setOnClickListener(v -> {
            SharedConfig.setRepeatMode(SharedConfig.repeatMode == 0 ? 1 : SharedConfig.repeatMode == 1 ? 2 : 0);
            updateControls();
        });
        for (IconButton b : new IconButton[]{shuffleButton, prevButton, playButton, nextButton, repeatButton}) {
            content.addView(b);
        }

        // pills: speed, sleep timer, go to message
        speedPill = pillText(context);
        speedPill.setOnClickListener(v -> {
            final float current = MediaController.getInstance().getPlaybackSpeed(true);
            int index = 0;
            for (int i = 0; i < SPEEDS.length; i++) {
                if (Math.abs(SPEEDS[i] - current) < 0.01f) index = (i + 1) % SPEEDS.length;
            }
            MediaController.getInstance().setPlaybackSpeed(true, SPEEDS[index]);
            updateControls();
        });
        speedPill.setOnLongClickListener(v -> {
            MediaController.getInstance().setPlaybackSpeed(true, 1f);
            updateControls();
            return true;
        });
        timerPill = pillText(context);
        timerPill.setOnClickListener(this::showSleepTimer);
        goPill = pillText(context);
        goPill.setText(LocaleController.getString(R.string.ParvaPlayerGoToMessage));
        setIcon(speedPill, R.drawable.msg_speed, 0xfff1e6ef);
        setIcon(timerPill, R.drawable.msg_timer, 0xfff1e6ef);
        setIcon(goPill, R.drawable.msg_message, 0xfff1e6ef);
        goPill.setOnClickListener(v -> goToMessage());
        content.addView(speedPill);
        content.addView(timerPill);
        content.addView(goPill);

        queue = new QueuePanel(context);
        content.addView(queue);

        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.messagePlayingDidReset);
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.messagePlayingDidStart);
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.fileLoaded);
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.fileLoadProgressChanged);
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.fileLoadFailed);
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.musicDidLoad);
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.moreMusicDidLoad);
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.messagePlayingSpeedChanged);

        updateAll();
    }

    // ---------------------------------------------------------------------------------------------------------- layout

    /** Positions every part for the sheet's height: the queue gets what the player does not use. */
    private void layoutChildren(int width, int height) {
        final int side = dp(26);
        final int topBar = dp(8 + 56);
        final int queueMin = dp(190);
        // fixed parts below the cover: title 62, seek 30, times 22, controls 84, pills 44, gaps
        final int fixed = dp(62 + 30 + 22 + 84 + 44 + 24);
        int coverSize = Math.min(Math.min(dp(230), width - dp(120)), height - topBar - fixed - queueMin);
        coverSize = Math.max(dp(96), coverSize);
        int y = topBar + dp(6);
        place(coverView, (width - coverSize) / 2, y, coverSize, coverSize);
        y += coverSize + dp(16);
        place(titleView, side, y, width - side * 2 - dp(110), dp(30));
        place(authorView, side, y + dp(30), width - side * 2 - dp(110), dp(22));
        measureWrap(savedView);
        place(savedView, width - side - savedView.getMeasuredWidth(), y + dp(12), savedView.getMeasuredWidth(), savedView.getMeasuredHeight());
        y += dp(62);
        place(seekView, side - dp(10), y, width - side * 2 + dp(20), dp(30));
        y += dp(30);
        place(timeView, side, y, dp(70), dp(20));
        remainView.setGravity(Gravity.RIGHT);
        place(remainView, width - side - dp(70), y, dp(70), dp(20));
        place(transferView, side + dp(64), y, width - side * 2 - dp(128), dp(20));
        y += dp(22);
        final int controls = dp(84);
        final int big = dp(72), small = dp(48);
        final int span = width - dp(30) * 2;
        final int[] centers = {dp(30) + small / 2, dp(30) + span / 4 + dp(4), width / 2, width - dp(30) - span / 4 - dp(4), width - dp(30) - small / 2};
        final IconButton[] buttons = {shuffleButton, prevButton, playButton, nextButton, repeatButton};
        for (int i = 0; i < buttons.length; i++) {
            final int s = i == 2 ? big : small;
            place(buttons[i], centers[i] - s / 2, y + (controls - s) / 2, s, s);
        }
        y += controls;
        measureWrap(speedPill);
        measureWrap(timerPill);
        measureWrap(goPill);
        final int gap = dp(8);
        final int total = speedPill.getMeasuredWidth() + timerPill.getMeasuredWidth() + goPill.getMeasuredWidth() + gap * 2;
        int x = Math.max(dp(8), (width - total) / 2);
        final TextView[] pills = LocaleController.isRTL ? new TextView[]{goPill, timerPill, speedPill} : new TextView[]{speedPill, timerPill, goPill};
        for (TextView pill : pills) {
            place(pill, x, y + dp(4), pill.getMeasuredWidth(), pill.getMeasuredHeight());
            x += pill.getMeasuredWidth() + gap;
        }
        y += dp(44 + 10);
        queue.setCollapsedTop(y, topBar);
        place(queue, 0, topBar, width, height - topBar);
    }

    private static void measureWrap(View view) {
        view.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
    }

    /** Measures and lays out one child exactly; x is from the content's left padding. */
    private void place(View view, int x, int y, int w, int h) {
        x += content.getPaddingLeft();
        view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        view.layout(x, y, x + w, y + h);
    }

    // --------------------------------------------------------------------------------------------------------- updates

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.messagePlayingDidStart || id == NotificationCenter.messagePlayingPlayStateChanged || id == NotificationCenter.messagePlayingDidReset) {
            if (id == NotificationCenter.messagePlayingDidReset && MediaController.getInstance().getPlayingMessageObject() == null) {
                dismiss();
                return;
            }
            updateAll();
        } else if (id == NotificationCenter.messagePlayingProgressDidChanged) {
            updateProgress();
        } else if (id == NotificationCenter.messagePlayingSpeedChanged) {
            updateControls();
        } else if (id == NotificationCenter.fileLoadProgressChanged) {
            final String name = (String) args[0];
            if (currentMessage != null && name.equals(currentMessage.getFileName())) {
                speedMeter.update(name, (Long) args[1], SystemClock.elapsedRealtime());
                final long now = SystemClock.elapsedRealtime();
                if (now - lastTransferUpdate > 400) {
                    lastTransferUpdate = now;
                    updateTransfer();
                }
            }
            queue.onFileProgress(name);
        } else if (id == NotificationCenter.fileLoaded || id == NotificationCenter.fileLoadFailed) {
            final String name = (String) args[0];
            if (currentMessage != null && name.equals(currentMessage.getFileName())) {
                updateTransfer();
            }
            queue.onFileProgress(name);
        } else if (id == NotificationCenter.musicDidLoad || id == NotificationCenter.moreMusicDidLoad) {
            queue.update();
        }
    }

    private void updateAll() {
        final MessageObject message = MediaController.getInstance().getPlayingMessageObject();
        final boolean changed = message != currentMessage;
        currentMessage = message;
        if (message == null) return;
        titleView.setText(message.getMusicTitle());
        authorView.setText(message.getMusicAuthor());
        chatView.setText(chatName(message));
        if (changed) {
            updateCover(message);
            speedMeter.update(null, 0, SystemClock.elapsedRealtime());
        }
        updateControls();
        updateProgress();
        updateTransfer();
        queue.update();
    }

    private String chatName(MessageObject message) {
        final long did = message.getDialogId();
        if (DialogObject.isUserDialog(did)) {
            final TLRPC.User user = MessagesController.getInstance(currentAccount).getUser(did);
            return user != null ? UserObject.getUserName(user) : "";
        }
        final TLRPC.Chat chat = MessagesController.getInstance(currentAccount).getChat(-did);
        return chat != null ? chat.title : "";
    }

    private void updateCover(MessageObject message) {
        final int index = message.getDocument() != null ? (int) (Math.abs(message.getDocument().id) % COVERS.length) : 0;
        setCoverColor(COVERS[index][1]);
        final AudioInfo audioInfo = MediaController.getInstance().getAudioInfo();
        if (audioInfo != null && audioInfo.getCover() != null) {
            coverView.setImageBitmap(audioInfo.getCover());
            setCoverColor(AndroidUtilities.calcBitmapColor(audioInfo.getCover()));
            return;
        }
        final TLRPC.Document document = message.getDocument();
        TLRPC.PhotoSize thumb = document != null ? FileLoader.getClosestPhotoSizeWithSize(document.thumbs, 360) : null;
        if (!(thumb instanceof TLRPC.TL_photoSize) && !(thumb instanceof TLRPC.TL_photoSizeProgressive)) {
            thumb = null;
        }
        final ImageLocation thumbLocation = thumb != null ? ImageLocation.getForDocument(thumb, document)
                : message.getArtworkUrl(true) != null ? ImageLocation.getForPath(message.getArtworkUrl(true)) : null;
        final String artworkUrl = message.getArtworkUrl(false);
        if (!TextUtils.isEmpty(artworkUrl)) {
            coverView.setImage(ImageLocation.getForPath(artworkUrl), null, thumbLocation, null, null, 0, 1, message);
        } else if (thumbLocation != null) {
            coverView.setImage(null, null, thumbLocation, null, null, 0, 1, message);
        } else {
            coverView.setImageDrawable(null);
        }
    }

    private void setCoverColor(int color) {
        // keep the tint readable: not too dark, not washed out
        final float[] hsl = new float[3];
        ColorUtils.colorToHSL(color, hsl);
        hsl[1] = Math.max(hsl[1], 0.35f);
        hsl[2] = Math.min(Math.max(hsl[2], 0.38f), 0.6f);
        final int target = ColorUtils.HSLToColor(hsl);
        if (target == coverColor) return;
        coverColor = target;
        if (colorAnimator != null) colorAnimator.cancel();
        final int from = shownColor == 0 ? target : shownColor;
        colorAnimator = ValueAnimator.ofFloat(0, 1);
        colorAnimator.addUpdateListener(a -> {
            shownColor = ColorUtils.blendARGB(from, target, (float) a.getAnimatedValue());
            seekView.setColor(shownColor);
            playButton.setGlow(shownColor);
            content.invalidate();
        });
        colorAnimator.setDuration(350);
        colorAnimator.start();
    }

    /** For listeners created in the constructor before {@link #queue} is assigned (javac definite assignment). */
    private void updateQueue() {
        if (queue != null) queue.update();
    }

    private void updateControls() {
        final boolean paused = MediaController.getInstance().isMessagePaused();
        playButton.setIcon(paused ? IconButton.PLAY : IconButton.PAUSE);
        playButton.setContentDescription(LocaleController.getString(paused ? R.string.AccActionPlay : R.string.AccActionPause));
        shuffleButton.setActive(SharedConfig.shuffleMusic);
        repeatButton.setIcon(SharedConfig.repeatMode == 2 ? IconButton.REPEAT_ONE : IconButton.REPEAT);
        repeatButton.setActive(SharedConfig.repeatMode != 0);
        final float speed = MediaController.getInstance().getPlaybackSpeed(true);
        speedPill.setText(LocaleController.formatString(R.string.ParvaPlayerSpeed, String.format(Locale.US, "%s×", trim(speed))));
        final long left = SleepTimer.remainingMinutes();
        final boolean atEnd = SleepTimer.atEndOfTrack();
        timerPill.setText((atEnd ? LocaleController.getString(R.string.ParvaPlayerSleepAtEnd)
                : left > 0 ? LocaleController.formatString(R.string.ParvaPlayerSleepIn, (int) left) : LocaleController.getString(R.string.ParvaPlayerSleepTimer)));
        final int timerColor = atEnd || left > 0 ? ACCENT_TEXT : 0xfff1e6ef;
        timerPill.setTextColor(timerColor);
        setIcon(timerPill, R.drawable.msg_timer, timerColor);
    }

    private static String trim(float speed) {
        final String s = String.format(Locale.US, "%.2f", speed);
        return s.replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    private void updateProgress() {
        final MessageObject message = currentMessage;
        if (message == null) return;
        final double duration = message.getDuration();
        if (!seekView.dragging) {
            seekView.setProgress(message.audioProgress);
        }
        final int position = (int) (seekView.dragging ? seekView.progress * duration : message.audioProgressSec);
        timeView.setText(AndroidUtilities.formatShortDuration(position));
        remainView.setText("-" + AndroidUtilities.formatShortDuration((int) Math.max(0, duration - position)));
    }

    private void updateTransfer() {
        final MessageObject message = currentMessage;
        if (message == null) return;
        final boolean saved = isSaved(currentAccount, message);
        savedView.setVisibility(saved ? View.VISIBLE : View.GONE);
        if (saved) {
            seekView.setBuffered(0);
            transferView.setText("");
            return;
        }
        final String name = message.getFileName();
        final long[] sizes = ImageLoader.getInstance().getFileProgressSizes(name);
        final boolean loading = FileLoader.getInstance(currentAccount).isLoadingFile(name);
        final long total = sizes != null && sizes[1] > 0 ? sizes[1] : message.getSize();
        final long done = sizes != null ? sizes[0] : message.loadedFileSize;
        final float fraction = MusicBubbleState.fraction(done, total);
        seekView.setBuffered(Math.max(fraction, message.bufferedProgress));
        if (loading && total > 0) {
            final String speed = MusicTransferInfo.speed(speedMeter.current(SystemClock.elapsedRealtime()));
            transferView.setTextColor(ACCENT_TEXT);
            transferView.setText(LocaleController.formatString(R.string.ParvaPlayerDownloadAmount, MusicTransferInfo.percent(done, total) + "%",
                    MusicTransferInfo.size(done), MusicTransferInfo.size(total)) + (speed.isEmpty() ? "" : " · " + speed));
        } else if (done > 0 && total > 0 && done < total) {
            transferView.setTextColor(WARN);
            transferView.setText(LocaleController.formatString(R.string.ParvaMusicStateStopped, MusicTransferInfo.percent(done, total) + "%"));
        } else {
            transferView.setText("");
        }
    }

    static boolean isSaved(int account, MessageObject message) {
        if (!TextUtils.isEmpty(message.messageOwner.attachPath) && new File(message.messageOwner.attachPath).exists()) {
            return true;
        }
        final File file = FileLoader.getInstance(account).getPathToMessage(message.messageOwner);
        return file != null && file.exists() && file.length() > 0;
    }

    private void goToMessage() {
        goToMessage(MediaController.getInstance().getPlayingMessageObject());
    }

    private void goToMessage(MessageObject message) {
        if (message == null || parentActivity == null) return;
        if (UserConfig.selectedAccount != currentAccount) {
            parentActivity.switchToAccount(currentAccount, true);
        }
        final Bundle args = new Bundle();
        long did = message.getDialogId();
        if (DialogObject.isEncryptedDialog(did)) {
            args.putInt("enc_id", DialogObject.getEncryptedChatId(did));
        } else if (DialogObject.isUserDialog(did)) {
            args.putLong("user_id", did);
        } else {
            final TLRPC.Chat chat = MessagesController.getInstance(currentAccount).getChat(-did);
            if (chat != null && chat.migrated_to != null) {
                args.putLong("migrated_to", did);
                did = -chat.migrated_to.channel_id;
            }
            args.putLong("chat_id", -did);
        }
        args.putInt("message_id", message.getId());
        NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.closeChats);
        parentActivity.presentFragment(new ChatActivity(args), false, false);
        dismiss();
    }

    private void showMenu(View anchor) {
        final ItemOptions options = ItemOptions.makeOptions(content, anchor);
        options.add(R.drawable.msg_message, LocaleController.getString(R.string.ParvaPlayerGoToMessage), this::goToMessage);
        final int missing = queue.notDownloaded().size();
        if (missing > 0) {
            options.add(R.drawable.msg_download, LocaleController.formatString(R.string.ParvaMusicDownloadQueue, missing), queue::downloadAll);
        }
        options.add(R.drawable.msg_photo_settings, LocaleController.getString(R.string.ParvaPlayerClassic), () -> {
            dismiss();
            AndroidUtilities.runOnUIThread(() -> new AudioPlayerAlert(parentActivity, resourcesProvider).show(), 220);
        });
        options.setDrawScrim(false);
        options.show();
    }

    /** Forwarding and saving are offered only where Telegram allows them (no protected content). */
    static boolean canShare(int account, MessageObject message) {
        if (message == null || message.messageOwner == null) return false;
        final long did = message.getDialogId();
        if (DialogObject.isEncryptedDialog(did)) return false;
        final MessagesController controller = MessagesController.getInstance(account);
        // the same rule as the chat's own message menu (ChatActivity: noforwardsOverride)
        final boolean noforwards = message.messageOwner.noforwards
                || (did < 0 ? controller.isChatNoForwards(-did) : controller.isUserNoForwards(did));
        return !(noforwards && !tw.nekomimi.nekogram.NekoXConfig.disableFlagSecure && !xyz.nextalone.nagram.NaConfig.INSTANCE.getForceCopy().Bool());
    }

    /** Long press on a queue track: see it in the chat, forward it, save it to Music. */
    private void showTrackMenu(View anchor, MessageObject message) {
        if (message == null) return;
        final ItemOptions options = ItemOptions.makeOptions(content, anchor);
        options.add(R.drawable.msg_message, LocaleController.getString(R.string.ParvaPlayerShowInChat), () -> goToMessage(message));
        if (canShare(currentAccount, message)) {
            options.add(R.drawable.msg_forward, LocaleController.getString(R.string.Forward), () -> {
                final org.telegram.ui.Components.ShareAlert alert = org.telegram.ui.Components.ShareAlert.createShareAlert(getContext(), message, null, false, null, false);
                alert.show();
            });
            {
                // not downloaded yet: Telegram's saver downloads it first
                options.add(R.drawable.msg_download, LocaleController.getString(R.string.SaveToMusic), () -> {
                    final ArrayList<MessageObject> list = new ArrayList<>();
                    list.add(message);
                    MediaController.saveFilesFromMessages(parentActivity != null ? parentActivity : getContext(), org.telegram.messenger.AccountInstance.getInstance(currentAccount), list, count -> {
                        if (count > 0) {
                            org.telegram.ui.Components.BulletinFactory.of(content, resourcesProvider)
                                    .createDownloadBulletin(org.telegram.ui.Components.BulletinFactory.FileType.AUDIOS, count, resourcesProvider).show();
                        }
                    });
                });
            }
        }
        options.setDrawScrim(false);
        options.show();
    }

    private void showSleepTimer(View anchor) {
        final ItemOptions options = ItemOptions.makeOptions(content, anchor);
        for (int minutes : new int[]{15, 30, 45, 60, 90}) {
            options.add(R.drawable.msg_timer, LocaleController.formatString(R.string.ParvaPlayerMinutes, minutes), () -> {
                SleepTimer.start(minutes);
                updateControls();
            });
        }
        options.add(R.drawable.msg_timer, LocaleController.getString(R.string.ParvaPlayerSleepEndOfTrack), () -> {
            SleepTimer.startAtEndOfTrack();
            updateControls();
        });
        if (SleepTimer.remainingMinutes() > 0 || SleepTimer.atEndOfTrack()) {
            options.add(R.drawable.msg_cancel, LocaleController.getString(R.string.ParvaPlayerSleepOff), () -> {
                SleepTimer.cancel();
                updateControls();
            });
        }
        options.setDrawScrim(false);
        options.show();
    }

    @Override
    public void dismissInternal() {
        super.dismissInternal();
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.messagePlayingDidReset);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.messagePlayingDidStart);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.messagePlayingProgressDidChanged);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.fileLoaded);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.fileLoadProgressChanged);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.fileLoadFailed);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.musicDidLoad);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.moreMusicDidLoad);
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.messagePlayingSpeedChanged);
        if (colorAnimator != null) colorAnimator.cancel();
    }

    @Override
    protected boolean canDismissWithSwipe() {
        return !queue.expanded && !seekView.dragging;
    }

    // ------------------------------------------------------------------------------------------------------ small views

    private static TextView text(Context context, float sp, int color, boolean bold) {
        final TextView view = new TextView(context);
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, sp);
        view.setTextColor(color);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        if (bold) {
            view.setTypeface(AndroidUtilities.bold());
        } else {
            xyz.nextalone.nagram.font.CustomFonts.apply(view);
        }
        return view;
    }

    /**
     * A small tinted icon before the label. Real drawables instead of text glyphs such as ⏾: those
     * are missing from many fonts (Vazirmatn among them) and showed up as nothing.
     */
    static void setIcon(TextView view, int res, int color) {
        final android.graphics.drawable.Drawable icon = view.getContext().getResources().getDrawable(res).mutate();
        icon.setColorFilter(new android.graphics.PorterDuffColorFilter(color, android.graphics.PorterDuff.Mode.SRC_IN));
        icon.setBounds(0, 0, dp(16), dp(16));
        // the app runs with supportsRtl=false, so "start" would always be the left side
        if (LocaleController.isRTL) {
            view.setCompoundDrawables(null, null, icon, null);
        } else {
            view.setCompoundDrawables(icon, null, null, null);
        }
        view.setCompoundDrawablePadding(dp(5));
    }

    private static GradientDrawable pill(int color) {
        final GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(16));
        return d;
    }

    private static TextView pillText(Context context) {
        final TextView view = text(context, 12.5f, 0xfff1e6ef, false);
        view.setPadding(dp(12), dp(6), dp(12), dp(6));
        view.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(16), 0x1affffff, 0x33ffffff));
        view.setGravity(Gravity.CENTER);
        return view;
    }

    /** Thick seek bar: track, downloaded part, played part in the cover's colour, and a white thumb. */
    private class SeekView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        float progress, buffered;
        boolean dragging;
        private int color = ACCENT;
        private Shader shader;
        private int shaderWidth, shaderColor;

        SeekView(Context context) {
            super(context);
            setContentDescription(LocaleController.getString(R.string.AccDescrPlayerDuration));
        }

        void setColor(int value) {
            color = value;
            invalidate();
        }

        void setProgress(float value) {
            progress = Math.max(0, Math.min(1, value));
            invalidate();
        }

        void setBuffered(float value) {
            buffered = Math.max(0, Math.min(1, value));
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float left = dp(10), right = getWidth() - dp(10), cy = getHeight() / 2f;
            final float w = right - left;
            paint.setShader(null);
            paint.setColor(0x24ffffff);
            rect.set(left, cy - dp(4), right, cy + dp(4));
            canvas.drawRoundRect(rect, dp(4), dp(4), paint);
            if (buffered > 0) {
                paint.setColor(0x47ffffff);
                rect.set(left, cy - dp(4), left + w * buffered, cy + dp(4));
                canvas.drawRoundRect(rect, dp(4), dp(4), paint);
            }
            if (shader == null || shaderWidth != getWidth() || shaderColor != color) {
                shaderWidth = getWidth();
                shaderColor = color;
                final int light = ColorUtils.blendARGB(color, 0xffffffff, 0.45f);
                shader = new LinearGradient(left, 0, right, 0, light, ColorUtils.blendARGB(color, 0xffff6f91, 0.35f), Shader.TileMode.CLAMP);
            }
            paint.setShader(shader);
            rect.set(left, cy - dp(4), left + w * progress, cy + dp(4));
            canvas.drawRoundRect(rect, dp(4), dp(4), paint);
            paint.setShader(null);
            paint.setColor(0x66000000);
            canvas.drawCircle(left + w * progress, cy + dp(1), dp(dragging ? 11 : 9.5f), paint);
            paint.setColor(0xffffffff);
            canvas.drawCircle(left + w * progress, cy, dp(dragging ? 10 : 9), paint);
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent event) {
            final float left = dp(10), w = getWidth() - dp(20);
            final float value = Math.max(0, Math.min(1, (event.getX() - left) / w));
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    dragging = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    setProgress(value);
                    updateProgress();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (dragging) {
                        setProgress(value);
                        updateProgress();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (dragging) {
                        dragging = false;
                        if (event.getAction() == MotionEvent.ACTION_UP && currentMessage != null) {
                            MediaController.getInstance().seekToProgress(currentMessage, value);
                        }
                        invalidate();
                    }
                    return true;
            }
            return false;
        }
    }

    /** Round control drawn with paths so it scales with the layout. */
    private static class IconButton extends View {
        static final int PLAY = 0, PAUSE = 1, PREV = 2, NEXT = 3, SHUFFLE = 4, REPEAT = 5, REPEAT_ONE = 6;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final android.graphics.drawable.Drawable shuffle, repeat, repeatOne;
        private int icon;
        private boolean active;
        private int glow = ACCENT;

        IconButton(Context context, int icon) {
            super(context);
            this.icon = icon;
            shuffle = context.getResources().getDrawable(R.drawable.player_new_shuffle).mutate();
            repeat = context.getResources().getDrawable(R.drawable.player_new_repeatall).mutate();
            repeatOne = context.getResources().getDrawable(R.drawable.player_new_repeatone).mutate();
            setBackground(Theme.createSelectorDrawable(0x22ffffff, 1, dp(30)));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            if (icon == SHUFFLE) setContentDescription(LocaleController.getString(R.string.ShuffleList));
            if (icon == REPEAT) setContentDescription(LocaleController.getString(R.string.RepeatList));
            if (icon == PREV) setContentDescription(LocaleController.getString(R.string.AccDescrPrevious));
            if (icon == NEXT) setContentDescription(LocaleController.getString(R.string.Next));
        }

        void setIcon(int value) {
            icon = value;
            invalidate();
        }

        void setActive(boolean value) {
            active = value;
            invalidate();
        }

        void setGlow(int value) {
            glow = value;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float cx = getWidth() / 2f, cy = getHeight() / 2f;
            paint.setStyle(Paint.Style.FILL);
            if (icon == PLAY || icon == PAUSE) {
                paint.setColor(ColorUtils.setAlphaComponent(glow, 0x59));
                canvas.drawCircle(cx, cy + dp(3), getWidth() / 2f, paint);
                paint.setColor(0xffffffff);
                canvas.drawCircle(cx, cy, getWidth() / 2f - dp(2), paint);
                paint.setColor(0xff1a1020);
                final float s = getWidth() * 0.2f;
                if (icon == PLAY) {
                    path.reset();
                    path.moveTo(cx - s * 0.75f, cy - s);
                    path.lineTo(cx + s * 1.05f, cy);
                    path.lineTo(cx - s * 0.75f, cy + s);
                    path.close();
                    canvas.drawPath(path, paint);
                } else {
                    canvas.drawRoundRect(cx - s * 0.85f, cy - s, cx - s * 0.25f, cy + s, dp(2), dp(2), paint);
                    canvas.drawRoundRect(cx + s * 0.25f, cy - s, cx + s * 0.85f, cy + s, dp(2), dp(2), paint);
                }
                return;
            }
            final int color = icon == PREV || icon == NEXT ? 0xffffffff : active ? 0xffff9fb4 : 0x8cffffff;
            if (icon == PREV || icon == NEXT) {
                paint.setColor(color);
                final float s = dp(11);
                final float dir = icon == NEXT ? 1 : -1;
                path.reset();
                path.moveTo(cx - dir * s * 0.8f, cy - s);
                path.lineTo(cx + dir * s * 0.6f, cy);
                path.lineTo(cx - dir * s * 0.8f, cy + s);
                path.close();
                canvas.drawPath(path, paint);
                final float bar = cx + dir * s * 0.75f;
                canvas.drawRoundRect(Math.min(bar, bar + dir * dp(3)), cy - s, Math.max(bar, bar + dir * dp(3)), cy + s, dp(1.5f), dp(1.5f), paint);
                return;
            }
            final android.graphics.drawable.Drawable d = icon == SHUFFLE ? shuffle : icon == REPEAT_ONE ? repeatOne : repeat;
            d.setColorFilter(new android.graphics.PorterDuffColorFilter(color, android.graphics.PorterDuff.Mode.SRC_IN));
            final int half = dp(12);
            d.setBounds((int) cx - half, (int) cy - half, (int) cx + half, (int) cy + half);
            d.draw(canvas);
            if (active) {
                paint.setColor(0xffff9fb4);
                canvas.drawCircle(cx, cy + dp(17), dp(2), paint);
            }
        }
    }

    // ------------------------------------------------------------------------------------------------------ sleep timer

    /**
     * Pauses playback after the chosen time, or when the track playing now ends; kept while the sheet is closed,
     * cleared when it fires. The end of the track is seen as the next track starting (MediaController moves on by
     * itself) or the playlist ending; the timer only pauses what MediaController plays, it never stops a download.
     */
    static final class SleepTimer implements NotificationCenter.NotificationCenterDelegate {
        private static final SleepTimer observer = new SleepTimer();
        private static long endsAt;
        private static int armedAccount = -1;
        private static long armedDialog;
        private static int armedId;
        private static final Runnable fire = () -> {
            endsAt = 0;
            pausePlaying();
        };

        private static void pausePlaying() {
            final MessageObject playing = MediaController.getInstance().getPlayingMessageObject();
            if (playing != null && !MediaController.getInstance().isMessagePaused()) {
                MediaController.getInstance().pauseMessage(playing);
            }
        }

        static void start(int minutes) {
            cancel();
            endsAt = SystemClock.elapsedRealtime() + minutes * 60_000L;
            AndroidUtilities.runOnUIThread(fire, minutes * 60_000L);
        }

        static void startAtEndOfTrack() {
            final MessageObject playing = MediaController.getInstance().getPlayingMessageObject();
            cancel();
            if (playing == null) return;
            armedAccount = playing.currentAccount;
            armedDialog = playing.getDialogId();
            armedId = playing.getId();
            NotificationCenter.getInstance(armedAccount).addObserver(observer, NotificationCenter.messagePlayingDidStart);
            NotificationCenter.getInstance(armedAccount).addObserver(observer, NotificationCenter.messagePlayingDidReset);
        }

        static void cancel() {
            AndroidUtilities.cancelRunOnUIThread(fire);
            endsAt = 0;
            disarm();
        }

        private static void disarm() {
            if (armedAccount >= 0) {
                NotificationCenter.getInstance(armedAccount).removeObserver(observer, NotificationCenter.messagePlayingDidStart);
                NotificationCenter.getInstance(armedAccount).removeObserver(observer, NotificationCenter.messagePlayingDidReset);
            }
            armedAccount = -1;
            armedDialog = 0;
            armedId = 0;
        }

        static boolean atEndOfTrack() {
            return armedId != 0;
        }

        static long remainingMinutes() {
            if (endsAt == 0) return 0;
            final long left = endsAt - SystemClock.elapsedRealtime();
            return left <= 0 ? 0 : (left + 59_999) / 60_000;
        }

        @Override
        public void didReceivedNotification(int id, int account, Object... args) {
            if (id == NotificationCenter.messagePlayingDidReset) {
                // the playlist ended or playback was closed: nothing is left to pause
                if (MediaController.getInstance().getPlayingMessageObject() == null) disarm();
            } else if (id == NotificationCenter.messagePlayingDidStart && args.length > 0 && args[0] instanceof MessageObject) {
                final MessageObject started = (MessageObject) args[0];
                if (MusicBubbleState.endOfTrackReached(armedDialog, armedId, started.getDialogId(), started.getId())) {
                    disarm();
                    // after MediaController finished starting it, like a tap on pause
                    AndroidUtilities.runOnUIThread(SleepTimer::pausePlaying);
                }
            }
        }
    }

    // ------------------------------------------------------------------------------------------------------------ queue

    /** The play queue: a rounded panel below the player that can be pulled up over it. */
    private class QueuePanel extends LinearLayout {
        private static final int FILTER_ALL = 0, FILTER_SAVED = 1;
        private final RecyclerView listView;
        private final Adapter adapter;
        private final TextView countView;
        private final TextView allChip, savedChip, downloadChip;
        private final Paint background = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final ArrayList<MessageObject> items = new ArrayList<>();
        private int filter = FILTER_ALL;
        private int collapsedTop, expandedTop;
        boolean expanded;
        private float downY, startTranslation;
        private boolean draggingPanel;

        @SuppressLint("ClickableViewAccessibility")
        QueuePanel(Context context) {
            super(context);
            setOrientation(VERTICAL);
            setWillNotDraw(false);
            background.setColor(0xff101420);

            final LinearLayout header = new LinearLayout(context);
            header.setOrientation(VERTICAL);
            final View handle = new View(context);
            handle.setBackground(pill(0x40ffffff));
            header.addView(handle, LayoutHelper.createLinear(40, 4, Gravity.CENTER_HORIZONTAL, 0, 8, 0, 8));
            final LinearLayout titleRow = new LinearLayout(context);
            titleRow.setOrientation(HORIZONTAL);
            titleRow.setGravity(Gravity.CENTER_VERTICAL | (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT));
            final TextView title = text(context, 15.5f, 0xffffffff, true);
            title.setText(LocaleController.getString(R.string.ParvaPlayerQueue));
            countView = text(context, 12.5f, SUB, false);
            titleRow.addView(title, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
            titleRow.addView(countView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 8, 0, 8, 0));
            header.addView(titleRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 0));
            final LinearLayout chips = new LinearLayout(context);
            chips.setOrientation(HORIZONTAL);
            chips.setGravity(LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT);
            allChip = chip(context, LocaleController.getString(R.string.ParvaPlayerFilterAll));
            savedChip = chip(context, LocaleController.getString(R.string.ParvaPlayerFilterSaved));
            downloadChip = chip(context, LocaleController.getString(R.string.ParvaPlayerDownloadAll));
            setIcon(downloadChip, R.drawable.msg_download, SUB);
            allChip.setOnClickListener(v -> setFilter(FILTER_ALL));
            savedChip.setOnClickListener(v -> setFilter(FILTER_SAVED));
            downloadChip.setOnClickListener(v -> downloadAll());
            chips.addView(allChip, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 28, 0, 0, 6, 0));
            chips.addView(savedChip, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 28, 0, 0, 6, 0));
            chips.addView(downloadChip, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 28));
            header.addView(chips, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 8, 14, 6));
            header.setOnTouchListener((v, event) -> onHeaderTouch(event));
            addView(header, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            listView = new RecyclerView(context);
            listView.setLayoutManager(new LinearLayoutManager(context));
            listView.setAdapter(adapter = new Adapter());
            listView.setClipToPadding(false);
            listView.setPadding(0, 0, 0, dp(12));
            listView.setVerticalScrollBarEnabled(false);
            addView(listView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1f));
        }

        private TextView chip(Context context, String label) {
            final TextView view = text(context, 12, SUB, false);
            view.setText(label);
            view.setGravity(Gravity.CENTER);
            view.setPadding(dp(12), 0, dp(12), 0);
            return view;
        }

        void setCollapsedTop(int collapsed, int expandedTopInContent) {
            // the panel is laid out at the top bar; translation moves it down to the collapsed position
            collapsedTop = collapsed - expandedTopInContent;
            expandedTop = 0;
            if (!draggingPanel) {
                setTranslationY(expanded ? expandedTop : collapsedTop);
            }
            listView.setPadding(0, 0, 0, dp(12) + (expanded ? 0 : collapsedTop));
        }

        private float interceptDownY;

        @Override
        public boolean onInterceptTouchEvent(MotionEvent event) {
            if (!expanded) return false;
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    interceptDownY = event.getRawY();
                    break;
                case MotionEvent.ACTION_MOVE: {
                    final float dy = event.getRawY() - interceptDownY;
                    final boolean overList = event.getY() >= listView.getTop();
                    if (overList && dy > android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop() && !listView.canScrollVertically(-1)) {
                        // continue as a drag of the queue panel from where the finger is now
                        downY = event.getRawY();
                        startTranslation = getTranslationY();
                        draggingPanel = true;
                        getParent().requestDisallowInterceptTouchEvent(true);
                        return true;
                    }
                    break;
                }
            }
            return false;
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (draggingPanel) {
                return onHeaderTouch(event);
            }
            return super.onTouchEvent(event);
        }

        private boolean onHeaderTouch(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downY = event.getRawY();
                    startTranslation = getTranslationY();
                    draggingPanel = false;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    final float dy = event.getRawY() - downY;
                    if (Math.abs(dy) > dp(6)) draggingPanel = true;
                    if (draggingPanel) {
                        setTranslationY(Math.max(expandedTop, Math.min(collapsedTop, startTranslation + dy)));
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    final boolean expand;
                    if (draggingPanel) {
                        expand = getTranslationY() < (collapsedTop + expandedTop) / 2f;
                    } else {
                        expand = !expanded;
                    }
                    draggingPanel = false;
                    setExpanded(expand);
                    return true;
                }
            }
            return false;
        }

        private void setExpanded(boolean value) {
            expanded = value;
            listView.setPadding(0, 0, 0, dp(12) + (expanded ? 0 : collapsedTop));
            animate().translationY(expanded ? expandedTop : collapsedTop).setDuration(220)
                    .setInterpolator(org.telegram.ui.Components.CubicBezierInterpolator.EASE_OUT_QUINT).start();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            rect.set(0, 0, getWidth(), getHeight() + dp(28));
            canvas.drawRoundRect(rect, dp(28), dp(28), background);
            background.setColor(0x14ffffff);
            canvas.drawRect(dp(28), 0, getWidth() - dp(28), 1, background);
            background.setColor(0xff101420);
        }

        private void setFilter(int value) {
            filter = value;
            update();
        }

        void update() {
            final ArrayList<MessageObject> playlist = MediaController.getInstance().getPlaylist();
            items.clear();
            final int n = playlist.size();
            for (int i = 0; i < n; i++) {
                final MessageObject message = SharedConfig.playOrderReversed ? playlist.get(i) : playlist.get(n - i - 1);
                if (message == null) continue;
                if (filter == FILTER_SAVED && !isSaved(currentAccount, message)) continue;
                items.add(message);
            }
            countView.setText(LocaleController.formatString(R.string.ParvaPlayerQueueCount, n));
            styleChip(allChip, filter == FILTER_ALL);
            styleChip(savedChip, filter == FILTER_SAVED);
            final int missing = notDownloaded().size();
            downloadChip.setVisibility(missing > 0 ? VISIBLE : GONE);
            styleChip(downloadChip, false);
            adapter.notifyDataSetChanged();
        }

        private void styleChip(TextView chip, boolean selected) {
            chip.setTextColor(selected ? ACCENT_TEXT : SUB);
            chip.setBackground(pill(selected ? ColorUtils.setAlphaComponent(ACCENT, 0x2e) : 0x12ffffff));
        }

        ArrayList<MessageObject> notDownloaded() {
            final ArrayList<MessageObject> result = new ArrayList<>();
            for (MessageObject message : MediaController.getInstance().getPlaylist()) {
                if (result.size() >= 50) break;
                if (message == null || message.getDocument() == null || isSaved(currentAccount, message)) continue;
                if (FileLoader.getInstance(currentAccount).isLoadingFile(message.getFileName())) continue;
                result.add(message);
            }
            return result;
        }

        void downloadAll() {
            for (MessageObject message : notDownloaded()) {
                FileLoader.getInstance(currentAccount).loadFile(message.getDocument(), message, FileLoader.PRIORITY_LOW, 0);
            }
            update();
        }

        void onFileProgress(String name) {
            for (int i = 0; i < listView.getChildCount(); i++) {
                final View child = listView.getChildAt(i);
                if (child instanceof TrackRow && ((TrackRow) child).message != null && name.equals(((TrackRow) child).message.getFileName())) {
                    child.invalidate();
                }
            }
        }

        private class Adapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                final TrackRow row = new TrackRow(parent.getContext());
                row.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(58)));
                return new RecyclerView.ViewHolder(row) {
                };
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                ((TrackRow) holder.itemView).bind(items.get(position));
            }

            @Override
            public int getItemCount() {
                return items.size();
            }
        }
    }

    /** One queue row: cover, title, artist · duration, and its state (playing, % ring, saved ✓, or size to download). */
    private class TrackRow extends View {
        private final ImageReceiver cover = new ImageReceiver(this);
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint subPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Path path = new Path();
        MessageObject message;
        private StaticLayout titleLayout, subLayout;
        private int layoutWidth;

        TrackRow(Context context) {
            super(context);
            cover.setRoundRadius(dp(12));
            titlePaint.setTextSize(dp(14));
            titlePaint.setTypeface(AndroidUtilities.bold());
            subPaint.setTextSize(dp(12));
            subPaint.setColor(SUB);
            xyz.nextalone.nagram.font.CustomFonts.apply(subPaint);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            setBackground(Theme.createSelectorDrawable(0x14ffffff, 2));
            setOnClickListener(v -> onTap(false));
            setOnLongClickListener(v -> {
                showTrackMenu(this, message);
                return true;
            });
        }

        void bind(MessageObject value) {
            message = value;
            layoutWidth = 0;
            final TLRPC.Document document = value.getDocument();
            // the real cover, not the tiny stripped preview Telegram keeps for blur-in (which looked out of focus);
            // the stripped one only fills in until the real one loads
            final TLRPC.PhotoSize thumb = document != null ? FileLoader.getClosestPhotoSizeWithSize(document.thumbs, 360) : null;
            TLRPC.PhotoSize stripped = null;
            if (document != null && document.thumbs != null) {
                for (TLRPC.PhotoSize size : document.thumbs) {
                    if (size instanceof TLRPC.TL_photoStrippedSize) {
                        stripped = size;
                        break;
                    }
                }
            }
            if (value.audioCover != null) {
                cover.setImageBitmap(value.audioCover);
            } else if (thumb instanceof TLRPC.TL_photoSize || thumb instanceof TLRPC.TL_photoSizeProgressive) {
                cover.setImage(ImageLocation.getForDocument(thumb, document), "44_44",
                        stripped instanceof TLRPC.TL_photoStrippedSize ? ImageLocation.getForDocument(stripped, document) : null, "44_44_b", (String) null, value, 1);
            } else if (value.getArtworkUrl(true) != null) {
                cover.setImage(ImageLocation.getForPath(value.getArtworkUrl(true)), "44_44", null, null, value, 1);
            } else {
                cover.setImageBitmap((android.graphics.drawable.Drawable) null);
            }
            setContentDescription(value.getMusicTitle() + ", " + value.getMusicAuthor());
            requestLayout();
            invalidate();
        }

        private boolean statusHit;

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                final float statusCenter = LocaleController.isRTL ? dp(36) : getWidth() - dp(36);
                statusHit = Math.abs(event.getX() - statusCenter) < dp(28);
            }
            return super.onTouchEvent(event);
        }

        private void onTap(boolean ignored) {
            if (message == null) return;
            final FileLoader loader = FileLoader.getInstance(currentAccount);
            final boolean saved = isSaved(currentAccount, message);
            final boolean loading = loader.isLoadingFile(message.getFileName());
            if (statusHit && !saved && !MediaController.getInstance().isPlayingMessage(message)) {
                if (loading) {
                    loader.cancelLoadFile(message.getDocument());
                } else {
                    loader.loadFile(message.getDocument(), message, FileLoader.PRIORITY_NORMAL, 0);
                }
                invalidate();
                return;
            }
            if (MediaController.getInstance().isPlayingMessage(message)) {
                if (MediaController.getInstance().isMessagePaused()) {
                    MediaController.getInstance().playMessage(message);
                } else {
                    MediaController.getInstance().pauseMessage(message);
                }
            } else {
                // same as Telegram's queue row: streaming starts the download too
                if (!saved && SharedConfig.streamMedia && !loading) {
                    loader.loadFile(message.getDocument(), message, FileLoader.PRIORITY_NORMAL, 0);
                }
                MediaController.getInstance().findMessageInPlaylistAndPlay(message);
            }
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            cover.onAttachedToWindow();
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            cover.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (message == null) return;
            final boolean rtl = LocaleController.isRTL;
            final int w = getWidth(), h = getHeight();
            final boolean current = MediaController.getInstance().isPlayingMessage(message);
            if (current) {
                paint.setColor(ColorUtils.setAlphaComponent(0xffff6f91, 0x1a));
                rect.set(dp(10), dp(2), w - dp(10), h - dp(2));
                canvas.drawRoundRect(rect, dp(14), dp(14), paint);
            }
            final float coverX = rtl ? w - dp(16) - dp(44) : dp(16);
            final float coverY = (h - dp(44)) / 2f;
            final int index = message.getDocument() != null ? (int) (Math.abs(message.getDocument().id) % COVERS.length) : 0;
            paint.setShader(new RadialGradient(coverX + dp(13), coverY + dp(13), dp(48), COVERS[index], new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            rect.set(coverX, coverY, coverX + dp(44), coverY + dp(44));
            canvas.drawRoundRect(rect, dp(12), dp(12), paint);
            paint.setShader(null);
            cover.setImageCoords(coverX, coverY, dp(44), dp(44));
            cover.draw(canvas);
            if (current && !MediaController.getInstance().isMessagePaused()) {
                paint.setColor(0x59000000);
                canvas.drawRoundRect(rect, dp(12), dp(12), paint);
                equalizer(canvas, coverX + dp(22), coverY + dp(22), dp(16));
                postInvalidateDelayed(60);
            }

            final int textWidth = w - dp(16 + 44 + 12 + 72);
            if (textWidth != layoutWidth) {
                layoutWidth = textWidth;
                titlePaint.setColor(0xffffffff);
                final CharSequence title = TextUtils.ellipsize(message.getMusicTitle(), titlePaint, textWidth, TextUtils.TruncateAt.END);
                titleLayout = new StaticLayout(title, titlePaint, Math.max(1, textWidth), rtl ? Layout.Alignment.ALIGN_OPPOSITE : Layout.Alignment.ALIGN_NORMAL, 1f, 0f, false);
                final String sub = message.getMusicAuthor() + " · " + AndroidUtilities.formatShortDuration((int) message.getDuration());
                subLayout = new StaticLayout(TextUtils.ellipsize(sub, subPaint, textWidth, TextUtils.TruncateAt.END), subPaint, Math.max(1, textWidth),
                        rtl ? Layout.Alignment.ALIGN_OPPOSITE : Layout.Alignment.ALIGN_NORMAL, 1f, 0f, false);
            }
            titlePaint.setColor(current ? 0xffffb3c4 : 0xffffffff);
            final float textX = rtl ? dp(72) : dp(16 + 44 + 12);
            canvas.save();
            canvas.translate(textX, h / 2f - dp(19));
            titleLayout.draw(canvas);
            canvas.translate(0, dp(21));
            subLayout.draw(canvas);
            canvas.restore();

            // state
            final float sx = rtl ? dp(36) : w - dp(36), sy = h / 2f;
            final FileLoader loader = FileLoader.getInstance(currentAccount);
            final String name = message.getFileName();
            if (current) {
                paint.setColor(0xffffb3c4);
                if (MediaController.getInstance().isMessagePaused()) {
                    path.reset();
                    path.moveTo(sx - dp(5), sy - dp(7));
                    path.lineTo(sx + dp(7), sy);
                    path.lineTo(sx - dp(5), sy + dp(7));
                    path.close();
                    canvas.drawPath(path, paint);
                } else {
                    canvas.drawRoundRect(sx - dp(6), sy - dp(7), sx - dp(2), sy + dp(7), dp(1.5f), dp(1.5f), paint);
                    canvas.drawRoundRect(sx + dp(2), sy - dp(7), sx + dp(6), sy + dp(7), dp(1.5f), dp(1.5f), paint);
                }
            } else if (isSaved(currentAccount, message)) {
                stroke.setColor(OK);
                stroke.setStrokeWidth(dp(2.2f));
                path.reset();
                path.moveTo(sx - dp(7), sy);
                path.lineTo(sx - dp(2), sy + dp(5));
                path.lineTo(sx + dp(8), sy - dp(6));
                canvas.drawPath(path, stroke);
            } else if (loader.isLoadingFile(name)) {
                final long[] sizes = ImageLoader.getInstance().getFileProgressSizes(name);
                final float p = sizes != null && sizes[1] > 0 ? sizes[0] / (float) sizes[1] : 0;
                stroke.setStrokeWidth(dp(3));
                stroke.setColor(0x26ffffff);
                canvas.drawCircle(sx, sy, dp(13), stroke);
                stroke.setColor(ACCENT);
                rect.set(sx - dp(13), sy - dp(13), sx + dp(13), sy + dp(13));
                canvas.drawArc(rect, -90, 360 * Math.max(0.03f, p), false, stroke);
                subPaint.setColor(ACCENT_TEXT);
                subPaint.setTextAlign(Paint.Align.CENTER);
                subPaint.setTextSize(dp(8.5f));
                canvas.drawText((int) (p * 100) + "%", sx, sy + dp(3), subPaint);
                subPaint.setTextSize(dp(12));
                subPaint.setTextAlign(Paint.Align.LEFT);
                subPaint.setColor(SUB);
            } else {
                final boolean stopped = message.loadedFileSize > 0 && message.loadedFileSize < message.getSize();
                stroke.setColor(stopped ? WARN : SUB);
                stroke.setStrokeWidth(dp(2));
                canvas.drawLine(sx, sy - dp(10), sx, sy, stroke);
                path.reset();
                path.moveTo(sx - dp(5), sy - dp(5));
                path.lineTo(sx, sy);
                path.lineTo(sx + dp(5), sy - dp(5));
                canvas.drawPath(path, stroke);
                canvas.drawLine(sx - dp(7), sy + dp(3), sx + dp(7), sy + dp(3), stroke);
                subPaint.setTextAlign(Paint.Align.CENTER);
                subPaint.setTextSize(dp(10));
                subPaint.setColor(stopped ? WARN : SUB);
                canvas.drawText(stopped ? MusicTransferInfo.percent(message.loadedFileSize, message.getSize()) + "%" : MusicTransferInfo.size(message.getSize()), sx, sy + dp(17), subPaint);
                subPaint.setTextSize(dp(12));
                subPaint.setTextAlign(Paint.Align.LEFT);
                subPaint.setColor(SUB);
            }
        }

        private void equalizer(Canvas canvas, float cx, float cy, float maxHeight) {
            final long t = SystemClock.elapsedRealtime();
            final float bw = dp(3), gap = dp(2.5f);
            final float left = cx - (4 * bw + 3 * gap) / 2f;
            paint.setColor(0xffffffff);
            for (int i = 0; i < 4; i++) {
                final float bh = maxHeight * (0.3f + 0.7f * (0.5f + 0.5f * (float) Math.sin(t / (130.0 + 40 * i) + i * 1.3)));
                rect.set(left + i * (bw + gap), cy + maxHeight / 2f - bh, left + i * (bw + gap) + bw, cy + maxHeight / 2f);
                canvas.drawRoundRect(rect, bw / 2f, bw / 2f, paint);
            }
        }
    }
}
