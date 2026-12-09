package org.telegram.ui.Cells;

import static org.telegram.messenger.AndroidUtilities.dp;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.text.StaticLayout;
import android.text.TextUtils;
import android.view.Gravity;
import androidx.core.graphics.ColorUtils;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.UserObject;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.TranscribeButton;

class ChatMessageAudio {

    private final ChatMessageCell cell;

    float transcribeX, transcribeY;
    StaticLayout songLayout;
    int songX;
    StaticLayout performerLayout;
    int performerX;
    float toSeekBarProgress;

    ChatMessageAudio(ChatMessageCell cell) {
        this.cell = cell;
    }

    void setVoiceContent(MessageObject messageObject, boolean drawAvatar) {
        cell.drawForwardedName = !cell.isRepliesChat;
        cell.drawName = (
            cell.isSavedChat && !messageObject.isOutOwner() && (messageObject.getSavedDialogId() < 0 ||
            messageObject.getSavedDialogId() == UserObject.ANONYMOUS) ||
            messageObject.isFromGroup() && messageObject.isSupergroup() ||
            messageObject.isImportedForward() && messageObject.messageOwner.fwd_from.from_id == null ||
            cell.isSideMenuEnabled && !messageObject.isOutOwner() && (cell.isForum || cell.isMonoForum && cell.isAllChats)
        );
        int maxWidth;
        if (AndroidUtilities.isTablet()) {
            cell.backgroundWidth = maxWidth = Math.min(AndroidUtilities.getMinTabletSide() - dp(50 + (cell.isSideMenued ? ChatActivity.SIDE_MENU_WIDTH : drawAvatar ? 52 : 0)), dp(270));
        } else {
            cell.backgroundWidth = maxWidth = Math.min(cell.getParentWidth() - dp(50 + (cell.isSideMenued ? ChatActivity.SIDE_MENU_WIDTH : drawAvatar ? 52 : 0)), dp(270));
        }
        cell.createDocumentLayout(cell.backgroundWidth, messageObject);

        cell.setMessageObjectInternal(messageObject);

        cell.totalHeight = dp(70) + cell.namesOffset;
        if (cell.drawPinnedTop) {
            cell.namesOffset -= dp(1);
        }
        if (!cell.reactionsLayoutInBubble.isSmall) {
            cell.reactionsLayoutInBubble.measure(maxWidth - (messageObject.isOutOwner() ? dp(32) : dp(24)), Gravity.LEFT);
            if (!cell.reactionsLayoutInBubble.isEmpty) {
                cell.reactionsLayoutInBubble.totalHeight = cell.reactionsLayoutInBubble.height;
                if (TextUtils.isEmpty(messageObject.caption)) {
                    cell.reactionsLayoutInBubble.totalHeight += dp(12);
                } else {
                    cell.reactionsLayoutInBubble.totalHeight += dp(8);
                }
                if (cell.reactionsLayoutInBubble.width > cell.backgroundWidth) {
                    cell.backgroundWidth = cell.reactionsLayoutInBubble.width;
                }
                int timeMore = cell.timeWidth + dp(6);
                if (messageObject.isQuickReply() && !messageObject.isSendError()) {
                    timeMore -= dp(3);
                } else if (messageObject.isOutOwner()) {
                    timeMore += dp(20.5f);
                }
                timeMore += cell.getExtraTimeX();
                if (!cell.isCompactTimeInName() && cell.reactionsLayoutInBubble.lastLineX + timeMore >= cell.backgroundWidth) {
                    cell.reactionsLayoutInBubble.totalHeight += dp(12);
                    cell.reactionsLayoutInBubble.positionOffsetY -= dp(12);
                }
                cell.totalHeight += cell.reactionsLayoutInBubble.totalHeight;
            }
        }
    }

    void setMusicContent(MessageObject messageObject, boolean drawAvatar) {
        cell.drawForwardedName = !cell.isRepliesChat && messageObject.messageOwner.fwd_from != null;
        cell.drawName = cell.isSavedChat && !messageObject.isOutOwner() && (messageObject.getSavedDialogId() < 0 || messageObject.getSavedDialogId() == UserObject.ANONYMOUS) || (messageObject.isFromGroup() && messageObject.isSupergroup() || messageObject.isImportedForward() && messageObject.messageOwner.fwd_from.from_id == null) && (cell.currentPosition == null || (cell.currentPosition.flags & MessageObject.POSITION_FLAG_TOP) != 0);
        int maxWidth;
        if (AndroidUtilities.isTablet()) {
            maxWidth = AndroidUtilities.getMinTabletSide() - dp(50 + (cell.isSideMenued ? ChatActivity.SIDE_MENU_WIDTH : drawAvatar ? 52 : 0));
            cell.backgroundWidth = Math.min(dp(270), maxWidth);
        } else {
            maxWidth = cell.getParentWidth() - dp(50 + (cell.isSideMenued ? ChatActivity.SIDE_MENU_WIDTH : drawAvatar ? 52 : 0));
            cell.backgroundWidth = Math.min(dp(270), maxWidth);
        }
        if (cell.currentPosition != null) {
            cell.backgroundWidth = maxWidth;
        }

        int durationWidth = cell.createDocumentLayout(maxWidth, messageObject);
        parvaLayout = parvaEnabledForLayout();
        if (parvaLayout) {
            cell.backgroundWidth = Math.min(dp(PARVA_WIDTH), maxWidth);
            parvaBuildLayouts(messageObject);
        }

        cell.setMessageObjectInternal(messageObject);

        if (parvaLayout) {
            cell.totalHeight = dp(PARVA_HEIGHT) + cell.namesOffset;
        } else {
            cell.totalHeight = dp(82) + cell.namesOffset;
            if (dp(76) + durationWidth >= cell.backgroundWidth - cell.timeWidth - dp(12)) {
                cell.totalHeight += dp(14);
            }
        }

        if (cell.currentPosition != null && cell.currentMessagesGroup != null && cell.currentMessagesGroup.messages.size() > 1) {
            if ((cell.currentPosition.flags & MessageObject.POSITION_FLAG_TOP) == 0) {
                cell.totalHeight -= dp(6);
                cell.mediaOffsetY -= dp(6);
            }
            if ((cell.currentPosition.flags & MessageObject.POSITION_FLAG_BOTTOM) == 0) {
                cell.totalHeight -= dp(6);
            }
        }
        if (cell.drawPinnedTop) {
            cell.namesOffset -= dp(1);
        }
        if (!cell.reactionsLayoutInBubble.isSmall) {
            cell.reactionsLayoutInBubble.measure(maxWidth - dp(24), Gravity.LEFT);
            if (!cell.reactionsLayoutInBubble.isEmpty) {
                cell.reactionsLayoutInBubble.totalHeight = cell.reactionsLayoutInBubble.height + dp(12);
                cell.measureTime(messageObject);
                if (cell.reactionsLayoutInBubble.width > cell.backgroundWidth) {
                    cell.backgroundWidth = cell.reactionsLayoutInBubble.width;
                }
                if (cell.reactionsLayoutInBubble.lastLineX + cell.timeWidth + dp(24) > cell.backgroundWidth) {
                    cell.reactionsLayoutInBubble.totalHeight += dp(12);
                    cell.reactionsLayoutInBubble.positionOffsetY -= dp(12);
                }
                if (!messageObject.isRestrictedMessage && messageObject.caption != null) {
                    cell.reactionsLayoutInBubble.positionOffsetY += dp(14);
                }
                cell.totalHeight += cell.reactionsLayoutInBubble.totalHeight;
            }
        }
    }

