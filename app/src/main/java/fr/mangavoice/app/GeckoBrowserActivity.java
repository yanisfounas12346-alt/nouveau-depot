package fr.mangavoice.app;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.widget.*;
import android.text.InputType;
import org.mozilla.geckoview.*;
import java.util.List;
import org.json.JSONObject;
import org.json.JSONArray;
import java.io.*;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.util.Base64;
import android.graphics.BitmapFactory;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

/** Firefox browser with a read-only, session-bound page discovery extension. */
public final class GeckoBrowserActivity extends Activity {
    private static GeckoRuntime runtime;
    private GeckoSession session;
    private GeckoView gecko;
    private EditText address;
    private TextView status;
    private ProgressBar progress;
    private TextView detection;
    private boolean extensionReady, writing;
    private final ExecutorService files = Executors.newSingleThreadExecutor();
    private boolean truncated,capturePending,captureSent,handedOff;
    private int unresolved,duplicates,stable,revision,captureRevision,expectedByUser;
    private File captureDir;
    private String captureToken,captureUrl,captureTitle;
    private int expected,received;
    private long captureBytes;
    private Button listenButton;
    private AssistedCapture zones;
    private final Handler timer=new Handler(Looper.getMainLooper());
    private final Runnable timeout=()->abortCapture("Capture interrompue : délai dépassé");
    private JSONArray candidates = new JSONArray();
    private boolean canGoBack;
    private String currentUrl = "";
    private static final int BG=0xff10121b, TEXT=0xfff3f1fc;

