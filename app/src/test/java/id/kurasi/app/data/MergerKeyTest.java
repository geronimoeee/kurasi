package id.kurasi.app.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import org.junit.Test;

/** Kunci barang yang sama saat menggabungkan cadangan. */
public class MergerKeyTest {
    private static final long DAY = 24L * 3600 * 1000;

    @Test
    public void sameItemDespiteCaseSpacingAndTime() {
        long day = 20_000 * DAY;
        assertEquals(Merger.itemKey(3, "Canon AE-1", day + 1000), Merger.itemKey(3, "canon  ae1", day + 5 * 3600_000));
    }

    @Test
    public void differentCollectionNameOrDay() {
        long day = 20_000 * DAY;
        String key = Merger.itemKey(3, "Canon AE-1", day);
        assertNotEquals(key, Merger.itemKey(4, "Canon AE-1", day));
        assertNotEquals(key, Merger.itemKey(3, "Canon AE-1 Program", day));
        assertNotEquals(key, Merger.itemKey(3, "Canon AE-1", day + DAY));
    }

    @Test
    public void undatedItemsStillMatch() {
        assertEquals(Merger.itemKey(1, "Dune", 0), Merger.itemKey(1, "DUNE", 0));
    }
}
