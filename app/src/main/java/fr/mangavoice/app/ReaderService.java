package fr.mangavoice.app;

import android.app.*;
import android.content.Intent;
import android.media.*;
import android.media.session.*;
import android.os.*;
import android.speech.tts.*;
import android.widget.Toast;
import java.io.File;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.json.JSONObject;

/** One utterance at a time, with an optional offline follow-up. Never fall back to a network voice. */
public class ReaderService extends Service {
    static final String PLAY="play", PAUSE="pause", NEXT="next", PREV="prev", STOP="stop", RESUME="resume";
    private static final String CHANNEL = "manga_playback";
    private static final int NOTIFICATION = 11;
    // The activity and service share the app process. Never persist an active session across death.
    static final ChapterQueue queue = new ChapterQueue();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService storage = Executors.newSingleThreadExecutor();
    private Future<?> loading;
    private int loadVersion;
    private boolean playWhenReady;
    private final List<Voice> voices = new ArrayList<>();
    private final AudioAttributes attributes = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
    private TextToSpeech tts;
    private MediaSession session;
    private AudioManager audio;
    private AudioFocusRequest focus;
    private boolean focused, playing, destroyed;
    private int index, generation;
    private String id = "", name = "MangaVoice";
    private List<Library.Line> lines = Collections.emptyList();

