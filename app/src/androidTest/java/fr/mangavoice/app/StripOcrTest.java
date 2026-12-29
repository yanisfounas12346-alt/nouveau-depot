package fr.mangavoice.app;

import android.content.Context;
import android.graphics.*;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.*;
import java.util.List;
import java.util.Locale;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class StripOcrTest {
    @Test public void rightCropExcludesOtherBubbleAndOverlapIsReadOnce() throws Exception {
        Context app=InstrumentationRegistry.getInstrumentation().getTargetContext();
        File file=File.createTempFile("strip-", ".png",app.getCacheDir());
        try (StripOcr reader=new StripOcr()) {
            Bitmap page=Bitmap.createBitmap(960,3450,Bitmap.Config.ARGB_8888);
            try (FileOutputStream stream=new FileOutputStream(file)) {
                Canvas canvas=new Canvas(page);
                canvas.drawColor(Color.WHITE);
                Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
                paint.setColor(Color.BLACK);
                paint.setTextSize(48);
                canvas.drawText("MAISON",50,200,paint);
                canvas.drawText("SOLEIL",580,200,paint);
                paint.setTextSize(32);
                canvas.drawText("JARDIN",580,1430,paint);
                paint.setTextSize(52);
                canvas.drawText("LUMIERE",580,3200,paint);
                assertTrue(page.compress(Bitmap.CompressFormat.PNG,100,stream));
            } finally {page.recycle();}
            int[] box={480,0,960,3450};
            assertTrue(StripOcr.supports(file));
            List<Library.Line> lines=reader.read(file,box,7,()->false);
            StringBuilder output=new StringBuilder();
            for(Library.Line line:lines){assertEquals(7,line.page);output.append(line.text).append(" ");}
            String s=output.toString().toUpperCase(Locale.ROOT);
            assertFalse(s,s.contains("MAISON"));
            assertTrue(s,s.contains("SOLEIL") && s.indexOf("JARDIN")>s.indexOf("SOLEIL")
                    && s.indexOf("LUMIERE")>s.indexOf("JARDIN"));
            assertEquals(s,s.indexOf("JARDIN"),s.lastIndexOf("JARDIN"));
            assertThrows(IOException.class,()->reader.read(file,new int[]{0,0,999,999},1,()->false));
            assertThrows(IOException.class,()->reader.read(file,box,1,()->true));
        } finally {file.delete();}
    }
}
