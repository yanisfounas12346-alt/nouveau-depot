package fr.mangavoice.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.widget.*;
import java.io.*;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import org.json.JSONObject;
import org.mozilla.geckoview.GeckoResult;

/** One authorized HTTPS document, at most one draft and one decoded preview. Main-thread state. */
final class AssistedCapture {
    private final Activity host;
    private final ExecutorService files;
    private final TextView message;
    private final Button zone, basket;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ArrayList<ZonePlan> approved=new ArrayList<>();
    private final Runnable redraw;
    private final Runnable timeout=()->fail("Aperçu trop lent. Les zones validées sont conservées.");
    private String url="", session="", title="", token="";
    private File directory, draft;
    private boolean automatic, writing, reviewing, available;
    private int scroll=-1, requestPage, requestRevision, chunks, sentScroll=-1;
    private long total, length;
    private JSONObject metadata;
    private AlertDialog dialog;

    AssistedCapture(Activity host, ExecutorService files, TextView message, Button zone, Button basket, Runnable redraw) {
        this.host=host; this.files=files; this.message=message; this.zone=zone; this.basket=basket;
        this.redraw=redraw;
        zone.setOnClickListener(v -> {
            if (pending()) fail("Aperçu annulé.");
            else ask(0,0);
        });
        basket.setOnClickListener(v -> menu());
        refresh();
    }

    boolean active(){ return directory!=null; }
    boolean pending(){ return !token.isEmpty(); }
    int count(){ return approved.size(); }

    void ready(String current,boolean enabled) {
        url=current;
        available=enabled && ChapterPages.https(url);
        refresh();
    }

    private void refresh() {
        zone.setText(pending() ? "Annuler" : "Zone OCR");
        zone.setEnabled(available && !reviewing);
        basket.setEnabled(active() && !reviewing);
        basket.setText("Mes zones · "+count()+(automatic?" · auto":""));
        redraw.run();
    }

    private void show(AlertDialog next) {
        dialog=next;
        next.setOnDismissListener(d -> { if(dialog==next)dialog=null; });
        next.show();
    }

    void ask(int page,int revision) {
        if (!available || pending() || reviewing) return;
        if (active()) { request(page,revision); return; }
        String target=url;
        CheckBox option=new CheckBox(host);
        option.setText("Proposer un aperçu après chaque défilement manuel");
        show(new AlertDialog.Builder(host).setTitle("Choisir les zones à lire")
            .setMessage("Pour tes pages autorisées uniquement. Fais défiler le lecteur jusqu’à l’image voulue. "
                    +"Ajuste le cadre et valide chaque extrait. Les images temporaires restent sur le téléphone. "
                    +"Aucune lecture avant ta confirmation finale.")
            .setView(option).setNegativeButton("Annuler",null)
            .setPositiveButton("Voir l’aperçu",(d,i)->{
                if (!target.equals(url) || !available || active()) return;
                session=UUID.randomUUID().toString();
                directory=new File(host.getCacheDir(),"gecko-"+session);
                automatic=option.isChecked();
                request(page,revision);
            }).create());
    }

    private void request(int page,int revision) {
        if (!available || !active() || pending() || reviewing) return;
        if (count()>=ZonePlan.LIMIT || total>=ZonePlan.TOTAL_LIMIT) {
            message.setText("Limite atteinte. Termine ce lot dans Mes zones."); return;
        }
        token=UUID.randomUUID().toString();
        requestPage=page; requestRevision=revision;
        draft=new File(directory,token+".part");
        metadata=null; length=0; chunks=0; writing=false; sentScroll=-1;
        message.setText("Préparation de l’aperçu… Garde la page immobile.");
        arm();refresh();
    }

    // Only the next report from this session can receive the command. A dropped command may be retried.
    JSONObject command(JSONObject report) {
        int position=report.optInt("scrollId",-1);
        boolean moved=scroll>=0 && position!=scroll;
        scroll=position;
        if (position<0 || report.optBoolean("scrolling") || !available) return null;
        if (automatic && moved && !pending() && !reviewing && dialog==null && host.hasWindowFocus())
            request(0,0);
        if (!pending() || metadata!=null || reviewing) return null;
        if (requestPage>0 && requestRevision!=report.optInt("revision")) {
            fail("La liste a changé. Sélectionne à nouveau la page.");return null;
        }
        if (sentScroll>=0 && position!=sentScroll) {
            fail("La page a bougé. Reprends l’aperçu.");return null;
        }
        sentScroll=position;
        try {
            return new JSONObject().put("zone",token).put("order",requestPage)
                    .put("revision",requestRevision).put("scrollId",position);
        } catch (Exception e) { fail("Aperçu indisponible.");return null; }
    }

