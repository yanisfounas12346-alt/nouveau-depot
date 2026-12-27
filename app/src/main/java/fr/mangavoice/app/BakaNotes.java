package fr.mangavoice.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executor;

/** An explicit personal memo, separate from the transient conversation and model context. */
final class BakaNotes {
    static final int EXPORT = 444;
    private static final String KEY = "memo";
    private static final int MAX_NOTE = 4000;
    private final Activity activity;
    private final SharedPreferences store;
    private final Executor io;

    BakaNotes(Activity activity, Executor io) {
        this.activity = activity;
        this.store = activity.getSharedPreferences("baka_personal", Activity.MODE_PRIVATE);
        this.io = io;
    }

    void open() {
        String saved = store.getString(KEY, "");
        EditText editor = new EditText(activity);
        editor.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        editor.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        editor.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        editor.setMinLines(3);
        editor.setMaxLines(8);
        editor.setFilters(new InputFilter[]{new InputFilter.LengthFilter(MAX_NOTE)});
        editor.setHint("Mon mémo · 4 000 caractères maximum");
        editor.setText(saved);
        AlertDialog.Builder dialog = new AlertDialog.Builder(activity)
                .setTitle("Mon mémo")
                .setMessage("Privé sur ce téléphone. Baka ne le joint pas aux questions. " +
                        "Seul le texte enregistré est exportable.")
                .setView(editor)
                .setPositiveButton("Enregistrer", null)
                .setNegativeButton("Fermer", null);
        if (!saved.isEmpty()) dialog.setNeutralButton("Options", null);
        AlertDialog shown = dialog.show();
        shown.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String text = editor.getText().toString().trim();
            if (text.isEmpty()) {
                editor.setError(saved.isEmpty() ? "Écris une note." : "Utilise Options pour supprimer le mémo.");
                return;
            }
            store.edit().putString(KEY, text).apply();
            shown.dismiss();
            toast("Mémo enregistré sur ce téléphone.");
        });
        if (!saved.isEmpty()) shown.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v ->
                new AlertDialog.Builder(activity).setTitle("Version enregistrée")
                        .setItems(new String[]{"Exporter en texte", "Supprimer le mémo"}, (choice, index) -> {
                            if (index == 0) confirmExport();
                            else new AlertDialog.Builder(activity)
                                    .setTitle("Supprimer le mémo et les modifications ?")
                                    .setMessage("Les copies déjà exportées resteront disponibles.")
                                    .setPositiveButton("Supprimer", (d, w) -> {
                                        store.edit().remove(KEY).apply();
                                        shown.dismiss();
                                        toast("Mémo supprimé.");
                                    }).setNegativeButton("Annuler", null).show();
                        }).show());
    }

    private void confirmExport() {
        new AlertDialog.Builder(activity)
                .setTitle("Exporter le mémo enregistré ?")
                .setMessage("Le fichier texte sera lisible sans mot de passe. Choisis un dossier du téléphone " +
                        "pour éviter une copie chez un fournisseur en ligne.")
                .setPositiveButton("Choisir un dossier", (d, w) -> {
                    Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                            .addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("text/plain").putExtra(Intent.EXTRA_TITLE, "memo-baka.txt");
                    try {
                        activity.startActivityForResult(create, EXPORT);
                    } catch (RuntimeException e) {
                        toast("Aucun sélecteur de fichiers disponible.");
                    }
                }).setNegativeButton("Annuler", null).show();
    }

    void export(Uri uri) {
        String saved = store.getString(KEY, "");
        if (saved.isEmpty() || uri == null || !ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) {
            toast("Export impossible.");
            return;
        }
        io.execute(() -> {
            try (OutputStream out = activity.getContentResolver().openOutputStream(uri, "wt")) {
                if (out == null) throw new IOException("Destination indisponible");
                out.write(saved.getBytes(StandardCharsets.UTF_8));
            } catch (IOException | RuntimeException e) {
                activity.runOnUiThread(() -> toast("Impossible d’écrire le fichier."));
                return;
            }
            activity.runOnUiThread(() -> toast("Mémo exporté."));
        });
    }

    private void toast(String message) {
        if (!activity.isDestroyed() && !activity.isFinishing()) {
            Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
        }
    }
}
