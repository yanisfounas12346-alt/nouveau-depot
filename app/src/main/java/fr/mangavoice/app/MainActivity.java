package fr.mangavoice.app;
import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.view.*;
import android.widget.*;
import com.google.mlkit.vision.text.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;
import fr.mangavoice.app.ChapterPages.Page;

public final class MainActivity extends BakaUi {
  private static final int PICK = 20;
  static final int GECKO_PICK = 21;
  private LinearLayout library;
  private TextView status, playback;
  private final ChapterQueue queue = ReaderService.queue;
  private final Runnable queueChanged = this::updateQueue;
  private List<Library.Entry> chapters = Collections.emptyList();
  private Button followUp, stop;
  private Button add;
  private ProgressBar progress;
  private final ExecutorService worker = Executors.newSingleThreadExecutor();
  private final Set<String> changingChapters = new HashSet<>();
  private volatile boolean cancel;
  private boolean busy, resumed, pendingPlay;
  private long playbackRevision;
  private int libraryVersion;

  @Override public void onCreate(Bundle b) {
    super.onCreate(b);
    build();
    if (b == null) receive(getIntent());
  }
  @Override protected void onPause() {
    resumed = false;
    queue.detach(queueChanged);
    super.onPause();
  }
  @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); receive(i); }
  @Override protected void onResume() {
    super.onResume();
    resumed = true;
    queue.observe(queueChanged);
    refresh();
  }

  private void build() {
    LinearLayout root = page("MangaVoice");
    root.addView(label("Tes chapitres à écouter", 20, INK));
    gap(root, 6);
    root.addView(label("Importe des images, un CBZ ou un ZIP. Le téléphone extrait le texte "
        + "et le lit avec une voix française hors ligne. Qwen est facultatif.", 15, SOFT));
    gap(root, 16);
    add = button("Importer un chapitre", true, () -> {
      if (busy) {
        cancel = true;
        status.setText("Annulation demandée…");
      } else pick();
    });
    root.addView(add);
    gap(root, 8);
    root.addView(button("Navigateur · zones OCR", false, () -> openGecko("")));
    gap(root, 8);
    root.addView(button("Voix et serveur facultatif", false, this::settings));
    gap(root, 10);
    status = label("Prêt", 14, MINT);
    status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    root.addView(status);
    progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
    progress.setVisibility(View.GONE);
    root.addView(progress);
    gap(root, 12);
    playback = label("", 16, INK);
    playback.setPadding(dp(14), dp(12), dp(14), dp(12));
    playback.setBackground(panel(CARD, 16));
    playback.setMaxLines(5);
    playback.setEllipsize(android.text.TextUtils.TruncateAt.END);
    playback.setVisibility(View.GONE);
    root.addView(playback);
    gap(root, 6);
    LinearLayout controls = row();
    String[][] actions = {{"◀", ReaderService.PREV, "Passage précédent"}, {"Pause", ReaderService.PAUSE},
        {"Lire", ReaderService.RESUME}, {"▶", ReaderService.NEXT, "Passage suivant"}};
    for (String[] action : actions) {
      Button b = button(action[0], false, () -> control(action[1]));
      if (action.length == 3) b.setContentDescription(action[2]);
      b.setPadding(dp(2),dp(10),dp(2),dp(10));
      if (controls.getChildCount() != 0) gap(controls, 5);
      flex(controls, b);
    }
    root.addView(controls);
    gap(root, 6);
    followUp = button("Choisir le chapitre suivant", false, this::chooseNext);
    followUp.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    root.addView(followUp);
    stop = button("Arrêter la lecture", false, () -> control(ReaderService.STOP));
    root.addView(stop);
    gap(root, 22);
    root.addView(label("MA BIBLIOTHÈQUE", 13, ACCENT));
    gap(root, 10);
    library = column();
    root.addView(library);
  }

  private void openGecko(String initial){
    if(busy){toast("Une conversion est déjà en cours.");return;}
    startActivityForResult(new Intent(this,GeckoBrowserActivity.class).putExtra("url",initial),GECKO_PICK);
  }
  private void pick() {
    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
    i.setType("*/*");
    i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*","application/zip",
        "application/vnd.comicbook+zip","application/x-cbz","application/octet-stream"});
    i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
    try { startActivityForResult(i, PICK); }
    catch (ActivityNotFoundException e) { toast("Sélecteur de fichiers indisponible."); }
  }

  @Override protected void onActivityResult(int request, int code, Intent data) {
    super.onActivityResult(request, code, data);
    if (code != RESULT_OK || data == null) return;
    if (request == GECKO_PICK) { convertGecko(data); return; }
    if (request != PICK) return;
    List<Uri> uris = new ArrayList<>();
    ClipData clip = data.getClipData();
    if (clip == null) uris.add(data.getData());
    else for (int j = 0; j < clip.getItemCount(); j++) uris.add(clip.getItemAt(j).getUri());
    prompt(uris, false);
  }

  @SuppressWarnings("deprecation") private void receive(Intent i) {
    if (i == null || busy) return;
    boolean single = Intent.ACTION_SEND.equals(i.getAction());
    if (!single && !Intent.ACTION_SEND_MULTIPLE.equals(i.getAction())) return;
    try {
      if (single && "text/plain".equals(i.getType())) {
        CharSequence shared = i.getCharSequenceExtra(Intent.EXTRA_TEXT);
        String link = shared == null ? "" : shared.toString().trim();
        if (link.startsWith("{")) { receiveTranscript(link); return; }
        if (!ChapterPages.https(link)) {
          java.util.regex.Matcher m = android.util.Patterns.WEB_URL.matcher(link);
          link = "";
          while (m.find()) if (ChapterPages.https(m.group())) { link = m.group(); break; }
        }
        if (link.isEmpty()) { toast("Partage une adresse HTTPS de chapitre."); return; }
        String target = link;
        new AlertDialog.Builder(this).setTitle("Ouvrir cette adresse dans Firefox ?")
            .setMessage(target).setNegativeButton("Annuler", null)
            .setPositiveButton("Ouvrir", (d,w) -> openGecko(target)).show();
        return;
      }
      if (i.getType() == null || !i.getType().startsWith("image/")) {
        toast("Format de partage inconnu."); return;
      }
      if (single) {
        Uri uri = i.getParcelableExtra(Intent.EXTRA_STREAM);
        prompt(Collections.singletonList(uri), true);
      } else {
        prompt(i.getParcelableArrayListExtra(Intent.EXTRA_STREAM), true);
      }
    } catch (RuntimeException e) { toast("Partage non lisible."); }
  }
  // A versioned, text-only handoff from an authorized browser extension.
  private void receiveTranscript(String raw){
    if(busy){toast("Une conversion est déjà en cours.");return;}
    try{
      if(raw.length()>2000000)throw new IOException("Chapitre trop volumineux");
      JSONObject j=new JSONObject(raw);
      if(!"mangavoice.chapter.v1".equals(j.optString("format")))throw new IOException("Format de chapitre inconnu");
      String title=j.optString("title","Chapitre web").trim();if(title.isEmpty())title="Chapitre web";if(title.length()>160)title=title.substring(0,160);
      final String name=title;
      JSONArray arr=j.getJSONArray("lines");
      if(arr.length()<1||arr.length()>10000)throw new IOException("Nombre de passages invalide");
      List<Library.Line> lines=new ArrayList<>();int previous=0;
      for(int k=0;k<arr.length();k++){
        JSONObject item=arr.getJSONObject(k);int page=item.getInt("page");
        String content=item.getString("text").trim(),speaker=item.optString("speaker","Narrateur").trim(),emotion=item.optString("emotion","neutre").trim();
        if(page<1||page>300||page<previous||content.isEmpty()||content.length()>3500||speaker.length()>120||emotion.length()>80)throw new IOException("Passage "+(k+1)+" invalide ou hors ordre");
        previous=page;lines.add(new Library.Line(speaker.isEmpty()?"Narrateur":speaker,content,emotion,page));
      }
      new AlertDialog.Builder(this).setTitle("Écouter · "+name).setMessage(lines.size()+" passages analysés, jusqu'à la page "+previous+". Le texte sera enregistré sur ton téléphone. Continue seulement si tu es autorisé à traiter ce chapitre.").setPositiveButton("Écouter",(d,w)->{
        if (busy) return;
        beginImport(true);
        status.setText("Enregistrement du chapitre…");
        String id=UUID.randomUUID().toString();
        worker.execute(() -> {
          try {
            if (cancel) {
              runOnUiThread(() -> done("Enregistrement annulé"));
              return;
            }
            Library.save(this, id, name, lines);
            runOnUiThread(() -> saved(id, "Chapitre prêt · " + lines.size() + " passages"));
          } catch (Exception e) {
            runOnUiThread(() -> done("Enregistrement impossible"));
          }
        });
      }).setNegativeButton("Annuler",null).show();
    }catch(Exception e){toast("Chapitre non importé : "+(e.getMessage()==null?"format invalide":e.getMessage()));}
  }
  private String filename(Uri u){try(Cursor c=getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst()&&!c.isNull(0))return c.getString(0);}catch(Exception ignored){}return "page";}
  private void prompt(List<Uri> uris, boolean autoplay) {
    if (busy) return;
    if (uris == null || uris.isEmpty() || uris.size() > ChapterPages.LIMIT) {
      toast("Sélectionne entre 1 et 300 fichiers."); return;
    }
    for (Uri uri : uris) {
      if (uri == null || !"content".equals(uri.getScheme()) || uri.getAuthority() == null) {
        toast("Page non accessible."); return;
      }
    }
    if (new HashSet<>(uris).size() != uris.size()) { toast("Page sélectionnée deux fois."); return; }
    LinearLayout group = column();
    group.setPadding(dp(20), 0, dp(20), 0);
    EditText title = new EditText(this);
    title.setHint("Nom du chapitre");
    title.setSingleLine(true);
    title.setFilters(new android.text.InputFilter[]{ new android.text.InputFilter.LengthFilter(160) });
    // Do not query another app's content provider before confirmation.
    title.setText(autoplay ? "Chapitre partagé" : "Nouveau chapitre");
    group.addView(title);
    SharedPreferences p = getSharedPreferences("settings", 0);
    String endpoint = p.getString("endpoint", "");
    String model = p.getString("model", "");
    CheckBox server = new CheckBox(this);
    if (ChapterPages.endpoint(endpoint) && !model.isEmpty()) {
      server.setText("Envoyer les pages, le texte et le contexte à " + endpoint
          + " pour la narration de ce chapitre");
      group.addView(server);
    }
    ScrollView scroll = new ScrollView(this);
    scroll.addView(group);
    new AlertDialog.Builder(this).setTitle("Importer " + uris.size() + " fichier(s)")
        .setMessage("Autorisation requise pour traiter ces pages. Par défaut, le téléphone extrait "
            + "et conserve le texte localement. Les copies temporaires des images sont supprimées.")
        .setView(scroll).setNegativeButton("Annuler", null)
        .setPositiveButton(autoplay ? "Importer et écouter" : "Importer", (d,w) ->
            convert(uris, title.getText().toString().trim(), autoplay, null, 0,
                server.isChecked() ? endpoint : "", model, null)).show();
  }

  private void settings() {
    SharedPreferences p = getSharedPreferences("settings", 0);
    LinearLayout l = column();
    l.setPadding(dp(20), dp(10), dp(20), dp(10));
    l.addView(label("Vitesse de lecture", 14, INK));
    SeekBar speed = new SeekBar(this);
    speed.setContentDescription("Vitesse de lecture");
    speed.setMax(12);
    speed.setProgress(Math.round((p.getFloat("speed", 1f) - 0.6f) * 10));
    l.addView(speed);
    l.addView(label("Installe une voix française hors ligne dans les réglages Android.", 14, SOFT));
    l.addView(button("Paramètres de synthèse vocale", false, () -> {
      try { startActivity(new Intent("com.android.settings.TTS_SETTINGS")); }
      catch (ActivityNotFoundException e) { toast("Ouvre les paramètres de synthèse vocale Android."); }
    }));
    gap(l, 16);
    l.addView(label("Serveur de narration facultatif", 16, INK));
    l.addView(label("Adresse HTTPS compatible OpenAI. Pour chaque import de fichiers, "
        + "tu choisis si tu veux envoyer les pages. Vide les deux champs pour oublier le serveur.", 14, SOFT));
    EditText url = new EditText(this);
    url.setSingleLine(true);
    url.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
    url.setHint("Adresse HTTPS sans identifiants");
    String saved = p.getString("endpoint", "");
    if (ChapterPages.endpoint(saved)) url.setText(saved);
    l.addView(url);
    EditText model = new EditText(this);
    model.setSingleLine(true);
    model.setHint("Identifiant du modèle multimodal");
    if (ChapterPages.endpoint(saved)) model.setText(p.getString("model",""));
    l.addView(model);
    ScrollView scroll = new ScrollView(this);
    scroll.addView(l);
    AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Réglages").setView(scroll)
        .setPositiveButton("Enregistrer", null).setNegativeButton("Annuler", null).show();
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
      String address = url.getText().toString().trim(), id = model.getText().toString().trim();
      if ((!address.isEmpty() || !id.isEmpty()) && (!ChapterPages.endpoint(address) || id.isEmpty())) {
        url.setError("Adresse HTTPS sans paramètres et nom de modèle requis.");
        return;
      }
      if (busy && (!address.equals(saved) || !id.equals(p.getString("model", "")))) {
        cancel = true;
        status.setText("Annulation demandée après changement de serveur…");
      }
      p.edit().remove("ai").putString("endpoint", address).putString("model", id)
          .putFloat("speed", 0.6f + speed.getProgress()/10f).apply();
      dialog.dismiss();
    });
  }

  private List<Page> pages(List<Uri> uris, File dir) throws IOException {
    ChapterPages input = new ChapterPages(dir, () -> cancel);
    for (Uri uri : uris) {
      if (cancel) throw new IOException("Annulé");
      try (InputStream stream = getContentResolver().openInputStream(uri)) {
        input.add(stream, filename(uri));
      }
    }
    return input.sorted();
  }
  private Bitmap bitmap(File f)throws IOException{BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeFile(f.getPath(),o);if(o.outWidth<=0||o.outHeight<=0)throw new IOException("Image invalide");int sample=1;while(Math.max(o.outWidth,o.outHeight)/sample>2600)sample*=2;o.inJustDecodeBounds=false;o.inSampleSize=sample;Bitmap b=BitmapFactory.decodeFile(f.getPath(),o);if(b==null)throw new IOException("Image invalide");return b;}
  static List<Library.Line> ocrLines(Text result, int page) {
    List<DialogueOrder.Block> blocks = new ArrayList<>();
    for (Text.TextBlock block : result.getTextBlocks()) {
      Rect box = block.getBoundingBox();
      blocks.add(new DialogueOrder.Block(block.getText(), box == null ? 0 : box.centerX(),
          box == null ? Integer.MAX_VALUE : box.centerY(), box == null ? 0 : box.height()));
    }
    return orderedLines(blocks,page);
  }
  static List<Library.Line> orderedLines(List<DialogueOrder.Block> blocks,int page) {
    List<Library.Line> lines = new ArrayList<>();
    for (String text : DialogueOrder.sort(blocks)) {
      for (int start = 0; start < text.length(); start += 3500) {
        String part = text.substring(start, Math.min(start + 3500, text.length()));
        lines.add(new Library.Line("Narrateur", part, "neutre", page));
      }
    }
    return lines;
  }
  private void convertGecko(Intent data){
    String id=data.getStringExtra("capture"),name=data.getStringExtra("title");
    int count=data.getIntExtra("count",0);
    if(id==null||!id.matches("[0-9a-f-]{36}")||count<1||count>300){toast("Capture invalide");return;}
    File dir=new File(getCacheDir(),"gecko-"+id);
    if(busy){deleteCapture(dir);return;}
    int[] boxes=data.getIntArrayExtra("boxes");
    if(boxes!=null && boxes.length!=4*count){deleteCapture(dir);toast("Cadrage invalide");return;}
    convert(java.util.Collections.emptyList(),name==null?"Chapitre web":name,true,dir,count,"","",boxes);
  }
  static void deleteCapture(File dir){
    File[] files=dir.listFiles();if(files!=null)for(File f:files)f.delete();dir.delete();
  }
  private List<Page> capturedPages(File dir,int count)throws IOException{
    List<Page> list=new ArrayList<>();long bytes=0;
    for(int i=1;i<=count;i++){
      File f=new File(dir,i+".jpg");
      if(!f.isFile()||f.length()<1||f.length()>4L*1024*1024)throw new IOException("Page "+i+" absente ou invalide");
      bytes+=f.length();if(bytes>100L*1024*1024)throw new IOException("Capture trop volumineuse");
      list.add(new Page(f,i+".jpg"));
    }
    return list;
  }
  private void beginImport(boolean autoplay) {
    busy = true;
    cancel = false;
    pendingPlay = autoplay;
    playbackRevision = queue.revision();
    add.setText("Annuler");
  }

  private void saved(String id, String message) {
    boolean start = pendingPlay && !cancel && resumed && !isFinishing() && !isDestroyed()
        && playbackRevision == queue.revision();
    done(cancel ? "Chapitre enregistré avant l’annulation" : message);
    refresh();
    if (start) play(id);
  }

  private void convert(List<Uri> uris, String name, boolean autoplay, File capture, int count,
                       String endpoint, String model, int[] boxes) {
    if (busy) return;
    beginImport(autoplay);
    progress.setVisibility(View.VISIBLE);
    progress.setIndeterminate(true);
    status.setText("Import des pages…");
    String chapter = name.isEmpty() ? "Chapitre" : name;
    worker.execute(() -> {
      File dir = new File(getCacheDir(), "import-" + UUID.randomUUID());
      try (StripOcr reader = new StripOcr()) {
        StringBuilder unreadable = new StringBuilder();
        if (!dir.mkdir()) throw new IOException("Cache indisponible");
        List<Page> pages = capture == null ? pages(uris, dir) : capturedPages(capture, count);
        if (pages.isEmpty()) throw new IOException("Aucune page image");
        List<Library.Line> lines = new ArrayList<>();
        String history = "";
        int fallback = 0, empty = 0, characters = 0;
        for (int i = 0; i < pages.size(); i++) {
          if (cancel) throw new IOException("Annulé");
          final int current = i + 1, total = pages.size();
          runOnUiThread(() -> {
            progress.setIndeterminate(false);
            progress.setMax(total);
            progress.setProgress(current - 1);
            status.setText((boxes==null?"Analyse page ":"OCR local · zone ") + current + " / " + total);
          });
          File file = pages.get(i).file;
          List<Library.Line> generated;
          if (capture!=null || (endpoint.isEmpty() && StripOcr.supports(file))) {
            int[] box=boxes==null?null:Arrays.copyOfRange(boxes,4*i,4*i+4);
            generated=reader.read(file,box,current,()->cancel);
          } else {
            // Local formats without region decoding or explicitly authorized visual analysis.
            Bitmap bitmap=bitmap(file);
            try {
              Text result=reader.scan(bitmap);
              generated=ocrLines(result,current);
              if (!cancel && !endpoint.isEmpty()) {
                try {
                  List<Library.Line> visual=Vision.analyze(bitmap,endpoint,model,history,result.getText(),current,()->cancel);
                  if (!visual.isEmpty()) generated=visual;
                  else fallback++;
                } catch (Exception ex) { fallback++; }
              }
            } finally { reader.release(bitmap); }
          }
          if (generated.isEmpty()) {
            empty++;
            if (empty<=8) unreadable.append(empty==1?"":", ").append(current);
          }
          lines.addAll(generated);
          StringBuilder context = new StringBuilder(history);
          for (Library.Line line : generated) {
            characters += line.text.length() + line.speaker.length() + line.emotion.length();
            if (lines.size() > 10000 || characters > 1500000)
              throw new IOException("Chapitre trop long. Importe moins de pages.");
            context.append(line.speaker).append(" : ").append(line.text).append('\n');
          }
          history = context.substring(Math.max(0, context.length() - 3500));
        }
        if (cancel) throw new IOException("Annulé");
        if (lines.isEmpty()) throw new IOException("Aucun texte lisible. Essaie un cadre plus serré autour des bulles entières.");
        String id = UUID.randomUUID().toString();
        Library.save(this, id, chapter, lines);
        String message = "Chapitre prêt · " + lines.size() + " passages"
            + (fallback > 0 ? " · OCR seul sur " + fallback + " page(s)" : "")
            + (empty > 0 ? " · " + empty + (boxes==null?" page(s)":" zone(s)") + " sans texte détecté ("
                + unreadable + (empty>8?", …":"") + ")" : "");
        runOnUiThread(() -> saved(id, message));
      } catch (Exception e) {
        runOnUiThread(() -> done("Import interrompu · " +
            (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage())));
      } catch (OutOfMemoryError error) {
        runOnUiThread(() -> done("Mémoire insuffisante. Essaie une zone plus petite."));
      } finally {
        deleteCapture(dir);
        if (capture != null) deleteCapture(capture);
      }
    });
  }
  private void done(String message) {
    busy = false;
    pendingPlay = false;
    add.setText("Importer un chapitre");
    status.setText(message);
    progress.setVisibility(View.GONE);
  }

  private void refresh() {
    if (isFinishing() || isDestroyed()) return;
    int version = ++libraryVersion;
    worker.execute(() -> {
      File[] files = Library.root(this).listFiles((dir,n) -> n.endsWith(".json"));
      List<Library.Entry> entries = new ArrayList<>();
      if (files != null) {
        Arrays.sort(files, (a,b) -> Long.compare(b.lastModified(), a.lastModified()));
        for (File file : files) {
          if (Thread.currentThread().isInterrupted()) return;
          String id = file.getName().substring(0, file.getName().length() - 5);
          try {
            JSONObject data = Library.read(this, id);
            entries.add(new Library.Entry(id, data.getString("name"), data.getJSONArray("lines").length()));
          } catch (Exception e) {
            entries.add(new Library.Entry(id, "Chapitre illisible", 0));
          }
        }
      }
      runOnUiThread(() -> {
        if (version != libraryVersion || isDestroyed() || isFinishing()) return;
        chapters = entries;
        updateQueue();
        library.removeAllViews();
        if (entries.isEmpty()) library.addView(label("Aucun chapitre pour le moment.", 15, SOFT));
        for (Library.Entry entry : entries) showEntry(entry);
      });
    });
  }

  private void updateQueue() {
    playback.setText(queue.detail());
    playback.setVisibility(queue.detail().isEmpty() ? View.GONE : View.VISIBLE);
    boolean active = !queue.current().isEmpty();
    stop.setVisibility(active ? View.VISIBLE : View.GONE);
    followUp.setVisibility(active ? View.VISIBLE : View.GONE);
    if (!active) return;
    if (queue.next().isEmpty()) {
      followUp.setText("Choisir le chapitre suivant");
      return;
    }
    String title = "chapitre suivant";
    for (Library.Entry entry : chapters) {
      if (entry.id.equals(queue.next())) { title = entry.title; break; }
    }
    followUp.setText("Annuler l’enchaînement · " + title);
  }

  private void chooseNext() {
    if (!queue.next().isEmpty()) {
      queue.cancel();
      return;
    }
    long revision = queue.revision();
    List<Library.Entry> choices = new ArrayList<>();
    List<String> labels = new ArrayList<>();
    for (Library.Entry entry : chapters) {
      if (entry.count < 1 || entry.id.equals(queue.current()) || changingChapters.contains(entry.id)) continue;
      choices.add(entry);
      int saved = getSharedPreferences("progress", 0).getInt(entry.id, 0);
      int pos = Math.max(0, Math.min(entry.count - 1, saved));
      labels.add(entry.title + " · reprise " + (pos + 1) + " / " + entry.count);
    }
    if (choices.isEmpty()) { toast("Importe un autre chapitre pour enchaîner."); return; }
    new AlertDialog.Builder(this).setTitle("Enchaîner une fois hors ligne")
        .setItems(labels.toArray(new String[0]), (d, index) -> {
          Library.Entry entry = choices.get(index);
          if (chapters.stream().noneMatch(item -> item.id.equals(entry.id) && item.count > 0)
              || changingChapters.contains(entry.id)
              || !queue.choose(revision, entry.id)) toast("La lecture ou la bibliothèque a changé.");
        }).setNegativeButton("Annuler", null).show();
  }

  private void showEntry(Library.Entry entry) {
    LinearLayout card = column();
    card.setPadding(dp(14),dp(14),dp(14),dp(14));
    card.setBackground(panel(CARD,16));
    TextView title = label(entry.title, 19, INK);
    title.setTypeface(null, Typeface.BOLD);
    card.addView(title);
    if (entry.count > 0) {
      int pos = getSharedPreferences("progress",0).getInt(entry.id,0);
      card.addView(label(entry.count + " passages · reprise " + (pos+1), 13, SOFT));
      gap(card, 8);
      LinearLayout actions = row();
      flex(actions, button("Écouter", true, () -> play(entry.id)));
      gap(actions, 8);
      flex(actions, button("Texte", false, () -> preview(entry)));
      card.addView(actions);
    } else {
      card.addView(button("Supprimer", false, () -> confirmDelete(entry.id)));
    }
    library.addView(card);
    gap(library, 10);
  }

  private void preview(Library.Entry entry) {
    if (busy) { toast("Attends la fin de l’import."); return; }
    worker.execute(() -> {
      try {
        List<Library.Line> lines = Library.lines(Library.read(this, entry.id));
        String[] passages = new String[lines.size()];
        for (int i = 0; i < lines.size(); i++) {
          Library.Line line = lines.get(i);
          passages[i] = "P. " + line.page + " · " + line.speaker + " · " + line.emotion + "\n" + line.text;
        }
        runOnUiThread(() -> {
          if (!resumed || isFinishing() || isDestroyed()) return;
          new AlertDialog.Builder(this).setTitle("Choisis un passage à corriger")
              .setItems(passages, (d, index) -> editLine(entry, index, lines.get(index)))
              .setPositiveButton("Fermer", null)
              .setNeutralButton("Supprimer le chapitre", (d,w) -> confirmDelete(entry.id)).show();
        });
      } catch (Exception e) { runOnUiThread(() -> toast("Chapitre illisible.")); }
    });
  }

  private EditText field(LinearLayout parent, String title, String value, int limit) {
    parent.addView(label(title, 14, ACCENT));
    EditText input = new EditText(this);
    input.setContentDescription(title);
    input.setSingleLine(limit < 3500);
    input.setFilters(new android.text.InputFilter[]{ new android.text.InputFilter.LengthFilter(limit) });
    input.setText(value);
    parent.addView(input);
    return input;
  }

  private void editLine(Library.Entry entry, int index, Library.Line line) {
    LinearLayout form = column();
    form.setPadding(dp(18), dp(12), dp(18), dp(12));
    EditText speaker = field(form, "Personnage", line.speaker, 120);
    EditText emotion = field(form, "Émotion", line.emotion, 80);
    EditText text = field(form, "Texte", line.text, 3500);
    form.addView(label("Le nom guide le choix de la voix locale. Colère et tristesse modulent la vitesse. "
        + "Enregistrer arrête la lecture de ce chapitre.", 14, SOFT));
    ScrollView scroll = new ScrollView(this);
    scroll.addView(form);
    AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Page " + line.page + " · Passage " + (index + 1))
        .setView(scroll).setPositiveButton("Enregistrer", null).setNegativeButton("Annuler", null).show();
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
      String content = text.getText().toString().trim();
      if (content.isEmpty()) { text.setError("Saisis un texte."); return; }
      String name = speaker.getText().toString().trim(), mood = emotion.getText().toString().trim();
      Library.Line edited = new Library.Line(name.isEmpty() ? "Narrateur" : name, content,
          mood.isEmpty() ? "neutre" : mood, line.page);
      dialog.dismiss();
      if (!beginChange(entry.id)) return;
      worker.execute(() -> {
        try {
          Library.replace(this, entry.id, index, line, edited);
          runOnUiThread(() -> finishChange(entry.id, "Passage corrigé."));
        } catch (Exception e) {
          runOnUiThread(() -> finishChange(entry.id, "Correction impossible. Rouvre le chapitre."));
        }
      });
    });
  }

  private void confirmDelete(String id) {
    new AlertDialog.Builder(this).setMessage("Supprimer ce chapitre et sa progression ?")
        .setPositiveButton("Supprimer", (d,w) -> {
          if (!beginChange(id)) return;
          worker.execute(() -> {
            boolean deleted = Library.remove(this,id);
            runOnUiThread(() -> finishChange(id, deleted ? "Chapitre supprimé." : "Suppression impossible."));
          });
        }).setNegativeButton("Annuler", null).show();
  }

  private boolean beginChange(String id) {
    if (!changingChapters.add(id)) return false;
    if (id.equals(queue.current())) stopService(new Intent(this, ReaderService.class));
    queue.remove(id);
    return true;
  }

  private void finishChange(String id, String message) {
    // A previous PLAY request may have reached the service after the confirmation.
    if (id.equals(queue.current())) stopService(new Intent(this, ReaderService.class));
    queue.remove(id);
    changingChapters.remove(id);
    if (isDestroyed() || isFinishing()) return;
    toast(message);
    refresh();
  }

  private void play(String id) {
    if (changingChapters.contains(id)) { toast("Modification en cours."); return; }
    pendingPlay = false;
    try {
      startForegroundService(new Intent(this,ReaderService.class).setAction(ReaderService.PLAY).putExtra("id",id));
    } catch (IllegalStateException | SecurityException e) {
      toast("Lecture refusée par Android. Réessaie depuis le lecteur.");
    }
  }
  private void control(String action) {
    pendingPlay = false;
    if (queue.current().isEmpty()) { toast("Sélectionne un chapitre"); return; }
    if (ReaderService.STOP.equals(action)) queue.cancel();
    try { startService(new Intent(this,ReaderService.class).setAction(action)); }
    catch (IllegalStateException | SecurityException e) { toast("Commande audio indisponible."); }
  }
  private void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
  @Override protected void onDestroy(){cancel=true;worker.shutdownNow();super.onDestroy();}
}
