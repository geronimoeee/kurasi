package id.kurasi.app.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SmartFilterTest {
    @Test
    public void bolakBalikTetapSama() {
        SmartFilter f = new SmartFilter();
        f.collection = 3;
        f.tier = 4;
        f.status = 1;
        f.sort = 2;
        f.query = "edisi | langka";
        f.advanced.condition = "MULUS";
        f.advanced.minPrice = 100_000;
        f.advanced.maxPrice = 1_000_000;
        f.advanced.withPhoto = true;
        SmartFilter back = SmartFilter.decode(f.encode());
        assertTrue(f.sameAs(back));
        assertEquals("edisi | langka", back.query);
        assertEquals(1_000_000, back.advanced.maxPrice);
        assertFalse(back.advanced.underWarranty);
    }

    @Test
    public void kosongTidakLayakDisimpan() {
        SmartFilter f = new SmartFilter();
        assertTrue(f.isEmpty());
        f.sort = 3;
        assertTrue("urutan saja bukan saringan", f.isEmpty());
        f.advanced.underWarranty = true;
        assertFalse(f.isEmpty());
    }

    @Test
    public void teksRusakJadiSaringanKosong() {
        assertTrue(SmartFilter.decode(null).isEmpty());
        assertTrue(SmartFilter.decode("9|1|2").isEmpty());
        assertTrue(SmartFilter.decode("1|x|0|0|0||0|0|0|0|").isEmpty());
    }
}
