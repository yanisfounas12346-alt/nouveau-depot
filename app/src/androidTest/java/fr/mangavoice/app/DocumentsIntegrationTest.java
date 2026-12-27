package fr.mangavoice.app;

import android.content.Context;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.InputStream;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class DocumentsIntegrationTest {
    private static boolean containsText(View current, String value) {
        if (current instanceof TextView && value.contentEquals(((TextView) current).getText())) return true;
        if (current instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) current;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (containsText(group.getChildAt(i), value)) return true;
            }
        }
        return false;
    }

    /** Synchronize with debounced filtering and disk IO, neither runs on Espresso's queue. */
    private static void awaitText(ActivityScenario<DocumentsActivity> screen, String message) {
        AtomicBoolean ready = new AtomicBoolean(false);
        long deadline = SystemClock.elapsedRealtime() + 10000;
        while (SystemClock.elapsedRealtime() < deadline) {
            screen.onActivity(a -> ready.set(containsText(a.getWindow().getDecorView(), message)));
            if (ready.get()) return;
            SystemClock.sleep(50);
        }
        fail("Texte attendu absent après recherche : " + message);
    }

    @Test public void bundledOcrPersistenceSearchAndConfirmedRemoval() throws Exception {
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Context tests = InstrumentationRegistry.getInstrumentation().getContext();
        String text;
        try (InputStream input = tests.getAssets().open("chapitre/page-1.png")) {
            text = DocumentsActivity.recognize(input);
        }
        assertTrue(text.toLowerCase(Locale.FRANCE).contains("lune"));
        String title = "Test " + UUID.randomUUID();
        DocumentStore store = new DocumentStore(app.getFilesDir());
        store.save(title + "\n" + text);
        try (ActivityScenario<DocumentsActivity> screen = ActivityScenario.launch(DocumentsActivity.class)) {
            String hint = "Rechercher dans les textes";
            awaitText(screen, title);
            onView(withHint(hint)).perform(scrollTo(), replaceText("absence-" + title), closeSoftKeyboard());
            awaitText(screen, "Aucun résultat.");
            onView(withHint(hint)).perform(scrollTo(), replaceText("LUNE"), closeSoftKeyboard());
            awaitText(screen, title);
            onView(withText(title)).perform(scrollTo(), click());
            onView(withText("Texte local")).check(matches(isDisplayed()));
            onView(withText("Supprimer")).perform(click());
            onView(withText("Supprimer ce texte ?")).check(matches(isDisplayed()));
            onView(withText("Supprimer")).perform(click());
            awaitText(screen, "Texte supprimé.");
            assertTrue(store.search(title).isEmpty());
        } finally {
            for (DocumentStore.Entry entry : store.search(title)) store.remove(entry);
        }
    }
}
