package fr.mangavoice.app;

import android.app.Activity;
import android.os.Bundle;
import android.net.Uri;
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
    private boolean extensionReady;
    private boolean truncated,capturePending,captureSent,handedOff;
    private File captureDir;
    private String captureToken,captureUrl,captureTitle;
    private int expected,received;
    private long captureBytes;
    private Button listenButton;
    private final Handler timer=new Handler(Looper.getMainLooper());
    private final Runnable timeout=()->abortCapture("Capture interrompue : délai dépassé");
    private JSONArray candidates = new JSONArray();
    private boolean canGoBack;
    private String currentUrl = "";
    private static final int BG=0xff10121b, TEXT=0xfff3f1fc;

    static boolean isHttps(String value) {
        try {
            java.net.URI u = new java.net.URI(value);
            return "https".equalsIgnoreCase(u.getScheme()) && u.getHost()!=null
                    && u.getUserInfo()==null;
        } catch (Exception e) { return false; }
    }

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
            android.graphics.Insets a=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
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
        status.setText("Firefox · navigation expérimentale");
        root.addView(status);
        detection=new TextView(this);detection.setTextColor(TEXT);detection.setPadding(dp(12),dp(4),dp(12),dp(8));
        detection.setText("Détection des pages : initialisation…");root.addView(detection);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);progress.setVisibility(View.GONE);root.addView(progress);
        gecko=new GeckoView(this);
        root.addView(gecko,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout actions=new LinearLayout(this);
        actions.addView(button("Pages détectées",this::showPages),new LinearLayout.LayoutParams(0,-2,1));
        actions.addView(button("Actualiser",()->{if(session!=null&&!currentUrl.isEmpty())session.reload();}),new LinearLayout.LayoutParams(0,-2,1));
        root.addView(actions);
        listenButton=button("Écouter les pages chargées",this::requestCapture);listenButton.setEnabled(false);root.addView(listenButton);
        setContentView(root);

        try {
            if(runtime==null)runtime=GeckoRuntime.create(getApplicationContext());
            session=new GeckoSession();
            session.setContentDelegate(new GeckoSession.ContentDelegate(){});
            session.setNavigationDelegate(new GeckoSession.NavigationDelegate(){
                @Override public void onCanGoBack(GeckoSession s,boolean allowed){canGoBack=allowed;}
                @Override public void onLocationChange(GeckoSession s,String url,List<GeckoSession.PermissionDelegate.ContentPermission> perms,Boolean gesture){
                    if(isHttps(url)){if(!sameDocument(currentUrl,url))resetDetection();currentUrl=url;address.setText(url);}else{currentUrl="";resetDetection();}
                }
                @Override public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession s,LoadRequest request){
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
                .accept(extension -> {
                    if(isDestroyed()||session==null||!session.isOpen())return;
                    session.getWebExtensionController().setMessageDelegate(extension,new WebExtension.MessageDelegate(){
                        @Override public GeckoResult<Object> onMessage(String app,Object message,WebExtension.MessageSender sender){
                            if(!"mangavoice".equals(app)||sender.session!=session
                                ||!sameDocument(sender.url,currentUrl)||!(message instanceof JSONObject))return null;
                            JSONObject report=(JSONObject)message;
                            if("capture-page-v1".equals(report.optString("type"))||"capture-end-v1".equals(report.optString("type"))||"capture-error-v1".equals(report.optString("type")))
                                return GeckoResult.fromValue((Object)receiveCapture(report));
                            if(!acceptReport(report))return GeckoResult.fromValue((Object)Boolean.FALSE);
                            if(capturePending&&!captureSent){
                                if(!sameDocument(captureUrl,currentUrl)||expected!=candidates.length()||!allLoaded()){
                                    abortCapture("Les pages ont changé ; relance la capture.");return GeckoResult.fromValue((Object)Boolean.FALSE);
                                }
                                captureSent=true;JSONObject command=new JSONObject();
                                try{command.put("capture",captureToken);command.put("count",expected);}catch(org.json.JSONException e){abortCapture("Commande invalide");return GeckoResult.fromValue((Object)Boolean.FALSE);}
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
    private void resetDetection(){
        if(capturePending)abortCapture("Navigation modifiée : capture annulée");
        candidates=new JSONArray();truncated=false;if(listenButton!=null)listenButton.setEnabled(false);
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
        candidates=safe;truncated=report.optBoolean("truncated");
        if(!capturePending)listenButton.setEnabled(allLoaded());
        if(!capturePending)detection.setText("Images candidates : "+safe.length()+" · chargées : "+loaded+
            (report.optBoolean("truncated")?" · limite atteinte":"")+" · chapitre non vérifié");
        return true;
    }
    private boolean allLoaded(){
        if(truncated||candidates.length()==0)return false;
        for(int i=0;i<candidates.length();i++)if(!candidates.optJSONObject(i).optBoolean("loaded"))return false;
        return true;
    }
    private void requestCapture(){
        if(capturePending){abortCapture("Capture annulée");return;}
        if(!allLoaded())return;
        new android.app.AlertDialog.Builder(this).setTitle("Écouter "+candidates.length()+" image(s)")
            .setMessage("Confirme que tu es autorisé à traiter ces images. Seules les images chargées et lisibles par le navigateur seront transférées. OCR local, sans serveur IA. Le chapitre complet n’est pas garanti.")
            .setPositiveButton("Confirmer et écouter",(d,w)->beginCapture())
            .setNegativeButton("Annuler",null).show();
    }
    private void beginCapture(){
        if(capturePending||!allLoaded()||!isHttps(currentUrl))return;
        captureToken=UUID.randomUUID().toString();captureUrl=currentUrl;captureTitle="Chapitre web";
        captureDir=new File(getCacheDir(),"gecko-"+captureToken);
        if(!captureDir.mkdir()){status.setText("Impossible de créer le cache");return;}
        expected=candidates.length();received=0;captureBytes=0;capturePending=true;captureSent=false;
        listenButton.setText("Annuler la capture");listenButton.setEnabled(true);
        detection.setText("Préparation de la capture…");timer.postDelayed(timeout,20000);
    }
    private boolean receiveCapture(JSONObject msg){
        if(!capturePending||!captureSent||!captureToken.equals(msg.optString("token"))||!sameDocument(captureUrl,currentUrl)||!sameDocument(msg.optString("url"),captureUrl))return false;
        String type=msg.optString("type");
        if("capture-error-v1".equals(type)){abortCapture("Image non lisible ou modifiée : capture interrompue");return false;}
        if("capture-end-v1".equals(type)){
            if(received!=expected){abortCapture("Capture incomplète");return false;}
            timer.removeCallbacks(timeout);capturePending=false;handedOff=true;
            String title=msg.optString("title","Chapitre web").trim();
            if(title.length()>160)title=title.substring(0,160);
            setResult(RESULT_OK,new Intent().putExtra("capture",captureToken).putExtra("count",expected).putExtra("title",title.isEmpty()?captureTitle:title));
            finish();return true;
        }
        try{
            int index=msg.optInt("index");
            String encoded=msg.optString("jpeg");
            if(index!=received+1||index>expected||encoded.length()==0||encoded.length()>5592408)throw new IOException("Message invalide");
            byte[] data=Base64.decode(encoded,Base64.DEFAULT);
            if(data.length<4||data.length>4*1024*1024||captureBytes+data.length>100L*1024*1024)throw new IOException("Limite de taille");
            BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;
            BitmapFactory.decodeByteArray(data,0,data.length,options);
            if(!"image/jpeg".equals(options.outMimeType)||options.outWidth<1||options.outHeight<1||options.outWidth>2600||options.outHeight>2600)throw new IOException("Image invalide");
            try(FileOutputStream out=new FileOutputStream(new File(captureDir,index+".jpg"))){out.write(data);}
            captureBytes+=data.length;received++;detection.setText("Capture : "+received+" / "+expected);
            timer.removeCallbacks(timeout);timer.postDelayed(timeout,20000);return true;
        }catch(Exception e){abortCapture("Capture interrompue : image invalide ou trop volumineuse");return false;}
    }
    private void abortCapture(String reason){
        timer.removeCallbacks(timeout);capturePending=false;captureSent=false;
        if(captureDir!=null&&!handedOff){File[] files=captureDir.listFiles();if(files!=null)for(File f:files)f.delete();captureDir.delete();}
        captureDir=null;captureToken=null;
        if(listenButton!=null){listenButton.setText("Écouter les pages chargées");listenButton.setEnabled(allLoaded());}
        if(detection!=null)detection.setText(reason);
    }
    private void showPages(){
        StringBuilder s=new StringBuilder("Images candidates détectées dans l’ordre du document. La présence de toutes les pages du chapitre n’est pas encore vérifiée.\n\n");
        for(int i=0;i<candidates.length();i++){
            JSONObject p=candidates.optJSONObject(i);
            if(p!=null)s.append(i+1).append(" · ").append(p.optInt("width")).append(" × ").append(p.optInt("height"))
                .append(p.optBoolean("loaded")?" · chargée":" · en attente").append('\n');
        }
        new android.app.AlertDialog.Builder(this).setTitle("Pages détectées").setMessage(s.toString()).setPositiveButton("Fermer",null).show();
    }
    private void load(String input){
        String url=input.trim();
        if(!isHttps(url)){status.setText("Saisis une adresse HTTPS valide.");return;}
        if(session==null||!session.isOpen()){status.setText("Firefox indisponible.");return;}
        address.clearFocus();
        InputMethodManager keyboard=(InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE);
        if(keyboard!=null)keyboard.hideSoftInputFromWindow(address.getWindowToken(),0);
        currentUrl=url;session.loadUri(url);
    }
    private void back(){if(session!=null&&canGoBack)session.goBack();else finish();}
    @Override public void onBackPressed(){back();}
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putString("url",currentUrl);}
    @Override protected void onDestroy(){
        timer.removeCallbacks(timeout);if(capturePending)abortCapture("Capture annulée");
        if(gecko!=null&&session!=null){gecko.releaseSession();if(session.isOpen())session.close();}
        super.onDestroy();
    }
}
