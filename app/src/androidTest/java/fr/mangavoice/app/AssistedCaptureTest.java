package fr.mangavoice.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.util.Base64;
import android.widget.Button;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.*;

/** Real dialogs and disk writes with a simulated Gecko message stream on the UI thread. */
@RunWith(AndroidJUnit4.class)
public class AssistedCaptureTest {
    private static final String URL="https://lecture.test/volume";
    private final ExecutorService files=Executors.newSingleThreadExecutor();
    private ActivityScenario<MainActivity> screen;
    private AssistedCapture zones;
    private Button basket;
    private String token;

    private void press(String text) {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        try {
            androidx.test.espresso.ViewInteraction button=onView(withText(text)).inRoot(isDialog());
            if(text.equals("Zoom +") || text.equals("Tout"))button.perform(scrollTo());
            button.check(matches(isDisplayed())).perform(click());
        } catch (RuntimeException | AssertionError failure) {
            throw new AssertionError("Action "+text+" : "+failure,failure);
        }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
    }

    private void command() throws Exception {
        JSONObject report=new JSONObject().put("scrollId",1).put("revision",1);
        screen.onActivity(a->{
            assertTrue("Aperçu attendu",zones.pending());
            JSONObject command=zones.command(report);
            assertNotNull("Commande absente",command);
            token=command.optString("zone");
        });
        assertFalse(token.isEmpty());
    }

    private boolean receive(String type,JSONObject data) throws Exception {
        data.put("url",URL).put("type",type).put("token",token);
        CountDownLatch done=new CountDownLatch(1);
        AtomicBoolean result=new AtomicBoolean();
        screen.onActivity(a->zones.receive(data).accept(value->{
            result.set(Boolean.TRUE.equals(value));done.countDown();
        },error->done.countDown()));
        assertTrue("Accusé de réception absent pour "+type,done.await(15,TimeUnit.SECONDS));
        return result.get();
    }

    private void preview(String jpeg) throws Exception {
        command();
        assertTrue(receive("zone-start-v1",new JSONObject().put("image",1).put("order",1)
                .put("sx",0).put("sy",0).put("sw",640).put("sh",480)
                .put("width",640).put("height",480)));
        assertTrue(receive("zone-chunk-v1",new JSONObject().put("number",0).put("data",jpeg)));
        assertTrue(receive("zone-end-v1",new JSONObject().put("chunks",1).put("title","Extrait")));
        files.submit(()->{}).get(10,TimeUnit.SECONDS);
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
    }

    @Test public void onlyApprovedBoxesReachTheReader() throws Exception {
        Context app=InstrumentationRegistry.getInstrumentation().getTargetContext();
        Bitmap image=Bitmap.createBitmap(640,480,Bitmap.Config.ARGB_8888);
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try {
            image.eraseColor(Color.WHITE);
            assertTrue(image.compress(Bitmap.CompressFormat.JPEG,90,out));
        } finally {image.recycle();}
        String jpeg=Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP);
        try(ActivityScenario<MainActivity> activity=ActivityScenario.launchActivityForResult(
                new Intent(app,MainActivity.class))) {
            screen=activity;
            screen.onActivity(a->{
                basket=new Button(a);
                zones=new AssistedCapture(a,files,new TextView(a),new Button(a),basket,()->{});
                zones.ready(URL,true);
                zones.ask(0,0);
            });
            press("Voir l’aperçu");
            preview(jpeg);
            press("Rejeter");
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            screen.onActivity(a->{assertEquals(0,zones.count());zones.ask(0,0);});
            preview(jpeg);
            press("Zoom +");
            press("Tout");
            press("Valider");
            AtomicBoolean navigated=new AtomicBoolean();
            screen.onActivity(a->{
                assertEquals(1,zones.count());
                zones.confirmDiscard(()->navigated.set(true));
            });
            press("Conserver");
            screen.onActivity(a->{
                assertFalse(navigated.get());
                assertEquals(1,zones.count());
                assertTrue(basket.isEnabled());
                assertTrue(basket.performClick());
            });
            press("Valider et lire");
            android.app.Instrumentation.ActivityResult returned=screen.getResult();
            assertEquals(Activity.RESULT_OK,returned.getResultCode());
            Intent data=returned.getResultData();
            File dir=new File(app.getCacheDir(),"gecko-"+data.getStringExtra("capture"));
            try {
                assertEquals(1,data.getIntExtra("count",0));
                assertArrayEquals(new int[]{0,0,640,480},data.getIntArrayExtra("boxes"));
                assertArrayEquals(new String[]{"1.jpg"},dir.list());
                assertEquals(out.size(),new File(dir,"1.jpg").length());
            } finally {MainActivity.deleteCapture(dir);}
        } finally {files.shutdown();}
    }
}
