package fr.mangavoice.app;

import java.util.HashSet;
import java.util.Set;

/** Main-thread state shared by the reader and resumed MangaVoice screens in this process. */
final class ChapterQueue {
    enum State { IDLE, PREPARING, PLAYING, PAUSED, FINISHED, ERROR }
    private final Set<Runnable> observers = new HashSet<>();
    private String current = "", next = "";
    private State state = State.IDLE;
    private String detail = "";
    private int position;
    private long revision;

    String current() { return current; }
    String next() { return next; }
    long revision() { return revision; }
    State state() { return state; }
    String detail() { return detail; }
    int position() { return position; }

    // A passage change must not invalidate an open picker for the same chapter.
    void progress(String id, boolean paused, int number, String text) {
        if (current.isEmpty() || !current.equals(id)) return;
        state = paused ? State.PAUSED : State.PLAYING;
        position = number;
        detail = text;
        notifyViews();
    }

    void result(String error) {
        if (!current.isEmpty()) return;
        state = error == null ? State.FINISHED : State.ERROR;
        detail = error == null ? "Lecture terminée" : error;
        notifyViews();
    }

    void observe(Runnable listener) {
        observers.add(listener);
        listener.run();
    }

    void detach(Runnable listener) { observers.remove(listener); }

    void start(String id) {
        current = id;
        next = "";
        state = id.isEmpty() ? State.IDLE : State.PREPARING;
        detail = id.isEmpty() ? "" : "Préparation de la lecture…";
        position = 0;
        changed();
    }

    void stop() {
        if (!current.isEmpty()) start("");
    }

    /** Reject a picker left open across a stop, restart, or change of chapter. */
    boolean choose(long expectedRevision, String id) {
        if (revision != expectedRevision || current.isEmpty() || !next.isEmpty()
                || id == null || !id.matches("[A-Za-z0-9-]+") || current.equals(id)) return false;
        next = id;
        changed();
        return true;
    }

    void cancel() {
        if (next.isEmpty()) return;
        next = "";
        changed();
    }

    void remove(String id) {
        if (current.equals(id)) stop();
        else if (next.equals(id)) cancel();
    }

    /** Only the natural end of the last utterance may consume the pending choice. */
    String complete(String finished) {
        if (current.isEmpty() || !current.equals(finished)) return "";
        String target = next;
        stop();
        return target;
    }

    private void changed() {
        revision++;
        notifyViews();
    }

    private void notifyViews() {
        for (Runnable observer : new HashSet<>(observers)) observer.run();
    }
}
