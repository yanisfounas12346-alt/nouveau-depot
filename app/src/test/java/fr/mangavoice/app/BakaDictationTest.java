package fr.mangavoice.app;

import org.junit.Test;
import static org.junit.Assert.*;

public class BakaDictationTest {
    @Test public void acceptsOnlyInitialStandalonePrefixAndPreservesMessage() {
        assertEquals("Ouvre Réglages", new BakaDictation(true).take("  BAKA, Ouvre Réglages  "));
        assertEquals("Quelle heure est-il ?", new BakaDictation(true).take("Baka : Quelle heure est-il ?"));
        assertEquals("date", new BakaDictation(true).take("baka date"));
        for (String phrase : new String[]{"ouvre Baka", "Bakara, ouvre", "Baka123", "heure"}) {
            assertEquals("", new BakaDictation(true).take(phrase));
        }
    }

    @Test public void ignoresEmptyCommandAndDisarmsEvenOnMismatch() {
        for (String phrase : new String[]{null, "", " ", "Baka", "Baka !", "autre"}) {
            BakaDictation once = new BakaDictation(true);
            assertEquals("", once.take(phrase));
            assertFalse(once.active());
            assertEquals("", once.take("Baka date"));
        }
    }

    @Test public void cancellationDiscardsLateResult() {
        BakaDictation once = new BakaDictation(true);
        assertTrue(once.active());
        once.cancel();
        assertFalse(once.active());
        assertEquals("", once.take("Baka appelle 0100000000"));
    }

    @Test public void regularDictationPreservesInitialWordAndAcceptsOnlyOneResult() {
        BakaDictation once = new BakaDictation(false);
        assertEquals("Baka, bonjour", once.take("Baka, bonjour"));
        assertEquals("", once.take("heure"));
    }
}
