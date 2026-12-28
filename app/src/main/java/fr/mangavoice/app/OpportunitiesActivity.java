package fr.mangavoice.app;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Locale;

public final class OpportunitiesActivity extends BakaUi {
    private static final String SOURCE =
            "https://help.fiverr.com/hc/en-us/articles/9234443621137-Your-earnings-page";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout l = page("Opportunités");
        l.addView(label("Mise au propre de scans", 22, ACCENT));
        gap(l, 8);
        l.addView(label("Piste à évaluer · 27 décembre 2026\n" +
                "Proposer la transcription et la correction de quelques pages en français. " +
                "C’est une hypothèse de service. Aucun client ni revenu garanti.", 16, INK));
        gap(l, 14);
        l.addView(label("Sur Fiverr, le vendeur reçoit 80 % du montant d’une commande terminée. " +
                "Vérifie le barème et les conditions d’éligibilité avant de te lancer.", 15, SOFT));
        gap(l, 10);
        l.addView(button("Source · aide officielle Fiverr", false, () ->
                open(new Intent(Intent.ACTION_VIEW, Uri.parse(SOURCE)))));
        gap(l, 22);
        l.addView(label("Simuler une commande", 20, ACCENT));
        l.addView(label("Exemple fictif, en euros. Ajuste le prix, les frais et le temps de prospection, de correction et de livraison.", 15, SOFT));
        EditText price = input(l, "Prix facturé (€)", "25", true);
        EditText costs = input(l, "Autres coûts (€)", "2", true);
        EditText time = input(l, "Durée totale (min)", "90", false);
        if (state != null) {
            price.setText(state.getString("price"));
            costs.setText(state.getString("costs"));
            time.setText(state.getString("time"));
        }
        fields = new EditText[]{price, costs, time};
        TextView result = label("", 17, MINT);
        result.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        result.setVisibility(View.GONE);
        result.setPadding(dp(16), dp(14), dp(16), dp(14));
        result.setBackground(panel(CARD, 16));
        TextWatcher invalidateEstimate = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) { result.setVisibility(View.GONE); }
        };
        for (EditText field : fields) field.addTextChangedListener(invalidateEstimate);
        gap(l, 12);
        l.addView(button("Calculer la marge", true, () -> {
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(l.getWindowToken(), 0);
            try {
                Estimate e = new Estimate(price.getText().toString(), costs.getText().toString(), time.getText().toString());
                result.setTextColor(MINT);
                result.setText(String.format(Locale.FRANCE, "Après commission · %.2f €\nMarge avant impôts et cotisations · %.2f €\n" +
                        "Soit %.2f €/h\nPrix minimal pour couvrir les frais · %.2f €", e.proceeds, e.margin, e.hourly, e.breakEven));
            } catch (IllegalArgumentException ex) {
                result.setTextColor(0xffffc5ae);
                result.setText("Vérifie les montants positifs ou nuls (deux décimales au plus) et la durée en minutes entières, supérieure à zéro.");
            }
            result.setVisibility(View.VISIBLE);
            // Wait for the new amount or the validation message to be measured.
            result.post(() -> {
                if (l.getParent() instanceof ScrollView scroll && result.isShown()) {
                    scroll.scrollTo(0, Math.max(0, result.getTop() - scroll.getHeight() / 3));
                }
            });
        }));
        gap(l, 12);
        l.addView(result);
        gap(l, 20);
        l.addView(label("Faire un essai", 20, ACCENT));
        l.addView(label("1. Chronomètre une page personnelle dans Documents.\n" +
                "2. Relis chaque ligne et chiffre les retouches, le change et les éventuels frais de retrait.\n" +
                "3. Définis un volume et un délai avant d’envisager une offre. " +
                "Vérifie tes obligations fiscales et les droits sur les pages.\n\n" +
                "Risques · demande incertaine, erreurs OCR, révisions et confidentialité. " +
                "N’utilise aucun document client sans autorisation.", 16, SOFT));
    }

    private EditText[] fields;

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("price", fields[0].getText().toString());
        state.putString("costs", fields[1].getText().toString());
        state.putString("time", fields[2].getText().toString());
    }

    private EditText input(LinearLayout l, String title, String example, boolean decimal) {
        gap(l, 8);
        EditText e = new EditText(this);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | (decimal ? InputType.TYPE_NUMBER_FLAG_DECIMAL : 0));
        e.setId(android.view.View.generateViewId());
        TextView t = label(title, 15, INK);
        t.setLabelFor(e.getId());
        l.addView(t);
        e.setText(example);
        e.setMinHeight(dp(48));
        l.addView(e);
        return e;
    }
}
