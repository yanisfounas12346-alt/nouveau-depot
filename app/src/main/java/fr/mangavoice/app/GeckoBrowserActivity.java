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
                            if(!"mangavoice".equals(app)||sender.session!=session||!sender.isTopLevel
                                ||!sameDocument(sender.url,currentUrl)||!(message instanceof JSONObject))return null;
                            acceptReport((JSONObject)message);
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
        candidates=new JSONArray();
        detection.setText(extensionReady?"Détection : en attente des images…":"Détection : initialisation…");
    }
    private void acceptReport(JSONObject report){
        if(!"chapter-candidates-v1".equals(report.optString("type"))||!sameDocument(report.optString("url"),currentUrl))return;
        JSONArray array=report.optJSONArray("pages");
        if(array==null||array.length()>300)return;
        JSONArray safe=new JSONArray();
        int loaded=0;
        for(int i=0;i<array.length();i++){
            JSONObject row=array.optJSONObject(i);
            if(row==null||row.optInt("order",-1)!=i+1)return;
            int w=row.optInt("width"),h=row.optInt("height");
            if(w<350||h<450||w>60000||h>60000)return;
            if(row.optBoolean("loaded"))loaded++;
            safe.put(row);
        }
        candidates=safe;
        detection.setText("Images candidates : "+safe.length()+" · chargées : "+loaded+
            (report.optBoolean("truncated")?" · limite atteinte":"")+" · chapitre non vérifié");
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
        if(gecko!=null&&session!=null){gecko.releaseSession();if(session.isOpen())session.close();}
        super.onDestroy();
    }
}
