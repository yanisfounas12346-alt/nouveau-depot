package fr.mangavoice.app;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.*;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

/** Disposable profile, a real offline French TTS engine and the two Chromium canvas captures. */
@RunWith(AndroidJUnit4.class)
public class MangaPlaybackTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final Context app = instrumentation.getTargetContext();
    private final ChapterQueue queue = ReaderService.queue;

    private void command(String action) {
        app.startService(new Intent(app, ReaderService.class).setAction(action));
    }

    @Test public void capturesToSpeechWithPauseAndOfflineFollowUp() throws Exception {
        File root = Library.root(app);
        assertArrayEquals("Un profil vierge est nécessaire", new String[0],
                root.list((dir, name) -> name.endsWith(".json")));
        String capture = UUID.randomUUID().toString();
        File dir = new File(app.getCacheDir(), "gecko-" + capture);
        String next = UUID.randomUUID().toString();
        String title = "Retour au port " + capture;
        SharedPreferences saved = app.getSharedPreferences("progress", 0);
        AtomicReference<String> chapter = new AtomicReference<>();
        AtomicReference<String> error = new AtomicReference<>();
        CountDownLatch paused = new CountDownLatch(1);
        CountDownLatch finished = new CountDownLatch(1);
        AtomicBoolean requestPause = new AtomicBoolean(true);
        List<String> events = new java.util.concurrent.CopyOnWriteArrayList<>();
        Runnable observe = () -> {
            boolean second = next.equals(queue.current());
            ChapterQueue.State state = queue.state();
            String event = (second ? "B" : "A") + state + queue.position();
            if (events.isEmpty() || !events.get(events.size() - 1).equals(event)) events.add(event);
            if (state == ChapterQueue.State.PREPARING && !second) chapter.set(queue.current());
            if (state == ChapterQueue.State.PLAYING && !second && queue.position() == 2
                    && requestPause.getAndSet(false)) command(ReaderService.PAUSE);
            if (state == ChapterQueue.State.PAUSED) paused.countDown();
            if (state == ChapterQueue.State.ERROR) {
                error.set(queue.detail());
                paused.countDown();
                finished.countDown();
            }
            if (state == ChapterQueue.State.FINISHED) finished.countDown();
        };

        try {
            assertTrue(dir.mkdir());
            for (String file : new String[]{"1.jpg", "2.jpg"}) {
                try (InputStream source = instrumentation.getContext().getAssets().open("capture/" + file)) {
                    Files.copy(source, new File(dir, file).toPath());
                }
            }
            Library.save(app, next, "Suite", Arrays.asList(
                    new Library.Line("Narrateur", "Déjà lu.", "neutre", 1),
                    new Library.Line("Lina", "Nous sommes au port.", "joie", 2)));
            saved.edit().putInt(next, 1).apply();
            try (ActivityScenario<MainActivity> reader = ActivityScenario.launch(MainActivity.class)) {
                reader.onActivity(a -> {
                    queue.observe(observe);
                    a.onActivityResult(MainActivity.GECKO_PICK, Activity.RESULT_OK,
                            new Intent().putExtra("capture", capture).putExtra("count", 2).putExtra("title", title));
                });
                boolean reached = paused.await(90, TimeUnit.SECONDS);
                assertNull(error.get());
                assertTrue("Pause absente " + events, reached);
                assertNotNull(chapter.get());
                List<Library.Line> lines = Library.lines(Library.read(app, chapter.get()));
                String[] words = {"nuit", "lune", "brille", "port"};
                assertEquals(4, lines.size());
                for (int i = 0; i < words.length; i++) {
                    assertEquals(1 + i / 2, lines.get(i).page);
                    assertTrue(lines.get(i).text.toLowerCase(Locale.FRANCE).contains(words[i]));
                }
                assertFalse("Les JPEG temporaires ont été conservés", dir.exists());
                reader.onActivity(a -> {
                    assertEquals(ChapterQueue.State.PAUSED, queue.state());
                    assertEquals(2, queue.position());
                    assertTrue(queue.choose(queue.revision(), next));
                    command(ReaderService.RESUME);
                });
                // Keep the foreground media service running while the reader is no longer visible.
                reader.moveToState(Lifecycle.State.CREATED);
                reached = finished.await(60, TimeUnit.SECONDS);
                assertNull(error.get());
                assertTrue("Fin absente " + events, reached);
                assertTrue(events.toString(), Collections.indexOfSubList(events, Arrays.asList(
                        "APLAYING1", "APLAYING2", "APAUSED2", "APLAYING2", "APLAYING3", "APLAYING4")) >= 0);
                assertTrue(events.toString(), events.contains("BPLAYING2"));
                assertFalse(events.toString(), events.contains("BPLAYING1"));
                long until = SystemClock.elapsedRealtime() + 5000;
                while ((saved.getInt(chapter.get(), -1) != 0 || saved.getInt(next, -1) != 0)
                        && SystemClock.elapsedRealtime() < until) SystemClock.sleep(40);
                assertEquals(0, saved.getInt(chapter.get(), -1));
                assertEquals(0, saved.getInt(next, -1));
            }
        } finally {
            instrumentation.runOnMainSync(() -> queue.detach(observe));
            app.stopService(new Intent(app, ReaderService.class));
            MainActivity.deleteCapture(dir);
            Library.remove(app, next);
            if (chapter.get() != null) Library.remove(app, chapter.get());
        }
    }
}
