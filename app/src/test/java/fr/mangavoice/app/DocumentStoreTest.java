package fr.mangavoice.app;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;

import static org.junit.Assert.*;

public class DocumentStoreTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    @Test public void searchIsLocalPersistentCaseAndAccentInsensitive() throws IOException {
        DocumentStore store = new DocumentStore(folder.getRoot());
        store.save("Facture\nConsultation à l’école");
        store.save("Recette\nCarottes à la crème");
        DocumentStore reopened = new DocumentStore(folder.getRoot());
        List<DocumentStore.Entry> found = reopened.search("ECOLE");
        assertEquals(1, found.size());
        assertEquals("Facture", found.get(0).title);
        assertEquals("Facture\nConsultation à l’école", found.get(0).text);
        reopened.remove(found.get(0));
        assertTrue(store.search("École").isEmpty());
        assertEquals(1, store.search("").size());
    }

    @Test public void refusesToOverwriteExistingDocumentsWhenFull() throws IOException {
        DocumentStore store = new DocumentStore(folder.getRoot());
        assertThrows(IOException.class, () -> store.save("  "));
        assertThrows(IOException.class, () -> store.save("a".repeat(DocumentStore.MAX_CHARS + 1)));
        for (int i = 0; i < DocumentStore.MAX_DOCUMENTS; i++) store.save("document " + i);
        assertThrows(IOException.class, () -> store.save("nouveau"));
        assertEquals(DocumentStore.MAX_DOCUMENTS, store.search("document").size());
    }

    @Test public void limitsInputAndDecodedBitmap() throws IOException {
        assertThrows(IOException.class, () -> DocumentStore.readImage(new ByteArrayInputStream(new byte[0])));
        assertThrows(IOException.class, () -> DocumentStore.readImage(
                new ByteArrayInputStream(new byte[DocumentStore.MAX_IMAGE_BYTES + 1])));
        assertEquals(1, DocumentStore.sampleSize(800, 1200));
        assertEquals(2, DocumentStore.sampleSize(4000, 3000));
        assertThrows(IOException.class, () -> DocumentStore.sampleSize(-1, 200));
        assertThrows(IOException.class, () -> DocumentStore.sampleSize(15000, 15000));
        assertThrows(IOException.class, () -> DocumentStore.sampleSize(Integer.MAX_VALUE, 1));
    }

    @Test public void summariesUseOnlyTheBeginningAndNeverSplitSurrogatePairs() {
        String input = "INTRO " + "abc".repeat(800) + "SECRET";
        String prompt = DocumentStore.summaryPrompt(input);
        assertTrue(prompt.contains("INTRO"));
        assertFalse(prompt.contains("SECRET"));
        assertEquals(BakaCommand.MAX_INPUT, prompt.length());
        String emoji = DocumentStore.summaryPrompt("🙂".repeat(1000));
        assertTrue(emoji.endsWith("🙂"));
        assertTrue(emoji.length() <= BakaCommand.MAX_INPUT);
    }
}
