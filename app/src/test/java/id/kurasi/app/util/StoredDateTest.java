package id.kurasi.app.util;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Calendar;

public class StoredDateTest {
    private static String millis(int year, int month, int day) {
        Calendar c = Calendar.getInstance();
        c.set(year, month, day, 12, 0, 0);
        return String.valueOf(c.getTimeInMillis());
    }

    @Test
    public void tanggalJadiTahunUntukAngka() {
        assertEquals("1959", Fmt.fromStoredDate(millis(1959, Calendar.AUGUST, 17), true));
    }

    @Test
    public void tanggalJadiTeksTerbaca() {
        String stored = millis(2024, Calendar.MARCH, 5);
        assertEquals(Fmt.date(Long.parseLong(stored)), Fmt.fromStoredDate(stored, false));
    }

    @Test
    public void isianBukanAngkaDibiarkan() {
        assertEquals("sekitar 1990", Fmt.fromStoredDate("sekitar 1990", false));
    }
}