    private static boolean isHttps(String value) { return ChapterPages.https(value); }

    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private Button button(String text, Runnable action) {
        Button b=new Button(this);b.setText(text);b.setAllCaps(false);
        b.setOnClickListener(v->action.run());return b;
    }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);
        if(android.os.Build.VERSION.SDK_INT>=35) root.setOnApplyWindowInsetsListener((v,i)->{
            android.graphics.Insets a=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(a.left,a.top,a.right,a.bottom);return i;
        });
        LinearLayout bar=new LinearLayout(this);
        bar.addView(button("Retour",this::back),new LinearLayout.LayoutParams(-2,-2));
        address=new EditText(this);address.setSingleLine(true);address.setHint("Adresse HTTPS du lecteur");
        address.setTextColor(TEXT);address.setHintTextColor(0xffaaaec4);
        address.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        bar.addView(address,new LinearLayout.LayoutParams(0,-2,1));
        bar.addView(button("Ouvrir",()->load(address.getText().toString())),new LinearLayout.LayoutParams(-2,-2));
        root.addView(bar);
        address.setOnEditorActionListener((v,a,e)->{load(address.getText().toString());return true;});
        status=new TextView(this);status.setTextColor(TEXT);status.setPadding(dp(12),dp(8),dp(12),dp(8));
        // Keep the viewport fixed while transfer progress changes on narrow phones.
        status.setLines(2);
        status.setText("Firefox · navigation expérimentale");
        root.addView(status);
        detection=new TextView(this);detection.setTextColor(TEXT);detection.setPadding(dp(12),dp(4),dp(12),dp(8));
        detection.setLines(2);
        detection.setText("Détection des pages : initialisation…");root.addView(detection);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);progress.setVisibility(View.GONE);root.addView(progress);
        gecko=new GeckoView(this);
        root.addView(gecko,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout actions=new LinearLayout(this);
        actions.addView(button("Pages détectées",this::showPages),new LinearLayout.LayoutParams(0,-2,1));
        actions.addView(button("Actualiser",()->zones.confirmDiscard(()->{
            if(session!=null&&!currentUrl.isEmpty())session.reload();
        })),new LinearLayout.LayoutParams(0,-2,1));
        root.addView(actions);
        LinearLayout selection=new LinearLayout(this);
        Button frame=button("Zone OCR",()->{}), basket=button("Mes zones",()->{});
        selection.addView(frame,new LinearLayout.LayoutParams(0,-2,1));
        selection.addView(basket,new LinearLayout.LayoutParams(0,-2,1));
        root.addView(selection);
        listenButton=button("Écouter les pages chargées",this::requestCapture);listenButton.setEnabled(false);root.addView(listenButton);
        zones=new AssistedCapture(this,files,status,frame,basket,this::updateButtons);
        setContentView(root);

        try {
            if(runtime==null)runtime=GeckoRuntime.create(getApplicationContext());
            session=new GeckoSession(new GeckoSessionSettings.Builder().usePrivateMode(true).build());
            session.setContentDelegate(new GeckoSession.ContentDelegate(){});
            session.setNavigationDelegate(new GeckoSession.NavigationDelegate(){
                @Override public void onCanGoBack(GeckoSession s,boolean allowed){canGoBack=allowed;}
                @Override public void onLocationChange(GeckoSession s,String url,List<GeckoSession.PermissionDelegate.ContentPermission> perms,Boolean gesture){
                    if(isHttps(url)){if(!sameDocument(currentUrl,url))resetDetection();currentUrl=url;address.setText(url);}else{currentUrl="";resetDetection();}
                }
                @Override public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession s,LoadRequest request){
                    if(zones.count()>0 && !sameDocument(request.uri,currentUrl)){
                        status.setText("Termine ou efface le lot dans Mes zones avant de changer de page.");
                        return GeckoResult.fromValue(AllowOrDeny.DENY);
                    }
                    boolean allowed=isHttps(request.uri)||"about:blank".equals(request.uri);
                    if(!allowed)status.setText("Navigation bloquée : adresse non HTTPS");
                    return GeckoResult.fromValue(allowed?AllowOrDeny.ALLOW:AllowOrDeny.DENY);
                }
            });
            session.setProgressDelegate(new GeckoSession.ProgressDelegate(){
                @Override public void onPageStart(GeckoSession s,String url){
                    resetDetection();progress.setVisibility(View.VISIBLE);progress.setProgress(0);status.setText("Chargement Firefox…");
                }
                @Override public void onProgressChange(GeckoSession s,int p){progress.setProgress(p);}
                @Override public void onPageStop(GeckoSession s,boolean success){
                    progress.setVisibility(View.GONE);
                    status.setText(success?"Page chargée · détection des images":"Échec de chargement · vérifier l'adresse ou la connexion");
                }
            });
            session.open(runtime);gecko.setSession(session);
            String initial=saved==null?getIntent().getStringExtra("url"):saved.getString("url");
            runtime.getWebExtensionController()
                .ensureBuiltIn("resource://android/assets/chapter-discovery/","discovery@mangavoice.local")
                .then(extension -> extension.metaData.allowedInPrivateBrowsing
                        ? GeckoResult.fromValue(extension)
                        : runtime.getWebExtensionController().setAllowedInPrivateBrowsing(extension,true))
                .accept(extension -> {
                    if(isDestroyed()||session==null||!session.isOpen())return;
                    session.getWebExtensionController().setMessageDelegate(extension,new WebExtension.MessageDelegate(){
                        @Override public GeckoResult<Object> onMessage(String app,Object message,WebExtension.MessageSender sender){
                            if(!"mangavoice".equals(app)||sender.session!=session||!sender.isTopLevel()
                                ||sender.environmentType!=WebExtension.MessageSender.ENV_TYPE_CONTENT_SCRIPT
                                ||!sameDocument(sender.url,currentUrl)||!(message instanceof JSONObject))return null;
                            JSONObject report=(JSONObject)message;
                            if(report.optString("type").startsWith("zone-"))return zones.receive(report);
                            if("capture-page-v1".equals(report.optString("type"))||"capture-end-v1".equals(report.optString("type"))||"capture-error-v1".equals(report.optString("type")))
                                return receiveCapture(report);
                            if(!acceptReport(report))return GeckoResult.fromValue((Object)Boolean.FALSE);
                            if(!capturePending) {
                                JSONObject manual=zones.command(report);
                                if(manual!=null)return GeckoResult.fromValue((Object)manual);
                            }
                            if(capturePending&&!captureSent){
                                if(!sameDocument(captureUrl,currentUrl)||captureRevision!=revision||expected!=candidates.length()||!allLoaded()){
                                    abortCapture("Les pages ont changé ; relance la capture.");return GeckoResult.fromValue((Object)Boolean.FALSE);
                                }
                                captureSent=true;JSONObject command=new JSONObject();
                                try{command.put("capture",captureToken);command.put("count",expected);command.put("revision",captureRevision);}catch(org.json.JSONException e){abortCapture("Commande invalide");return GeckoResult.fromValue((Object)Boolean.FALSE);}
                                return GeckoResult.fromValue((Object)command);
                            }
                            return GeckoResult.fromValue((Object)Boolean.TRUE);
                        }
                    },"mangavoice");
                    extensionReady=true;resetDetection();
                    if(isHttps(initial))load(initial);else session.loadUri("about:blank");
                }, error -> {
                    if(isDestroyed())return;
                    status.setText("Extension indisponible · navigation seule");
                    detection.setText("Échec d’initialisation de la détection");
                    if(isHttps(initial))load(initial);
                });
        } catch (RuntimeException e) {
            status.setText("Firefox indisponible : "+e.getClass().getSimpleName());
        }
    }

    private static boolean sameDocument(String a,String b){
        if(!isHttps(a)||!isHttps(b))return false;
        int i=a.indexOf('#'),k=b.indexOf('#');
        return (i<0?a:a.substring(0,i)).equals(k<0?b:b.substring(0,k));
    }
    private void updateButtons() {
        if(zones==null || listenButton==null)return;
        listenButton.setEnabled(capturePending || (!zones.active() && allLoaded()));
    }
    private void resetDetection(){
        zones.clear();
        if(capturePending)abortCapture("Navigation modifiée : capture annulée");
        zones.ready("",false);
        candidates=new JSONArray();truncated=false;unresolved=duplicates=stable=revision=expectedByUser=0;if(listenButton!=null)listenButton.setEnabled(false);
        detection.setText(extensionReady?"Détection : en attente des images…":"Détection : initialisation…");
    }
    private boolean acceptReport(JSONObject report){
        if(!"chapter-candidates-v1".equals(report.optString("type"))||!sameDocument(report.optString("url"),currentUrl))return false;
        JSONArray array=report.optJSONArray("pages");
        if(array==null||array.length()>300)return false;
        JSONArray safe=new JSONArray();
        int loaded=0;
        for(int i=0;i<array.length();i++){
            JSONObject row=array.optJSONObject(i);
            if(row==null||row.optInt("order",-1)!=i+1)return false;
            int w=row.optInt("width"),h=row.optInt("height");
            if(w<350||h<450||w>60000||h>60000)return false;
            if(row.optBoolean("loaded"))loaded++;
            safe.put(row);
        }
        int r=report.optInt("revision",0),st=report.optInt("stable",0),u=report.optInt("unresolved",-1),du=report.optInt("duplicates",-1);
        if(r<1||st<1||st>3||u<0||u>5000||du<0||du>300)return false;
        candidates=safe;truncated=report.optBoolean("truncated");revision=r;stable=st;unresolved=u;duplicates=du;
        zones.ready(report.optString("url"),extensionReady&&!capturePending);
        updateButtons();
        if(!capturePending)detection.setText("Images candidates : "+safe.length()+" · chargées : "+loaded+
            " · "+readinessLabel());
        return true;
    }
    private String readinessLabel(){
        if(truncated)return "limite atteinte";
        if(unresolved>0)return unresolved+" image(s) potentiellement manquante(s)";
        if(duplicates>0)return duplicates+" doublon(s) à vérifier";
        if(stable<2)return "stabilisation en cours";
        if(expectedByUser>0&&expectedByUser!=candidates.length())return "nombre attendu différent : "+expectedByUser;
        return allLoaded()?"lot stable · totalité non garantie":"images en attente";
    }
    private boolean allLoaded(){
        if(truncated||unresolved>0||duplicates>0||stable<2||candidates.length()==0||(expectedByUser>0&&expectedByUser!=candidates.length()))return false;
        for(int i=0;i<candidates.length();i++)if(!candidates.optJSONObject(i).optBoolean("loaded"))return false;
        return true;
    }
    private void requestCapture(){
        if(capturePending){abortCapture("Capture annulée");return;}
        if(zones.active() || !allLoaded())return;
        final int confirmedRevision=revision,confirmedCount=candidates.length();
        final String confirmedUrl=currentUrl;
        EditText expectedInput=new EditText(this);expectedInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        expectedInput.setHint("Nombre total de pages (facultatif)");expectedInput.setSingleLine(true);
        new android.app.AlertDialog.Builder(this).setTitle("Écouter "+confirmedCount+" image(s)")
            .setMessage("Confirme que tu es autorisé à traiter ces images. Si tu connais le total du chapitre, indique-le pour vérifier les pages manquantes. Sinon, seule la stabilité du lot détecté est contrôlée. OCR local.")
            .setView(expectedInput)
            .setPositiveButton("Confirmer et écouter",(d,w)->{
                if(!confirmedUrl.equals(currentUrl)||confirmedRevision!=revision||confirmedCount!=candidates.length()){detection.setText("Le lot a changé : vérifie de nouveau.");return;}
                String raw=expectedInput.getText().toString().trim();int n=0;
                try{if(!raw.isEmpty()){n=Integer.parseInt(raw);if(n<1||n>300)throw new NumberFormatException();}}catch(NumberFormatException e){detection.setText("Nombre attendu invalide (1 à 300)");return;}
                if(n>0&&n!=confirmedCount){detection.setText("Capture refusée : "+confirmedCount+" images détectées sur "+n+" attendues.");return;}
                expectedByUser=n;beginCapture();
            })
            .setNegativeButton("Annuler",null).show();
    }
    private void beginCapture(){
        if(zones.active()||capturePending||!allLoaded()||!isHttps(currentUrl))return;
        zones.ready(currentUrl,false);
        captureToken=UUID.randomUUID().toString();captureUrl=currentUrl;captureTitle="Chapitre web";
        captureDir=new File(getCacheDir(),"gecko-"+captureToken);
        if(!captureDir.mkdir()){zones.ready(currentUrl,true);status.setText("Impossible de créer le cache");return;}
        expected=candidates.length();captureRevision=revision;received=0;captureBytes=0;capturePending=true;captureSent=false;
        listenButton.setText("Annuler la capture");listenButton.setEnabled(true);
        detection.setText("Préparation de la capture…");timer.postDelayed(timeout,20000);
    }
    private static GeckoResult<Object> ack(boolean ok) {
        return GeckoResult.fromValue((Object) ok);
    }

    private GeckoResult<Object> receiveCapture(JSONObject msg){
        if(!capturePending||!captureSent||!captureToken.equals(msg.optString("token"))||!sameDocument(captureUrl,currentUrl)||!sameDocument(msg.optString("url"),captureUrl))return ack(false);
        String type=msg.optString("type");
        if("capture-error-v1".equals(type)){abortCapture("Image non lisible ou modifiée : capture interrompue");return ack(false);}
        if("capture-end-v1".equals(type)){
            if(received!=expected){abortCapture("Capture incomplète");return ack(false);}
            timer.removeCallbacks(timeout);capturePending=false;handedOff=true;
            String title=msg.optString("title","Chapitre web").trim();
            if(title.length()>160)title=title.substring(0,160);
            setResult(RESULT_OK,new Intent().putExtra("capture",captureToken).putExtra("count",expected).putExtra("title",title.isEmpty()?captureTitle:title));
            finish();return ack(true);
        }
        int index = msg.optInt("index");
        String encoded = msg.optString("jpeg");
        if (writing || index != received + 1 || index > expected || encoded.isEmpty() || encoded.length() > 5592408) {
            abortCapture("Page invalide ou hors ordre");
            return ack(false);
        }

        // JS waits for each acknowledgment. Keep JPEG decoding and file writes off the UI thread.
        writing = true;
        String token = captureToken;
        File destination = new File(captureDir, index + ".jpg");
        long remaining = 100L * 1024 * 1024 - captureBytes;
        GeckoResult<Object> result = new GeckoResult<>();
        files.execute(() -> {
            int length;
            try {
                length = writeJpeg(encoded, destination, remaining);
            } catch (IOException | IllegalArgumentException e) {
                length = 0;
            }
            int bytes = length;
            timer.post(() -> {
                if (!capturePending || !token.equals(captureToken)) {
                    result.complete(false);
                    return;
                }
                writing = false;
                if (bytes == 0) {
                    abortCapture("Image invalide, trop volumineuse ou espace insuffisant.");
                    result.complete(false);
                    return;
                }
                captureBytes += bytes;
                received++;
                detection.setText("Capture · " + received + " / " + expected);
                timer.removeCallbacks(timeout);
                timer.postDelayed(timeout,20000);
                result.complete(true);
            });
        });
        return result;
    }

    private static int writeJpeg(String encoded, File destination, long remaining) throws IOException {
        byte[] data = Base64.decode(encoded,Base64.DEFAULT);
        if (data.length < 4 || data.length > 4*1024*1024 || data.length > remaining)
            throw new IOException("Limite de taille");
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data,0,data.length,options);
        if (!"image/jpeg".equals(options.outMimeType) || options.outWidth < 1 || options.outHeight < 1
                || options.outWidth > 2600 || options.outHeight > 2600)
            throw new IOException("Image invalide");
        try (FileOutputStream out = new FileOutputStream(destination)) { out.write(data); }
        return data.length;
    }

    private void abortCapture(String reason){
        timer.removeCallbacks(timeout);capturePending=false;captureSent=false;
        writing = false;
        File discarded = captureDir;
        if (discarded != null && !handedOff) files.execute(() -> MainActivity.deleteCapture(discarded));
        captureDir=null;captureToken=null;
        if(listenButton!=null){listenButton.setText("Écouter les pages chargées");listenButton.setEnabled(allLoaded());}
        if(detection!=null)detection.setText(reason);
        zones.ready(currentUrl,extensionReady);
    }
    private void showPages(){
        if(capturePending || zones.pending())return;
        if(candidates.length()==0){
            status.setText("Aucune page détectée. Centre une image visible et essaie Zone OCR.");
            return;
        }
        int version=revision;
        String document=currentUrl;
        String[] labels=new String[candidates.length()];
        boolean[] ready=new boolean[labels.length];
        for(int i=0;i<labels.length;i++){
            JSONObject row=candidates.optJSONObject(i);
            ready[i]=row.optBoolean("loaded");
            labels[i]=(i+1)+" · "+row.optInt("width")+" × "+row.optInt("height")
                    +(ready[i]?" · Aperçu":" · En attente");
        }
        new android.app.AlertDialog.Builder(this).setTitle("Choisis une image · "+readinessLabel())
                .setItems(labels,(d,i)->{
                    if(!ready[i]){status.setText("Image encore en attente.");return;}
                    if(version!=revision || !sameDocument(document,currentUrl)){status.setText("Les pages ont changé. Rouvre la liste.");return;}
                    zones.ask(i+1,version);
                }).setNegativeButton("Fermer",null).show();
    }
    private void load(String input){
        String url=input.trim();
        if(!isHttps(url)){status.setText("Saisis une adresse HTTPS valide.");return;}
        if(session==null||!session.isOpen()){status.setText("Firefox indisponible.");return;}
        address.clearFocus();
        InputMethodManager keyboard=(InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE);
        if(keyboard!=null)keyboard.hideSoftInputFromWindow(address.getWindowToken(),0);
        zones.confirmDiscard(()->{resetDetection();currentUrl=url;session.loadUri(url);});
    }
    private void back(){
        if(zones.active()){zones.confirmDiscard();return;}
        if(session!=null&&canGoBack)session.goBack();else finish();
    }
    @Override protected void onPause(){zones.pause();super.onPause();}
    @Override public void onBackPressed(){back();}
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putString("url",currentUrl);}
    @Override protected void onDestroy(){
        timer.removeCallbacks(timeout);if(capturePending)abortCapture("Capture annulée");
        zones.clear();
        files.shutdown();
        if(gecko!=null&&session!=null){gecko.releaseSession();if(session.isOpen())session.close();}
        super.onDestroy();
    }
}