    @Override public void onCreate() {
        super.onCreate();
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL, "Lecture manga", NotificationManager.IMPORTANCE_LOW));
        audio = getSystemService(AudioManager.class);
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attributes).setWillPauseWhenDucked(true)
                .setOnAudioFocusChangeListener(change -> {
                    if (change < 0 && playing) pause();
                }, handler).build();
        session = new MediaSession(this, "MangaVoice");
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { resume(); }
            @Override public void onPause() { pause(); }
            @Override public void onSkipToNext() { skip(1); }
            @Override public void onSkipToPrevious() { skip(-1); }
            @Override public void onStop() { stopPlayback(); }
        });
        session.setActive(true);
        tts = new TextToSpeech(this, status -> handler.post(() -> initialize(status)));
    }

    private static boolean offlineFrench(Voice voice) {
        return voice != null && !voice.isNetworkConnectionRequired()
                && "fr".equals(voice.getLocale().getLanguage())
                && (voice.getFeatures() == null ||
                    !voice.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED));
    }

    private void initialize(int status) {
        if (destroyed) return;
        if (status != TextToSpeech.SUCCESS) { error("Moteur vocal indisponible"); return; }
        tts.setAudioAttributes(attributes);
        Set<Voice> all = tts.getVoices();
        if (all != null) for (Voice voice : all) if (offlineFrench(voice)) voices.add(voice);
        voices.sort(Comparator.comparing(Voice::getName));
        if (voices.isEmpty()) { error("Installe une voix française hors ligne dans Android"); return; }
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String utterance) {}
            @Override public void onDone(String utterance) {
                handler.post(() -> {
                    if (!playing || !token().equals(utterance)) return;
                    index++;
                    if (index < lines.size()) { save(); speak(); }
                    else {
                        index = 0;
                        String next = queue.complete(id);
                        if (next.isEmpty()) {
                            stopPlayback();
                            queue.result(null);
                        }
                        else prepare(next);
                    }
                });
            }
            @Override public void onError(String utterance) {
                handler.post(() -> {
                    if (playing && token().equals(utterance)) error("Erreur de synthèse vocale");
                });
            }
        });
        if (playing) speak();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (PLAY.equals(action)) {
            prepare(intent.getStringExtra("id"));
        } else if (STOP.equals(action) || queue.current().isEmpty()) stopPlayback();
        else if (PAUSE.equals(action)) pause();
        else if (RESUME.equals(action)) resume();
        else if (NEXT.equals(action)) skip(1);
        else if (PREV.equals(action)) skip(-1);
        return START_NOT_STICKY;
    }

    private void prepare(String requested) {
        clearChapter();
        if (requested == null || requested.isEmpty()) {
            error("Chapitre introuvable");
            return;
        }
        queue.start(requested);
        playWhenReady = true;
        update();
        int version = loadVersion;
        loading = storage.submit(() -> {
            try {
                JSONObject data = Library.read(this, requested);
                if (Thread.currentThread().isInterrupted()) return;
                List<Library.Line> loaded = Library.lines(data);
                String title = data.getString("name");
                int position = getSharedPreferences("progress", 0).getInt(requested, 0);
                handler.post(() -> {
                    if (version != loadVersion || destroyed) return;
                    loading = null;
                    if (loaded.isEmpty()) { error("Chapitre vide"); return; }
                    name = title;
                    lines = loaded;
                    id = requested;
                    index = Math.max(0, Math.min(loaded.size() - 1, position));
                    if (playWhenReady) resume();
                    else update();
                });
            } catch (Exception e) {
                handler.post(() -> {
                    if (version == loadVersion && !destroyed) error("Chapitre illisible");
                });
            }
        });
    }

    // Pausing a pending load changes its intent without discarding the decoded chapter.
    // Switching or stopping invalidates both the load and all outstanding utterances.
    private void clearChapter() {
        loadVersion++;
        if (loading != null) loading.cancel(true);
        loading = null;
        pause(false);
        queue.stop();
        id = "";
        name = "MangaVoice";
        lines = Collections.emptyList();
    }

    private void stopPlayback() {
        clearChapter();
        stopSelf();
    }

    // Reject late callbacks from a previous play, pause, skip or chapter.
    private String token() { return generation + ":" + index; }

    private void resume() {
        if (loading != null) {
            playWhenReady = true;
            update();
            return;
        }
        if (playing || destroyed || lines.isEmpty()) return;
        focused = audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        if (!focused) { error("Audio indisponible"); return; }
        playing = true;
        generation++;
        if (voices.isEmpty()) update();
        else speak();
    }

    private void pause() { pause(true); }

    private void pause(boolean publishState) {
        playWhenReady = false;
        playing = false;
        generation++;
        if (tts != null && !voices.isEmpty()) tts.stop();
        save();
        if (focused) { audio.abandonAudioFocusRequest(focus); focused = false; }
        if (publishState && !destroyed && (!lines.isEmpty() || loading != null)) update();
    }

    private void skip(int direction) {
        if (destroyed || lines.isEmpty()) return;
        generation++;
        if (!voices.isEmpty()) tts.stop();
        index = Math.max(0, Math.min(lines.size() - 1, index + direction));
        save();
        if (playing && !voices.isEmpty()) speak();
        else update();
    }

    private void speak() {
        Library.Line line = lines.get(index);
        int hash = line.speaker.hashCode();
        Voice selected = voices.get(Math.floorMod(hash, voices.size()));
        if (tts.setVoice(selected) != TextToSpeech.SUCCESS || !offlineFrench(tts.getVoice())) {
            error("Voix française hors ligne indisponible");
            return;
        }
        tts.setPitch(line.speaker.equalsIgnoreCase("Narrateur") ? 0.90f : 0.87f + Math.floorMod(hash,7) * 0.045f);
        float speed = getSharedPreferences("settings",0).getFloat("speed",1f);
        String emotion = line.emotion.toLowerCase(Locale.ROOT);
        if (emotion.contains("colère") || emotion.contains("anger")) speed *= 1.08f;
        else if (emotion.contains("trist") || emotion.contains("sad")) speed *= 0.90f;
        tts.setSpeechRate(speed);
        if (tts.speak(line.text, TextToSpeech.QUEUE_FLUSH, null, token()) == TextToSpeech.ERROR)
            error("Lecture impossible");
        else update();
    }

    private void error(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        stopPlayback();
        queue.result(message);
    }

    private void save() {
        if (id.isEmpty()) return;
        String chapter = id;
        int position = index;
        storage.execute(() -> {
            // Library.remove holds this same lock when deleting progress.
            synchronized (Library.class) {
                if (new File(Library.root(this), chapter + ".json").isFile())
                    getSharedPreferences("progress", 0).edit().putInt(chapter, position).apply();
            }
        });
    }

    private PendingIntent action(String action) {
        return PendingIntent.getService(this, action.hashCode(),
                new Intent(this, ReaderService.class).setAction(action),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private Notification notification() {
        boolean canPause = playing || playWhenReady;
        String subtitle = lines.isEmpty() ? "Préparation de la lecture"
                : (index + 1) + " / " + lines.size() + " · " + lines.get(index).speaker;
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(name).setContentText(subtitle)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setContentIntent(PendingIntent.getActivity(this, 0,
                        new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP),
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT))
                .setOnlyAlertOnce(true).setOngoing(canPause)
                .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_previous,
                        "Précédent", action(PREV)).build())
                .addAction(new Notification.Action.Builder(canPause ? android.R.drawable.ic_media_pause
                        : android.R.drawable.ic_media_play, canPause ? "Pause" : "Lire", action(canPause ? PAUSE : RESUME)).build())
                .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_next,
                        "Suivant", action(NEXT)).build())
                .addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,
                        "Arrêter", action(STOP)).build())
                .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken())
                        .setShowActionsInCompactView(0,1,2)).build();
    }

    private void update() {
        int state = playing ? PlaybackState.STATE_PLAYING :
                playWhenReady ? PlaybackState.STATE_BUFFERING : PlaybackState.STATE_PAUSED;
        session.setMetadata(new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, name)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, "MangaVoice").build());
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE |
                        PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_STOP)
                .setState(state,
                        PlaybackState.PLAYBACK_POSITION_UNKNOWN, playing ? 1f : 0f).build());
        startForeground(NOTIFICATION, notification());
        if (!lines.isEmpty() && (!playing || !voices.isEmpty())) {
            Library.Line line = lines.get(index);
            String header = (playing ? "Lecture" : "Pause") + " · page " + line.page
                    + " · passage " + (index + 1) + " / " + lines.size();
            queue.progress(id, !playing, index + 1, header + "\n" + line.speaker + " · " + line.text);
        }
    }

    @Override public void onDestroy() {
        destroyed = true;
        clearChapter();
        storage.shutdown();
        handler.removeCallbacksAndMessages(null);
        if (tts != null) tts.shutdown();
        session.setActive(false);
        session.release();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
