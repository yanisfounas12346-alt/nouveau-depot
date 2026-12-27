package fr.mangavoice.app;

import java.util.HashSet;
import java.util.Set;

/** Main-thread state shared by the reader and resumed MangaVoice screens in this process. */
final class ChapterQueue {
    private final Set<Runnable> observers = new HashSet<>();
    private String current = "", next = "";
    private long revision;

    String current() { return current; }
    String next() { return next; }
    long revision() { return revision; }

    void observe(Runnable listener) {
        observers.add(listener);
        listener.run();
    }

    void detach(Runnable listener) { observers.remove(listener); }

    void start(String id) {
        current = id;
        next = "";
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
        for (Runnable observer : observers) observer.run();
    }
}