    void layoutMusic() {
        if (cell.currentMessageObject.isOutOwner()) {
            cell.seekBarX = cell.layoutWidth - cell.backgroundWidth + dp(56);
            cell.buttonX = cell.layoutWidth - cell.backgroundWidth + dp(14);
            cell.timeAudioX = cell.layoutWidth - cell.backgroundWidth + dp(67);
        } else {
            cell.seekBarX = dp(65);
            cell.buttonX = dp(23);
            cell.timeAudioX = dp(76);
            if (cell.isSideMenuLeftMargin()) {
                cell.seekBarX += dp(ChatActivity.SIDE_MENU_WIDTH);
                cell.buttonX += dp(ChatActivity.SIDE_MENU_WIDTH);
                cell.timeAudioX += dp(ChatActivity.SIDE_MENU_WIDTH);
            } else if (cell.needDrawAvatar()) {
                cell.seekBarX += dp(48);
                cell.buttonX += dp(48);
                cell.timeAudioX += dp(48);
            }
        }
        if (cell.hasLinkPreview) {
            cell.seekBarX += dp(10);
            cell.buttonX += dp(10);
            cell.timeAudioX += dp(10);
        }
        if (parvaLayout) {
            parvaLayoutMusic();
            return;
        }
        cell.updateSeekBarWaveformWidth(null);
        cell.seekBarY = dp(29) + cell.namesOffset + cell.mediaOffsetY + (cell.captionAbove && cell.captionLayout != null ? cell.captionLayout.textHeight(cell.transitionParams) : 0);
        cell.buttonY = dp(13) + cell.namesOffset + cell.mediaOffsetY + (cell.captionAbove && cell.captionLayout != null ? cell.captionLayout.textHeight(cell.transitionParams) : 0);
        cell.radialProgress.setProgressRect(cell.buttonX, cell.buttonY, cell.buttonX + dp(44), cell.buttonY + dp(44));

        cell.updatePlayingMessageProgress();
    }

    void drawMusic(Canvas canvas, float buttonX, float buttonY) {
        if (cell.currentMessageObject.isOutOwner()) {
            Theme.chat_audioTitlePaint.setColor(cell.getThemedColor(Theme.key_chat_outAudioTitleText));
            Theme.chat_audioPerformerPaint.setColor(cell.getThemedColor(cell.isDrawSelectionBackground() ? Theme.key_chat_outAudioPerformerSelectedText : Theme.key_chat_outAudioPerformerText));
            Theme.chat_audioTimePaint.setColor(cell.getThemedColor(cell.isDrawSelectionBackground() ? Theme.key_chat_outAudioDurationSelectedText : Theme.key_chat_outAudioDurationText));
            cell.radialProgress.setProgressColor(cell.getThemedColor(cell.isDrawSelectionBackground() || cell.buttonPressed != 0 ? Theme.key_chat_outAudioSelectedProgress : Theme.key_chat_outAudioProgress));
        } else if (cell.linkLine != null && cell.hasLinkPreview) {
            Theme.chat_audioTitlePaint.setColor(cell.linkLine.getColor());
            Theme.chat_audioPerformerPaint.setColor(Theme.adaptHue(cell.getThemedColor(cell.isDrawSelectionBackground() ? Theme.key_chat_inAudioPerformerSelectedText : Theme.key_chat_inAudioPerformerText), cell.linkLine.getColor()));
            Theme.chat_audioTimePaint.setColor(Theme.adaptHue(cell.getThemedColor(cell.isDrawSelectionBackground() ? Theme.key_chat_inAudioDurationSelectedText : Theme.key_chat_inAudioDurationText), cell.linkLine.getColor()));
            cell.radialProgress.setProgressColor(Theme.adaptHue(cell.getThemedColor(cell.isDrawSelectionBackground() || cell.buttonPressed != 0 ? Theme.key_chat_inAudioSelectedProgress : Theme.key_chat_inAudioProgress), cell.linkLine.getColor()));

            cell.seekBar.setColors(Theme.adaptHue(cell.getThemedColor(Theme.key_chat_inAudioSeekbar), cell.linkLine.getColor()), Theme.adaptHue(cell.getThemedColor(Theme.key_chat_inAudioCacheSeekbar), cell.linkLine.getColor()), Theme.adaptHue(cell.getThemedColor(Theme.key_chat_inAudioSeekbarFill), cell.linkLine.getColor()), Theme.adaptHue(cell.getThemedColor(Theme.key_chat_inAudioSeekbarFill), cell.linkLine.getColor()), Theme.adaptHue(cell.getThemedColor(Theme.key_chat_inAudioSeekbarSelected), cell.linkLine.getColor()));
        } else {
            Theme.chat_audioTitlePaint.setColor(cell.getThemedColor(Theme.key_chat_inAudioTitleText));
            Theme.chat_audioPerformerPaint.setColor(cell.getThemedColor(cell.isDrawSelectionBackground() ? Theme.key_chat_inAudioPerformerSelectedText : Theme.key_chat_inAudioPerformerText));
            Theme.chat_audioTimePaint.setColor(cell.getThemedColor(cell.isDrawSelectionBackground() ? Theme.key_chat_inAudioDurationSelectedText : Theme.key_chat_inAudioDurationText));
            cell.radialProgress.setProgressColor(cell.getThemedColor(cell.isDrawSelectionBackground() || cell.buttonPressed != 0 ? Theme.key_chat_inAudioSelectedProgress : Theme.key_chat_inAudioProgress));
        }
        float tx = 0;
        if (cell.transitionParams.animateBackgroundBoundsInner) {
            tx = cell.transitionParams.deltaLeft;
        }

        if (parvaLayout) {
            parvaDraw(canvas, tx);
        } else {
        cell.radialProgress.setBackgroundDrawable(cell.isDrawSelectionBackground() ? cell.currentBackgroundSelectedDrawable : cell.currentBackgroundDrawable);
        cell.radialProgress.iconScale = 1f;
        if (cell.drawPhotoImage && cell.currentMessageObject != null && cell.currentMessageObject.hasMediaSpoilers() && cell.currentMessageObject.isSensitive() && (!cell.currentMessageObject.isMediaSpoilersRevealed || cell.mediaSpoilerRevealProgress != 0 && cell.mediaSpoilerRevealProgress < 1)) {
            cell.radialProgress.iconScale *= cell.mediaSpoilerRevealProgress;
        }
        cell.radialProgress.draw(canvas);

        canvas.save();
        canvas.translate(tx + cell.timeAudioX + songX, dp(13) + cell.namesOffset + cell.getMediaOffsetY());
        songLayout.draw(canvas);
        canvas.restore();

        boolean showSeekbar = MediaController.getInstance().isPlayingMessage(cell.currentMessageObject);
        if (showSeekbar && toSeekBarProgress != 1f) {
            toSeekBarProgress += 16f / 100f;
            if (toSeekBarProgress > 1f) {
                toSeekBarProgress = 1f;
            }
            cell.invalidate();
        } else if (!showSeekbar && toSeekBarProgress != 0) {
            toSeekBarProgress -= 16f / 100f;
            if (toSeekBarProgress < 0) {
                toSeekBarProgress = 0;
            }
            cell.invalidate();
        }
        if (toSeekBarProgress > 0) {
            float y = cell.seekBarY;
            if (cell.transitionParams.animateBackgroundBoundsInner) {
                y += cell.transitionParams.deltaTop;
            }
            if (toSeekBarProgress != 1f) {
                canvas.saveLayerAlpha(tx + cell.seekBarX, y, tx + cell.seekBarX + cell.seekBar.getWidth() + dp(24), y + dp(24), (int) (255 * (toSeekBarProgress)), Canvas.ALL_SAVE_FLAG);
            } else {
                canvas.save();
            }
            canvas.translate(tx + cell.seekBarX, y);
            cell.seekBar.draw(canvas);
            canvas.restore();
        }
        if (toSeekBarProgress < 1f) {
            float x = tx + cell.timeAudioX + performerX;
            float y = dp(35) + cell.namesOffset + cell.getMediaOffsetY();
            if (toSeekBarProgress != 0) {
                canvas.saveLayerAlpha(x, y, x + performerLayout.getWidth(), y + performerLayout.getHeight(), (int) (255 * (1f - toSeekBarProgress)), Canvas.ALL_SAVE_FLAG);
            } else {
                canvas.save();
            }
            if (toSeekBarProgress != 0) {
                float s = 0.7f + 0.3f * (1f - toSeekBarProgress);
                canvas.scale(s, s, x, y + performerLayout.getHeight() / 2f);
            }
            canvas.translate(x, y);
            performerLayout.draw(canvas);
            canvas.restore();
        }

        canvas.save();
        canvas.translate(tx + cell.timeAudioX, dp(57) + cell.namesOffset + cell.getMediaOffsetY());
        cell.durationLayout.draw(canvas);
        canvas.restore();
        }

        if (cell.shouldDrawMenuDrawable()) {
            Drawable menuDrawable;
            if (cell.currentMessageObject.isOutOwner()) {
                menuDrawable = cell.getThemedDrawable(cell.isDrawSelectionBackground() ? Theme.key_drawable_msgOutMenuSelected : Theme.key_drawable_msgOutMenu);
            } else {
                menuDrawable = cell.isDrawSelectionBackground() ? Theme.chat_msgInMenuSelectedDrawable : Theme.chat_msgInMenuDrawable;
            }
            cell.setDrawableBounds(menuDrawable, cell.otherX = (int) buttonX + cell.backgroundWidth - dp(cell.currentMessageObject.type == MessageObject.TYPE_TEXT ? 58 : 48) - dp(cell.hasLinkPreview ? 18 : 0), cell.otherY = (int) buttonY - dp(2));
            if (cell.transitionParams.animateChangeProgress != 1f && cell.transitionParams.animateShouldDrawMenuDrawable) {
                menuDrawable.setAlpha((int) (255 * cell.transitionParams.animateChangeProgress));
            }
            menuDrawable.draw(canvas);
            if (cell.transitionParams.animateChangeProgress != 1f && cell.transitionParams.animateShouldDrawMenuDrawable) {
                menuDrawable.setAlpha(255);
            }
        }
    }

