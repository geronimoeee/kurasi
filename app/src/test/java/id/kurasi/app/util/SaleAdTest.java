package id.kurasi.app.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

public class SaleAdTest {
    private static final long DAY = 24L * 3600 * 1000;
    private static final long NOW = 1_800_000_000_000L;

    private static SaleAd.Input input() {
        SaleAd.Input in = new SaleAd.Input();
        in.name = "Canon AE-1";
        in.condition = "MULUS";
        in.acquiredAt = NOW - 1000 * DAY;
        in.details = Arrays.asList(new String[]{"Merek", "Canon"}, new String[]{"Lensa", ""});
        in.note = "Light seal baru";
        in.price = 2_500_000;
        in.nego = true;
        return in;
    }

    @Test
    public void isiIklan() {
        String t = SaleAd.text(input(), NOW);
        assertTrue(t.startsWith("DIJUAL: Canon AE-1\n"));
        assertTrue(t.contains("Kondisi: Mulus\n"));
        assertTrue(t.contains("(2 tahun 8 bulan)"));
        assertTrue(t.contains("Merek: Canon\n"));
        assertFalse("isian kosong dilewati", t.contains("Lensa"));
        assertFalse("catatan hanya kalau diminta", t.contains("Light seal"));
        assertTrue(t.contains("Harga: Rp 2.500.000 (bisa nego)"));
    }

    @Test
    public void catatanDanTanpaHarga() {
        SaleAd.Input in = input();
        in.withNote = true;
        in.price = 0;
        String t = SaleAd.text(in, NOW);
        assertTrue(t.contains("Catatan: Light seal baru"));
        assertTrue(t.contains("Harga: tanya lewat pesan"));
    }

    @Test
    public void lamaDimiliki() {
        assertEquals("", SaleAd.held(NOW - 10 * DAY, NOW));
        assertEquals("3 bulan", SaleAd.held(NOW - 100 * DAY, NOW));
        assertEquals("1 tahun", SaleAd.held(NOW - 370 * DAY, NOW));
    }
}
