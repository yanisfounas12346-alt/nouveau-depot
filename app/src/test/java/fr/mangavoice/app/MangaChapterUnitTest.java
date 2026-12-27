package fr.mangavoice.app;

import java.io.*;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class MangaChapterUnitTest {
    @Rule public final TemporaryFolder temp = new TemporaryFolder();

    private ByteArrayInputStream zip(String... names) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (String name : names) {
                zip.putNextEntry(new ZipEntry(name));
                zip.write(1);
                zip.closeEntry();
            }
        }
        return new ByteArrayInputStream(bytes.toByteArray());
    }

    @Test public void sortNumericallyAndIgnoreNonImages() throws Exception {
        ChapterPages pages = new ChapterPages(temp.getRoot(), () -> false);
        pages.add(zip("10.jpg", "1.png", "__MACOSX/3.png", "meta.txt", "2.WEBP"), "fixture.CBZ");
        List<ChapterPages.Page> result = pages.sorted();
        assertEquals(3, result.size());
        assertEquals("1.png", result.get(0).label);
        assertEquals("2.WEBP", result.get(1).label);
        assertEquals("10.jpg", result.get(2).label);
        assertEquals(temp.getRoot(), result.get(0).file.getParentFile());
        assertEquals(1, result.get(0).file.length());
    }

    @Test public void emptyAndInterruptedImportsFail() {
        ChapterPages pages = new ChapterPages(temp.getRoot(), () -> false);
        assertThrows(IOException.class, () -> pages.add(new ByteArrayInputStream(new byte[0]), "01.png"));
        ChapterPages cancelled = new ChapterPages(temp.getRoot(), () -> true);
        assertThrows(IOException.class, () -> cancelled.add(zip("notes.txt", "01.png"), "book.zip"));
        assertTrue(cancelled.sorted().isEmpty());
    }

    @Test public void capIsSharedByFilesAndArchives() throws Exception {
        ChapterPages pages = new ChapterPages(temp.getRoot(), () -> false);
        String[] names = new String[300];
        for (int i = 0; i < names.length; i++) names[i] = i + ".png";
        pages.add(zip(names), "test.cbz");
        assertThrows(IOException.class, () -> pages.add(new ByteArrayInputStream(new byte[]{1}), "more.png"));
        assertEquals(300, pages.sorted().size());
    }

    @Test public void httpsRequiresHostAndNoEmbeddedCredentials() {
        assertTrue(ChapterPages.https("https://lecture.test/chapitre?q=1"));
        assertFalse(ChapterPages.https("http://lecture.test/"));
        assertFalse(ChapterPages.https("https://user@lecture.test/"));
        assertFalse(ChapterPages.https("https:///chapitre"));
        assertFalse(ChapterPages.https("https://lecture.test:66000/"));
        assertFalse(ChapterPages.https("file:///chapitre"));
        assertFalse(ChapterPages.https(null));
    }

    @Test public void orderByRowThenRightToLeftRegardlessOfPixelBucket() {
        List<DialogueOrder.Block> blocks = Arrays.asList(
            new DialogueOrder.Block("En bas", 450, 470, 160),
            new DialogueOrder.Block("Gauche", 150, 119, 70),
            new DialogueOrder.Block("Droite", 450, 122, 70),
            new DialogueOrder.Block("   ", 0, 0, 0),
            new DialogueOrder.Block("Sans position", 0, Integer.MAX_VALUE, 0));
        assertEquals(Arrays.asList("Droite", "Gauche", "En bas", "Sans position"), DialogueOrder.sort(blocks));
    }
}