    // [Parva] Redesigned music bubble (the approved design; off with "Telegram's default music view"). A rounded
    // cover with an equalizer, play button or transfer ring on it, chips for format, bitrate and size, a full-width
    // bar (Telegram's seek bar while it plays, else the transfer or saved state) and a coloured status line.
    // Display only: every number comes from what FileLoader, the upload path and MediaController already report.
    // Grouped music and link previews keep Telegram's layout. The same flag decides measure, layout and draw.
    static final int PARVA_WIDTH = 300;
    static final int PARVA_HEIGHT = 112;
    static final int PARVA_COVER = 56;
    private static final int[][] PARVA_COVERS = {
            {0xffffb36b, 0xffe2456f, 0xff5a1f6b}, {0xff7ef0d0, 0xff2a8bd6, 0xff1a2a6b}, {0xfff7e27a, 0xff6bbf59, 0xff1d4d3a},
            {0xffc3a6ff, 0xff6a4bd8, 0xff22164d}, {0xffff8a8a, 0xffb33a3a, 0xff3b1111}, {0xff9be7ff, 0xff3b7dd8, 0xff121f45}};
    private static final float[] PARVA_STOPS = {0f, 0.55f, 1f};
    private static final Paint parvaPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint parvaStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final android.graphics.Path parvaPath = new android.graphics.Path();
    private static final android.graphics.RectF parvaRect = new android.graphics.RectF();
    private static android.text.TextPaint parvaChipPaint, parvaPercentPaint;
    boolean parvaLayout;
    private String parvaFormat, parvaKbps, parvaSize;
    private android.graphics.Shader parvaCoverShader;
    private float parvaShaderX = Float.NaN, parvaShaderY = Float.NaN;
    private final tw.nekomimi.nekogram.helpers.MusicTransferInfo.SpeedMeter parvaSpeed = new tw.nekomimi.nekogram.helpers.MusicTransferInfo.SpeedMeter();
    private MessageObject parvaTransferMessage;
    private long parvaDone, parvaTotal;
    private final java.util.HashMap<CharSequence, StaticLayout> parvaLayouts = new java.util.HashMap<>();
    private tw.nekomimi.nekogram.ui.ParvaMediaTrace parvaCoverTrace;
    private final android.graphics.Path parvaWave = new android.graphics.Path();

    private boolean parvaEnabledForLayout() {
        return tw.nekomimi.nekogram.NekoConfig.parvaRedesign() && cell.currentPosition == null && !cell.hasLinkPreview
                && cell.documentAttach != null;
    }

    void onTransferProgress(String fileName, long done, long total) {
        parvaTransferMessage = cell.currentMessageObject;
        parvaDone = done;
        parvaTotal = total;
        parvaSpeed.update(fileName, done, android.os.SystemClock.elapsedRealtime());
    }

    private void parvaBuildLayouts(MessageObject messageObject) {
        final int w = Math.max(dp(60), cell.backgroundWidth - dp(122));
        CharSequence text = TextUtils.ellipsize(messageObject.getMusicTitle().replace('\n', ' '), Theme.chat_audioTitlePaint, w, TextUtils.TruncateAt.END);
        songLayout = new StaticLayout(text, Theme.chat_audioTitlePaint, w, android.text.Layout.Alignment.ALIGN_NORMAL, 1.0f, 0.0f, false);
        songX = songLayout.getLineCount() > 0 ? -(int) Math.ceil(songLayout.getLineLeft(0)) : 0;
        text = TextUtils.ellipsize(messageObject.getMusicAuthor().replace('\n', ' '), Theme.chat_audioPerformerPaint, w, TextUtils.TruncateAt.END);
        performerLayout = new StaticLayout(text, Theme.chat_audioPerformerPaint, w, android.text.Layout.Alignment.ALIGN_NORMAL, 1.0f, 0.0f, false);
        performerX = performerLayout.getLineCount() > 0 ? -(int) Math.ceil(performerLayout.getLineLeft(0)) : 0;

        final org.telegram.tgnet.TLRPC.Document document = cell.documentAttach;
        parvaFormat = tw.nekomimi.nekogram.helpers.MusicBubbleState.format(document.mime_type, org.telegram.messenger.FileLoader.getDocumentFileName(document));
        final int kbps = tw.nekomimi.nekogram.helpers.MusicTransferInfo.kbps(document.size, messageObject.getDuration());
        parvaKbps = kbps > 0 ? "~" + kbps + " kbps" : null;
        parvaSize = document.size > 0 ? tw.nekomimi.nekogram.helpers.MusicTransferInfo.size(document.size) : null;
        cell.availableTimeWidth = cell.backgroundWidth - dp(28);
        parvaLayouts.clear();
    }

    private int parvaBarWidth() {
        return cell.backgroundWidth - dp(cell.currentMessageObject != null && cell.currentMessageObject.isOutOwner() ? 34 : 28);
    }

    private void parvaLayoutMusic() {
        final int captionTop = cell.captionAbove && cell.captionLayout != null ? (int) cell.captionLayout.textHeight(cell.transitionParams) : 0;
        cell.buttonY = dp(12) + cell.namesOffset + cell.mediaOffsetY + captionTop;
        cell.timeAudioX = cell.buttonX + dp(PARVA_COVER + 12);
        cell.seekBarX = cell.buttonX - dp(12);
        cell.seekBarY = cell.buttonY + dp(PARVA_COVER);
        cell.seekBar.setSize(parvaBarWidth() + dp(24), dp(24));
        cell.radialProgress.setProgressRect(cell.buttonX + dp(8), cell.buttonY + dp(8), cell.buttonX + dp(48), cell.buttonY + dp(48));
        cell.updatePlayingMessageProgress();
    }

    private static void parvaPaints() {
        if (parvaChipPaint == null) {
            parvaChipPaint = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
            parvaChipPaint.setTextSize(dp(10.5f));
            parvaChipPaint.setTypeface(AndroidUtilities.bold());
            parvaPercentPaint = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
            parvaPercentPaint.setTextSize(dp(11));
            parvaPercentPaint.setTypeface(AndroidUtilities.bold());
            parvaPercentPaint.setTextAlign(Paint.Align.CENTER);
            parvaStroke.setStyle(Paint.Style.STROKE);
            parvaStroke.setStrokeCap(Paint.Cap.ROUND);
            parvaStroke.setStrokeJoin(Paint.Join.ROUND);
        }
    }

    /** The played part as a soft sine wave that flows while the track plays; flat at its start. */
    private android.graphics.Shader parvaWaveShader;
    private float parvaWaveX0, parvaWaveX1;
    private int parvaWaveColor;

