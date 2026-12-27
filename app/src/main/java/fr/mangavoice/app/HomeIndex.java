package fr.mangavoice.app;

import java.text.Collator;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class HomeIndex {
    static String key(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT).trim();
    }

    static final class Entry {
        final String id, name, search;
        Entry(String id, String label) {
            this.id = id;
            this.name = label;
            search = key(label);
        }
    }

    private final Map<String, Entry> byId = new LinkedHashMap<>();

    HomeIndex(Collection<Entry> entries) {
        List<Entry> sorted = new ArrayList<>(entries);
        Collator fr = Collator.getInstance(Locale.FRENCH);
        sorted.sort(Comparator.comparing((Entry e) -> e.name, fr).thenComparing(e -> e.id));
        for (Entry e : sorted) byId.putIfAbsent(e.id, e);
    }

    List<Entry> filter(String query, Collection<String> ids) {
        String q = key(query);
        List<Entry> out = new ArrayList<>();
        for (Entry e : byId.values()) {
            if ((ids == null || ids.contains(e.id)) && e.search.contains(q)) out.add(e);
        }
        return out;
    }
}
