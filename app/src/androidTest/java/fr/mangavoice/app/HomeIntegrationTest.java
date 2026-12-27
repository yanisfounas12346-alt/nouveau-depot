package fr.mangavoice.app;

import android.os.SystemClock;
import android.widget.GridView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Test;
import org.junit.runner.RunWith;

import androidx.test.espresso.Espresso;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class HomeIntegrationTest {
    @Test public void searchRestoresQueryAndBackReturnsHome() {
        try (ActivityScenario<BakaHomeActivity> screen = ActivityScenario.launch(BakaHomeActivity.class)) {
            onView(withText("Toutes les applications")).perform(scrollTo(), click());
            AtomicBoolean loaded = new AtomicBoolean();
            long deadline = SystemClock.elapsedRealtime() + 10000;
            do {
                onView(isAssignableFrom(GridView.class)).check((view, error) -> {
                    if (error != null) throw error;
                    loaded.set(((GridView) view).getCount() > 0);
                });
                if (!loaded.get()) SystemClock.sleep(80);
            } while (!loaded.get() && SystemClock.elapsedRealtime() < deadline);
            assertTrue("Aucune activité LAUNCHER dans le profil de test", loaded.get());
            onView(isAssignableFrom(GridView.class)).check(matches(isDisplayed()));
            String hint = "Rechercher une application";
            onView(withHint(hint)).perform(replaceText("introuvable-21993587"), closeSoftKeyboard());
            onView(withText("Aucun résultat")).check(matches(isDisplayed()));
            screen.recreate();
            onView(withHint(hint)).check(matches(withText("introuvable-21993587")));
            Espresso.closeSoftKeyboard();
            pressBack();
            onView(withHint(hint)).check(matches(withText("")));
            pressBack();
            onView(withText("BAKA OS")).check(matches(isDisplayed()));
        }
    }

    @Test public void opensReaderAndSystemSelectionMenu() {
        try (ActivityScenario<BakaHomeActivity> screen = ActivityScenario.launch(BakaHomeActivity.class)) {
            onView(withText("MangaVoice")).perform(scrollTo(), click());
            onView(withText("Importer un chapitre")).perform(scrollTo()).check(matches(isDisplayed()));
            onView(withText("‹  Retour")).perform(scrollTo(), click());
            onView(withText("Réglages")).perform(scrollTo(), click());
            onView(withText("Revenir au lanceur d’origine")).check(matches(isDisplayed()));
            pressBack();
        }
    }
}
