package fr.mangavoice.app;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Queue;
import java.util.Set;

import static org.junit.Assert.*;

public class BakaConversationTest {
    private static class Fake implements LocalAiEngine {
        Request current;
        Listener listener;
        int cancelled, closed;

        @Override public Set<Capability> capabilities() { return Collections.singleton(Capability.TEXT); }
        @Override public Cancellation generate(Request request, Listener listener) {
            current = request;
            this.listener = listener;
            return () -> cancelled++;
        }
        @Override public void close() { closed++; }
    }

    private static class Output implements BakaConversation.Output {
        String progress, complete;
        LocalAiEngine.Error error;
        @Override public void progress(String text) { progress = text; }
        @Override public void complete(String text) { complete = text; }
        @Override public void failure(LocalAiEngine.Error reason) { error = reason; }
    }

    private final Fake engine = new Fake();
    private final Queue<Runnable> main = new ArrayDeque<>();
    private final Output out = new Output();
    private final BakaConversation chat = new BakaConversation(main::add);

    private void drain() { while (!main.isEmpty()) main.remove().run(); }

    @Before public void setup() {
        chat.attach(engine);
    }

    @Test public void streamsAndKeepsOnlyCompletedTurns() {
        chat.ask("question", out);
        LocalAiEngine.Request first = engine.current;
        assertNull(first.image);
        engine.listener.onChunk("Bon");
        engine.listener.onChunk("jour");
        drain();
        assertEquals("Bonjour", out.progress);
        assertNull(out.complete);
        engine.listener.onComplete();
        engine.listener.onError(LocalAiEngine.Error.FAILED);
        drain();
        assertEquals("Bonjour", out.complete);
        assertNull(out.error);
        assertTrue(first.history.isEmpty());
        chat.ask("autre question", out);
        assertEquals(1, engine.current.history.size());
        assertEquals("question", engine.current.history.get(0).user);
        assertEquals("Bonjour", engine.current.history.get(0).assistant);
        assertEquals(0, engine.cancelled);
    }

    @Test public void ignoresStaleResponsesAfterCancellationOrReplacement() {
        chat.ask("annuler", out);
        LocalAiEngine.Listener stale = engine.listener;
        stale.onChunk("ignoré");
        chat.cancel();
        chat.ask("nouvelle", out);
        stale.onComplete();
        stale.onError(LocalAiEngine.Error.CANCELLED);
        drain();
        assertEquals(1, engine.cancelled);
        assertNull(out.progress);
        assertNull(out.complete);
        assertNull(out.error);
        assertTrue(engine.current.history.isEmpty());
    }

    @Test public void reportsModelErrorsAndBoundsMemory() {
        chat.ask("trop long", out);
        engine.listener.onChunk("x".repeat(8193));
        engine.listener.onComplete();
        drain();
        assertEquals(LocalAiEngine.Error.FAILED, out.error);
        assertEquals(1, engine.cancelled);
        assertNull(out.complete);
        chat.ask("essai", out);
        assertTrue(engine.current.history.isEmpty());
        engine.listener.onError(LocalAiEngine.Error.LOW_MEMORY);
        drain();
        assertEquals(LocalAiEngine.Error.LOW_MEMORY, out.error);
        chat.ask("encore", out);
        assertTrue(engine.current.history.isEmpty());
    }

    @Test public void clearsAndBoundsSessionHistory() {
        for (int i = 0; i < 6; i++) {
            chat.ask("q" + i, out);
            engine.listener.onChunk("réponse");
            engine.listener.onComplete();
            drain();
        }
        chat.ask("fin", out);
        assertEquals(4, engine.current.history.size());
        assertEquals("q2", engine.current.history.get(0).user);
        chat.clear();
        chat.ask("début", out);
        assertTrue(engine.current.history.isEmpty());
    }

    @Test public void releasesEngineInBackgroundWithoutLosingCompletedContext() {
        chat.ask("question", out);
        engine.listener.onChunk("réponse");
        engine.listener.onComplete();
        drain();
        chat.ask("interruption", out);
        chat.detach();
        assertEquals(1, engine.closed);
        assertEquals(1, engine.cancelled);
        assertFalse(chat.available());
        chat.ask("hors ligne", out);
        assertEquals(LocalAiEngine.Error.MODEL_MISSING, out.error);
        Fake next = new Fake();
        chat.attach(next);
        chat.ask("reprise", out);
        assertEquals(1, next.current.history.size());
        chat.close();
        assertEquals(1, next.closed);
    }
}
