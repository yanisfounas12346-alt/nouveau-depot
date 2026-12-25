package fr.mangavoice.app;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.view.*;
import android.widget.*;
import android.webkit.*;
import java.net.HttpURLConnection;
import java.net.URL;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;
import org.json.*;
public class MainActivity extends Activity {
  private static final int PICK=20, GECKO_PICK=21; private final int BG=0xff10121b,CARD=0xff1d2130,TEXT=0xfff3f1fc,MUTED=0xffaaaec4,ACCENT=0xffb6a1ff;
  private LinearLayout root,library;private TextView status;private Button add;private ProgressBar progress;private final ExecutorService worker=Executors.newSingleThreadExecutor();private volatile boolean busy=false,cancel=false;private String active="";
  @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);build();if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},30);if(b==null)receive(getIntent());}
  @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);receive(i);}
  @Override protected void onResume(){super.onResume();if(library!=null)refresh();}
  private int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
  private GradientDrawable bg(int color,int r){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(r));return d;}
  private TextView text(String s,int size,int color){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);return v;}
  private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
  private Button button(String s,Runnable action,boolean primary){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(15);b.setTextColor(primary?BG:TEXT);b.setBackground(bg(primary?ACCENT:CARD,14));b.setPadding(dp(13),dp(10),dp(13),dp(10));b.setOnClickListener(v->action.run());return b;}
  private void gap(LinearLayout l,int n){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(1,dp(n)));}
  private void build(){ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);root=column();root.setPadding(dp(20),dp(20),dp(20),dp(24));scroll.addView(root);setContentView(scroll);
    if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,insets)->{android.graphics.Insets a=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(dp(20)+a.left,dp(20)+a.top,dp(20)+a.right,dp(24)+a.bottom);return insets;});
    TextView title=text("MANGA / VOICE",30,TEXT);title.setTypeface(null,Typeface.BOLD);root.addView(title);root.addView(text("Tes chapitres, à écouter.",16,MUTED));gap(root,22);
    LinearLayout panel=column();panel.setPadding(dp(16),dp(16),dp(16),dp(16));panel.setBackground(bg(CARD,20));panel.addView(text("NOUVEAU CHAPITRE",12,ACCENT));gap(panel,8);panel.addView(text("Partage des pages depuis ton lecteur vers MangaVoice.",18,TEXT));gap(panel,6);panel.addView(text("Écoute directe depuis le menu Partager Android si le lecteur transmet les images. OCR français local, narration IA optionnelle.",14,MUTED));gap(panel,14);add=button("+ Importer un chapitre",()->{if(busy){cancel=true;status.setText("Annulation demandée…");}else pick();},true);panel.addView(add);gap(panel,10);panel.addView(button("Navigateur Firefox (test)",()->openGecko(""),true));gap(panel,8);panel.addView(button("Ancien navigateur",()->browser(""),false));gap(panel,10);status=text("Prêt",14,MUTED);panel.addView(status);progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setVisibility(View.GONE);panel.addView(progress);root.addView(panel);gap(root,14);root.addView(button("Paramètres · voix et IA locale",this::settings,false));gap(root,18);
    LinearLayout controls=new LinearLayout(this);for(String[] a:new String[][]{{"◀","prev"},{"Pause","pause"},{"Lire","resume"},{"▶","next"}}){Button b=button(a[0],()->control(a[1]),false);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(48),1);p.setMargins(0,0,dp(4),0);controls.addView(b,p);}root.addView(controls);gap(root,18);TextView header=text("MA BIBLIOTHÈQUE",13,ACCENT);root.addView(header);gap(root,8);library=column();root.addView(library);refresh();}

  private static boolean https(String value){try{URL u=new URL(value);return "https".equalsIgnoreCase(u.getProtocol())&&u.getHost()!=null&&!u.getHost().isEmpty()&&u.getUserInfo()==null;}catch(Exception e){return false;}}
  private void openGecko(String initial){
    if(busy){toast("Une conversion est déjà en cours.");return;}
    startActivityForResult(new Intent(this,GeckoBrowserActivity.class).putExtra("url",initial),GECKO_PICK);
  }
  private void browser(String initial){
    if(busy){toast("Une conversion est déjà en cours.");return;}
    Dialog d=new Dialog(this);LinearLayout body=column();body.setBackgroundColor(BG);
    EditText address=new EditText(this);address.setSingleLine(true);address.setTextColor(TEXT);address.setHintTextColor(MUTED);address.setHint("Adresse HTTPS du chapitre");address.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);address.setText(initial);body.addView(address);
    TextView webStatus=text("Saisis ou partage une adresse de chapitre HTTPS.",13,MUTED);webStatus.setPadding(dp(8),dp(4),dp(8),dp(4));body.addView(webStatus);
    WebView web=new WebView(this);WebSettings ws=web.getSettings();ws.setJavaScriptEnabled(true);ws.setDomStorageEnabled(true);ws.setAllowFileAccess(false);ws.setAllowContentAccess(false);ws.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);ws.setJavaScriptCanOpenWindowsAutomatically(false);ws.setSupportMultipleWindows(false);
    web.setWebViewClient(new WebViewClient(){
      @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){return !https(request.getUrl().toString());}
      private boolean mainError=false;
      @Override public void onPageStarted(WebView view,String url,Bitmap favicon){mainError=false;webStatus.setText("Chargement…");}
      @Override public void onReceivedError(WebView view,WebResourceRequest request,WebResourceError error){if(request.isForMainFrame()){mainError=true;webStatus.setText("Page inaccessible : "+error.getDescription()+" ("+error.getErrorCode()+")");}}
      @Override public void onReceivedHttpError(WebView view,WebResourceRequest request,WebResourceResponse response){if(request.isForMainFrame()){mainError=true;webStatus.setText("Page refusée : HTTP "+response.getStatusCode());}}
      @Override public void onPageFinished(WebView view,String url){address.setText(url);if(!mainError)webStatus.setText("Page ouverte. Sélectionne le chapitre puis prépare l'écoute.");}
    
    });
    LinearLayout bar=new LinearLayout(this);bar.addView(button("Retour",()->{if(web.canGoBack())web.goBack();else d.dismiss();},false),new LinearLayout.LayoutParams(0,dp(48),1));bar.addView(button("Ouvrir",()->{String url=address.getText().toString().trim();if(https(url))web.loadUrl(url);else toast("Adresse HTTPS nécessaire");},false),new LinearLayout.LayoutParams(0,dp(48),1));body.addView(bar);
    body.addView(web,new LinearLayout.LayoutParams(-1,0,1));
    body.addView(button("Préparer le chapitre hors ligne",()->{
      String pageUrl=web.getUrl();if(!https(pageUrl)){toast("Ouvre un chapitre HTTPS.");return;}
      String script="JSON.stringify(Array.from(document.images).filter(i=>i.complete&&i.naturalWidth>=350&&i.naturalHeight>=450&&i.getClientRects().length>0).map(i=>i.currentSrc||i.src))";
      web.evaluateJavascript(script,raw->{
        if(!d.isShowing()||!Objects.equals(pageUrl,web.getUrl()))return;
        try{Object decoded=new JSONTokener(raw).nextValue();if(!(decoded instanceof String))throw new IOException("Page non disponible");JSONArray found=new JSONArray((String)decoded);LinkedHashSet<String> unique=new LinkedHashSet<>();for(int j=0;j<found.length();j++){String u=found.optString(j);if(https(u))unique.add(u);}
          if(unique.isEmpty()){toast("Aucune page chargée détectée. Ouvre le chapitre complet.");return;}
          if(unique.size()>300){toast("Limite : 300 images par chapitre.");return;}
          List<Uri> links=new ArrayList<>();for(String u:unique)links.add(Uri.parse(u));String title=web.getTitle();if(title==null||title.trim().isEmpty())title="Chapitre web";if(title.length()>160)title=title.substring(0,160);final String name=title;
          boolean ai=getSharedPreferences("settings",0).getBoolean("ai",false);
          new AlertDialog.Builder(this).setTitle("Préparer "+links.size()+" pages").setMessage("Vérifie que ce nombre correspond au chapitre entier. Continue uniquement si tu es autorisé à enregistrer et analyser ces pages. "+(ai?"Les images seront envoyées à ton serveur IA configuré.":"Le texte sera conservé localement pour l'écoute hors connexion.")+" Aucun contournement des restrictions d'accès.").setPositiveButton("Préparer et écouter",(x,y)->{d.dismiss();convert(links,name,true,true);}).setNegativeButton("Annuler",null).show();
        }catch(Exception e){toast("Impossible de détecter les pages de ce lecteur.");}
      });
    },true));d.setContentView(body);d.setOnDismissListener(x->{web.stopLoading();web.destroy();});d.show();if(d.getWindow()!=null)d.getWindow().setLayout(-1,-1);if(https(initial))web.loadUrl(initial);
  }
  private List<Page> remotePages(List<Uri> urls,File dir)throws Exception{
    List<Page> all=new ArrayList<>();long total=0;
    for(Uri uri:urls){if(cancel)throw new IOException("Annulé");String address=uri.toString();if(!https(address))throw new IOException("Image HTTPS requise");HttpURLConnection c=(HttpURLConnection)new URL(address).openConnection();c.setConnectTimeout(10000);c.setReadTimeout(20000);c.setInstanceFollowRedirects(false);c.setRequestProperty("Accept","image/*");
      try{if(c.getResponseCode()!=200)throw new IOException("Image inaccessible : HTTP "+c.getResponseCode());String type=c.getContentType();if(type==null||!type.toLowerCase(Locale.ROOT).startsWith("image/"))throw new IOException("Réponse non image");File f=new File(dir,"p"+all.size());long remaining=300L*1024*1024-total;if(remaining<=0)throw new IOException("Limite : 300 Mo");try(InputStream in=c.getInputStream()){copy(in,f,Math.min(32L*1024*1024,remaining));}total+=f.length();all.add(new Page(f,"page "+(all.size()+1)));int n=all.size();runOnUiThread(()->status.setText("Préparation "+n+" / "+urls.size()));
      }finally{c.disconnect();}
    }return all;
  }

  private void pick(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/*","application/zip","application/vnd.comicbook+zip","application/octet-stream"});i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);startActivityForResult(i,PICK);}
  @Override protected void onActivityResult(int r,int c,Intent d){super.onActivityResult(r,c,d);if(r==GECKO_PICK){if(c==RESULT_OK&&d!=null)convertGecko(d);return;}if(r!=PICK||c!=RESULT_OK||d==null)return;List<Uri> uris=new ArrayList<>();if(d.getClipData()!=null)for(int j=0;j<d.getClipData().getItemCount();j++)uris.add(d.getClipData().getItemAt(j).getUri());else if(d.getData()!=null)uris.add(d.getData());prompt(uris);}
  @SuppressWarnings("deprecation") private void receive(Intent i){if(i==null)return;if(Intent.ACTION_SEND.equals(i.getAction())&&"text/plain".equals(i.getType())){CharSequence shared=i.getCharSequenceExtra(Intent.EXTRA_TEXT);String link=shared==null?"":shared.toString().trim();if(link.startsWith("{")){receiveTranscript(link);return;}if(!https(link)||link.matches(".*\\s+.*")){java.util.regex.Matcher m=android.util.Patterns.WEB_URL.matcher(link);link="";while(m.find()){String candidate=m.group();if(https(candidate)){link=candidate;break;}}}if(https(link))browser(link);else toast("Partage une adresse HTTPS de chapitre.");return;}List<Uri> list=new ArrayList<>();if(Intent.ACTION_SEND.equals(i.getAction())){Uri u=i.getParcelableExtra(Intent.EXTRA_STREAM);if(u!=null)list.add(u);}else if(Intent.ACTION_SEND_MULTIPLE.equals(i.getAction())){ArrayList<Uri> v=i.getParcelableArrayListExtra(Intent.EXTRA_STREAM);if(v!=null)list.addAll(v);}if(!list.isEmpty())listenShared(list);else if(Intent.ACTION_SEND.equals(i.getAction())||Intent.ACTION_SEND_MULTIPLE.equals(i.getAction()))toast("Aucune page partagée par cette application.");}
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
        if(busy)return;busy=true;status.setText("Enregistrement du chapitre…");
        String id=UUID.randomUUID().toString();
        worker.execute(()->{try{Library.save(this,id,name,lines);runOnUiThread(()->{done("Chapitre prêt · "+lines.size()+" passages");refresh();if(!isFinishing()&&!isDestroyed())play(id);});}catch(Exception e){runOnUiThread(()->done("Enregistrement impossible"));}});
      }).setNegativeButton("Annuler",null).show();
    }catch(Exception e){toast("Chapitre non importé : "+(e.getMessage()==null?"format invalide":e.getMessage()));}
  }
  private void listenShared(List<Uri> uris){
    if(busy){toast("Une conversion est déjà en cours.");return;}
    for(Uri u:uris){if(u==null||!"content".equals(u.getScheme())){toast("Pages partagées non accessibles.");return;}}
    String name=uris.size()==1?filename(uris.get(0)).replaceFirst("\\.[^.]+$",""):"Chapitre partagé";
    boolean ai=getSharedPreferences("settings",0).getBoolean("ai",false);
    new AlertDialog.Builder(this).setTitle("Écouter ce chapitre").setMessage(ai?"Les pages partagées seront analysées par ton serveur IA configuré. Continue seulement si tu es autorisé à les traiter.":"Les pages partagées seront analysées sur ton téléphone et la lecture commencera automatiquement. Continue seulement si tu es autorisé à les traiter.").setPositiveButton("Écouter",(d,w)->convert(uris,name,true)).setNegativeButton("Annuler",null).show();
  }
  private String filename(Uri u){try(Cursor c=getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst()&&!c.isNull(0))return c.getString(0);}catch(Exception ignored){}return "page";}
  private void prompt(List<Uri> uris){if(uris.isEmpty()||busy)return;EditText e=new EditText(this);e.setSingleLine(true);e.setText(uris.size()==1?filename(uris.get(0)).replaceFirst("\\.[^.]+$",""):"Nouveau chapitre");boolean ai=getSharedPreferences("settings",0).getBoolean("ai",false);new AlertDialog.Builder(this).setTitle("Nom du chapitre").setMessage(ai?"Les images et le texte seront envoyés au serveur IA configuré. Importe uniquement des pages que tu es autorisé à traiter.":"Les images restent sur ton téléphone. Lecture des bulles, sans description automatique des scènes.").setView(e).setPositiveButton("Convertir",(d,w)->convert(uris,e.getText().toString().trim())).setNegativeButton("Annuler",null).show();}
  private void settings(){SharedPreferences p=getSharedPreferences("settings",0);LinearLayout l=column();l.setPadding(dp(20),dp(10),dp(20),dp(10));Switch ai=new Switch(this);ai.setText("Narration IA via serveur personnel");ai.setChecked(p.getBoolean("ai",false));l.addView(ai);l.addView(text("Adresse complète OpenAI-compatible (LM Studio / Ollama). Utilise HTTPS ou ton réseau local de confiance.",13,MUTED));EditText url=new EditText(this);url.setSingleLine(true);url.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);url.setText(p.getString("endpoint","http://192.168.1.10:1234/v1/chat/completions"));l.addView(url);EditText model=new EditText(this);model.setSingleLine(true);model.setHint("Identifiant du modèle multimodal");model.setText(p.getString("model",""));l.addView(model);l.addView(text("Vitesse de lecture",14,TEXT));SeekBar speed=new SeekBar(this);speed.setMax(12);speed.setProgress(Math.round((p.getFloat("speed",1f)-0.6f)*10));l.addView(speed);l.addView(text("Les voix sont celles du moteur Android. Installe des voix françaises hors ligne dans les paramètres système.",13,MUTED));l.addView(button("Paramètres de synthèse vocale",()->{try{startActivity(new Intent("com.android.settings.TTS_SETTINGS"));}catch(Exception e){toast("Ouvre les paramètres de synthèse vocale Android.");}},false));ScrollView s=new ScrollView(this);s.addView(l);new AlertDialog.Builder(this).setTitle("Réglages").setView(s).setPositiveButton("Enregistrer",(d,w)->{p.edit().putBoolean("ai",ai.isChecked()).putString("endpoint",url.getText().toString().trim()).putString("model",model.getText().toString().trim()).putFloat("speed",0.6f+speed.getProgress()/10f).apply();}).setNegativeButton("Annuler",null).show();}
  private static class Page {final File f;final String name;Page(File f,String n){this.f=f;name=n;}}
  private static int natural(String a,String b){String[] x=a.toLowerCase(Locale.ROOT).split("(?<=\\D)(?=\\d)|(?<=\\d)(?=\\D)"),y=b.toLowerCase(Locale.ROOT).split("(?<=\\D)(?=\\d)|(?<=\\d)(?=\\D)");for(int i=0;i<Math.min(x.length,y.length);i++){int c;if(x[i].matches("\\d+")&&y[i].matches("\\d+"))c=new java.math.BigInteger(x[i]).compareTo(new java.math.BigInteger(y[i]));else c=x[i].compareTo(y[i]);if(c!=0)return c;}return Integer.compare(x.length,y.length);}
  private void copy(InputStream in,File f,long max)throws IOException{try(OutputStream o=new FileOutputStream(f)){byte[] b=new byte[65536];long total=0;int n;while((n=in.read(b))!=-1){if(cancel)throw new IOException("Annulé");total+=n;if(total>max)throw new IOException("Fichier trop volumineux");o.write(b,0,n);}}}
  private List<Page> pages(List<Uri> uris,File dir)throws Exception{List<Page> all=new ArrayList<>();long bytes=0;for(Uri u:uris){String n=filename(u),lower=n.toLowerCase(Locale.ROOT);if(lower.endsWith(".cbz")||lower.endsWith(".zip")){try(InputStream in=getContentResolver().openInputStream(u);ZipInputStream zip=new ZipInputStream(in)){ZipEntry entry;while((entry=zip.getNextEntry())!=null){String en=entry.getName();if(!entry.isDirectory()&&en.toLowerCase(Locale.ROOT).matches(".*\\.(png|jpe?g|webp|bmp)$")&&!en.contains("__MACOSX")){File f=new File(dir,"p"+all.size());copy(zip,f,32L*1024*1024);all.add(new Page(f,en));bytes+=f.length();}zip.closeEntry();if(all.size()>300||bytes>300L*1024*1024)throw new IOException("Limite : 300 pages / 300 Mo");}}}else{File f=new File(dir,"p"+all.size());try(InputStream in=getContentResolver().openInputStream(u)){copy(in,f,32L*1024*1024);}all.add(new Page(f,n));bytes+=f.length();}if(all.size()>300||bytes>300L*1024*1024)throw new IOException("Limite : 300 pages / 300 Mo");}all.sort((a,b)->natural(a.name,b.name));return all;}
  private Bitmap bitmap(File f)throws IOException{BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeFile(f.getPath(),o);if(o.outWidth<=0||o.outHeight<=0)throw new IOException("Image invalide");int sample=1;while(Math.max(o.outWidth,o.outHeight)/sample>2600)sample*=2;o.inJustDecodeBounds=false;o.inSampleSize=sample;Bitmap b=BitmapFactory.decodeFile(f.getPath(),o);if(b==null)throw new IOException("Image invalide");return b;}
  private List<Library.Line> ocrLines(Text result,int page){List<Text.TextBlock> blocks=new ArrayList<>(result.getTextBlocks());blocks.sort((a,b)->{Rect x=a.getBoundingBox(),y=b.getBoundingBox();if(x==null||y==null)return x==y?0:x==null?1:-1;int rowX=x.centerY()/120,rowY=y.centerY()/120;if(rowX!=rowY)return Integer.compare(rowX,rowY);return Integer.compare(y.centerX(),x.centerX());});List<Library.Line> list=new ArrayList<>();for(Text.TextBlock block:blocks){String t=block.getText().trim().replace('\n',' ');if(!t.isEmpty())list.add(new Library.Line("Narrateur",t,"neutre",page));}return list;}
  private void convert(List<Uri> uris,String name){convert(uris,name,false);}
  private void convert(List<Uri> uris,String name,boolean autoplay){convert(uris,name,autoplay,false);}
  private void convertGecko(Intent data){
    String id=data.getStringExtra("capture"),name=data.getStringExtra("title");
    int count=data.getIntExtra("count",0);
    if(id==null||!id.matches("[0-9a-f-]{36}")||count<1||count>300){toast("Capture invalide");return;}
    File dir=new File(getCacheDir(),"gecko-"+id);
    if(busy){deleteCapture(dir);return;}
    convert(java.util.Collections.emptyList(),name==null?"Chapitre web":name,true,false,dir,count);
  }
  private static void deleteCapture(File dir){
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
  private void convert(List<Uri> uris,String name,boolean autoplay,boolean remote){convert(uris,name,autoplay,remote,null,0);}
  private void convert(List<Uri> uris,String name,boolean autoplay,boolean remote,File capture,int count){if(busy)return;busy=true;cancel=false;add.setText("Annuler");progress.setVisibility(View.VISIBLE);progress.setIndeterminate(true);status.setText("Import des pages…");SharedPreferences p=getSharedPreferences("settings",0);boolean ai=capture==null&&p.getBoolean("ai",false);String endpoint=p.getString("endpoint",""),model=p.getString("model","");String chapter=name.isEmpty()?"Chapitre":name;worker.execute(()->{File dir=new File(getCacheDir(),"import-"+UUID.randomUUID());dir.mkdirs();TextRecognizer recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);try{List<Page> pages=capture!=null?capturedPages(capture,count):remote?remotePages(uris,dir):pages(uris,dir);if(pages.isEmpty())throw new IOException("Aucune page image");if(ai&&(endpoint.isEmpty()||model.isEmpty()))throw new IOException("Configure l'adresse et le modèle IA");List<Library.Line> lines=new ArrayList<>();String history="";int fallback=0;for(int i=0;i<pages.size();i++){if(cancel)throw new IOException("Annulé");final int current=i+1,total=pages.size();runOnUiThread(()->{progress.setIndeterminate(false);progress.setMax(total);progress.setProgress(current-1);status.setText("Analyse page "+current+" / "+total);});Bitmap b=bitmap(pages.get(i).f);try{Text result=Tasks.await(recognizer.process(InputImage.fromBitmap(b,0)),60,TimeUnit.SECONDS);List<Library.Line> generated=ocrLines(result,current);if(ai){try{List<Library.Line> visual=Vision.analyze(b,endpoint,model,history,result.getText(),current);if(!visual.isEmpty()||generated.isEmpty())generated=visual;else fallback++;}catch(Exception ex){fallback++;}}lines.addAll(generated);StringBuilder h=new StringBuilder();for(Library.Line line:generated)h.append(line.speaker).append(": ").append(line.text).append('\n');history+=h.toString();if(history.length()>3500)history=history.substring(history.length()-3500);}finally{b.recycle();}}
    if(cancel)throw new IOException("Annulé");if(lines.isEmpty())throw new IOException("Aucun dialogue ou récit détecté");String id=UUID.randomUUID().toString();Library.save(this,id,chapter,lines);final int size=lines.size(),fb=fallback;runOnUiThread(()->{active=id;done("Chapitre prêt · "+size+" passages"+(fb>0?" · OCR seul sur "+fb+" page(s)":""));refresh();if(autoplay&&!isFinishing()&&!isDestroyed())play(id);});}catch(Exception e){runOnUiThread(()->done("Import interrompu : "+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage())));}finally{recognizer.close();File[] fs=dir.listFiles();if(fs!=null)for(File f:fs)f.delete();dir.delete();if(capture!=null)deleteCapture(capture);}});}
  private void done(String s){busy=false;add.setText("+ Importer un chapitre");status.setText(s);progress.setVisibility(View.GONE);}
  private void refresh(){library.removeAllViews();File[] fs=Library.root(this).listFiles((dir,n)->n.endsWith(".json"));if(fs==null||fs.length==0){library.addView(text("Aucun chapitre pour le moment.",15,MUTED));return;}Arrays.sort(fs,(a,b)->Long.compare(b.lastModified(),a.lastModified()));for(File f:fs){String id=f.getName().replaceFirst("\\.json$","");try{JSONObject j=Library.read(this,id);String title=j.getString("name");List<Library.Line> lines=Library.lines(j);int pos=getSharedPreferences("progress",0).getInt(id,0);LinearLayout card=column();card.setPadding(dp(14),dp(14),dp(14),dp(14));card.setBackground(bg(CARD,16));TextView t=text(title,19,TEXT);t.setTypeface(null,Typeface.BOLD);card.addView(t);card.addView(text(lines.size()+" passages · reprise "+(pos+1),13,MUTED));gap(card,8);LinearLayout row=new LinearLayout(this);Button play=button("Écouter",()->play(id),true),detail=button("Texte",()->preview(id,title),false);row.addView(play,new LinearLayout.LayoutParams(0,dp(48),1));row.addView(detail,new LinearLayout.LayoutParams(0,dp(48),1));card.addView(row);library.addView(card);gap(library,10);}catch(Exception ignored){}}}
  private void preview(String id,String title){try{List<Library.Line> lines=Library.lines(Library.read(this,id));StringBuilder s=new StringBuilder();for(Library.Line line:lines)s.append("P.").append(line.page).append(" · ").append(line.speaker).append(" : ").append(line.text).append("\n\n");TextView t=text(s.toString(),15,TEXT);t.setPadding(dp(18),dp(8),dp(18),dp(8));t.setTextIsSelectable(true);ScrollView sc=new ScrollView(this);sc.addView(t);new AlertDialog.Builder(this).setTitle(title).setView(sc).setPositiveButton("Fermer",null).setNeutralButton("Supprimer",(d,w)->new AlertDialog.Builder(this).setMessage("Supprimer ce chapitre ?").setPositiveButton("Supprimer",(d2,w2)->{if(active.equals(id)){stopService(new Intent(this,ReaderService.class));active="";}new File(Library.root(this),id+".json").delete();getSharedPreferences("progress",0).edit().remove(id).apply();refresh();}).setNegativeButton("Annuler",null).show()).show();}catch(Exception e){toast("Chapitre illisible");}}
  private void play(String id){active=id;startForegroundService(new Intent(this,ReaderService.class).setAction(ReaderService.PLAY).putExtra("id",id));toast("Lecture lancée");}
  private void control(String action){if(active.isEmpty()){toast("Sélectionne un chapitre");return;}startService(new Intent(this,ReaderService.class).setAction(action));}
  private void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
  @Override protected void onDestroy(){cancel=true;worker.shutdownNow();super.onDestroy();}
}
