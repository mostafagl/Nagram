package org.telegram.tgnet;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.ApplicationLoader;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Which API layer this client declares to the server.
 *
 * <p>Telegram opens a new layer to official clients first; until it does the same for this app's
 * api_id, every request wrapped in the new layer fails with {@code CONNECTION_LAYER_INVALID}
 * (messages stay unsent, settings screens never load). The client then falls back to the previous
 * layer, whose changed response layouts TLRPC still reads (the {@code _layer233} classes), and tries
 * the newer layer again after {@link #RETRY_NEWER_AFTER_MS}.
 */
public final class LayerPolicy {

    /** The layer before {@link TLRPC#LAYER}; TLRPC must be able to read its responses. */
    public static final int FALLBACK_LAYER = 233;
    /** How long to stay on the fallback layer before trying the newer one again. */
    public static final long RETRY_NEWER_AFTER_MS = 3L * 24 * 60 * 60 * 1000;
    /** Requests failed by the layer switch itself are sent again, at most this many per process. */
    static final int MAX_RESENDS = 200;

    private static final String PREFS = "parva_layer";
    private static final String KEY_FALLBACK_UNTIL = "fallback_until";
    private static final String KEY_FALLBACK_FOR = "fallback_for_layer";
    private static final String KEY_DECLARED = "declared_layer_";
    private static long pendingRedeclare;

    private static long fallbackUntil = -1;
    private static boolean loaded;
    private static final AtomicInteger resends = new AtomicInteger();

    private LayerPolicy() {
    }

    /** The layer to declare at {@code now}, given the stored fallback deadline. */
    public static int layerFor(long now, long fallbackUntil) {
        // ">=": the rejection itself sets fallbackUntil = now + RETRY, and a check in the same millisecond must see it
        return fallbackUntil > 0 && now < fallbackUntil && now >= fallbackUntil - RETRY_NEWER_AFTER_MS ? FALLBACK_LAYER : TLRPC.LAYER;
    }

    /**
     * The new fallback deadline after the server rejected {@code rejectedLayer}, or {@code -1} when there
     * is nothing older to fall back to (the fallback layer itself was rejected).
     */
    public static long fallbackUntilAfterRejection(long now, int rejectedLayer) {
        return rejectedLayer == FALLBACK_LAYER ? -1 : now + RETRY_NEWER_AFTER_MS;
    }

    public static synchronized int current() {
        load();
        return layerFor(System.currentTimeMillis(), fallbackUntil);
    }

    /**
     * The server answered CONNECTION_LAYER_INVALID. Returns true when the client must switch to
     * {@link #FALLBACK_LAYER} now (it was on the newer layer).
     */
    public static synchronized boolean onLayerRejected() {
        load();
        final long now = System.currentTimeMillis();
        final int layer = layerFor(now, fallbackUntil);
        final long until = fallbackUntilAfterRejection(now, layer);
        if (until < 0) {
            return false;
        }
        fallbackUntil = until;
        try {
            prefs().edit().putLong(KEY_FALLBACK_UNTIL, until).putInt(KEY_FALLBACK_FOR, TLRPC.LAYER).apply();
        } catch (Exception ignore) {
        }
        return true;
    }

    /**
     * The layer for {@code account}'s native init. tgnet only sends initConnection again when the app
     * version changes, so when the layer differs from the one this account last declared, the init
     * versions are reset (see {@link ConnectionsManager#native_setLayer}) right after init.
     */
    public static synchronized int layerToDeclare(int account) {
        final int layer = current();
        try {
            final SharedPreferences p = prefs();
            final String key = KEY_DECLARED + account;
            if (p.getInt(key, layer) != layer) {
                pendingRedeclare |= 1L << Math.min(account, 63);
            }
            p.edit().putInt(key, layer).apply();
        } catch (Exception ignore) {
        }
        return layer;
    }

    /** Whether {@code account} must declare its layer again (the layer changed since it last did). Clears the mark. */
    public static synchronized boolean takeRedeclare(int account) {
        final long bit = 1L << Math.min(account, 63);
        final boolean r = (pendingRedeclare & bit) != 0;
        pendingRedeclare &= ~bit;
        return r;
    }

    /** Requests whose payload is freed once serialized can't be sent again from here. */
    public static boolean isResendable(TLObject object) {
        return !(object instanceof TLRPC.TL_upload_saveFilePart || object instanceof TLRPC.TL_upload_saveBigFilePart
                || object instanceof TLRPC.TL_messages_sendEncrypted || object instanceof TLRPC.TL_messages_sendEncryptedFile
                || object instanceof TLRPC.TL_messages_sendEncryptedMultiMedia || object instanceof TLRPC.TL_messages_sendEncryptedService);
    }

    /** Whether a request that failed with CONNECTION_LAYER_INVALID may be sent again on the fallback layer. */
    public static boolean mayResend() {
        return current() == FALLBACK_LAYER && resends.incrementAndGet() <= MAX_RESENDS;
    }

    private static void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        try {
            final SharedPreferences p = prefs();
            // A fallback recorded for another (older) newest layer says nothing about this one.
            if (p.getInt(KEY_FALLBACK_FOR, 0) == TLRPC.LAYER) {
                fallbackUntil = p.getLong(KEY_FALLBACK_UNTIL, -1);
            }
        } catch (Exception ignore) {
        }
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
