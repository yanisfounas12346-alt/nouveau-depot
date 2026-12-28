package fr.mangavoice.app;

import android.widget.EditText;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.CoreMatchers.allOf;
import static org.hamcrest.CoreMatchers.containsString;

@RunWith(AndroidJUnit4.class)
public class ModulesIntegrationTest {
    @Test public void opensModulesFromHomeAndValidatesEstimate() {
        try (ActivityScenario<BakaHomeActivity> home = ActivityScenario.launch(BakaHomeActivity.class)) {
            onView(withContentDescription("Baka, ouvrir l’assistant local")).perform(scrollTo(), click());
            onView(withHint("Écris à Baka…")).perform(scrollTo()).check(matches(isDisplayed()));
            returnHome("Retour");

            onView(withText("Documents")).perform(scrollTo(), click());
            onView(withText("Importer une image")).perform(scrollTo()).check(matches(isDisplayed()));
            returnHome("‹  Retour");

            onView(withText("Opportunités · calcul de rentabilité")).perform(scrollTo(), click());
            onView(withText("Opportunités")).perform(scrollTo()).check(matches(isDisplayed()));
            onView(withText("Calculer la marge")).perform(scrollTo(), click());
            onView(withText(containsString("Soit 12,00 €/h"))).perform(scrollTo())
                    .check(matches(allOf(isDisplayed(), withText(containsString("cotisations · 18,00 €")))));

            onView(allOf(isAssignableFrom(EditText.class), withText("90")))
                    .perform(scrollTo(), replaceText("0"));
            // Espresso re-evaluates the matcher before each action. The field no longer says 90.
            androidx.test.espresso.Espresso.closeSoftKeyboard();
            onView(allOf(isAssignableFrom(EditText.class), withText("0"))).check(matches(isDisplayed()));
            onView(withText(containsString("Soit 12,00 €/h")))
                    .check(matches(withEffectiveVisibility(Visibility.GONE)));
            onView(withText("Calculer la marge")).perform(scrollTo(), click());
            onView(withText(containsString("minutes entières, supérieure à zéro")))
                    .perform(scrollTo()).check(matches(isDisplayed()));
            onView(withText(containsString("Soit 12,00 €/h"))).check(doesNotExist());
            returnHome("‹  Retour");
        }
    }

    private static void returnHome(String label) {
        onView(withText(label)).perform(scrollTo(), click());
        onView(withText("BAKA OS")).perform(scrollTo()).check(matches(isDisplayed()));
    }
}
