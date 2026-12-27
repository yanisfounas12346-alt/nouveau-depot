package fr.mangavoice.app;

import android.content.Context;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class Library {
    private static final int MAX_BYTES = 8 * 1024 * 1024;

    static final class Entry {
        final String id, title;
        final int count;
        Entry(String id, String title, int count) {
            this.id = id;
            this.title = title;
            this.count = count;
        }
    }

    static final class Line {
        final String speaker, text, emotion;
        final int page;
        Line(String speaker, String text, String emotion, int page) {
            this.speaker = speaker;
            this.text = text;
            this.emotion = emotion;
            this.page = page;
        }
    }

    static File root(Context c) {
        File dir = new File(c.getFilesDir(), "chapters");
        dir.mkdirs();
        return dir;
    }

    private static File file(Context c, String id) throws IOException {
        if (id == null || !id.matches("[a-zA-Z0-9-]+")) throw new IOException("Identifiant invalide");
        return new File(root(c), id + ".json");
    }

    static synchronized void save(Context c, String id, String name, List<Line> lines) throws Exception {
        File target = file(c, id);
        JSONArray array = new JSONArray();
        for (Line l : lines) array.put(new JSONObject().put("speaker", l.speaker)
                .put("text", l.text).put("emotion", l.emotion).put("page", l.page));
        byte[] bytes = new JSONObject().put("name", name).put("lines", array)
                .toString().getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_BYTES) throw new IOException("Chapitre trop volumineux");
        File temp = new File(root(c), id + ".tmp");
        try {
            try (FileOutputStream stream = new FileOutputStream(temp)) {
                stream.write(bytes);
            }
            if (!temp.renameTo(target)) throw new IOException("Impossible d’enregistrer le chapitre");
        } finally {
            if (temp.exists()) temp.delete();
        }
    }

    static synchronized void replace(Context c, String id, int index, Line original, Line edited) throws Exception {
        JSONObject data = read(c, id);
        List<Line> lines = lines(data);
        Line current = lines.get(index);
        if (current.page != original.page || !current.text.equals(original.text)
                || !current.speaker.equals(original.speaker) || !current.emotion.equals(original.emotion))
            throw new IOException("Le passage a changé");
        lines.set(index, edited);
        save(c, id, data.getString("name"), lines);
    }

    static synchronized boolean remove(Context c, String id) {
        try {
            if (!file(c, id).delete()) return false;
            c.getSharedPreferences("progress",0).edit().remove(id).apply();
            return true;
        } catch (IOException e) { return false; }
    }

    static JSONObject read(Context c, String id) throws Exception {
        try (FileInputStream stream = new FileInputStream(file(c, id))) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while ((n = stream.read(buffer)) != -1) {
                if (out.size() + n > MAX_BYTES) throw new IOException("Chapitre trop volumineux");
                out.write(buffer,0,n);
            }
            return new JSONObject(out.toString("UTF-8"));
        }
    }

    static List<Line> lines(JSONObject o) throws JSONException {
        List<Line> lines = new ArrayList<>();
        JSONArray entries = o.getJSONArray("lines");
        for (int i = 0; i < entries.length(); i++) {
            JSONObject item = entries.getJSONObject(i);
            lines.add(new Line(item.optString("speaker","Narrateur"), item.getString("text"),
                    item.optString("emotion","neutre"), item.optInt("page",1)));
        }
        return lines;
    }
}
