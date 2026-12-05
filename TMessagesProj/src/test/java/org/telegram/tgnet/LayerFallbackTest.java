package org.telegram.tgnet;

import static org.junit.Assert.*;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.telegram.messenger.ApplicationLoader;

/**
 * Layer 233 is this fork's compatibility fallback. Exercise it independently of the newest layer,
 * and preserve the layer-233 and layer-234 wire-format fixtures when upgrading Telegram.
 */
@RunWith(RobolectricTestRunner.class)
@Config(application = android.app.Application.class, sdk = 28)
public class LayerFallbackTest {

    private static final int VECTOR = 0x1cb5c415;

    private static void emptyVectors(SerializedData d, int n) {
        for (int i = 0; i < n; i++) {
            d.writeInt32(VECTOR);
            d.writeInt32(0);
        }
    }

    private static void state(SerializedData d) {
        d.writeInt32(TLRPC.TL_updates_state.constructor);
        d.writeInt32(11); // pts
        d.writeInt32(12); // qts
        d.writeInt32(13); // date
        d.writeInt32(14); // seq
        d.writeInt32(15); // unread_count
    }

    private static SerializedData read(SerializedData written) {
        return new SerializedData(written.toByteArray());
    }

    @Test public void policyFallsBackOnceAndRetriesTheNewerLayerLater() {
        final long now = 1_000_000_000_000L;
        assertEquals(TLRPC.LAYER, LayerPolicy.layerFor(now, -1));
        final long until = LayerPolicy.fallbackUntilAfterRejection(now, TLRPC.LAYER);
        assertEquals(now + LayerPolicy.RETRY_NEWER_AFTER_MS, until);
        assertEquals(LayerPolicy.FALLBACK_LAYER, LayerPolicy.layerFor(now + 1, until));
        assertEquals("same millisecond as the rejection", LayerPolicy.FALLBACK_LAYER, LayerPolicy.layerFor(now, until));
        assertEquals(TLRPC.LAYER, LayerPolicy.layerFor(until, until));
        // Nothing older to fall back to.
        assertEquals(-1, LayerPolicy.fallbackUntilAfterRejection(now, LayerPolicy.FALLBACK_LAYER));
        // A clock set far back must not pin the client to the old layer.
        assertEquals(TLRPC.LAYER, LayerPolicy.layerFor(until - 2 * LayerPolicy.RETRY_NEWER_AFTER_MS, until));
        // Keep the established fallback covered by the wire-format fixtures below.
        // An upstream layer bump does not establish support for its immediate predecessor.
        assertEquals(233, LayerPolicy.FALLBACK_LAYER);
        assertTrue(TLRPC.LAYER > LayerPolicy.FALLBACK_LAYER);
    }

    @Test public void rejectionIsPersistedAndAppliesOnlyOnce() {
        Context context = ApplicationProvider.getApplicationContext();
        ApplicationLoader.applicationContext = context;
        context.getSharedPreferences("parva_layer", Context.MODE_PRIVATE).edit().clear().commit();
        assertEquals(TLRPC.LAYER, LayerPolicy.current());
        assertTrue(LayerPolicy.onLayerRejected());
        assertEquals(LayerPolicy.FALLBACK_LAYER, LayerPolicy.current());
        assertFalse("layer 233 rejected too: no further switch", LayerPolicy.onLayerRejected());
        assertTrue(LayerPolicy.mayResend());
        assertEquals(TLRPC.LAYER, context.getSharedPreferences("parva_layer", Context.MODE_PRIVATE).getInt("fallback_for_layer", 0));
    }

    @Test public void redeclaresAfterRestartOnlyWhenTheLayerChanged() {
        Context context = ApplicationProvider.getApplicationContext();
        ApplicationLoader.applicationContext = context;
        android.content.SharedPreferences p = context.getSharedPreferences("parva_layer", Context.MODE_PRIVATE);
        p.edit().clear().commit();
        int layer = LayerPolicy.layerToDeclare(7);
        assertFalse("first start: nothing declared before", LayerPolicy.takeRedeclare(7));
        p.edit().putInt("declared_layer_7", layer - 1).commit();
        assertEquals(layer, LayerPolicy.layerToDeclare(7));
        assertTrue(LayerPolicy.takeRedeclare(7));
        assertFalse("mark is cleared", LayerPolicy.takeRedeclare(7));
    }

