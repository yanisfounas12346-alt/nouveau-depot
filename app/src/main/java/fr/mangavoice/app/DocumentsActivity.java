package fr.mangavoice.app;

import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import androidx.exifinterface.media.ExifInterface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public final class DocumentsActivity extends BakaUi {
    private static final int PICK = 450;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable refresh = this::search;
    private final BakaConversation summary = new BakaConversation(ui::post);
    private DocumentStore store;
    private TextView status;
    private LinearLayout results;
    private EditText query;
    private Button add;
    private Future<?> importing;
    private int importId, searchId;
    private AlertDialog summaryDialog;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        store = new DocumentStore(getFilesDir());
        LinearLayout root = page("Documents");
        root.addView(label("Sélectionne une image de 16 Mio maximum. Vérifie le texte reconnu sur le téléphone. " +
                "Seul le texte que tu enregistres est conservé.", 16, SOFT));
        gap(root, 16);
        add = button("Importer une image", true, this::pick);
        root.addView(add);
        status = label("", 15, ACCENT);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(status);
        gap(root, 8);
        query = field("Rechercher dans les textes", 100);
        query.setSingleLine(true);
        query.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                searchId++;
                ui.removeCallbacks(refresh);
                ui.postDelayed(refresh, 200);
            }
        });
        root.addView(query);
        gap(root, 10);
        results = column();
        root.addView(results);
        search();
    }

    private EditText field(String hint, int limit) {
        EditText edit = new EditText(this);
        edit.setHint(hint);
        edit.setTextColor(INK);
        edit.setHintTextColor(SOFT);
        edit.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        edit.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        edit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});
        return edit;
    }

    private void pick() {
        if (importing != null) {
            cancelImport();
            return;
        }
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
                    .putExtra(Intent.EXTRA_LOCAL_ONLY, true), PICK);
        } catch (RuntimeException e) {
            notice("Aucun sélecteur d’images disponible.");
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK || resultCode != RESULT_OK || data == null || importing != null) return;
        Uri uri = data.getData();
        if (uri == null || !ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) {
            notice("Accès à cette image impossible.");
            return;
        }
        int id = ++importId;
        add.setText("Annuler l’import");
        status.setText("Reconnaissance locale du texte…");
        importing = worker.submit(() -> {
            try {
                String text;
                try (InputStream stream = getContentResolver().openInputStream(uri)) {
                    text = recognize(stream);
                }
                ui.post(() -> {
                    if (id != importId || isFinishing() || isDestroyed()) return;
                    if (text.isEmpty()) finishImport("Aucun texte détecté. Essaie une image plus nette.");
                    else if (text.length() > DocumentStore.MAX_CHARS) finishImport("Plus de 32 000 caractères. Recadre l’image.");
                    else {
                        finishImport("");
                        review(text);
                    }
                });
            } catch (Exception | OutOfMemoryError e) {
                ui.post(() -> {
                    if (id == importId) finishImport("Échec de lecture. Essaie une image plus petite ou vérifie son accès.");
                });
            }
        });
    }

    static String recognize(InputStream input) throws Exception {
        byte[] bytes = DocumentStore.readImage(input);
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        options.inSampleSize = DocumentStore.sampleSize(options.outWidth, options.outHeight);
        options.inJustDecodeBounds = false;
        int orientation = 0;
        try (ByteArrayInputStream stream = new ByteArrayInputStream(bytes)) {
            int value = new ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1);
            if (value == ExifInterface.ORIENTATION_ROTATE_90) orientation = 90;
            else if (value == ExifInterface.ORIENTATION_ROTATE_180) orientation = 180;
            else if (value == ExifInterface.ORIENTATION_ROTATE_270) orientation = 270;
        } catch (IOException ignored) {
            // Some supported image formats have no EXIF data.
        }
        Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        if (bitmap == null) throw new IOException("Image invalide.");
        TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        Task<Text> task;
        try {
            task = recognizer.process(InputImage.fromBitmap(bitmap, orientation));
        } catch (RuntimeException e) {
            recognizer.close();
            bitmap.recycle();
            throw e;
        }
        // A timeout or user cancellation may happen before ML Kit has finished reading the bitmap.
        task.addOnCompleteListener(Runnable::run, ignored -> {
            recognizer.close();
            bitmap.recycle();
        });
        return Tasks.await(task, 60, TimeUnit.SECONDS).getText().trim();
    }

    private void cancelImport() {
        if (importing == null) return;
        importId++;
        importing.cancel(true);
        finishImport("Import annulé.");
    }

    private void finishImport(String message) {
        importing = null;
        add.setText("Importer une image");
        status.setText(message);
    }

    private void review(String text) {
        EditText edit = field("Texte du document", DocumentStore.MAX_CHARS);
        edit.setMaxLines(12);
        edit.setText(text);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Vérifie le texte reconnu")
                .setMessage("La première ligne servira de titre. Jusqu’à 50 documents privés.")
                .setView(edit).setPositiveButton("Enregistrer", null).setNegativeButton("Annuler", null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String value = edit.getText().toString().trim();
            if (value.isEmpty()) {
                edit.setError("Texte vide.");
                return;
            }
            v.setEnabled(false);
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);
            dialog.setCancelable(false);
            worker.execute(() -> {
                try {
                    store.save(value);
                    ui.post(() -> {
                        if (isDestroyed() || isFinishing()) return;
                        dialog.dismiss();
                        status.setText("Texte enregistré sur le téléphone.");
                        query.setText("");
                    });
                } catch (IOException e) {
                    ui.post(() -> {
                        v.setEnabled(true);
                        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(true);
                        dialog.setCancelable(true);
                        edit.setError("Bibliothèque pleine ou stockage indisponible.");
                    });
                }
            });
        });
    }

    private void search() {
        String term = query.getText().toString();
        int id = ++searchId;
        worker.execute(() -> {
            try {
                List<DocumentStore.Entry> found = store.search(term);
                ui.post(() -> {
                    if (id != searchId || isDestroyed()) return;
                    results.removeAllViews();
                    if (found.isEmpty()) results.addView(label(term.trim().isEmpty()
                            ? "Aucun texte enregistré." : "Aucun résultat.", 16, SOFT));
                    for (DocumentStore.Entry entry : found) {
                        results.addView(button(entry.title, false, () -> showText(entry)));
                        gap(results, 8);
                    }
                });
            } catch (IOException e) {
                ui.post(() -> { if (id == searchId) status.setText("Bibliothèque indisponible."); });
            }
        });
    }

    private void showText(DocumentStore.Entry entry) {
        TextView text = label(entry.text, 16, INK);
        text.setPadding(dp(20), dp(12), dp(20), dp(12));
        text.setTextIsSelectable(true);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(text);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Texte local").setView(scroll)
                .setPositiveButton("Fermer", null)
                .setNeutralButton("Résumer", null)
                .setNegativeButton("Supprimer", (d, w) -> confirmDelete(entry)).show();
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> summarize(entry.text));
    }

    private void confirmDelete(DocumentStore.Entry entry) {
        new AlertDialog.Builder(this).setTitle("Supprimer ce texte ?").setMessage(entry.title)
                .setPositiveButton("Supprimer", (d, w) -> worker.execute(() -> {
                    try {
                        store.remove(entry);
                        ui.post(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            status.setText("Texte supprimé.");
                            search();
                        });
                    } catch (IOException e) {
                        ui.post(() -> status.setText("Suppression impossible."));
                    }
                })).setNegativeButton("Annuler", null).show();
    }

    private void summarize(String text) {
        summary.attach(new BakaTextEngine(getApplicationContext()));
        if (!summary.available()) {
            summary.close();
            new AlertDialog.Builder(this).setTitle("Modèle texte absent")
                    .setMessage("Le texte et la recherche restent disponibles hors ligne.")
                    .setPositiveButton("Gérer le modèle", (d, w) -> open(new Intent(this, ModelActivity.class)))
                    .setNegativeButton("Retour", null).show();
            return;
        }
        summaryDialog = new AlertDialog.Builder(this).setTitle("Résumé IA du début du texte")
                .setMessage("Génération locale en cours…")
                .setNegativeButton("Annuler", null).show();
        summaryDialog.setOnDismissListener(d -> {
            summary.close();
            summaryDialog = null;
        });
        summary.ask(DocumentStore.summaryPrompt(text), new BakaConversation.Output() {
            @Override public void progress(String answer) {
                if (summaryDialog != null) summaryDialog.setMessage(answer);
            }
            @Override public void complete(String answer) {
                if (summaryDialog == null) return;
                summaryDialog.setMessage("Extrait limité au début du texte. Vérifie ce résumé avec l’original.\n\n" + answer);
                summaryDialog.getButton(AlertDialog.BUTTON_NEGATIVE).setText("Fermer");
            }
            @Override public void failure(LocalAiEngine.Error error) {
                if (summaryDialog == null) return;
                summaryDialog.setMessage("Résumé local indisponible. Le texte original reste accessible.");
                summaryDialog.getButton(AlertDialog.BUTTON_NEGATIVE).setText("Fermer");
            }
        });
    }

    @Override protected void onStop() {
        cancelImport();
        if (summaryDialog != null) summaryDialog.dismiss();
        super.onStop();
    }

    @Override protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        worker.shutdownNow();
        summary.close();
        super.onDestroy();
    }
}
