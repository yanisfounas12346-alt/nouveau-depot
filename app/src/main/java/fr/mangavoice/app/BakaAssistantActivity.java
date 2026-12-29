package fr.mangavoice.app;

import android.Manifest;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** An optional local text model complements a small, explicit command vocabulary. */
public final class BakaAssistantActivity extends BakaUi {
    private static final int MIC_PERMISSION = 440;
    private static final String HELP = "Essaie « heure », « date », « ouvre Photos », « réglages » " +
            "ou « MangaVoice ».\n\nPour préparer un appel ou un message, tape « appelle » puis le numéro, " +
            "« SMS » puis le numéro sans espaces et le texte, ou « mail » puis l’adresse et le texte. " +
            "Tu confirmes avant d’ouvrir l’application.";
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private BakaConversation conversation;
    private BakaNotes notes;
    private BakaSpeech speech;
    private ScrollView scroll;
    private LinearLayout feed;
    private TextView mode, status;
    private EditText input;
    private Button send, dictate, trigger, read;
    private boolean resumed;
    private String latest = "";
    private boolean generating, waitingPermission, canDictate;
    private TextView answer;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        conversation = new BakaConversation(ui::post);
        notes = new BakaNotes(this, io);
        speech = new BakaSpeech(this, this::updateStatus, text -> {
            input.setText(text);
            input.setSelection(text.length());
        });
        build();
    }

    private void build() {
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout root = column();
        root.setPadding(dp(18), dp(12), dp(18), dp(20));
        scroll.addView(root);
        pair(root, action("Retour", this::finish, false),
                action("Mon mémo", () -> {
                    speech.stop("");
                    notes.open();
                }, false));
        TextView title = label("Baka", 34, INK);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(0, dp(12), 0, 0);
        root.addView(title);
        mode = label("", 15, ACCENT);
        root.addView(mode);
        TextView intro = label("Essaie « ouvre Photos », « heure » ou « aide ». " +
                "La conversation reste en mémoire pendant cette session.", 15, SOFT);
        intro.setPadding(0, dp(8), 0, dp(8));
        root.addView(intro);
        feed = column();
        root.addView(feed);
        input = new EditText(this);
        input.setTextSize(17);
        input.setTextColor(INK);
        input.setHintTextColor(SOFT);
        input.setHint("Écris à Baka…");
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(BakaCommand.MAX_INPUT)});
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        input.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEND) return false;
            if (send.isEnabled() && !generating) submit();
            return true;
        });
        input.setMinimumHeight(dp(56));
        root.addView(input);
        dictate = action("Dicter", () -> toggleMic(false), false);
        send = action("Envoyer", () -> {
            if (generating) cancel();
            else submit();
        }, true);
        pair(root, dictate, send);
        trigger = action("Dire « Baka » puis une demande", () -> toggleMic(true), false);
        root.addView(trigger);
        status = label("", 15, ACCENT);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setPadding(0, dp(6), 0, dp(6));
        root.addView(status);
        read = action("Lire la réponse", () -> {
            if (speech.reading()) speech.stop("");
            else speech.read(latest);
        }, false);
        pair(root, read, action("Effacer le fil", this::confirmClear, false));
        root.addView(action("Gérer le modèle", () -> {
            cancel();
            launch(new Intent(this, ModelActivity.class));
        }, false));
        display(scroll);
    }

    private void updateStatus(String message) {
        status.setText(message);
        boolean recording = speech.listening();
        dictate.setText(recording ? "Couper le micro" : "Dicter");
        dictate.setEnabled(recording || (!generating && !waitingPermission && canDictate));
        trigger.setEnabled(!recording && !generating && !waitingPermission && canDictate);
        send.setEnabled(!recording && !waitingPermission);
        input.setEnabled(!recording && !generating && !waitingPermission);
        send.setText(generating ? "Annuler" : "Envoyer");
        read.setText(speech.reading() ? "Arrêter la voix" : "Lire la réponse");
        read.setEnabled(!recording && !waitingPermission && !generating && !latest.isEmpty());
    }

    @Override protected void onStart() {
        super.onStart();
        if (ModelActivity.lightMode(this)) conversation.detach();
        else conversation.attach(new BakaTextEngine(getApplicationContext()));
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        canDictate = speech.available();
        mode.setText((ModelActivity.lightMode(this) ? "Mode léger · commandes locales"
                : conversation.available() ? "Modèle local et commandes" : "Commandes locales sans IA")
                + (canDictate ? "" : "\nDictée locale indisponible sur cet appareil"));
        updateStatus(status.getText().toString());
    }

    private void submit() {
        String text = input.getText().toString();
        if (text.trim().isEmpty()) {
            input.setError("Écris une commande ou une question.");
            return;
        }
        speech.stop("");
        input.setText("");
        // Remove whole exchanges, preserving the visible question/answer pairing.
        if (feed.getChildCount() >= 12) feed.removeViews(0, 2);
        bubble("Toi", text, 0xff392a56);
        answer = bubble("Baka", "…", CARD);
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
        BakaCommand command = BakaCommand.parse(text);
        switch (command.kind) {
            case HELP: reply(HELP); break;
            case TIME: reply(LocalTime.now().format(DateTimeFormatter.ofPattern("HH 'h' mm", Locale.FRANCE))); break;
            case DATE: reply(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRANCE))); break;
            case SETTINGS:
                reply("Ouverture des réglages Android.");
                launch(new Intent(Settings.ACTION_SETTINGS));
                break;
            case MANGA:
                reply("Ouverture de MangaVoice.");
                launch(new Intent(this, MainActivity.class));
                break;
            case APPS:
                reply("Choisis l’application à ouvrir dans le tiroir.");
                launch(new Intent(this, BakaHomeActivity.class).putExtra("search", command.target));
                break;
            case DIAL: case SMS: case EMAIL:
                confirmDraft(command);
                break;
            case INVALID:
                reply("Commande incomplète ou incorrecte.\n\n" + HELP);
                break;
            case QUESTION:
                ask(text);
                break;
        }
    }

    private void confirmDraft(BakaCommand command) {
        String action, scheme, label;
        if (command.kind == BakaCommand.Kind.DIAL) {
            action = Intent.ACTION_DIAL;
            scheme = "tel";
            label = "Ouvrir le clavier téléphonique ?";
        } else {
            action = Intent.ACTION_SENDTO;
            scheme = command.kind == BakaCommand.Kind.SMS ? "smsto" : "mailto";
            label = command.kind == BakaCommand.Kind.SMS ? "Préparer un SMS ?" : "Préparer un e-mail ?";
        }
        Intent intent = new Intent(action, Uri.fromParts(scheme, command.target, null));
        if (!command.body.isEmpty()) {
            intent.putExtra(command.kind == BakaCommand.Kind.SMS ? "sms_body" : Intent.EXTRA_TEXT, command.body);
        }
        reply("En attente de ta confirmation.");
        new AlertDialog.Builder(this).setTitle(label)
                .setMessage(command.target + (command.body.isEmpty() ? "" : "\n\n" + command.body)
                        + "\n\nVérifie le destinataire dans l’application. Baka ne lance aucun appel ni envoi.")
                .setPositiveButton("Ouvrir", (d, w) -> {
                    reply("Vérifie le brouillon dans l’application choisie.");
                    launch(intent);
                })
                .setNegativeButton("Annuler", (d, w) -> reply("Préparation annulée."))
                .setOnCancelListener(d -> reply("Préparation annulée.")).show();
    }

    private void launch(Intent intent) {
        try {
            startActivity(intent);
        } catch (RuntimeException e) {
            updateStatus("Aucune application disponible pour cette action.");
        }
    }

    private void ask(String question) {
        if (ModelActivity.lightMode(this) || !conversation.available()) {
            reply((ModelActivity.lightMode(this)
                    ? "Mode léger actif. Tu peux réactiver Qwen dans Gérer le modèle."
                    : "Aucun modèle texte disponible. Les commandes locales fonctionnent.") + "\n\n" + HELP);
            return;
        }
        generating = true;
        updateStatus("Réponse locale en cours…");
        conversation.ask(question, new BakaConversation.Output() {
            @Override public void progress(String text) { answer.setText(text); }
            @Override public void complete(String text) { reply(text); }
            @Override public void failure(LocalAiEngine.Error error) {
                String reason = switch (error) {
                    case MODEL_MISSING -> "Modèle introuvable. Vérifie le fichier importé.";
                    case LOW_MEMORY -> "RAM insuffisante pour Qwen. Dans Gérer le modèle, active le mode léger. MangaVoice fonctionne sans Qwen.";
                    case OFFLINE -> "Ressource indisponible hors connexion.";
                    case CANCELLED -> "Génération annulée.";
                    case OVERHEATING -> "Téléphone trop chaud. Laisse-le refroidir.";
                    case UNSUPPORTED -> "Ce modèle ou cet appareil est incompatible.";
                    case BUSY -> "Le moteur est déjà occupé.";
                    case FAILED -> "Le moteur n’a pas pu générer de réponse.";
                };
                reply(reason + " Les commandes locales restent disponibles.");
            }
        });
    }

    private void cancel() {
        if (!generating) return;
        conversation.cancel();
        reply("Génération annulée.");
    }

    private void reply(String text) {
        generating = false;
        latest = text;
        answer.setText(text);
        updateStatus("");
    }

    private void confirmClear() {
        speech.stop("");
        if (feed.getChildCount() == 0) return;
        new AlertDialog.Builder(this).setTitle("Effacer la conversation ?")
                .setMessage("Le mémo restera enregistré.")
                .setPositiveButton("Effacer", (d, w) -> {
                    conversation.clear();
                    generating = false;
                    latest = "";
                    answer = null;
                    feed.removeAllViews();
                    input.setText("");
                    updateStatus("Conversation effacée.");
                }).setNegativeButton("Annuler", null).show();
    }

    private void toggleMic(boolean requirePrefix) {
        if (speech.listening()) {
            speech.stop("Micro coupé.");
            return;
        }
        speech.stop("");
        boolean granted = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        if (granted && !requirePrefix) {
            beginDictation(false);
            return;
        }
        String explanation = requirePrefix
                ? "Dis par exemple « Baka, quelle heure est-il ? ». Android transcrit une seule phrase " +
                  "sur l’appareil, pendant 30 secondes maximum. Le micro s’arrête si tu quittes cet écran. " +
                  "Seule une demande commençant par « Baka » sera proposée pour relecture avant envoi."
                : "Android transcrit une phrase sur l’appareil. Vérifie ensuite le texte avant " +
                  "d’envoyer. Tu peux couper le micro et retirer l’autorisation dans les réglages Android.";
        new AlertDialog.Builder(this).setTitle(requirePrefix ? "Écouter une phrase avec « Baka » ?" : "Dicter avec le micro ?")
                .setMessage(explanation)
                .setPositiveButton(granted ? "Écouter une fois" : "Continuer", (d, w) -> {
                    if (granted) {
                        beginDictation(true);
                    } else {
                        waitingPermission = true;
                        updateStatus("");
                        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MIC_PERMISSION);
                    }
                }).setNegativeButton("Annuler", null).show();
    }

    private void beginDictation(boolean requirePrefix) {
        if (!resumed || isFinishing() || isDestroyed() || getSystemService(KeyguardManager.class).isDeviceLocked()) {
            updateStatus("Reviens dans Baka après avoir déverrouillé le téléphone.");
            return;
        }
        speech.dictate(requirePrefix);
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code != MIC_PERMISSION || !waitingPermission) return;
        waitingPermission = false;
        if (results.length == 1 && results[0] == PackageManager.PERMISSION_GRANTED) {
            updateStatus("Micro autorisé. Choisis une dictée pour commencer.");
        } else {
            updateStatus("Micro non autorisé. Utilise le clavier ou accorde l’accès dans les réglages Android.");
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == BakaNotes.EXPORT && resultCode == RESULT_OK && data != null) notes.export(data.getData());
    }

    @Override protected void onPause() {
        resumed = false;
        if (speech.listening() || speech.reading()) speech.stop("");
        super.onPause();
    }

    @Override protected void onStop() {
        cancel();
        conversation.detach();
        super.onStop();
    }

    @Override protected void onDestroy() {
        conversation.close();
        speech.stop("");
        io.shutdown();
        super.onDestroy();
    }

    private TextView bubble(String who, String message, int color) {
        LinearLayout card = column();
        card.setBackground(panel(color, 18));
        card.setPadding(dp(16), dp(12), dp(16), dp(12));
        card.addView(label(who, 13, ACCENT));
        TextView content = label(message, 17, INK);
        content.setTextIsSelectable(true);
        content.setLineSpacing(0, 1.1f);
        card.addView(content);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(8);
        feed.addView(card, params);
        return content;
    }

    private Button action(String name, Runnable callback, boolean primary) {
        Button button = button(name, primary, callback);
        button.setPadding(dp(8), dp(10), dp(8), dp(10));
        button.setTextColor(new ColorStateList(new int[][]{{-android.R.attr.state_enabled}, {}},
                new int[]{primary ? 0xff514263 : 0xff9a93ae, primary ? BG : INK}));
        return button;
    }

    private void pair(LinearLayout root, Button left, Button right) {
        LinearLayout row = row();
        row.setPadding(0, 0, 0, dp(8));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
        params.setMarginEnd(dp(8));
        row.addView(left, params);
        row.addView(right, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(row);
    }
}