    /** The seek bar's thumb as in the design: white, with a soft ring so it also reads on a light bubble. */
    private void parvaThumb(Canvas canvas, float cx, float cy, float alpha) {
        parvaPaint.setColor(0x2e000000);
        parvaPaint.setAlpha((int) (0x2e * alpha));
        canvas.drawCircle(cx, cy, dp(7.5f), parvaPaint);
        parvaPaint.setColor(0xffffffff);
        parvaPaint.setAlpha((int) (255 * alpha));
        canvas.drawCircle(cx, cy, dp(6.5f), parvaPaint);
    }

    private void parvaDrawWave(Canvas canvas, float x0, float x1, float barWidth, float cy, int color, float alpha) {
        if (x1 - x0 < dp(2)) {
            return;
        }
        final boolean motion = tw.nekomimi.nekogram.ui.ParvaMediaDraw.motionAllowed();
        final float amplitude = dp(2.2f);
        final float wavelength = dp(14);
        final double phase = motion ? (android.os.SystemClock.uptimeMillis() % 1400L) / 1400.0 * Math.PI * 2 : 0;
        parvaWave.reset();
        final float step = dp(1.5f);
        for (float px = x0; ; px = Math.min(x1, px + step)) {
            final float taper = Math.min(1f, (px - x0) / dp(10)) * Math.min(1f, (x1 - px) / dp(6) + 0.35f);
            final float py = cy + (float) (amplitude * taper * Math.sin((px - x0) / wavelength * Math.PI * 2 - phase));
            if (px == x0) {
                parvaWave.moveTo(px, py);
            } else {
                parvaWave.lineTo(px, py);
            }
            if (px >= x1) break;
        }
        parvaStroke.setStrokeWidth(dp(3));
        // the played part runs from a lighter accent into a violet-tinted accent over the whole bar's length
        if (parvaWaveShader == null || parvaWaveX0 != x0 || parvaWaveX1 != x0 + barWidth || parvaWaveColor != color) {
            parvaWaveX0 = x0;
            parvaWaveX1 = x0 + barWidth;
            parvaWaveColor = color;
            parvaWaveShader = new android.graphics.LinearGradient(x0, 0, x0 + barWidth, 0,
                    ColorUtils.blendARGB(color, 0xffffffff, 0.22f), ColorUtils.blendARGB(color, 0xffa27bff, 0.5f), android.graphics.Shader.TileMode.CLAMP);
        }
        parvaStroke.setColor(0xffffffff);
        parvaStroke.setShader(parvaWaveShader);
        parvaStroke.setAlpha((int) (255 * alpha));
        canvas.drawPath(parvaWave, parvaStroke);
        parvaStroke.setShader(null);
        if (motion) {
            cell.invalidate();
        }
    }

    private StaticLayout parvaText(CharSequence text, android.text.TextPaint paint) {
        StaticLayout layout = parvaLayouts.get(text);
        if (layout == null) {
            if (parvaLayouts.size() > 24) parvaLayouts.clear();
            layout = new StaticLayout(text, paint, (int) Math.ceil(android.text.Layout.getDesiredWidth(text, paint)) + 1,
                    android.text.Layout.Alignment.ALIGN_NORMAL, 1.0f, 0.0f, false);
            parvaLayouts.put(text, layout);
        }
        return layout;
    }

