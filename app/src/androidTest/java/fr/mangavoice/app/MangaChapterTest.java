package fr.mangavoice.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.io.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

/** Original chapter through the production CBZ reader, bundled ML Kit, ordering and persistence. */
@RunWith(AndroidJUnit4.class)
public class MangaChapterTest {
    @Test public void twoPagesFromArchiveToOfflineLibrary() throws Exception {
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Context tests = InstrumentationRegistry.getInstrumentation().getContext();
        String id = UUID.randomUUID().toString();
        File dir = new File(app.getCacheDir(), id);
        assertTrue(dir.mkdir());
        try (TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)) {
            ByteArrayOutputStream archive = new ByteArrayOutputStream();
            try (ZipOutputStream zip = new ZipOutputStream(archive)) {
                for (String file : new String[]{"page-2.png", "page-1.png"}) {
                    zip.putNextEntry(new ZipEntry(file));
                    try (InputStream input = tests.getAssets().open("chapitre/" + file)) {
                        byte[] bytes = new byte[8192];
                        int n;
                        while ((n = input.read(bytes)) > 0) zip.write(bytes, 0, n);
                    }
                    zip.closeEntry();
                }
            }
            ChapterPages chapter = new ChapterPages(dir, () -> false);
            chapter.add(new ByteArrayInputStream(archive.toByteArray()), "retour.cbz");
            List<Library.Line> lines = new ArrayList<>();
            int number = 0;
            for (ChapterPages.Page page : chapter.sorted()) {
                Bitmap bitmap = BitmapFactory.decodeFile(page.file.getPath());
                try {
                    Text text = Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0)), 60, TimeUnit.SECONDS);
                    lines.addAll(MainActivity.ocrLines(text, ++number));
                } finally { bitmap.recycle(); }
            }
            assertEquals(2, number);
            Library.save(app, id, "Retour au port", lines);
            List<Library.Line> saved = Library.lines(Library.read(app, id));
            String[] words = {"nuit", "lune", "brille", "port"};
            assertEquals(words.length, saved.size());
            for (int i = 0; i < words.length; i++) {
                assertEquals(i / 2 + 1, saved.get(i).page);
                assertTrue(saved.get(i).text, saved.get(i).text.toLowerCase(Locale.FRANCE).contains(words[i]));
            }
            Library.Line original = saved.get(0);
            Library.Line edited = new Library.Line("Sacha", "La nuit tombe.", "joie", 1);
            Library.replace(app, id, 0, original, edited);
            Library.Line first = Library.lines(Library.read(app, id)).get(0);
            assertEquals("Sacha", first.speaker);
            assertEquals("joie", first.emotion);
            assertEquals(1, first.page);
            assertThrows(IOException.class, () -> Library.replace(app, id, 0, original, edited));
            app.getSharedPreferences("progress", 0).edit().putInt(id, 1).apply();
            assertTrue(Library.remove(app, id));
            assertFalse(app.getSharedPreferences("progress", 0).contains(id));
        } finally {
            new File(Library.root(app), id + ".json").delete();
            File[] files = dir.listFiles();
            if (files != null) for (File file : files) file.delete();
            dir.delete();
        }
    }
}
