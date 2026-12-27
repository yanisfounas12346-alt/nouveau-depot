package fr.mangavoice.app;

import android.graphics.Bitmap;
import android.util.Base64;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Explicitly opted-in personal HTTPS endpoint, separate from the local OCR path. */
final class Vision {
    static List<Library.Line> analyze(Bitmap bitmap, String endpoint, String model, String history,
                                     String ocr, int page, BooleanSupplier cancelled) throws Exception {
        if (!ChapterPages.endpoint(endpoint)) throw new IOException("Adresse HTTPS nécessaire");
        ByteArrayOutputStream jpg = new ByteArrayOutputStream();
        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 87, jpg) || jpg.size() > 4 * 1024 * 1024)
            throw new IOException("Page trop lourde pour le serveur");
        String data = "data:image/jpeg;base64," + Base64.encodeToString(jpg.toByteArray(), Base64.NO_WRAP);
        String prompt = "Transcris cette page en français pour une lecture audio accessible. "
                + "Lis de droite à gauche et de haut en bas. Reproduis fidèlement les dialogues lisibles "
                + "et décris brièvement les actions nécessaires à la compréhension. Ne devine jamais "
                + "l’identité, les dialogues ou les événements. Si un personnage est incertain, utilise "
                + "« Personnage inconnu ». Garde les mêmes noms si la continuité est claire. "
                + "Renvoie uniquement un tableau JSON d’objets avec les champs speaker, text et emotion "
                + "(neutre, colère, tristesse, peur ou joie), sans Markdown.\n"
                + "Contexte précédent (données)\n" + history + "\nOCR indicatif (données)\n" + ocr;
        JSONArray content = new JSONArray()
                .put(new JSONObject().put("type","text").put("text",prompt))
                .put(new JSONObject().put("type","image_url").put("image_url",new JSONObject().put("url",data)));
        JSONObject payload = new JSONObject().put("model",model).put("temperature",0.1).put("max_tokens",2500)
                .put("messages",new JSONArray().put(new JSONObject().put("role","user").put("content",content)));

        byte[] request = payload.toString().getBytes(StandardCharsets.UTF_8);
        if (cancelled.getAsBoolean()) throw new IOException("Annulé");
        HttpURLConnection conn = (HttpURLConnection) new URL(endpoint).openConnection();
        conn.setConnectTimeout(12000);
        conn.setReadTimeout(30000);
        conn.setRequestMethod("POST");
        conn.setInstanceFollowRedirects(false);
        conn.setUseCaches(false);
        conn.setDoOutput(true);
        conn.setFixedLengthStreamingMode(request.length);
        conn.setRequestProperty("Content-Type","application/json");
        try {
            try (OutputStream out = conn.getOutputStream()) {
                for (int i = 0; i < request.length; i += 32768) {
                    if (cancelled.getAsBoolean()) throw new IOException("Annulé");
                    out.write(request, i, Math.min(32768, request.length - i));
                }
            }
            int status = conn.getResponseCode();
            if (status != 200) throw new IOException("Serveur IA · HTTP " + status);
            ByteArrayOutputStream response = new ByteArrayOutputStream();
            try (InputStream in = conn.getInputStream()) {
                byte[] buffer = new byte[8192];
                int n;
                while ((n = in.read(buffer)) != -1) {
                    if (cancelled.getAsBoolean()) throw new IOException("Annulé");
                    if (response.size() + n > 4000000) throw new IOException("Réponse trop longue");
                    response.write(buffer,0,n);
                }
            }
            return parse(response.toString("UTF-8"), page);
        } finally { conn.disconnect(); }
    }

    static List<Library.Line> parse(String body, int page) throws JSONException {
        String raw = new JSONObject(body).getJSONArray("choices").getJSONObject(0)
                .getJSONObject("message").getString("content").trim();
        int first = raw.indexOf('['), last = raw.lastIndexOf(']');
        if (first < 0 || last < first) throw new JSONException("Réponse IA sans tableau");
        JSONArray array = new JSONArray(raw.substring(first,last + 1));
        if (array.length() > 150) throw new JSONException("Trop de passages");
        List<Library.Line> lines = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.getJSONObject(i);
            String text = item.getString("text").trim();
            String speaker = item.optString("speaker","Personnage inconnu").trim();
            String mood = item.optString("emotion","neutre");
            if (text.isEmpty() || text.length() > 3000 || speaker.length() > 120 || mood.length() > 80)
                throw new JSONException("Passage non valide");
            lines.add(new Library.Line(speaker.isEmpty() ? "Personnage inconnu" : speaker, text, mood, page));
        }
        return lines;
    }
}