    private static GeckoResult<Object> ack(boolean ok){return GeckoResult.fromValue((Object)ok);}
    private void arm(){ ui.removeCallbacks(timeout); ui.postDelayed(timeout,25000); }

    GeckoResult<Object> receive(JSONObject event) {
        if (!pending() || reviewing || sentScroll<0 || !token.equals(event.optString("token"))
                || !url.equals(event.optString("url"))) return ack(false);
        String kind=event.optString("type","");
        if ("zone-error-v1".equals(kind)) {
            String reason=event.optString("reason","");
            fail(switch(reason){
                case "cors" -> "Accès à l’image refusé par le site. Utilise un fichier local autorisé.";
                case "missing" -> "Centre une image chargée dans le lecteur ou choisis-la via Pages détectées.";
                case "changed" -> "La page a changé. Reste immobile pendant l’aperçu.";
                case "long","size" -> "Image trop grande. Découpe-la en plusieurs zones visibles.";
                default -> "Aperçu impossible pour cette image.";
            });
            return ack(false);
        }
        if (writing) return ack(false);
        if ("zone-start-v1".equals(kind) && metadata==null) {
            int w=event.optInt("width"), h=event.optInt("height");
            if (w<32 || h<32 || w>2600 || h>2600 || (long)w*h>2350000 ||
                    (requestPage>0 && requestPage!=event.optInt("order"))) {
                fail("Dimensions ou page incorrectes."); return ack(false);
            }
            metadata=event;arm();return ack(true);
        }
        if (metadata==null) { fail("Aperçu incomplet.");return ack(false); }
        if ("zone-chunk-v1".equals(kind)) {
            String data=event.optString("data","");
            if (event.optInt("number",-1)!=chunks || chunks>=57 || data.isEmpty() || data.length()>98304) {
                fail("Bloc manquant ou hors ordre.");return ack(false);
            }
            return append(data);
        }
        if ("zone-end-v1".equals(kind) && chunks>0 && chunks==event.optInt("chunks")) {
            String value=event.optString("title","").trim();
            title=value.substring(0,Math.min(160,value.length()));
            preview();return ack(true);
        }
        fail("Aperçu incomplet.");return ack(false);
    }

    private GeckoResult<Object> append(String data) {
        File target=draft, dir=directory;
        long remaining=Math.min(ZonePlan.FILE_LIMIT-length,ZonePlan.TOTAL_LIMIT-total-length);
        String request=token;
        GeckoResult<Object> result=new GeckoResult<>();
        writing=true;
        files.execute(()->{
            int added=0;
            try {
                byte[] bytes=Base64.decode(data,Base64.NO_WRAP);
                if (bytes.length==0 || bytes.length>remaining || (!dir.isDirectory()&&!dir.mkdir())
                        || dir.getUsableSpace()<bytes.length+(16L<<20)) throw new IOException();
                try (FileOutputStream stream=new FileOutputStream(target,true)){ stream.write(bytes); }
                added=bytes.length;
            } catch (RuntimeException | IOException ignored) {}
            int n=added;
            ui.post(()->{
                if (!token.equals(request)) {result.complete(false);return;}
                writing=false;
                if(n==0){fail("Espace insuffisant ou image trop lourde.");result.complete(false);return;}
                length+=n;chunks++;arm();
                message.setText("Aperçu · "+(length/1024)+" Kio reçus");
                result.complete(true);
            });
        });
        return result;
    }

