package fr.mangavoice.app;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.provider.Settings;
import android.view.WindowInsets;
import android.widget.*;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import java.util.ArrayList;
import java.util.Comparator;

public final class BakaHomeActivity extends Activity {
    private static final int BG=0xff10121b, PANEL=0xff212438, INK=0xfff4efff, ACCENT=0xffb6a1ff;
    private LinearLayout root,apps;
    private EditText search;
    private TextView appCount;
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String value,int size,int color){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);return t;
    }
    private void button(LinearLayout parent,String name,Runnable action){
        Button b=new Button(this);b.setText(name);b.setAllCaps(false);b.setTextColor(INK);
        GradientDrawable bg=new GradientDrawable();bg.setColor(PANEL);bg.setCornerRadius(dp(14));b.setBackground(bg);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(52));lp.bottomMargin=dp(8);
        parent.addView(b,lp);b.setOnClickListener(v->action.run());
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(20),dp(32),dp(20),dp(24));scroll.addView(root);
        if(android.os.Build.VERSION.SDK_INT>=30)root.setOnApplyWindowInsetsListener((v,i)->{
            android.graphics.Insets a=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(dp(20)+a.left,dp(20)+a.top,dp(20)+a.right,dp(20)+a.bottom);return i;
        });
        root.addView(text("BAKA OS",34,ACCENT));
        root.addView(text("Prototype · Android conservé · sans root",14,INK));
        TextClock clock=new TextClock(this);clock.setFormat24Hour("HH:mm");clock.setTextSize(48);clock.setTextColor(INK);root.addView(clock);
        button(root,"MangaVoice · lecteur expérimental",()->startActivity(new Intent(this,MainActivity.class)));
        button(root,"Choisir mon écran d’accueil",()->{
            try{startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));}
            catch(Exception e){Toast.makeText(this,"Ouvre les réglages des applications par défaut.",Toast.LENGTH_LONG).show();}
        });
        root.addView(text("Applications installées",22,ACCENT));
        search=new EditText(this);search.setSingleLine(true);search.setHint("Rechercher une application");search.setTextColor(INK);search.setHintTextColor(0xffc5bfd8);search.setContentDescription("Rechercher une application");root.addView(search,new LinearLayout.LayoutParams(-1,dp(56)));
        appCount=text("",14,INK);root.addView(appCount);
        search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){} public void onTextChanged(CharSequence s,int start,int before,int count){if(apps!=null)refreshApps();} public void afterTextChanged(android.text.Editable e){}});
        root.setFocusableInTouchMode(true);root.requestFocus();
        apps=new LinearLayout(this);apps.setOrientation(LinearLayout.VERTICAL);root.addView(apps);setContentView(scroll);
    }
    @Override protected void onResume(){super.onResume();if(apps!=null)refreshApps();}
    private void refreshApps(){
        apps.removeAllViews();
        Intent query=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        ArrayList<ResolveInfo> list=new ArrayList<>(getPackageManager().queryIntentActivities(query,0));
        list.sort(Comparator.comparing(r->r.loadLabel(getPackageManager()).toString(),String.CASE_INSENSITIVE_ORDER));
        int visible=0;
        String filter=search.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);
        for(ResolveInfo r:list){
            if(r.activityInfo.packageName.equals(getPackageName()))continue;
            String name=r.loadLabel(getPackageManager()).toString();
            if(!name.toLowerCase(java.util.Locale.ROOT).contains(filter))continue;
            visible++;
            button(apps,name,()->{
                try{startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(r.activityInfo.packageName,r.activityInfo.name));}
                catch(Exception e){Toast.makeText(this,"Application indisponible.",Toast.LENGTH_SHORT).show();}
            });
        }
        appCount.setText(visible+" application(s)");
        if(visible==0)apps.addView(text("Aucune application trouvée",16,INK));
    }
}
