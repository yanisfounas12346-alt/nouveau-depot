package fr.mangavoice.app;

import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Test;
import org.junit.runner.RunWith;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.assertTrue;

/** Exercise the packaged Gecko engine and the private-session extension without contacting a reader. */
@RunWith(AndroidJUnit4.class)
public class GeckoIntegrationTest {
    private static boolean ready(View view) {
        if (view instanceof TextView text
                && "Détection : en attente des images…".contentEquals(text.getText())) return true;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++)
                if (ready(group.getChildAt(i))) return true;
        }
        return false;
    }

    @Test public void privateExtensionStartsAndPlainHttpIsRefused() {
        try (ActivityScenario<GeckoBrowserActivity> screen = ActivityScenario.launch(GeckoBrowserActivity.class)) {
            AtomicBoolean started = new AtomicBoolean();
            long until = SystemClock.elapsedRealtime() + 45000;
            do {
                screen.onActivity(a -> started.set(ready(a.getWindow().getDecorView())));
                if (!started.get()) SystemClock.sleep(150);
            } while (!started.get() && SystemClock.elapsedRealtime() < until);
            assertTrue("Extension de détection indisponible en navigation privée", started.get());
            onView(withHint("Adresse HTTPS du lecteur")).perform(
                    replaceText("http://lecture.invalid/"), closeSoftKeyboard());
            onView(withText("Ouvrir")).perform(click());
            onView(withText("Saisis une adresse HTTPS valide.")).check(matches(isDisplayed()));
            onView(withText("Écouter les pages chargées")).check(matches(not(isEnabled())));
        }
    }
}
