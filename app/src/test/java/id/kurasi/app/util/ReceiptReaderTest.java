package id.kurasi.app.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

public class ReceiptReaderTest {
    private static final TimeZone WIB = TimeZone.getTimeZone("Asia/Jakarta");

    private static long now() {
        Calendar c = Calendar.getInstance(WIB);
        c.clear();
        c.set(2026, Calendar.DECEMBER, 4, 20, 0, 0);
        return c.getTimeInMillis();
    }

    private static long noon(int y, int m, int d) {
        Calendar c = Calendar.getInstance(WIB);
        c.clear();
        c.set(y, m - 1, d, 12, 0, 0);
        return c.getTimeInMillis();
    }

    private static ReceiptReader.Result read(String... rows) {
        return ReceiptReader.read(Arrays.asList(rows), now(), WIB);
    }

    @Test
    public void notaMinimarket() {
        ReceiptReader.Result r = read(
                "TOKO SINAR JAYA",
                "Jl. Merdeka No. 12, Tangerang",
                "Telp 021-5551234",
                "03/12/2026 14:22   Kasir: Rina",
                "KAMERA ANALOG     1   2.450.000",
                "TALI KAMERA       1      50.000",
                "SUBTOTAL              2.500.000",
                "DISKON                  100.000",
                "TOTAL                 2.400.000",
                "TUNAI                 2.500.000",
                "KEMBALI                 100.000");
        assertEquals(2_400_000, r.total);
        assertEquals(noon(2026, 12, 3), r.date);
        assertEquals("Toko Sinar Jaya", r.store);
    }

    @Test
    public void totalDiBarisBawahDanFormatRibuanKoma() {
        ReceiptReader.Result r = read("Kedai Vinyl", "Grand Total", "Rp 1,250,000.00", "Cash 1,300,000.00");
        assertEquals(1_250_000, r.total);
        assertEquals("Kedai Vinyl", r.store);
    }

    @Test
    public void tanpaKataKunciAmbilAngkaUangTerbesar() {
        ReceiptReader.Result r = read("Pasar Loak", "Sepatu 350.000", "Kaos 75.000", "No. 0812345678");
        assertEquals(350_000, r.total);
    }

    @Test
    public void totalBertingkatMengalahkanSubtotal() {
        assertEquals(110_000, read("Sub Total 100.000", "PPN 10.000", "Total Bayar 110.000").total);
        assertEquals(100_000, read("Subtotal 100.000", "Tunai 150.000").total);
    }

    @Test
    public void barisJumlahBarangBukanTotal() {
        assertEquals(64_000, read("TOTAL ITEM 3", "TOTAL 64.000").total);
    }

    @Test
    public void angkaUang() {
        assertEquals(125_000, ReceiptReader.parseAmount("125.000"));
        assertEquals(125_000, ReceiptReader.parseAmount("125.000,00"));
        assertEquals(1_250_000, ReceiptReader.parseAmount("1.250.000"));
        assertEquals(125_000, ReceiptReader.parseAmount("125000"));
        assertEquals(12, ReceiptReader.parseAmount("12,50"));
    }

    @Test
    public void ragamTanggal() {
        assertEquals(noon(2026, 11, 28), read("Tgl: 2026-11-28 10:01").date);
        assertEquals(noon(2026, 11, 2), read("02.11.26").date);
        assertEquals(noon(2026, 12, 1), read("1 Desember 2026").date);
        assertEquals(noon(2025, 8, 17), read("17-Agu-2025").date);
        // bulan di depan, karena 25 tidak mungkin bulan
        assertEquals(noon(2026, 10, 25), read("10/25/2026").date);
    }

    @Test
    public void tanggalTidakMasukAkalDilewati() {
        assertEquals(0, read("31/02/2026").date);
        assertEquals(0, read("05/01/2027").date);
        assertEquals(0, read("14.22.05").date);
        // nama barang yang diawali nama bulan bukan tanggal
        assertEquals(0, read("1 MARGARIN 20").date);
    }

    @Test
    public void tokoMelewatiAlamatDanTanggal() {
        assertEquals("Ace Hardware", read("04/12/2026", "Jl. Raya Serpong", "Ace Hardware", "Total 10.000").store);
        assertEquals("PT. ABC Jaya", ReceiptReader.titleCase("PT. ABC JAYA"));
    }

    @Test
    public void notaKosong() {
        assertTrue(read("", "12345").isEmpty());
        assertTrue(ReceiptReader.read(Arrays.asList(), now(), WIB).isEmpty());
    }

    @Test
    public void barisDisusunDariPotonganSejajar() {
        List<ReceiptReader.Piece> pieces = Arrays.asList(
                new ReceiptReader.Piece("2.400.000", 300, 101, 121),
                new ReceiptReader.Piece("TOKO", 10, 0, 20),
                new ReceiptReader.Piece("TOTAL", 10, 100, 120),
                new ReceiptReader.Piece("TUNAI", 10, 130, 150),
                new ReceiptReader.Piece("2.500.000", 300, 131, 151));
        assertEquals(Arrays.asList("TOKO", "TOTAL 2.400.000", "TUNAI 2.500.000"), ReceiptReader.rows(pieces));
    }
}
