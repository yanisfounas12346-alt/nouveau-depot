package fr.mangavoice.app;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class ChapterQueueTest {
    private final ChapterQueue queue = new ChapterQueue();

    @Test public void progressPreservesPickerAndDoesNotLeakAcrossChapters() {
        queue.start("A");
        long picker = queue.revision();
        queue.progress("A", false, 1, "Bonjour");
        assertEquals(ChapterQueue.State.PLAYING, queue.state());
        queue.progress("A", true, 2, "Salut");
        assertEquals(ChapterQueue.State.PAUSED, queue.state());
        assertEquals(2, queue.position());
        assertTrue(queue.choose(picker, "B"));
        queue.start(queue.complete("A"));
        queue.progress("A", false, 3, "Ancien chapitre");
        queue.result("Ancienne erreur");
        assertEquals(ChapterQueue.State.PREPARING, queue.state());
        assertEquals(0, queue.position());
        assertFalse(queue.detail().contains("Ancien"));
        queue.stop();
        queue.result("Lecture impossible");
        assertEquals(ChapterQueue.State.ERROR, queue.state());
        queue.start("A");
        queue.complete("A");
        queue.result(null);
        assertEquals(ChapterQueue.State.FINISHED, queue.state());
    }

    @Test public void onlyOneExplicitChoiceIsConsumedOnce() {
        assertFalse(queue.choose(queue.revision(), "B"));
        queue.start("A");
        assertFalse(queue.choose(queue.revision(), "A"));
        assertFalse(queue.choose(queue.revision(), "https://example.org"));
        assertTrue(queue.choose(queue.revision(), "B"));
        assertFalse(queue.choose(queue.revision(), "C"));
        assertEquals("", queue.complete("old"));
        assertEquals("B", queue.complete("A"));
        assertEquals("", queue.complete("A"));
        queue.start("B");
        assertEquals("", queue.complete("B"));
    }

    @Test public void stopOrExplicitPlaybackInvalidatesThePreviousSelection() {
        queue.start("A");
        long oldPicker = queue.revision();
        queue.stop();
        queue.start("A");
        assertFalse(queue.choose(oldPicker, "B"));
        assertTrue(queue.choose(queue.revision(), "B"));
        queue.start("C");
        assertEquals("", queue.next());
        assertTrue(queue.choose(queue.revision(), "A"));
        queue.stop();
        assertEquals("", queue.complete("C"));
    }

    @Test public void cancellationAndRemovalDoNotInterruptTheCurrentChapter() {
        queue.start("A");
        assertTrue(queue.choose(queue.revision(), "B"));
        queue.cancel();
        assertEquals("A", queue.current());
        assertEquals("", queue.next());
        assertTrue(queue.choose(queue.revision(), "C"));
        queue.remove("B");
        assertEquals("C", queue.next());
        queue.remove("C");
        assertEquals("A", queue.current());
        assertEquals("", queue.complete("A"));
        queue.start("D");
        assertTrue(queue.choose(queue.revision(), "E"));
        queue.remove("D");
        assertEquals("", queue.complete("D"));
    }

    @Test public void resumedScreensSeeThePendingChoiceAndCanDetach() {
        List<String> seen = new ArrayList<>();
        Runnable listener = () -> seen.add(queue.next());
        queue.start("A");
        assertTrue(queue.choose(queue.revision(), "B"));
        queue.observe(listener);
        queue.cancel();
        queue.detach(listener);
        queue.stop();
        assertEquals(java.util.Arrays.asList("B", ""), seen);
    }
}
