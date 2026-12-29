package fr.mangavoice.app;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.speech.SpeechRecognizer;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class AssistantIntegrationTest {
    private static Context app() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }

    private static void send(String command) {
        onView(withHint("Écris à Baka…")).perform(scrollTo(), replaceText(command), closeSoftKeyboard());
        onView(withText("Envoyer")).perform(scrollTo(), click());
    }

    @Test public void lightModePersistsAcrossScreens() {
        SharedPreferences options=app().getSharedPreferences("assistant_options",Context.MODE_PRIVATE);
        boolean previous=ModelActivity.lightMode(app());
        try {
            options.edit().putBoolean("light_mode",false).apply();
            try(ActivityScenario<ModelActivity> screen=ActivityScenario.launch(ModelActivity.class)){
                onView(withText("Mode léger · désactiver Qwen")).perform(scrollTo(),click());
                assertTrue(ModelActivity.lightMode(app()));
            }
            try(ActivityScenario<BakaAssistantActivity> screen=ActivityScenario.launch(BakaAssistantActivity.class)){
                onView(withSubstring("Mode léger · commandes locales")).perform(scrollTo()).check(matches(isDisplayed()));
                send("Que lis-tu ?");
                onView(withSubstring("Mode léger actif.")).check(matches(withSubstring("Gérer le modèle")));
            }
        } finally {options.edit().putBoolean("light_mode",previous).apply();}
    }

    @Test public void keyboardAndCancellationWorkWithoutMicrophonePermission() {
        int initial = app().checkSelfPermission(Manifest.permission.RECORD_AUDIO);
        try (ActivityScenario<BakaAssistantActivity> screen = ActivityScenario.launch(BakaAssistantActivity.class)) {
            if (initial == PackageManager.PERMISSION_DENIED && Build.VERSION.SDK_INT >= 31
                    && SpeechRecognizer.isOnDeviceRecognitionAvailable(app())) {
                onView(withText("Dicter")).perform(scrollTo(), click());
                onView(withText("Dicter avec le micro ?")).check(matches(isDisplayed()));
                onView(withText("Annuler")).perform(click());
            }
            send("appelle 0100000000");
            onView(withText("Ouvrir le clavier téléphonique ?")).check(matches(isDisplayed()));
            onView(withText("Annuler")).perform(click());
            onView(withText("Préparation annulée.")).perform(scrollTo()).check(matches(isDisplayed()));
            assertEquals(initial, app().checkSelfPermission(Manifest.permission.RECORD_AUDIO));
        }
    }

    @Test public void explicitMemoSurvivesRecreationCanBeEditedThenDeleted() {
        SharedPreferences store = app().getSharedPreferences("baka_personal", Context.MODE_PRIVATE);
        assertFalse("Exécuter sur un profil de test sans mémo.", store.contains("memo"));
        final String hint = "Mon mémo · 4 000 caractères maximum";
        try (ActivityScenario<BakaAssistantActivity> screen = ActivityScenario.launch(BakaAssistantActivity.class)) {
            onView(withText("Mon mémo")).perform(scrollTo(), click());
            onView(withHint(hint)).perform(replaceText("Note de test"), closeSoftKeyboard());
            onView(withText("Enregistrer")).perform(click());
            screen.recreate();
            onView(withText("Mon mémo")).perform(scrollTo(), click());
            onView(withHint(hint)).check(matches(withText("Note de test")))
                    .perform(replaceText("Note corrigée"), closeSoftKeyboard());
            onView(withText("Enregistrer")).perform(click());
            assertEquals("Note corrigée", store.getString("memo", ""));
            onView(withText("Mon mémo")).perform(scrollTo(), click());
            onView(withText("Options")).perform(click());
            onView(withText("Supprimer le mémo")).perform(click());
            onView(withText("Supprimer")).perform(click());
            assertFalse(store.contains("memo"));
        } finally {
            String saved = store.getString("memo", "");
            if ("Note de test".equals(saved) || "Note corrigée".equals(saved)) {
                store.edit().remove("memo").apply();
            }
        }
    }
}
