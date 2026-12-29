package fr.mangavoice.app;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapRegionDecoder;
import android.graphics.Rect;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/** One worker, one recognizer, one live OCR bitmap. Never decode the entire strip to crop it. */
final class StripOcr implements AutoCloseable {
    private TextRecognizer client=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
    private Task<Text> pending;

    static boolean supports(File file) {
        BitmapFactory.Options info=new BitmapFactory.Options();
        info.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(file.getPath(),info);
        return "image/jpeg".equals(info.outMimeType) || "image/png".equals(info.outMimeType)
                || "image/webp".equals(info.outMimeType);
    }

    Text scan(Bitmap image) throws Exception {
        pending=client.process(InputImage.fromBitmap(image,0));
        return Tasks.await(pending,60,TimeUnit.SECONDS);
    }

    void release(Bitmap image) {
        // An interrupted await does not cancel ML Kit's native image read.
        if (pending!=null && !pending.isComplete()) {
            TextRecognizer stillReading=client;
            client=null;
            pending.addOnCompleteListener(Runnable::run, ignored->{
                image.recycle();
                stillReading.close();
            });
        } else image.recycle();
        pending=null;
    }

    @SuppressWarnings("deprecation") // The one-argument factory is only available from API 31.
    List<Library.Line> read(File file,int[] crop,int page,BooleanSupplier cancelled) throws Exception {
        BitmapRegionDecoder decoder=BitmapRegionDecoder.newInstance(file.getPath(),false);
        if(decoder==null)throw new IOException("Image illisible");
        try {
            int w=decoder.getWidth(), h=decoder.getHeight();
            if(crop!=null && !ZonePlan.valid(crop,w,h))throw new IOException("Zone hors de l’image");
            Rect area=crop==null?new Rect(0,0,w,h):new Rect(crop[0],crop[1],crop[2],crop[3]);
            BitmapFactory.Options options=new BitmapFactory.Options();
            int sample=ZonePlan.sample(area.width(),area.height());
            if(Math.min(area.width(),area.height())/sample<32)return new ArrayList<>();
            options.inSampleSize=sample;
            int height=(area.height()+sample-1)/sample;
            int step=ZonePlan.BAND-ZonePlan.OVERLAP;
            List<DialogueOrder.Block> blocks=new ArrayList<>();
            for(int y=0;y<height;y+=step) {
                if(cancelled.getAsBoolean())throw new IOException("Annulé");
                int stop=Math.min(height,y+ZonePlan.BAND);
                Rect strip=new Rect(area.left,area.top+y*sample,area.right,
                        Math.min(area.bottom,area.top+stop*sample));
                Bitmap image=decoder.decodeRegion(strip,options);
                if(image==null)throw new IOException("Bande illisible");
                try {
                    Text result=scan(image);
                    if(height<=ZonePlan.BAND)return MainActivity.ocrLines(result,page);
                    for (Text.TextBlock block:result.getTextBlocks()) {
                        Rect box=block.getBoundingBox();
                        if(box==null)continue;
                        int center=y+box.centerY();
                        // Each half of the overlap belongs to the nearest strip interior.
                        if((y>0 && center<y+ZonePlan.OVERLAP/2) ||
                                (stop<height && center>=stop-ZonePlan.OVERLAP/2))continue;
                        if(blocks.size()>=2000)throw new IOException("Trop de texte. Sélectionne une zone plus petite.");
                        boolean repeated=false;
                        if(y>0 && center<=y+ZonePlan.OVERLAP) {
                            for(DialogueOrder.Block prior:blocks) {
                                if(Math.abs(prior.y-center)<24 && Math.abs(prior.x-box.centerX())<24
                                        && prior.text.equals(block.getText())) { repeated=true; break; }
                            }
                        }
                        if(!repeated)blocks.add(new DialogueOrder.Block(block.getText(),box.centerX(),center,box.height()));
                    }
                } finally { release(image); }
                if(stop==height)break;
            }
            return MainActivity.orderedLines(blocks,page);
        } finally { decoder.recycle(); }
    }

    @Override public void close() {
        if(client!=null)client.close();
        client=null;
    }
}
