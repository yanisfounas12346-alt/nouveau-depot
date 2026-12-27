package fr.mangavoice.app;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A single foreground utterance. Cancellation and recognition callbacks run on the UI thread. */
final class BakaDictation {
    private static final Pattern PREFIX = Pattern.compile("^baka[\\p{Zs},.!?:…]+", Pattern.CASE_INSENSITIVE);
    private final boolean requirePrefix;
    private boolean active = true;

    BakaDictation(boolean requirePrefix) {
        this.requirePrefix = requirePrefix;
    }

    boolean active() { return active; }
    void cancel() { active = false; }

    String take(String transcript) {
        if (!active) return "";
        active = false;
        if (transcript == null) return "";
        String phrase = transcript.trim();
        if (!requirePrefix) return phrase;
        Matcher prefix = PREFIX.matcher(phrase);
        if (!prefix.find()) return "";
        return phrase.substring(prefix.end()).trim();
    }
}
