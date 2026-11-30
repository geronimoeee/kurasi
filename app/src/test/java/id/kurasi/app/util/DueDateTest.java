package id.kurasi.app.util;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Calendar;

public class DueDateTest {
    private static long at(int day, int hour) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(2026, Calendar.NOVEMBER, day, hour, 0, 0);
        return c.getTimeInMillis();
    }

    @Test
    public void hitunganMengikutiHariKalender() {
        assertEquals("Jatuh tempo besok", DueDate.status(at(11, 1), at(10, 23)));
        assertEquals("Sisa 5 hari", DueDate.status(at(15, 9), at(10, 9)));
        assertEquals("Jatuh tempo hari ini", DueDate.status(at(10, 20), at(10, 8)));
    }

    @Test
    public void lewatTempo() {
        assertEquals("Lewat tempo hari ini", DueDate.status(at(10, 8), at(10, 20)));
        assertEquals("Terlambat 3 hari", DueDate.status(at(10, 8), at(13, 7)));
    }

    @Test
    public void pengembalian() {
        assertEquals("Tepat waktu", DueDate.returned(at(10, 8), at(10, 22)));
        assertEquals("Tepat waktu", DueDate.returned(at(10, 8), at(7, 10)));
        assertEquals("Terlambat 2 hari", DueDate.returned(at(10, 8), at(12, 10)));
    }

    @Test
    public void perpanjangDariTempoAtauDariSekarang() {
        assertEquals(at(19, 8), DueDate.extend(at(12, 8), at(10, 8)));
        assertEquals(at(27, 8), DueDate.extend(at(12, 8), at(20, 8)));
    }
}