    private void preview() {
        ui.removeCallbacks(timeout);
        File target=draft;
        String request=token;
        int w=metadata.optInt("width"),h=metadata.optInt("height");
        reviewing=true; refresh();
        files.execute(()->{
            try {
                BitmapFactory.Options options=new BitmapFactory.Options();
                options.inJustDecodeBounds=true;
                BitmapFactory.decodeFile(target.getPath(),options);
                if (!"image/jpeg".equals(options.outMimeType) || options.outWidth!=w || options.outHeight!=h)
                    throw new IOException();
                MessageDigest hash=MessageDigest.getInstance("SHA-256");
                try(InputStream in=new FileInputStream(target)){
                    byte[] buf=new byte[16384];int n;
                    while ((n=in.read(buf))!=-1)hash.update(buf,0,n);
                }
                String digest=Base64.encodeToString(hash.digest(),Base64.NO_WRAP);
                options.inJustDecodeBounds=false;
                options.inSampleSize=Math.max(w,h)>1400 ? 2 : 1;
                Bitmap bitmap=BitmapFactory.decodeFile(target.getPath(),options);
                if (bitmap==null) throw new IOException();
                ui.post(()->{
                    if (!request.equals(token) || host.isDestroyed() || host.isFinishing()) {bitmap.recycle();return;}
                    crop(bitmap,w,h,digest);
                });
            } catch (Exception | OutOfMemoryError error) {
                ui.post(()->{ if (request.equals(token))fail("Image illisible ou mémoire insuffisante. Essaie une zone plus petite."); });
            }
        });
    }

