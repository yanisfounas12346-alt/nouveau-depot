package fr.mangavoice.app;

import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ModelActivity extends BakaUi {
    private static final int PICK = 42;
    static boolean lightMode(android.content.Context context) {
        return context.getSharedPreferences("assistant_options", MODE_PRIVATE).getBoolean("light_mode",false);
    }
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private File target;
    private TextView status;
    private Button install, remove;
    private boolean busy;
    private volatile boolean cancel;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        target = new File(getNoBackupFilesDir(), ModelFile.NAME);
        LinearLayout l = page("Modèle de texte");
        CheckBox light = new CheckBox(this);
        light.setText("Mode léger · désactiver Qwen");
        light.setTextColor(INK);
        light.setTextSize(17);
        light.setChecked(lightMode(this));
        light.setOnCheckedChangeListener((view,enabled) ->
                getSharedPreferences("assistant_options",MODE_PRIVATE).edit().putBoolean("light_mode",enabled).apply());
        l.addView(light);
        l.addView(label("Garde le fichier sans charger le modèle. Les commandes locales, l’OCR et "
                + "la lecture audio restent disponibles. Décoche pour réactiver les réponses de Qwen.", 15, SOFT));
        gap(l, 18);
        l.addView(label("Qwen3 0,6B · INT4 · CPU", 21, ACCENT));
        gap(l, 8);
        l.addView(label("Optionnel · 331,2 Mio · Apache 2.0\nSource : litert-community sur Hugging Face. " +
                "Prévois 3 Gio de RAM libre pour ce premier essai et environ 700 Mio de stockage " +
                "avec le téléchargement. Ces estimations restent à vérifier sur ton appareil.", 16, SOFT));
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
        getSystemService(ActivityManager.class).getMemoryInfo(info);
        gap(l, 8);
        l.addView(label(String.format(Locale.FRANCE, "RAM disponible maintenant : %.1f Gio sur %.1f Gio",
                info.availMem / 1073741824d, info.totalMem / 1073741824d), 15, MINT));
        gap(l, 16);
        l.addView(label("Modèle expérimental de texte, sans vision. Les réponses peuvent être incorrectes. " +
                "La génération se fait sur ce téléphone. Les commandes locales fonctionnent sans modèle.", 15, INK));
        gap(l, 16);
        l.addView(button("Consulter la fiche et la licence", false, () -> visit(ModelFile.SOURCE)));
        gap(l, 8);
        l.addView(button("Télécharger dans le navigateur", false, () ->
                new AlertDialog.Builder(this).setTitle("Télécharger 331,2 Mio ?")
                    .setMessage("Ton navigateur contactera Hugging Face pour récupérer le fichier Apache 2.0. " +
                            "Ensuite, reviens ici pour l’importer depuis Téléchargements.")
                    .setPositiveButton("Ouvrir", (d,w) -> visit(ModelFile.DOWNLOAD))
                    .setNegativeButton("Annuler", null).show()));
        gap(l, 20);
        l.addView(label("Fichier attendu", 14, ACCENT));
        TextView hash = label(ModelFile.NAME + "\nSHA-256 · " + ModelFile.SHA256, 13, SOFT);
        hash.setTextIsSelectable(true);
        l.addView(hash);
        gap(l, 14);
        status = label("", 16, INK);
        status.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);
        l.addView(status);
        gap(l, 12);
        install = button("Importer et vérifier", true, () -> {
            if (busy) { cancel = true; status.setText("Annulation…"); return; }
            try {
                startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .setType("*/*").addCategory(Intent.CATEGORY_OPENABLE)
                        .putExtra(Intent.EXTRA_LOCAL_ONLY, true), PICK);
            } catch (RuntimeException e) { notice("Sélecteur de fichiers indisponible."); }
        });
        l.addView(install);
        gap(l, 8);
        remove = button("Supprimer la copie de Baka", false, () ->
                new AlertDialog.Builder(this).setTitle("Supprimer le modèle de Baka ?")
                    .setMessage("Le fichier d’origine restera dans tes téléchargements.")
                    .setPositiveButton("Supprimer", (d,w) ->
                            update(target.delete() ? "Modèle retiré." : "Suppression impossible."))
                    .setNegativeButton("Annuler", null).show());
        l.addView(remove);
        update("");
    }

    private void update(String message) {
        busy = false;
        boolean present = target.length() == ModelFile.BYTES;
        status.setText(message.isEmpty() ? (present ? "Fichier vérifié et installé." : "Modèle absent.") : message);
        install.setText("Importer et vérifier");
        install.setEnabled(!present);
        remove.setEnabled(target.exists());
    }

    private void visit(String link) { open(new Intent(Intent.ACTION_VIEW, Uri.parse(link))); }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK || result != RESULT_OK || data == null || busy) return;
        Uri uri = data.getData();
        if (uri == null || !"content".equals(uri.getScheme())) { update("Fichier inaccessible."); return; }
        if (getNoBackupFilesDir().getUsableSpace() < ModelFile.BYTES + (64L << 20)) {
            update("Libère au moins 400 Mio avant d’importer."); return;
        }
        busy = true;
        cancel = false;
        remove.setEnabled(false);
        install.setText("Annuler l’import");
        status.setText("Vérification du modèle…");
        io.execute(() -> {
            File tmp = null;
            String message;
            try {
                tmp = File.createTempFile("qwen-", ".part", getNoBackupFilesDir());
                try (InputStream input = getContentResolver().openInputStream(uri);
                     OutputStream out = new FileOutputStream(tmp)) {
                    if (input == null) throw new IOException("Lecture impossible.");
                    ModelFile.copy(input, out, () -> cancel, pct -> runOnUiThread(() -> {
                        if (!cancel) status.setText("Vérification · " + pct + " %");
                    }));
                }
                if (cancel) throw new InterruptedIOException();
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE);
                message = "Fichier vérifié. Essaie une question courte dans Baka.";
            } catch (IOException | RuntimeException e) {
                message = cancel ? "Import annulé." : "Échec de l’import. Vérifie le fichier et l’espace libre.";
            } finally { if (tmp != null && tmp.exists()) tmp.delete(); }
            String resultText = message;
            runOnUiThread(() -> { if (!isDestroyed()) update(resultText); });
        });
    }

    @Override protected void onDestroy() {
        cancel = true;
        io.shutdownNow();
        super.onDestroy();
    }
}