    @Test public void freedPayloadsAreNotResent() {
        assertFalse(LayerPolicy.isResendable(new TLRPC.TL_upload_saveFilePart()));
        assertFalse(LayerPolicy.isResendable(new TLRPC.TL_messages_sendEncrypted()));
        assertTrue(LayerPolicy.isResendable(new TLRPC.TL_messages_sendMessage()));
    }

    @Test public void readsLayer233Dialogs() {
        SerializedData d = new SerializedData();
        d.writeInt32(0x15ba6c40); // messages.dialogs#15ba6c40 dialogs messages chats users
        emptyVectors(d, 4);
        SerializedData in = read(d);
        TLRPC.messages_Dialogs r = TLRPC.messages_Dialogs.TLdeserialize(in, in.readInt32(true), true);
        assertTrue(r instanceof TLRPC.TL_messages_dialogs);
        assertNull(r.topics);
        assertEquals(0, in.remaining());

        d = new SerializedData();
        d.writeInt32(0x71e094f3); // messages.dialogsSlice#71e094f3 count dialogs messages chats users
        d.writeInt32(42);
        emptyVectors(d, 4);
        in = read(d);
        r = TLRPC.messages_Dialogs.TLdeserialize(in, in.readInt32(true), true);
        assertTrue(r instanceof TLRPC.TL_messages_dialogsSlice);
        assertEquals(42, r.count);
        assertEquals(0, in.remaining());
    }

    @Test public void stillReadsLayer234Dialogs() {
        SerializedData d = new SerializedData();
        d.writeInt32(0xd1747044); // messages.dialogsSlice (234): flags count topics? dialogs messages chats users
        d.writeInt32(1);
        d.writeInt32(5);
        emptyVectors(d, 5);
        SerializedData in = read(d);
        TLRPC.messages_Dialogs r = TLRPC.messages_Dialogs.TLdeserialize(in, in.readInt32(true), true);
        assertTrue(r instanceof TLRPC.TL_messages_dialogsSlice);
        assertEquals(5, r.count);
        assertNotNull(r.topics);
        assertEquals(0, in.remaining());
    }

    @Test public void readsLayer233Difference() {
        SerializedData d = new SerializedData();
        d.writeInt32(0x00f49ca0); // updates.difference#f49ca0 new_messages new_encrypted other_updates chats users state
        emptyVectors(d, 5);
        state(d);
        SerializedData in = read(d);
        TLRPC.updates_Difference r = TLRPC.updates_Difference.TLdeserialize(in, in.readInt32(true), true);
        assertTrue(r instanceof TLRPC.TL_updates_difference);
        assertEquals(11, r.state.pts);
        assertEquals(0, in.remaining());

        d = new SerializedData();
        d.writeInt32(0xa8fb1981); // updates.differenceSlice#a8fb1981 ... intermediate_state
        emptyVectors(d, 5);
        state(d);
        in = read(d);
        r = TLRPC.updates_Difference.TLdeserialize(in, in.readInt32(true), true);
        assertTrue(r instanceof TLRPC.TL_updates_differenceSlice);
        assertEquals(15, r.intermediate_state.unread_count);
        assertEquals(0, in.remaining());
    }

    @Test public void readsLayer233PeerDialogs() {
        SerializedData d = new SerializedData();
        d.writeInt32(0x3371c354); // messages.peerDialogs#3371c354 dialogs messages chats users state
        emptyVectors(d, 4);
        state(d);
        SerializedData in = read(d);
        TLRPC.TL_messages_peerDialogs r = TLRPC.TL_messages_peerDialogs.TLdeserialize(in, in.readInt32(true), true);
        assertNotNull(r);
        assertEquals(14, r.state.seq);
        assertEquals(0, in.remaining());
    }

    @Test public void acceptsLayer233IdsWithUnchangedLayouts() {
        SerializedData d = new SerializedData();
        d.writeInt32(0x367617d3); // messages.forumTopics (233): flags count topics messages chats users pts
        d.writeInt32(0);
        d.writeInt32(3);
        emptyVectors(d, 4);
        d.writeInt32(99);
        SerializedData in = read(d);
        TLRPC.TL_messages_forumTopics r = TLRPC.TL_messages_forumTopics.TLdeserialize(in, in.readInt32(true), true);
        assertNotNull(r);
        assertEquals(3, r.count);
        assertEquals(0, in.remaining());
    }
}
