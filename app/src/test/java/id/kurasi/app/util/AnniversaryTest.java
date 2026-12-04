package id.kurasi.app.util;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

public class AnniversaryTest {
    private static final TimeZone WIB = TimeZone.getTimeZone("Asia/Jakarta");

    private static long at(int y, int m, int d, int hour) {
        Calendar c = Calendar.getInstance(WIB);
        c.clear();
        c.set(y, m - 1, d, hour, 0, 0);
        return c.getTimeInMillis();
    }

    @Test
    public void tanggalDanBulanSama() {
        assertEquals(1, Anniversary.yearsOn(at(2025, 12, 4, 21), at(2026, 12, 4, 7), WIB));
        assertEquals(3, Anniversary.yearsOn(at(2023, 12, 4, 9), at(2026, 12, 4, 23), WIB));
        assertEquals(0, Anniversary.yearsOn(at(2025, 12, 5, 9), at(2026, 12, 4, 9), WIB));
        assertEquals(0, Anniversary.yearsOn(at(2025, 11, 4, 9), at(2026, 12, 4, 9), WIB));
    }

    @Test
    public void belumSetahunBukanHariJadi() {
        assertEquals(0, Anniversary.yearsOn(at(2026, 12, 4, 9), at(2026, 12, 4, 20), WIB));
        assertEquals(0, Anniversary.yearsOn(0, at(2026, 12, 4, 20), WIB));
    }

    @Test
    public void duaPuluhSembilanFebruari() {
        assertEquals(1, Anniversary.yearsOn(at(2024, 2, 29, 9), at(2025, 2, 28, 9), WIB));
        assertEquals(4, Anniversary.yearsOn(at(2024, 2, 29, 9), at(2028, 2, 29, 9), WIB));
        assertEquals(0, Anniversary.yearsOn(at(2024, 2, 29, 9), at(2028, 2, 28, 9), WIB));
    }

    @Test
    public void hariJadiBeberapaHariLalu() {
        assertArrayEquals(new int[]{2, 0}, Anniversary.recent(at(2024, 12, 4, 9), at(2026, 12, 4, 20), 7, WIB));
        assertArrayEquals(new int[]{1, 3}, Anniversary.recent(at(2025, 12, 1, 9), at(2026, 12, 4, 20), 7, WIB));
        assertNull(Anniversary.recent(at(2025, 11, 20, 9), at(2026, 12, 4, 20), 7, WIB));
    }
}
