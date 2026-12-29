package fr.mangavoice.app;

import org.junit.Test;
import static org.junit.Assert.*;

public class ZonePlanTest {
    private static ZonePlan zone(int id,int page,int y,int left,String hash) {
        return new ZonePlan(id,page,0,y,1200,800,600,400,hash,1000,
                new int[]{left,0,600,400});
    }

    @Test public void comparesOriginalPixelsAcrossPreviewScales() {
        ZonePlan first=zone(1,1,100,30,"a");
        ZonePlan same=new ZonePlan(1,1,60,100,1140,800,1140,800,"b",999,
                new int[]{0,0,1140,800});
        assertTrue(first.duplicate(same));
        assertTrue(first.duplicate(zone(7,3,200,30,"a")));
        assertFalse(first.duplicate(zone(1,1,100,55,"a")));
        assertFalse(first.duplicate(zone(2,2,100,30,"b")));
    }

    @Test public void distinguishesGapsOverlapAndSkippedPages() {
        ZonePlan first=zone(1,1,0,0,"a");
        assertEquals("",first.warningAfter(null));
        assertEquals("",zone(1,1,800,0,"b").warningAfter(first));
        assertTrue(zone(1,1,700,0,"b").warningAfter(first).contains("Chevauchement"));
        assertTrue(zone(1,1,900,0,"b").warningAfter(first).contains("non couvert"));
        assertTrue(first.warningAfter(zone(1,1,900,0,"b")).contains("Retour"));
        assertEquals("",zone(2,2,0,0,"b").warningAfter(first));
        assertFalse(zone(3,3,0,0,"c").warningAfter(first).isEmpty());
    }

    @Test public void rejectsInvalidPixelsAndExcessStorage() {
        assertTrue(ZonePlan.valid(new int[]{10,20,42,52},42,52));
        assertFalse(ZonePlan.valid(new int[]{10,20,41,52},42,52));
        assertFalse(ZonePlan.valid(new int[]{0,0,99,100},99,99));
        assertFalse(ZonePlan.valid(new int[]{-1,0,99,99},99,99));
        assertThrows(IllegalArgumentException.class,()->new ZonePlan(1,1,0,0,2200,2200,
                2200,2200,"a",1000,new int[]{0,0,2200,2200}));
        assertThrows(IllegalArgumentException.class,()->new ZonePlan(1,1,0,0,600,400,
                600,400,"a",ZonePlan.FILE_LIMIT+1,new int[]{0,0,600,400}));
    }

    @Test public void tallPagesPreserveSmallPrintWithinBitmapBudget() {
        assertEquals(1,ZonePlan.sample(1200,48000));
        assertEquals(2,ZonePlan.sample(1441,2200));
        assertEquals(1,ZonePlan.sample(1600,48));
        assertEquals(1,ZonePlan.sample(2600,32));
        assertEquals(4,ZonePlan.sample(5000,45000));
        assertTrue(4L*ZonePlan.WIDTH*ZonePlan.BAND<9L*1024*1024);
        assertThrows(IllegalArgumentException.class,()->ZonePlan.sample(1,Integer.MAX_VALUE));
    }
}