    private void parvaDraw(Canvas canvas, float tx) {
        parvaPaints();
        final MessageObject message = cell.currentMessageObject;
        final boolean out = message.isOutOwner();
        final MediaController controller = MediaController.getInstance();
        final boolean playing = controller.isPlayingMessage(message);
        final boolean running = playing && !controller.isMessagePaused();
        final boolean dark = Theme.isCurrentThemeDark();
        final int accent = cell.getThemedColor(out ? Theme.key_chat_outAudioSeekbarFill : Theme.key_chat_inAudioSeekbarFill);
        final int sub = Theme.chat_audioTimePaint.getColor();
        final int warn = out ? 0xffffc977 : dark ? 0xffffb547 : 0xffe0850c;
        final int okColor = out ? 0xffa6f5c0 : dark ? 0xff4cd07d : 0xff2e9e55;

        final boolean uploading = cell.buttonState == 4 && message.isOut() && (message.isSending() || message.isEditing());
        final boolean loading = cell.isMusicTransferring() && !uploading;
        final int miniProgress = cell.getHasMiniProgress();
        final boolean saved = miniProgress == 1 || miniProgress == 0 && (cell.buttonState == 0 || cell.buttonState == 1) || message.mediaExists;
        final boolean ours = parvaTransferMessage == message && parvaTotal > 0;
        final long total = ours ? parvaTotal : cell.documentAttach.size;
        final long done = ours ? parvaDone : message.loadedFileSize;
        final int state = tw.nekomimi.nekogram.helpers.MusicBubbleState.state(uploading, loading, saved, done, total, playing);
        final float fraction = tw.nekomimi.nekogram.helpers.MusicBubbleState.fraction(done, total);
        final int tone;
        switch (tw.nekomimi.nekogram.helpers.MusicBubbleState.tone(state)) {
            case tw.nekomimi.nekogram.helpers.MusicBubbleState.TONE_ACCENT: tone = accent; break;
            case tw.nekomimi.nekogram.helpers.MusicBubbleState.TONE_WARN: tone = warn; break;
            case tw.nekomimi.nekogram.helpers.MusicBubbleState.TONE_OK: tone = okColor; break;
            default: tone = sub;
        }

        // cover: a gradient for tracks without artwork, the artwork on top once it is loaded
        final float size = dp(PARVA_COVER);
        final float x = tx + cell.buttonX;
        final float y = cell.buttonY;
        final float radius = dp(14);
        parvaRect.set(x, y, x + size, y + size);
        if (parvaCoverShader == null || parvaShaderX != x || parvaShaderY != y) {
            final int[] colors = PARVA_COVERS[(int) (Math.abs(cell.documentAttach.id) % PARVA_COVERS.length)];
            parvaCoverShader = new android.graphics.RadialGradient(x + size * 0.3f, y + size * 0.3f, size * 1.1f, colors, PARVA_STOPS, android.graphics.Shader.TileMode.CLAMP);
            parvaShaderX = x;
            parvaShaderY = y;
        }
        parvaPaint.setShader(parvaCoverShader);
        canvas.drawRoundRect(parvaRect, radius, radius, parvaPaint);
        parvaPaint.setShader(null);
        final org.telegram.messenger.ImageReceiver artwork = cell.radialProgress.overlayImageView;
        if (artwork.hasImageSet()) {
            final int oldRadius = cell.radialProgress.getRadius();
            artwork.setRoundRadius((int) radius);
            artwork.setImageCoords(x, y, size, size);
            artwork.draw(canvas);
            artwork.setRoundRadius(oldRadius);
        }
        parvaPaint.setColor(cell.buttonPressed != 0 ? 0x80000000 : 0x4d000000);
        parvaRect.set(x, y, x + size, y + size);
        canvas.drawRoundRect(parvaRect, radius, radius, parvaPaint);

        // v2: a border traces the cover while it downloads or uploads, then glows and fades
        if (parvaCoverTrace == null) {
            parvaCoverTrace = new tw.nekomimi.nekogram.ui.ParvaMediaTrace();
        }
        final boolean transferring = state == tw.nekomimi.nekogram.helpers.MusicBubbleState.DOWNLOADING || state == tw.nekomimi.nekogram.helpers.MusicBubbleState.UPLOADING;
        final float gap = dp(3.5f);
        if (parvaCoverTrace.draw(canvas, message, x - gap, y - gap, x + size + gap, y + size + gap, radius + gap,
                transferring, uploading ? cell.radialProgress.getProgress() : fraction, saved || out && !message.isSending(), accent)) {
            cell.invalidate();
        }

        final float cx = x + size / 2f, cy = y + size / 2f;
        if (cell.buttonState == 4) {
            final float p = cell.radialProgress.getProgress();
            parvaRing(canvas, cx, cy, dp(19), dp(3.5f), 0x40ffffff, uploading ? 0xffffffff : accent, p);
            parvaPercentPaint.setColor(0xffffffff);
            canvas.drawText((int) (p * 100) + "%", cx, cy + dp(4), parvaPercentPaint);
        } else if (running || cell.buttonState != 2) {
            // the equalizer's bars slide into the play triangle on pause, and back out of it on play
            final long now = android.os.SystemClock.uptimeMillis();
            final float target = running ? 1f : 0f;
            if (parvaEqMessage != message) {
                parvaEqMessage = message;
                parvaEqMorph = target;
                parvaEqTime = now;
            }
            final long dt = Math.min(64, now - parvaEqTime);
            parvaEqTime = now;
            parvaEqMorph = tw.nekomimi.nekogram.ui.ParvaMediaDraw.motionAllowed()
                    ? tw.nekomimi.nekogram.helpers.ParvaRedesign.stepMorph(parvaEqMorph, target, dt) : target;
            parvaEqualizerToPlay(canvas, cx, cy, parvaEqMorph);
            if (parvaEqMorph != target) {
                cell.invalidate();
            } else if (running) {
                cell.postInvalidateDelayed(50);
            }
        } else {
            parvaPaint.setColor(accent);
            parvaRect.set(cx - dp(16), cy - dp(16), cx + dp(16), cy + dp(16));
            canvas.drawRoundRect(parvaRect, dp(10), dp(10), parvaPaint);
            parvaArrow(canvas, cx, cy, dp(13), 0xffffffff, dp(2));
        }

        // streaming download control, where Telegram has its mini button (same touch area)
        if (miniProgress == 2 && cell.miniButtonState >= 0) {
            final float bx = x + size - dp(4), by = y + size - dp(4);
            parvaPaint.setColor(cell.getThemedColor(out ? Theme.key_chat_outBubble : Theme.key_chat_inBubble));
            canvas.drawCircle(bx, by, dp(13), parvaPaint);
            if (cell.miniButtonState == 0) {
                parvaPaint.setColor(state == tw.nekomimi.nekogram.helpers.MusicBubbleState.STOPPED ? warn : accent);
                canvas.drawCircle(bx, by, dp(11), parvaPaint);
                parvaArrow(canvas, bx, by, dp(10), 0xffffffff, dp(1.7f));
            } else {
                parvaPaint.setColor(0xe6101820);
                canvas.drawCircle(bx, by, dp(11), parvaPaint);
                parvaRing(canvas, bx, by, dp(8.5f), dp(2), 0x40ffffff, accent, cell.radialProgress.getProgress());
                parvaCross(canvas, bx, by, dp(6), 0xffffffff, dp(1.6f));
            }
        }

        // title and performer
        canvas.save();
        canvas.translate(tx + cell.timeAudioX + songX, y + dp(1));
        songLayout.draw(canvas);
        canvas.restore();
        canvas.save();
        canvas.translate(tx + cell.timeAudioX + performerX, y + dp(21));
        performerLayout.draw(canvas);
        canvas.restore();

        // chips
        final float chipsRight = x + parvaBarWidth();
        float chipX = tx + cell.timeAudioX;
        final float chipY = y + dp(40);
        if (state == tw.nekomimi.nekogram.helpers.MusicBubbleState.STOPPED) {
            chipX = parvaChip(canvas, chipX, chipY, org.telegram.messenger.LocaleController.formatString(org.telegram.messenger.R.string.ParvaMusicStateStopped,
                    tw.nekomimi.nekogram.helpers.MusicTransferInfo.percent(done, total) + "%"), warn, chipsRight);
        } else {
            if (parvaFormat != null) chipX = parvaChip(canvas, chipX, chipY, parvaFormat, sub, chipsRight);
            if (parvaKbps != null && state != tw.nekomimi.nekogram.helpers.MusicBubbleState.UPLOADING) {
                chipX = parvaChip(canvas, chipX, chipY, parvaKbps, sub, chipsRight);
            }
            if (parvaSize != null && state != tw.nekomimi.nekogram.helpers.MusicBubbleState.DOWNLOADING) {
                if (saved && !uploading && state != tw.nekomimi.nekogram.helpers.MusicBubbleState.SAVED) {
                    parvaChip(canvas, chipX, chipY, "✓ " + parvaSize, okColor, chipsRight);
                } else {
                    parvaChip(canvas, chipX, chipY, parvaSize, sub, chipsRight);
                }
            }
        }

        // bar: Telegram's seek bar while it plays (buffered = downloaded part), else the transfer or saved state
        final boolean showSeekbar = playing;
        if (showSeekbar && toSeekBarProgress != 1f) {
            toSeekBarProgress = Math.min(1f, toSeekBarProgress + 16f / 100f);
            cell.invalidate();
        } else if (!showSeekbar && toSeekBarProgress != 0) {
            toSeekBarProgress = Math.max(0f, toSeekBarProgress - 16f / 100f);
            cell.invalidate();
        }
        final float barWidth = parvaBarWidth();
        float seekY = cell.seekBarY;
        if (cell.transitionParams.animateBackgroundBoundsInner) {
            seekY += cell.transitionParams.deltaTop;
        }
        final float barCy = seekY + dp(12);
        final int track = ColorUtils.setAlphaComponent(sub, 0x38);
        if (toSeekBarProgress > 0) {
            cell.seekBar.setSize((int) barWidth + dp(24), dp(24));
            cell.seekBar.setLineHeight(dp(4));
            // v2: while it plays, the played part is a gentle wave (drawn below); dragging shows Telegram's line
            final boolean wave = running && !cell.seekBar.isDragging();
            cell.seekBar.setColors(track, ColorUtils.setAlphaComponent(sub, 0x70), wave ? 0 : running ? accent : warn, running ? accent : warn,
                    cell.getThemedColor(out ? Theme.key_chat_outAudioSeekbarSelected : Theme.key_chat_inAudioSeekbarSelected));
            if (!saved) {
                cell.seekBar.setBufferedProgress(Math.max(message.bufferedProgress, Math.max(0f, fraction)));
            }
            if (toSeekBarProgress != 1f) {
                canvas.saveLayerAlpha(tx + cell.seekBarX, seekY, tx + cell.seekBarX + barWidth + dp(24), seekY + dp(24), (int) (255 * toSeekBarProgress), Canvas.ALL_SAVE_FLAG);
            } else {
                canvas.save();
            }
            canvas.translate(tx + cell.seekBarX, seekY);
            cell.seekBar.draw(canvas);
            canvas.restore();
            cell.seekBar.setLineHeight(dp(2));
            if (!cell.seekBar.isDragging()) {
                // getThumbX() is already the thumb's centre inside the bar (it includes half the thumb's width)
                final float thumbCx = tx + cell.seekBarX + cell.seekBar.getThumbX();
                if (running) {
                    parvaDrawWave(canvas, tx + cell.seekBarX + dp(12), thumbCx, barWidth, barCy, accent, toSeekBarProgress);
                }
                parvaThumb(canvas, thumbCx, barCy, toSeekBarProgress);
            }
        }
        if (toSeekBarProgress < 1f) {
            final float alpha = 1f - toSeekBarProgress;
            parvaRect.set(x, barCy - dp(2), x + barWidth, barCy + dp(2));
            parvaPaint.setColor(track);
            parvaPaint.setAlpha((int) (Color.alpha(track) * alpha));
            canvas.drawRoundRect(parvaRect, dp(2), dp(2), parvaPaint);
            float fill = -1;
            int fillColor = tone;
            if (state == tw.nekomimi.nekogram.helpers.MusicBubbleState.DOWNLOADING || state == tw.nekomimi.nekogram.helpers.MusicBubbleState.STOPPED) {
                fill = fraction;
            } else if (state == tw.nekomimi.nekogram.helpers.MusicBubbleState.UPLOADING) {
                fill = cell.radialProgress.getProgress();
            } else if (state == tw.nekomimi.nekogram.helpers.MusicBubbleState.SAVED) {
                fill = 1f;
                fillColor = ColorUtils.setAlphaComponent(okColor, 0x8c);
            }
            if (fill > 0) {
                parvaRect.set(x, barCy - dp(2), x + barWidth * fill, barCy + dp(2));
                parvaPaint.setColor(fillColor);
                parvaPaint.setAlpha((int) (Color.alpha(fillColor) * alpha));
                canvas.drawRoundRect(parvaRect, dp(2), dp(2), parvaPaint);
            }
        }

        // status line: time or amount, then the state as a coloured chip (the approved v2 footer)
        final CharSequence durationText = cell.durationLayout != null ? cell.durationLayout.getText() : "";
        String left = durationText.toString();
        String right = null;
        String chip = null;
        int chipColor = 0;
        boolean chipBars = false;
        final boolean details = tw.nekomimi.nekogram.NekoConfig.musicTransferInfo.Bool();
        final String percent = tw.nekomimi.nekogram.helpers.MusicTransferInfo.percent(done, total) + "%";
        final String speed = ours ? tw.nekomimi.nekogram.helpers.MusicTransferInfo.speed(parvaSpeed.current(android.os.SystemClock.elapsedRealtime())) : "";
        final String amount = total > 0 ? tw.nekomimi.nekogram.helpers.MusicTransferInfo.transferLines(done, total, 0)[0] : "";
        final String amountShort = amount.substring(0, amount.indexOf(" · ") > 0 ? amount.indexOf(" · ") : amount.length());
        boolean withSpeed = false;
        if (state == tw.nekomimi.nekogram.helpers.MusicBubbleState.DOWNLOADING) {
            if (!playing && details && !amount.isEmpty()) left = amountShort;
            chip = org.telegram.messenger.LocaleController.formatString(org.telegram.messenger.R.string.ParvaMusicStateDownload, percent);
            chipColor = warn;
            withSpeed = details && !speed.isEmpty();
        } else if (state == tw.nekomimi.nekogram.helpers.MusicBubbleState.UPLOADING) {
            if (details && !amount.isEmpty()) left = amountShort;
            chip = org.telegram.messenger.LocaleController.formatString(org.telegram.messenger.R.string.ParvaMusicStateUpload,
                    (int) (cell.radialProgress.getProgress() * 100) + "%");
            chipColor = accent;
            withSpeed = details && !speed.isEmpty();
        } else if (state == tw.nekomimi.nekogram.helpers.MusicBubbleState.STOPPED && details && !amount.isEmpty()) {
            right = amountShort;
        } else if (state == tw.nekomimi.nekogram.helpers.MusicBubbleState.PLAYING) {
            chip = org.telegram.messenger.LocaleController.getString(running ? org.telegram.messenger.R.string.ParvaVoicePlaying : org.telegram.messenger.R.string.ParvaMusicPaused);
            chipColor = running ? okColor : warn;
            chipBars = running;
        } else if (state == tw.nekomimi.nekogram.helpers.MusicBubbleState.SAVED) {
            chip = org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.ParvaMusicSaved) + " ✓";
            chipColor = okColor;
        }
        final float avail = cell.backgroundWidth - dp(28) - cell.timeWidth - dp(14);
        final float chipWidth = chip != null ? parvaStateChipWidth(chip, chipBars) + dp(8) : 0;
        CharSequence line = parvaStatus(withSpeed ? left + " · " + speed : left, right, null, sub, tone);
        if (Theme.chat_audioTimePaint.measureText(line, 0, line.length()) + chipWidth > avail) {
            line = parvaStatus(left, right, null, sub, tone);
            if (Theme.chat_audioTimePaint.measureText(line, 0, line.length()) + chipWidth > avail) {
                line = right != null ? parvaStatus(null, right, null, sub, tone) : "";
            }
        }
        final float lineTop = barCy + dp(9);
        float lineWidth = 0;
        if (line.length() > 0) {
            final StaticLayout status = parvaText(line, Theme.chat_audioTimePaint);
            lineWidth = status.getLineWidth(0);
            canvas.save();
            canvas.translate(x, lineTop);
            status.draw(canvas);
            canvas.restore();
        }
        if (chip != null) {
            final float chipCy = lineTop + Theme.chat_audioTimePaint.getTextSize() * 0.62f;
            parvaStateChip(canvas, x + (lineWidth > 0 ? lineWidth + dp(8) : 0), chipCy, chip, chipColor, chipBars);
        }
    }

    private static float parvaStateChipWidth(String text, boolean bars) {
        parvaPaints();
        return dp(8) + (bars ? dp(9) + dp(4) : 0) + parvaChipPaint.measureText(text) + dp(8);
    }

    /** A state chip: tinted pill, coloured text, and small moving bars while it plays. */
    private static void parvaStateChip(Canvas canvas, float left, float cy, String text, int color, boolean bars) {
        final float w = parvaStateChipWidth(text, bars), h = dp(18);
        parvaRect.set(left, cy - h / 2f, left + w, cy + h / 2f);
        parvaPaint.setColor(ColorUtils.setAlphaComponent(color, 0x2e));
        canvas.drawRoundRect(parvaRect, h / 2f, h / 2f, parvaPaint);
        float tx = left + dp(8);
        if (bars) {
            final long t = android.os.SystemClock.elapsedRealtime();
            parvaPaint.setColor(color);
            final float bw = dp(1.8f), gap = dp(1.8f), maxH = dp(8);
            for (int i = 0; i < 3; i++) {
                final float bh = parvaEqHeight(i, t, maxH);
                parvaRect.set(tx + i * (bw + gap), cy + maxH / 2f - bh, tx + i * (bw + gap) + bw, cy + maxH / 2f);
                canvas.drawRoundRect(parvaRect, bw / 2f, bw / 2f, parvaPaint);
            }
            tx += dp(9) + dp(4);
        }
        parvaChipPaint.setColor(color);
        final Paint.FontMetrics fm = parvaChipPaint.getFontMetrics();
        canvas.drawText(text, tx, cy - (fm.ascent + fm.descent) / 2f, parvaChipPaint);
    }

    private static CharSequence parvaStatus(String left, String right, String speed, int sub, int tone) {
        final android.text.SpannableStringBuilder b = new android.text.SpannableStringBuilder();
        if (left != null && !left.isEmpty()) {
            b.append(left, new android.text.style.ForegroundColorSpan(sub), 0);
        }
        if (right != null) {
            if (b.length() > 0) b.append(" · ", new android.text.style.ForegroundColorSpan(sub), 0);
            b.append(right + (speed != null ? " · " + speed : ""), new android.text.style.ForegroundColorSpan(tone), 0);
        }
        // the span colours are part of the cache key's equality through toString + colours
        return new ParvaKey(b, sub, tone);
    }

    /** A spanned line whose equality includes its colours, so cached layouts are reused only for the same look. */
    private static final class ParvaKey implements CharSequence, android.text.Spanned {
        private final android.text.SpannableStringBuilder text;
        private final int sub, tone;

        ParvaKey(android.text.SpannableStringBuilder text, int sub, int tone) {
            this.text = text;
            this.sub = sub;
            this.tone = tone;
        }

        @Override public int length() { return text.length(); }
        @Override public char charAt(int index) { return text.charAt(index); }
        @Override public CharSequence subSequence(int start, int end) { return text.subSequence(start, end); }
        @Override public String toString() { return text.toString(); }
        @Override public <T> T[] getSpans(int start, int end, Class<T> type) { return text.getSpans(start, end, type); }
        @Override public int getSpanStart(Object tag) { return text.getSpanStart(tag); }
        @Override public int getSpanEnd(Object tag) { return text.getSpanEnd(tag); }
        @Override public int getSpanFlags(Object tag) { return text.getSpanFlags(tag); }
        @Override public int nextSpanTransition(int start, int limit, Class type) { return text.nextSpanTransition(start, limit, type); }
        @Override public boolean equals(Object o) {
            return o instanceof ParvaKey && ((ParvaKey) o).sub == sub && ((ParvaKey) o).tone == tone && o.toString().equals(toString());
        }
        @Override public int hashCode() { return toString().hashCode() * 31 + sub * 7 + tone; }
    }

    /**
     * [Parva] voice footer: a small coloured label after the duration instead of Telegram's unread dot.
     * It says only what the client knows: not played yet (the same flag as the dot), playing, or
     * downloading with its percentage. Returns false where Telegram's dot stays.
     */
    private boolean parvaVoiceState(Canvas canvas, int timeAudioX, float yoffset) {
        final MessageObject message = cell.currentMessageObject;
        if (message.type == MessageObject.TYPE_TEXT || !tw.nekomimi.nekogram.helpers.ParvaRedesign.voiceShape(
                tw.nekomimi.nekogram.NekoConfig.parvaRedesign(), message.isVoice() && !message.isVoiceOnce())) {
            return false;
        }
        final MediaController controller = MediaController.getInstance();
        final String label;
        switch (tw.nekomimi.nekogram.helpers.ParvaRedesign.voiceLabel(cell.buttonState == 4,
                controller.isPlayingMessage(message) && !controller.isMessagePaused(), message.isContentUnread())) {
            case tw.nekomimi.nekogram.helpers.ParvaRedesign.VOICE_LABEL_DOWNLOADING:
                label = org.telegram.messenger.LocaleController.formatString(org.telegram.messenger.R.string.ParvaMusicStateDownload,
                        (int) (cell.radialProgress.getProgress() * 100) + "%");
                break;
            case tw.nekomimi.nekogram.helpers.ParvaRedesign.VOICE_LABEL_PLAYING:
                label = org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.ParvaVoicePlaying);
                break;
            case tw.nekomimi.nekogram.helpers.ParvaRedesign.VOICE_LABEL_UNPLAYED:
                label = org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.ParvaVoiceUnplayed);
                break;
            default:
                return true;
        }
        parvaPaints();
        final int color = cell.getThemedColor(message.isOutOwner() ? Theme.key_chat_outVoiceSeekbarFill : Theme.key_chat_inVoiceSeekbarFill);
        final float x = timeAudioX + cell.timeWidthAudio + dp(8);
        final float top = dp(43) + cell.namesOffset + cell.getMediaOffsetY() + yoffset;
        // room up to the message time; when the label does not fit, Telegram's dot stays
        final float maxX = x + Math.max(0, cell.backgroundWidth - dp(66 + 8) - cell.timeWidthAudio - cell.timeWidth - dp(20));
        return parvaChip(canvas, x, top, label, color, maxX) != maxX || label.isEmpty();
    }

    private float parvaChip(Canvas canvas, float x, float top, String text, int color, float maxX) {
        final StaticLayout layout = parvaText(text, parvaChipPaint);
        final float width = layout.getLineWidth(0) + dp(12);
        if (x + width > maxX) return maxX;
        parvaRect.set(x, top, x + width, top + dp(16));
        parvaPaint.setColor(color);
        parvaPaint.setAlpha((int) (Color.alpha(color) * 0.16f));
        canvas.drawRoundRect(parvaRect, dp(8), dp(8), parvaPaint);
        parvaChipPaint.setColor(color);
        canvas.save();
        canvas.translate(x + dp(6), top + (dp(16) - layout.getHeight()) / 2f);
        layout.draw(canvas);
        canvas.restore();
        return x + width + dp(5);
    }

    private static void parvaRing(Canvas canvas, float cx, float cy, float r, float stroke, int trackColor, int color, float progress) {
        parvaStroke.setStrokeWidth(stroke);
        parvaStroke.setColor(trackColor);
        canvas.drawCircle(cx, cy, r, parvaStroke);
        parvaStroke.setColor(color);
        parvaRect.set(cx - r, cy - r, cx + r, cy + r);
        canvas.drawArc(parvaRect, -90, 360 * Math.max(0.02f, Math.min(1f, progress)), false, parvaStroke);
    }

    private static void parvaEqualizer(Canvas canvas, float cx, float cy, float maxHeight, int color) {
        final long t = android.os.SystemClock.elapsedRealtime();
        final float w = dp(3.5f), gap = dp(3);
        final float left = cx - (4 * w + 3 * gap) / 2f;
        parvaPaint.setColor(color);
        for (int i = 0; i < 4; i++) {
            final float h = parvaEqHeight(i, t, maxHeight);
            parvaRect.set(left + i * (w + gap), cy + maxHeight / 2f - h, left + i * (w + gap) + w, cy + maxHeight / 2f);
            canvas.drawRoundRect(parvaRect, w / 2f, w / 2f, parvaPaint);
        }
    }

    private static float parvaEqHeight(int i, long t, float maxHeight) {
        return maxHeight * (0.3f + 0.7f * (0.5f + 0.5f * (float) Math.sin(t / (130.0 + 40 * i) + i * 1.3)));
    }

    private float parvaEqMorph;
    private long parvaEqTime;
    private MessageObject parvaEqMessage;
    private static final android.graphics.Path parvaSlice = new android.graphics.Path();

    /**
     * morph 1: the white equalizer; morph 0: the play button (light disc, dark triangle). In between, each of the
     * four bars moves to a quarter of the triangle (the triangle cut into four vertical slices), so the bars close
     * up into the triangle while the disc grows in behind them and the bars turn dark.
     */
    private static void parvaEqualizerToPlay(Canvas canvas, float cx, float cy, float morph) {
        final float p = 1f - Math.max(0f, Math.min(1f, morph));
        final float e = p * p * (3f - 2f * p);
        if (e > 0f) {
            parvaPaint.setColor(0xebffffff);
            parvaPaint.setAlpha((int) (0xeb * e));
            final float half = dp(16) * (0.55f + 0.45f * e);
            parvaRect.set(cx - half, cy - half, cx + half, cy + half);
            canvas.drawRoundRect(parvaRect, half * 0.62f, half * 0.62f, parvaPaint);
        }
        if (e <= 0f) {
            parvaEqualizer(canvas, cx, cy, dp(20), 0xffffffff);
            return;
        }
        if (e >= 1f) {
            parvaPlay(canvas, cx + dp(1.5f), cy, dp(16), 0xff121a24);
            return;
        }
        final long t = android.os.SystemClock.elapsedRealtime();
        final float maxHeight = dp(20);
        final float w = dp(3.5f), gap = dp(3);
        final float eqLeft = cx - (4 * w + 3 * gap) / 2f;
        final float eqBottom = cy + maxHeight / 2f;
        // the same triangle parvaPlay draws: r 16dp, shifted 1.5dp right
        final float r = dp(16), pcx = cx + dp(1.5f);
        final float triL = pcx - r * 0.32f, triR = pcx + r * 0.42f, triHalf = r * 0.42f;
        final float slice = (triR - triL) / 4f;
        parvaPaint.setColor(androidx.core.graphics.ColorUtils.blendARGB(0xffffffff, 0xff121a24, e));
        for (int i = 0; i < 4; i++) {
            final float h = parvaEqHeight(i, t, maxHeight);
            final float el = eqLeft + i * (w + gap), er = el + w, et = eqBottom - h;
            final float al = triL + i * slice, ar = al + slice;
            final float hl = triHalf * (triR - al) / (triR - triL), hr = triHalf * (triR - ar) / (triR - triL);
            final float xl = AndroidUtilities.lerp(el, al, e), xr = AndroidUtilities.lerp(er, ar, e);
            parvaSlice.reset();
            parvaSlice.moveTo(xl, AndroidUtilities.lerp(et, cy - hl, e));
            parvaSlice.lineTo(xr, AndroidUtilities.lerp(et, cy - hr, e));
            parvaSlice.lineTo(xr, AndroidUtilities.lerp(eqBottom, cy + hr, e));
            parvaSlice.lineTo(xl, AndroidUtilities.lerp(eqBottom, cy + hl, e));
            parvaSlice.close();
            canvas.drawPath(parvaSlice, parvaPaint);
        }
    }

    private static void parvaPlay(Canvas canvas, float cx, float cy, float r, int color) {
        parvaPath.reset();
        parvaPath.moveTo(cx - r * 0.32f, cy - r * 0.42f);
        parvaPath.lineTo(cx + r * 0.42f, cy);
        parvaPath.lineTo(cx - r * 0.32f, cy + r * 0.42f);
        parvaPath.close();
        parvaPaint.setColor(color);
        canvas.drawPath(parvaPath, parvaPaint);
    }

    private static void parvaArrow(Canvas canvas, float cx, float cy, float h, int color, float stroke) {
        parvaStroke.setStrokeWidth(stroke);
        parvaStroke.setColor(color);
        canvas.drawLine(cx, cy - h / 2f, cx, cy + h / 2f, parvaStroke);
        parvaPath.reset();
        parvaPath.moveTo(cx - h * 0.36f, cy + h / 2f - h * 0.36f);
        parvaPath.lineTo(cx, cy + h / 2f);
        parvaPath.lineTo(cx + h * 0.36f, cy + h / 2f - h * 0.36f);
        canvas.drawPath(parvaPath, parvaStroke);
    }

    private static void parvaCross(Canvas canvas, float cx, float cy, float s, int color, float stroke) {
        parvaStroke.setStrokeWidth(stroke);
        parvaStroke.setColor(color);
        canvas.drawLine(cx - s / 2f, cy - s / 2f, cx + s / 2f, cy + s / 2f, parvaStroke);
        canvas.drawLine(cx + s / 2f, cy - s / 2f, cx - s / 2f, cy + s / 2f, parvaStroke);
    }

    void drawTranscribeButton(Canvas canvas, float transcribeAlpha, float playingRoundAlpha, int seekBarX) {
        canvas.save();
        int backgroundWidth = cell.getCurrentBackgroundRight() - cell.getCurrentBackgroundLeft() + dp(cell.pinnedBottom ? 6 : 0);
        int seekBarWidth = backgroundWidth - dp(92 + (cell.hasLinkPreview ? 10 : 0) + 36);
        if (cell.transcribeButton == null) {
            cell.transcribeButton = new TranscribeButton(cell, cell.seekBarWaveform) {
                @Override
                public void drawGradientBackground(Canvas canvas, Rect bounds, float alpha) {
                    Paint paint;
                    if (cell.currentMessageObject.shouldDrawWithoutBackground()) {
                        paint = cell.getThemedPaint(Theme.key_paint_chatActionBackground);
                    } else {
                        paint = cell.getThemedPaint(Theme.key_paint_chatTimeBackground);
                    }
                    int oldAlpha = paint.getAlpha();
                    paint.setAlpha((int) (oldAlpha * alpha));

                    cell.applyServiceShaderMatrix();
                    canvas.drawRect(bounds, paint);
                    if (paint == cell.getThemedPaint(Theme.key_paint_chatActionBackground) && cell.hasGradientService()) {
                        int oldAlpha2 = Theme.chat_actionBackgroundGradientDarkenPaint.getAlpha();
                        Theme.chat_actionBackgroundGradientDarkenPaint.setAlpha((int) (oldAlpha2 * alpha));
                        canvas.drawRect(bounds, Theme.chat_actionBackgroundGradientDarkenPaint);
                        Theme.chat_actionBackgroundGradientDarkenPaint.setAlpha(oldAlpha2);
                    }
                    paint.setAlpha(oldAlpha);
                }

                @Override
                protected void onOpen() {
                    cell.wasTranscriptionOpen = true;
                }
            };
            cell.transcribeButton.setOpen(cell.currentMessageObject.messageOwner != null && cell.currentMessageObject.messageOwner.voiceTranscriptionOpen && cell.currentMessageObject.messageOwner.voiceTranscriptionFinal && TranscribeButton.isVideoTranscriptionOpen(cell.currentMessageObject), false);
            cell.transcribeButton.setLoading(TranscribeButton.isTranscribing(cell.currentMessageObject), false);
            cell.transcribeButton.setLock(TranscribeButton.showTranscribeLock(cell.currentMessageObject), false);
        }
        if (cell.drawSideButton != 0) {
            transcribeX = AndroidUtilities.lerp(
                seekBarX + dp(13 + 8) + seekBarWidth,
                cell.sideStartX,
                1f - cell.getVideoTranscriptionProgress()
            );
            transcribeY = AndroidUtilities.lerp(
                cell.seekBarY + dp(3),
                cell.sideStartY - dp(32 + 8),
                1f - cell.getVideoTranscriptionProgress()
            );
        } else {
            transcribeX = AndroidUtilities.lerp(
                seekBarX + dp(13 + 8) + seekBarWidth,
                cell.currentMessageObject != null && cell.currentMessageObject.isOutOwner() ?
                    cell.getCurrentBackgroundLeft() - dp(32 + 8) + dp(28) * playingRoundAlpha :
                    cell.isCompactLayout() ?
                        // compact: next to the circle, also while it grows to its playing size
                        Math.min(cell.getPhotoImage().getImageX2() + dp(8), cell.getCompactRight() - dp(32)) :
                        cell.getCurrentBackgroundRight() + dp(8) - dp(40) * playingRoundAlpha,
                1f - cell.getVideoTranscriptionProgress()
            );
            float y = cell.layoutHeight + cell.transitionParams.deltaBottom - dp(28 - (cell.drawPinnedBottom ? 2 : 0));
            if (!cell.reactionsLayoutInBubble.isEmpty) {
                y -= cell.reactionsLayoutInBubble.getCurrentTotalHeight(cell.transitionParams.animateChangeProgress);
            }
            y = AndroidUtilities.lerp(y, dp(44) + cell.namesOffset + cell.getMediaOffsetY() - dp(1.7f), cell.getVideoTranscriptionProgress());
            y += dp(1.7f);
            transcribeY = AndroidUtilities.lerp(
                cell.seekBarY + dp(3),
                y - dp(12) - (cell.currentMessageObject.isOutOwner() ? 0 : dp(28) * playingRoundAlpha),
                1f - cell.getVideoTranscriptionProgress()
            );
        }
        cell.transcribeButton.setBounds(
            (int) transcribeX,
            (int) transcribeY,
            AndroidUtilities.lerp(dp(30), dp(32), 1f - cell.getVideoTranscriptionProgress()),
            AndroidUtilities.lerp(dp(24), dp(32), 1f - cell.getVideoTranscriptionProgress()),
            AndroidUtilities.lerp(dp(8), dp(16), 1f - cell.getVideoTranscriptionProgress())
        );
        cell.transcribeButton.setColor(
            ColorUtils.blendARGB(
                cell.getThemedColor(cell.isCompactLayout() ? Theme.key_chat_compact_sideButtonIcon : Theme.key_chat_serviceText),
                cell.getThemedColor(cell.currentMessageObject.isOutOwner() ? Theme.key_chat_outReactionButtonBackground : Theme.key_chat_inReactionButtonBackground),
                cell.documentAttachType == ChatMessageCell.DOCUMENT_ATTACH_TYPE_AUDIO ? 1 : cell.getVideoTranscriptionProgress()
            ),
            cell.getThemedColor(Theme.key_windowBackgroundWhiteGrayText),
            cell.currentMessageObject.isOut(),
            cell.documentAttachType == ChatMessageCell.DOCUMENT_ATTACH_TYPE_AUDIO ? 0 : 1f - cell.getVideoTranscriptionProgress()
        );
        cell.transcribeButton.draw(canvas, transcribeAlpha);
        canvas.restore();
    }

    void drawVoiceDuration(Canvas canvas, int timeAudioX, float yoffset) {
        canvas.save();
        canvas.translate(timeAudioX, dp(44) + cell.namesOffset + cell.getMediaOffsetY() + yoffset);
        cell.durationLayout.draw(canvas);
        canvas.restore();

        if (parvaVoiceState(canvas, timeAudioX, yoffset)) {
            return;
        }
        if (cell.currentMessageObject.type != MessageObject.TYPE_TEXT && cell.currentMessageObject.isContentUnread()) {
            Theme.chat_docBackPaint.setColor(cell.getThemedColor(cell.currentMessageObject.isOutOwner() ? Theme.key_chat_outVoiceSeekbarFill : Theme.key_chat_inVoiceSeekbarFill));
            canvas.drawCircle(timeAudioX + cell.timeWidthAudio + dp(6), dp(51) + cell.namesOffset + cell.getMediaOffsetY(), dp(3), Theme.chat_docBackPaint);
        }
    }
}
