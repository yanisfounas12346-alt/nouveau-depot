package fr.mangavoice.app;

import org.junit.Test;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class HomeAndToolsTest {
    @Test public void searchTrimsAndFoldsAccentsAndRespectsComponentIds() {
        HomeIndex.Entry first = new HomeIndex.Entry("exemple/A", "École");
        HomeIndex.Entry second = new HomeIndex.Entry("exemple/B", "École");
        HomeIndex index = new HomeIndex(Arrays.asList(second, first, first,
                new HomeIndex.Entry("autre/C", "Musique")));
        assertEquals(Arrays.asList(first, second), index.filter("  eCoLE ", null));
        assertEquals(Collections.singletonList(second),
                index.filter("éco", Arrays.asList("exemple/B", "absent/A")));
        assertTrue(index.filter("sport", null).isEmpty());
        assertTrue(index.filter("", Collections.emptySet()).isEmpty());
    }

    @Test public void marginIncludesCommissionAndReportsLosses() {
        Estimate sale = new Estimate("25,00", "2", "90");
        assertEquals(new BigDecimal("20.00"), sale.proceeds);
        assertEquals(new BigDecimal("12.00"), sale.hourly);
        assertEquals(new BigDecimal("2.50"), sale.breakEven);
        Estimate loss = new Estimate("0", "0.01", "30");
        assertEquals(new BigDecimal("-0.01"), loss.margin);
        assertEquals(new BigDecimal("0.02"), loss.breakEven);
    }

    @Test public void estimateRejectsZeroTimeAndInvalidAmounts() {
        assertThrows(IllegalArgumentException.class, () -> new Estimate("10", "0", "0"));
        for (String invalid : Arrays.asList("", "-2", "1.999", "1e2", "NaN")) {
            assertThrows(IllegalArgumentException.class, () -> new Estimate(invalid, "0", "60"));
        }
    }

    @Test public void modelImporterRejectsShortOrCancelledInput() {
        byte[] truncated = new byte[2048];
        ByteArrayOutputStream sink = new ByteArrayOutputStream();
        assertThrows(IOException.class, () -> ModelFile.copy(
                new ByteArrayInputStream(truncated), sink, () -> false, percent -> fail()));
        sink.reset();
        assertThrows(InterruptedIOException.class, () -> ModelFile.copy(
                new ByteArrayInputStream(truncated), sink, () -> true, percent -> fail()));
        assertEquals(0, sink.size());
    }

    @Test public void promptKeepsRecentCompleteTurnsWithinBudget() {
        List<LocalAiEngine.Turn> history = Arrays.asList(
                new LocalAiEngine.Turn("ancien", String.join("", Collections.nCopies(1200, "x"))),
                new LocalAiEngine.Turn("train", "Paris"));
        String prompt = BakaTextEngine.prompt(new LocalAiEngine.Request("Quand ?", history, null));
        assertFalse(prompt.contains("ancien"));
        assertTrue(prompt.contains("train"));
        assertTrue(prompt.contains("Paris"));
        assertTrue(prompt.endsWith("Quand ?"));
    }
}
