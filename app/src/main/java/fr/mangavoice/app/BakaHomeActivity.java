package fr.mangavoice.app;

import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import static android.view.ViewGroup.LayoutParams.*;
import static fr.mangavoice.app.HomeIndex.Entry;

public final class BakaHomeActivity extends BakaUi {
    private static final String FAV = "favorites", FOLDER = "folder.";
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final LruCache<String, Drawable.ConstantState> icons = new LruCache<>(64);
    private SharedPreferences prefs;
    private HomeIndex index = new HomeIndex(Collections.emptyList());
    private LinearLayout pinned;
    private EditText search;
    private TextView results;
    private AppAdapter adapter;
    private String folder, query = "";
    private boolean drawer, editing, loaded;
    private int refresh;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("home", MODE_PRIVATE);
        if (state != null && state.getBoolean("drawer")) {
            editing = state.getBoolean("editing");
            showDrawer(state.getString("folder"), state.getString("query", ""), false);
        } else route(getIntent());
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::back);
        }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putBoolean("drawer", drawer);
        out.putBoolean("editing", editing);
        out.putString("query", query);
        out.putString("folder", folder);
        super.onSaveInstanceState(out);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        route(intent);
    }

    private void route(Intent intent) {
        String q = intent.getStringExtra("search");
        editing = false;
        if (q != null && q.length() <= 1000) showDrawer(null, q, false);
        else showHome();
    }

    private void back() {
        if (drawer && editing) {
            editing = false;
            showDrawer(folder, query, false);
        } else if (drawer && !query.isEmpty()) search.setText("");
        else if (drawer) showHome();
        else if (!getIntent().hasCategory(Intent.CATEGORY_HOME)) super.onBackPressed();
    }

    @Override public void onBackPressed() { back(); }

    private Button shortcut(String name, int icon, boolean primary, Runnable action) {
        Button b = button(name, primary, action);
        b.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0);
        b.setCompoundDrawablePadding(dp(9));
        return b;
    }

    private void showHome() {
        if (search != null) getSystemService(InputMethodManager.class)
                .hideSoftInputFromWindow(search.getWindowToken(), 0);
        drawer = editing = false;
        adapter = null;
        search = null;
        query = "";
        folder = null;
        LinearLayout l = page(null);
        LinearLayout top = row();
        TextView brand = label("BAKA OS", 15, ACCENT);
        brand.setTypeface(null, Typeface.BOLD);
        brand.setLetterSpacing(0.17f);
        flex(top, brand);
        top.addView(shortcut("Réglages", R.drawable.ic_settings, false, this::settings));
        l.addView(top);
        gap(l, 18);
        TextClock clock = new TextClock(this);
        clock.setFormat24Hour("HH:mm");
        clock.setFormat12Hour("h:mm a");
        clock.setTextSize(54);
        clock.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        clock.setTextColor(INK);
        l.addView(clock);
        java.time.format.DateTimeFormatter fullDate =
                java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRANCE);
        TextView date = label(fullDate.format(java.time.LocalDate.now()), 17, SOFT);
        // Follow the system clock's ticks and time zone updates, even on a non-French device.
        clock.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                String today = fullDate.format(java.time.LocalDate.now());
                if (!today.contentEquals(date.getText())) date.setText(today);
            }
        });
        l.addView(date);
        gap(l, 20);
        Button find = button("Rechercher une application", false, () -> showDrawer(null, "", true));
        find.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_search, 0, 0, 0);
        find.setCompoundDrawablePadding(dp(8));
        find.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        l.addView(find);
        gap(l, 16);
        LinearLayout assistant = row();
        LinearLayout caption = column();
        GradientDrawable gradient = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xff493272, 0xff2e2653, 0xff222044});
        gradient.setCornerRadius(dp(24));
        assistant.setBackground(gradient);
        assistant.setPadding(dp(18), dp(14), dp(14), dp(14));
        TextView title = label("Baka", 26, INK);
        title.setTypeface(null, Typeface.BOLD);
        caption.addView(title);
        caption.addView(label("Ton assistant local", 15, INK));
        gap(caption, 12);
        caption.addView(label("Ouvrir l’assistant  →", 15, MINT));
        flex(assistant, caption);
        if (getResources().getConfiguration().screenWidthDp >= 340
                && getResources().getConfiguration().fontScale < 1.5f) {
            ImageView mascot = new ImageView(this);
            mascot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            mascot.setImageResource(R.drawable.baka_assistant);
            assistant.addView(mascot, dp(106), dp(96));
        }
        assistant.setContentDescription("Baka, ouvrir l’assistant local");
        tap(assistant, () -> open(new Intent(this, BakaAssistantActivity.class)));
        l.addView(assistant);
        gap(l, 12);
        Button reader = shortcut("MangaVoice", R.drawable.ic_reader, false,
                () -> open(new Intent(this, MainActivity.class)));
        Button documents = shortcut("Documents", R.drawable.ic_document, false,
                () -> open(new Intent(this, DocumentsActivity.class)));
        if (getResources().getConfiguration().screenWidthDp >= 372
                && getResources().getConfiguration().fontScale <= 1.1f) {
            LinearLayout tiles = row();
            flex(tiles, reader);
            gap(tiles, 10);
            flex(tiles, documents);
            l.addView(tiles);
        } else {
            l.addView(reader);
            gap(l, 10);
            l.addView(documents);
        }
        gap(l, 10);
        l.addView(button("Opportunités · calcul de rentabilité", false,
                () -> open(new Intent(this, OpportunitiesActivity.class))));
        gap(l, 20);
        LinearLayout row = row();
        flex(row, label("Favoris", 19, INK));
        row.addView(button("Organiser", false, () -> {
            editing = true;
            showDrawer(null, "", false);
        }));
        l.addView(row);
        gap(l, 10);
        pinned = column();
        l.addView(pinned);
        showPinned();
        gap(l, 18);
        l.addView(shortcut("Toutes les applications", R.drawable.ic_apps, true, () -> showDrawer(null, "", false)));
        if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
            assistant.setAlpha(0.8f);
            assistant.animate().alpha(1).setDuration(180).start();
        }
    }

    private Set<String> favorites() {
        return new HashSet<>(prefs.getStringSet(FAV, Collections.emptySet()));
    }

    private List<Entry> entries() {
        if (folder == null) return index.filter(query, null);
        Set<String> ids = new HashSet<>();
        for (Entry e : index.filter("", null)) {
            if (folder.equals(prefs.getString(FOLDER + e.id, ""))) ids.add(e.id);
        }
        return index.filter(query, ids);
    }

    private int columns() {
        int width = getResources().getConfiguration().screenWidthDp;
        float scale = Math.max(1, getResources().getConfiguration().fontScale);
        return Math.max(2, Math.min(7, (int) ((width - 40) / (78 * scale))));
    }

    private void showPinned() {
        pinned.removeAllViews();
        List<Entry> matches = index.filter("", favorites());
        if (matches.isEmpty()) {
            pinned.addView(label(loaded ? "Choisis tes raccourcis avec « Organiser »." : "Chargement…", 15, SOFT));
        }
        int count = columns();
        for (int i = 0; i < matches.size(); i += count) {
            LinearLayout strip = row();
            for (int j = i; j < i + count; j++) {
                if (j >= matches.size()) {
                    strip.addView(new Space(this), new LinearLayout.LayoutParams(0, 0, 1));
                    continue;
                }
                Entry e = matches.get(j);
                TextView v = tile(e, null);
                tap(v, () -> launch(e));
                v.setOnLongClickListener(x -> { organize(e); return true; });
                flex(strip, v);
            }
            pinned.addView(strip);
        }
        Set<String> names = new TreeSet<>();
        for (Entry e : index.filter("", null)) {
            String name = prefs.getString(FOLDER + e.id, "");
            if (!name.isEmpty()) names.add(name);
        }
        for (String name : names) {
            gap(pinned, 8);
            pinned.addView(button("Dossier · " + name, false, () -> showDrawer(name, "", false)));
        }
    }

    private void showDrawer(String selected, String initial, boolean keyboard) {
        drawer = true;
        folder = selected;
        query = initial;
        LinearLayout body = column();
        LinearLayout l = column();
        l.setPadding(dp(16), dp(12), dp(16), 0);
        body.addView(l, MATCH_PARENT, MATCH_PARENT);
        LinearLayout nav = row();
        nav.addView(button("‹  Accueil", false, this::showHome));
        nav.addView(new Space(this), new LinearLayout.LayoutParams(0, 0, 1));
        nav.addView(button(editing ? "Terminer" : "Organiser", editing, () -> {
            editing = !editing;
            showDrawer(folder, query, false);
        }));
        l.addView(nav);
        gap(l, 12);
        l.addView(label(folder == null ? "Applications" : folder, 24, INK));
        search = new EditText(this);
        search.setHint("Rechercher une application");
        search.setTextColor(INK);
        search.setHintTextColor(SOFT);
        search.setFilters(new InputFilter[]{new InputFilter.LengthFilter(1000)});
        search.setSingleLine(true);
        search.setText(initial);
        search.setSelection(search.length());
        search.setMinHeight(dp(56));
        l.addView(search);
        if (editing) l.addView(label("Sélectionne une appli pour gérer son favori ou son dossier.", 14, MINT));
        results = label("", 14, SOFT);
        results.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        l.addView(results);
        gap(l, 12);
        GridView grid = new GridView(this);
        grid.setNumColumns(columns());
        grid.setVerticalSpacing(dp(8));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        adapter = new AppAdapter();
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((parent, view, i, id) -> {
            Entry app = adapter.getItem(i);
            if (editing) organize(app); else launch(app);
        });
        grid.setOnItemLongClickListener((parent, view, i, id) -> {
            organize(adapter.getItem(i));
            return true;
        });
        l.addView(grid, new LinearLayout.LayoutParams(MATCH_PARENT, 0, 1));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                query = s.toString();
                updateDrawer();
            }
        });
        search.setOnEditorActionListener((v, action, event) -> {
            if (!editing && adapter.getCount() == 1) launch(adapter.getItem(0));
            return true;
        });
        display(body);
        updateDrawer();
        if (keyboard) {
            EditText input = search;
            input.requestFocus();
            input.post(() -> getSystemService(InputMethodManager.class)
                    .showSoftInput(input, InputMethodManager.SHOW_IMPLICIT));
        } else {
            l.setFocusableInTouchMode(true);
            l.requestFocus();
        }
    }

    private void updateDrawer() {
        adapter.apps = entries();
        adapter.notifyDataSetChanged();
        int n = adapter.getCount();
        results.setText(!loaded ? "Chargement…" : n == 0 ? "Aucun résultat" :
                n + (n == 1 ? " application" : " applications"));
    }

    private final class AppAdapter extends BaseAdapter {
        List<Entry> apps = Collections.emptyList();
        @Override public int getCount() { return apps.size(); }
        @Override public Entry getItem(int i) { return apps.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public View getView(int i, View v, ViewGroup parent) {
            return tile(getItem(i), (TextView) v);
        }
    }

    private TextView tile(Entry e, TextView recycled) {
        TextView t = recycled == null ? label("", 13, INK) : recycled;
        t.setTag(e.id);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setPadding(dp(2), dp(6), dp(2), dp(6));
        t.setLines(2);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setText(e.name);
        t.setContentDescription(e.name + (favorites().contains(e.id) ? ", favori" : ""));
        t.setCompoundDrawablePadding(dp(5));
        Drawable.ConstantState cached = icons.get(e.id);
        drawIcon(t, cached == null ? getPackageManager().getDefaultActivityIcon() : cached.newDrawable());
        if (cached == null) worker.execute(() -> {
            try {
                Drawable icon = getPackageManager().getActivityIcon(ComponentName.unflattenFromString(e.id));
                if (icon.getConstantState() != null) icons.put(e.id, icon.getConstantState());
                runOnUiThread(() -> { if (e.id.equals(t.getTag())) drawIcon(t, icon); });
            } catch (Exception ignored) { /* Default icon remains until the next scan. */ }
        });
        return t;
    }

    private void drawIcon(TextView t, Drawable d) {
        d.setBounds(0, 0, dp(44), dp(44));
        t.setCompoundDrawables(null, d, null, null);
    }

    private void launch(Entry e) {
        open(Intent.makeMainActivity(ComponentName.unflattenFromString(e.id))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
    }

    private void organize(Entry e) {
        Set<String> favs = favorites();
        String key = FOLDER + e.id;
        String old = prefs.getString(key, "");
        List<String> options = new ArrayList<>();
        options.add(favs.contains(e.id) ? "Retirer des favoris" : "Ajouter aux favoris");
        options.add(old.isEmpty() ? "Classer dans un dossier" : "Changer de dossier · " + old);
        options.add("Infos de l’application");
        if (!old.isEmpty()) options.add("Retirer du dossier");
        new AlertDialog.Builder(this).setTitle(e.name).setItems(options.toArray(new String[0]), (d,i) -> {
            if (i == 0) {
                if (!favs.remove(e.id)) favs.add(e.id);
                prefs.edit().putStringSet(FAV, favs).apply();
                redraw();
            } else if (i == 1) {
                EditText input = new EditText(this);
                input.setSingleLine(true);
                input.setHint("Nom nouveau ou existant");
                input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});
                input.setText(old);
                new AlertDialog.Builder(this).setTitle("Dossier").setView(input)
                        .setPositiveButton("Enregistrer", (dialog, which) -> {
                            String name = input.getText().toString().trim();
                            if (name.isEmpty()) { notice("Nom vide, classement inchangé."); return; }
                            prefs.edit().putString(key, name).apply();
                            redraw();
                        }).setNegativeButton("Annuler", null).show();
            } else if (i == 2) {
                open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", ComponentName.unflattenFromString(e.id).getPackageName(), null)));
            } else {
                prefs.edit().remove(key).apply();
                redraw();
            }
        }).setNegativeButton("Fermer", null).show();
    }

    private void settings() {
        String[] options = {"Choisir Baka comme accueil", "Revenir au lanceur d’origine",
                "Réglages Android", "Modèle IA sur cet appareil", "Accès au micro et permissions"};
        new AlertDialog.Builder(this).setTitle("Réglages").setItems(options, (d,i) -> {
            switch (i) {
                case 0:
                    if (Build.VERSION.SDK_INT >= 29) {
                        RoleManager roles = getSystemService(RoleManager.class);
                        if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME)) {
                            if (roles.isRoleHeld(RoleManager.ROLE_HOME)) notice("Baka est déjà ton accueil.");
                            else open(roles.createRequestRoleIntent(RoleManager.ROLE_HOME));
                            return;
                        }
                    }
                    chooseHome();
                    break;
                case 1:
                    notice("Dans les réglages, sélectionne le lanceur système ou HyperOS.");
                    chooseHome();
                    break;
                case 2: open(new Intent(Settings.ACTION_SETTINGS)); break;
                case 3: open(new Intent(this, ModelActivity.class)); break;
                case 4: open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", getPackageName(), null))); break;
            }
        }).setNegativeButton("Fermer", null).show();
    }

    private void chooseHome() {
        try { startActivity(new Intent(Settings.ACTION_HOME_SETTINGS)); }
        catch (RuntimeException e) { open(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)); }
    }

    private void redraw() { if (drawer) updateDrawer(); else showPinned(); }

    @Override protected void onResume() {
        super.onResume();
        int ticket = ++refresh;
        worker.execute(() -> {
            List<Entry> entries = new ArrayList<>();
            Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            try {
                for (ResolveInfo r : getPackageManager().queryIntentActivities(q, 0)) {
                    if (r.activityInfo == null || !r.activityInfo.exported
                            || r.activityInfo.packageName.equals(getPackageName())) continue;
                    ComponentName c = new ComponentName(r.activityInfo.packageName, r.activityInfo.name);
                    entries.add(new Entry(c.flattenToString(), r.loadLabel(getPackageManager()).toString()));
                }
            } catch (RuntimeException e) {
                runOnUiThread(() -> notice("Certaines applications sont indisponibles."));
            }
            HomeIndex next = new HomeIndex(entries);
            runOnUiThread(() -> {
                if (ticket != refresh || isDestroyed()) return;
                loaded = true;
                index = next;
                redraw();
            });
        });
    }

    @Override protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }
}