    private void crop(Bitmap bitmap,int w,int h,String digest) {
        LinearLayout form=new LinearLayout(host);
        form.setOrientation(LinearLayout.VERTICAL);
        ZoneCropView crop=new ZoneCropView(host,bitmap,w,h,new Rect(0,0,w,h));
        form.addView(crop,new LinearLayout.LayoutParams(-1,Math.max(1,(int)(host.getResources()
                .getDisplayMetrics().heightPixels*.43f))));
        LinearLayout controls=new LinearLayout(host);
        Button zoom=new Button(host),reset=new Button(host);
        zoom.setText("Zoom +"); reset.setText("Tout");
        zoom.setOnClickListener(v->zoom.setText(crop.toggleZoom()?"Zoom −":"Zoom +"));
        reset.setOnClickListener(v->{crop.reset();zoom.setText("Zoom +");});
        controls.addView(zoom,new LinearLayout.LayoutParams(0,-2,1));
        controls.addView(reset,new LinearLayout.LayoutParams(0,-2,1));
        form.addView(controls);
        TextView hint=new TextView(host);
        hint.setPadding(24,8,24,8);
        hint.setText("Glisse les coins autour du texte. Garde les bulles entières.");
        form.addView(hint);
        String request=token;
        int page=metadata.optInt("order");
        ScrollView viewport=new ScrollView(host);
        viewport.addView(form);
        AlertDialog view=new AlertDialog.Builder(host).setTitle("Zone "+(count()+1)+(page>0?" · image "+page:""))
                .setView(viewport).setNegativeButton("Rejeter",null).setPositiveButton("Valider",null).create();
        dialog=view;
        view.setOnDismissListener(d->{
            bitmap.recycle();
            if (dialog==view) dialog=null;
            if (request.equals(token))fail("Aperçu rejeté. Fais défiler puis sélectionne une autre zone.");
        });
        view.show();
        view.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            Rect r=crop.selected();
            try {
                ZonePlan plan=new ZonePlan(metadata.optInt("image"),page,metadata.optInt("sx"),metadata.optInt("sy"),
                        metadata.optInt("sw"),metadata.optInt("sh"),w,h,digest,length,
                        new int[]{r.left,r.top,r.right,r.bottom});
                for (ZonePlan old:approved) if(plan.duplicate(old)){
                    hint.setText("Déjà validée. Change le cadre ou rejette cet aperçu.");return;
                }
                String warning=plan.warningAfter(count()==0?null:approved.get(count()-1));
                if (!warning.isEmpty() && !java.util.Arrays.equals((int[])v.getTag(),plan.box)) {
                    v.setTag(plan.box); hint.setText(warning+" Touche à nouveau Valider pour accepter.");return;
                }
                if (!draft.renameTo(new File(directory,(count()+1)+".jpg"))) {
                    hint.setText("Enregistrement impossible. Vérifie le stockage.");return;
                }
                total+=length;approved.add(plan);
                draft=null;token="";metadata=null;reviewing=false;
                view.dismiss();refresh();
                message.setText(count()+" zone(s) validée(s). Défile ou ouvre Mes zones pour lire.");
            } catch (IllegalArgumentException ex) { hint.setText("Zone invalide. Recommence le cadrage."); }
        });
    }

    private void menu() {
        if (!active() || reviewing) return;
        if (pending())fail("Aperçu annulé.");
        StringBuilder text=new StringBuilder("Seules les zones validées seront lues dans cet ordre. Vérifie les lacunes et les bulles coupées.\n");
        for (int i=0;i<count();i++){
            ZonePlan plan=approved.get(i);
            text.append("\n").append(i+1).append(" · ").append(plan.page>0?"Image "+plan.page:"Extrait")
                .append(" · ").append(plan.box[2]-plan.box[0]).append(" × ").append(plan.box[3]-plan.box[1]);
            String warning=plan.warningAfter(i==0?null:approved.get(i-1));
            if(!warning.isEmpty())text.append("\n").append(warning);
        }
        LinearLayout l=new LinearLayout(host);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(32,8,32,8);
        CheckBox option=new CheckBox(host);
        option.setText("Aperçu après défilement");option.setChecked(automatic);
        option.setOnCheckedChangeListener((b,on)->{automatic=on;refresh();});
        l.addView(option);
        Button remove=new Button(host);
        remove.setText("Retirer la dernière zone");
        remove.setEnabled(count()>0);
        remove.setOnClickListener(v->{
            if (count()==0) return;
            File file=new File(directory,count()+".jpg");
            total-=approved.remove(count()-1).bytes;
            files.execute(()->file.delete());
            dialog.dismiss();refresh();menu();
        });
        l.addView(remove);
        TextView list=new TextView(host);
        list.setText(text); list.setTextSize(15);
        l.addView(list);
        ScrollView scrollView=new ScrollView(host);scrollView.addView(l);
        AlertDialog view=new AlertDialog.Builder(host).setTitle("Mes zones · "+count()+" / 300")
            .setView(scrollView).setNegativeButton("Retour",null)
            .setNeutralButton("Effacer",(d,i)->confirmDiscard())
            .setPositiveButton("Valider et lire",(d,i)->finish()).create();
        show(view);
        view.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(count()>0);
    }

    private void finish() {
        if (!active() || count()==0 || pending())return;
        int[] boxes=new int[4*count()];
        for(int i=0;i<count();i++) System.arraycopy(approved.get(i).box,0,boxes,4*i,4);
        Intent data=new Intent().putExtra("capture",session).putExtra("title",title.isEmpty()?"Zones web":title)
                .putExtra("count",count()).putExtra("boxes",boxes);
        directory=null;
        automatic=false;
        host.setResult(Activity.RESULT_OK,data);host.finish();
    }

    void confirmDiscard(){ confirmDiscard(()->{}); }

    void confirmDiscard(Runnable after){
        if(!active()){after.run();return;}
        if(pending())fail("Aperçu annulé.");
        if(count()==0){clear();after.run();return;}
        show(new AlertDialog.Builder(host).setTitle("Effacer les zones ?")
                .setMessage("Les extraits temporaires de ce lot seront supprimés.")
                .setNegativeButton("Conserver",null).setPositiveButton("Effacer",(d,i)->{
                    clear();after.run();
                }).create());
    }

    private void fail(String reason){
        ui.removeCallbacks(timeout);
        File tmp=draft;
        draft=null;token="";metadata=null;writing=reviewing=false;
        if(tmp!=null)files.execute(()->tmp.delete());
        message.setText(reason);refresh();
    }

    void pause(){ automatic=false; if (pending() && !reviewing) fail("Aperçu interrompu.");refresh(); }

    void clear(){
        ui.removeCallbacks(timeout);
        File old=directory;
        directory=null;draft=null;token="";metadata=null;automatic=writing=reviewing=false;
        if(dialog!=null)dialog.dismiss();
        dialog=null;
        approved.clear();total=0;scroll=-1;
        if(old!=null)files.execute(()->MainActivity.deleteCapture(old));
        if(old!=null)message.setText("Sélection effacée.");
        refresh();
    }
}
