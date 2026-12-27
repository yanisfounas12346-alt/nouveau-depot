package fr.mangavoice.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;

import java.util.ArrayList;
import java.util.Set;
import java.util.function.Consumer;

/** Foreground, single-utterance voice controls. Never falls back to a general recognizer. */
final class BakaSpeech {
    private final Activity activity;
    private final Consumer<String> status;
    private final Consumer<String> transcription;
    private final Handler main = new Handler(Looper.getMainLooper());
    private SpeechRecognizer mic;
    private BakaDictation dictation;
    private TextToSpeech speaker;
    private int generation;

    BakaSpeech(Activity activity, Consumer<String> status, Consumer<String> transcription) {
        this.activity = activity;
        this.status = status;
        this.transcription = transcription;
    }

    boolean available() {
        if (Build.VERSION.SDK_INT < 31) return false;
        try {
            return SpeechRecognizer.isOnDeviceRecognitionAvailable(activity);
        } catch (RuntimeException e) {
            return false;
        }
    }

    boolean listening() { return mic != null; }
    boolean reading() { return speaker != null; }

    void stop(String message) {
        generation++;
        main.removeCallbacksAndMessages(null);
        if (dictation != null) {
            dictation.cancel();
            dictation = null;
        }
        if (mic != null) {
            SpeechRecognizer previous = mic;
            mic = null;
            // System services can disconnect, for example on permission revocation.
            try { previous.cancel(); } catch (RuntimeException ignored) {}
            try { previous.destroy(); } catch (RuntimeException ignored) {}
        }
        if (speaker != null) {
            TextToSpeech previous = speaker;
            speaker = null;
            try { previous.stop(); } catch (RuntimeException ignored) {}
            try { previous.shutdown(); } catch (RuntimeException ignored) {}
        }
        status.accept(message);
    }

    void dictate(boolean requirePrefix) {
        stop("");
        if (Build.VERSION.SDK_INT < 31 || !available()) {
            status.accept("Dictée locale indisponible. Utilise le clavier.");
            return;
        }
        if (activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            status.accept("Micro non autorisé. Le clavier reste disponible.");
            return;
        }
        BakaDictation session = new BakaDictation(requirePrefix);
        dictation = session;
        try {
            mic = SpeechRecognizer.createOnDeviceSpeechRecognizer(activity);
            mic.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle params) {}
                @Override public void onBeginningOfSpeech() {}
                @Override public void onRmsChanged(float rms) {}
                @Override public void onBufferReceived(byte[] data) {}
                @Override public void onPartialResults(Bundle partial) {}
                @Override public void onEvent(int type, Bundle params) {}
                @Override public void onEndOfSpeech() {
                    if (session.active()) status.accept("Fin de dictée · transcription locale…");
                }
                @Override public void onResults(Bundle result) {
                    if (!session.active()) return;
                    ArrayList<String> values = result == null ? null :
                            result.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    String phrase = session.take(values == null || values.isEmpty() ? null : values.get(0));
                    if (phrase.isEmpty()) {
                        stop(requirePrefix ? "Dis « Baka » puis ta demande dans la même phrase."
                                : "Aucun mot reconnu. Réessaie ou utilise le clavier.");
                    } else if (phrase.length() > BakaCommand.MAX_INPUT) {
                        stop("Dictée trop longue. Essaie une phrase plus courte.");
                    } else {
                        stop("Vérifie le texte avant d’envoyer.");
                        transcription.accept(phrase);
                    }
                }
                @Override public void onError(int error) {
                    if (!session.active()) return;
                    stop(error == SpeechRecognizer.ERROR_NO_MATCH ||
                            error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                            ? "Aucun mot reconnu. Réessaie ou utilise le clavier."
                            : "Échec de la dictée locale. Vérifie le micro et la langue française hors ligne.");
                }
            });
            Intent request = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
                    .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                    .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
            status.accept(requirePrefix ? "Micro actif · dis « Baka » puis ta demande · 30 s maximum."
                    : "Micro actif · dicte une phrase.");
            mic.startListening(request);
            main.postDelayed(() -> {
                if (session.active()) stop("Dictée terminée. Réessaie ou utilise le clavier.");
            }, 30000);
        } catch (RuntimeException e) {
            stop("Impossible d’activer la dictée locale.");
        }
    }

    void read(String text) {
        stop("");
        if (text.isEmpty()) return;
        int id = generation;
        try {
            speaker = new TextToSpeech(activity, code -> main.post(() -> {
                if (id != generation) return;
                try {
                    if (code != TextToSpeech.SUCCESS || !selectVoice()) {
                        stop("Installe une voix française hors ligne dans les réglages Android.");
                        return;
                    }
                    speaker.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                        @Override public void onStart(String token) {}
                        @Override public void onDone(String token) { finish(""); }
                        @Override public void onError(String token) { finish("Lecture impossible."); }
                        private void finish(String message) {
                            main.post(() -> {
                                if (generation == id) stop(message);
                            });
                        }
                    });
                    int max = TextToSpeech.getMaxSpeechInputLength();
                    boolean clipped = text.length() > max;
                    status.accept(clipped ? "Lecture du début de la réponse…" : "Lecture à voix haute…");
                    if (speaker.speak(text.substring(0, Math.min(text.length(), max)),
                            TextToSpeech.QUEUE_FLUSH, null, "baka-" + id) == TextToSpeech.ERROR) {
                        stop("Lecture impossible.");
                    }
                } catch (RuntimeException e) {
                    stop("Moteur vocal indisponible.");
                }
            }));
            status.accept("Préparation de la voix locale…");
        } catch (RuntimeException e) {
            stop("Moteur vocal indisponible.");
        }
    }

    private boolean selectVoice() {
        Set<Voice> voices = speaker.getVoices();
        if (voices == null) return false;
        for (Voice voice : voices) {
            if ("fr".equals(voice.getLocale().getLanguage()) && !voice.isNetworkConnectionRequired()
                    && (voice.getFeatures() == null ||
                    !voice.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))
                    && speaker.setVoice(voice) == TextToSpeech.SUCCESS) {
                Voice selected = speaker.getVoice();
                if (selected != null && !selected.isNetworkConnectionRequired()
                        && selected.getName().equals(voice.getName())) return true;
            }
        }
        return false;
    }
}
