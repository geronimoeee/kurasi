package id.kurasi.app.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Calendar;

public class SoldDateTest {
    @Test
    public void hanyaBarangTerjualYangPunyaTanggal() {
        assertEquals(0, SoldDate.resolve(Models.S_OWNED, Models.S_SOLD, 500, 1000));
        assertEquals(500, SoldDate.resolve(Models.S_SOLD, Models.S_OWNED, 500, 1000));
    }

    @Test
    public void baruDijualDicatatHariIni() {
        assertEquals(1000, SoldDate.resolve(Models.S_SOLD, Models.S_OWNED, 0, 1000));
        assertEquals(1000, SoldDate.resolve(Models.S_SOLD, null, 0, 1000));
    }

    @Test
    public void yangSudahLamaTerjualTidakDikarang() {
        assertEquals(0, SoldDate.resolve(Models.S_SOLD, Models.S_SOLD, 0, 1000));
    }

    private static long at(int day, int hour) {
        Calendar c = Calendar.getInstance();
        c.set(2026, Calendar.MARCH, day, hour, 0, 0);
        return c.getTimeInMillis();
    }

    @Test
    public void dibandingkanPerHari() {
        assertFalse(SoldDate.beforePurchase(at(5, 8), at(5, 20)));
        assertTrue(SoldDate.beforePurchase(at(4, 23), at(5, 1)));
        assertFalse(SoldDate.beforePurchase(0, at(5, 1)));
        assertFalse(SoldDate.beforePurchase(at(1, 1), 0));
    }
}
