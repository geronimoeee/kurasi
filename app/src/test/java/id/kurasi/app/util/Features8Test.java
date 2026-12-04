package id.kurasi.app.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;

import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Care;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Models.Loan;

/** Barcode, riwayat rawat, pemakaian, tabungan, daftar tukar, kerusakan, kalender, dan label lokasi. */
public class Features8Test {
    private static final TimeZone JKT = TimeZone.getTimeZone("Asia/Jakarta");

    private static long at(int y, int m, int d, int h) {
        Calendar c = Calendar.getInstance(JKT);
        c.clear();
        c.set(y, m - 1, d, h, 0, 0);
        return c.getTimeInMillis();
    }

    // ---------------------------------------------------------------- barcode

    @Test
    public void barcodeDirapikanDanUpcJadiEan() {
        assertEquals("9786020332956", Barcodes.normalize(" 978-602-03-3295-6 "));
        assertEquals("0012345678905", Barcodes.normalize("012345678905"));
        assertEquals("0012345678905", Barcodes.normalize("0012345678905"));
        assertEquals("060233295X", Barcodes.normalize("060233295x"));
    }

    @Test
    public void bukanBarcodeJadiKosong() {
        assertEquals("", Barcodes.normalize(null));
        assertEquals("", Barcodes.normalize(""));
        assertEquals("", Barcodes.normalize("12345"));
        assertEquals("", Barcodes.normalize("123456789012345"));
        assertEquals("", Barcodes.normalize("ABC12345"));
        assertEquals("", Barcodes.normalize("12X45678"));
        assertNull(Barcodes.fromScan("https://contoh.id"));
        assertEquals("8992761111111", Barcodes.fromScan("8992761111111"));
    }

    // ---------------------------------------------------------------- riwayat rawat

    @Test
    public void rangkaianTepatWaktuDihitungDariYangTerbaru() {
        long now = at(2026, 12, 10, 9);
        // tiap 7 hari: 10, 4, 28 Nov (jarak 6 dan 6 hari), lalu 10 Nov (jarak 18 hari, putus)
        List<Long> done = Arrays.asList(at(2026, 12, 10, 8), at(2026, 12, 4, 8), at(2026, 11, 28, 8),
                at(2026, 11, 10, 8));
        assertEquals(3, CareDue.streak(done, 7, now, JKT));
        assertEquals(0, CareDue.streak(Collections.emptyList(), 7, now, JKT));
    }

    @Test
    public void rangkaianPutusKalauSekarangTerlambat() {
        List<Long> done = Arrays.asList(at(2026, 12, 1, 8), at(2026, 11, 28, 8));
        assertEquals(2, CareDue.streak(done, 3, at(2026, 12, 4, 20), JKT));
        assertEquals(0, CareDue.streak(done, 3, at(2026, 12, 5, 0), JKT));
    }

    // ---------------------------------------------------------------- pemakaian

    @Test
    public void biayaPerPakai() {
        assertEquals(50_000, Usage.costPerUse(500_000, 10));
        assertEquals(166_667, Usage.costPerUse(500_000, 3));
        assertEquals(0, Usage.costPerUse(0, 3));
        assertEquals(0, Usage.costPerUse(500_000, 0));
    }

    @Test
    public void lamaTidakDipakai() {
        long now = at(2026, 12, 10, 9);
        assertEquals(-1, Usage.idleDays(0, now, JKT));
        assertEquals(0, Usage.idleDays(at(2026, 12, 10, 1), now, JKT));
        assertEquals(1, Usage.idleDays(at(2026, 12, 9, 23), now, JKT));
        assertEquals(40, Usage.idleDays(at(2026, 10, 31, 12), now, JKT));
        assertEquals("belum pernah dicatat", Usage.idleText(-1));
        assertEquals("dipakai hari ini", Usage.idleText(0));
        assertEquals("kemarin", Usage.idleText(1));
        assertEquals("12 hari lalu", Usage.idleText(12));
        assertTrue(Usage.usedToday(at(2026, 12, 10, 1), now, JKT));
        assertFalse(Usage.usedToday(at(2026, 12, 9, 23), now, JKT));
        assertFalse(Usage.usedToday(0, now, JKT));
    }

    // ---------------------------------------------------------------- tabungan

    @Test
    public void tabunganMemakaiTargetLaluHarga() {
        Item it = new Item();
        it.price = 900_000;
        assertEquals(900_000, Savings.goal(it));
        it.targetPrice = 750_000;
        assertEquals(750_000, Savings.goal(it));
        assertEquals(40, Savings.percent(300_000, 750_000));
        assertEquals(100, Savings.percent(800_000, 750_000));
        assertEquals(0, Savings.percent(0, 0));
        assertEquals(100, Savings.percent(10, 0));
        assertEquals(450_000, Savings.remaining(300_000, 750_000));
        assertEquals(0, Savings.remaining(800_000, 750_000));
    }

    // ---------------------------------------------------------------- daftar tukar

    @Test
    public void teksTukarDenganDanTanpaNilai() {
        Item a = new Item();
        a.name = "Kartu Naga";
        a.collectionName = "Kartu";
        a.condition = "MULUS";
        a.value = 150_000;
        Item w = new Item();
        w.name = "Kartu Phoenix";
        String with = TradeText.build(Collections.singletonList(a), Collections.singletonList(w), true);
        assertTrue(with.startsWith("Barang yang bisa aku tukar (1)"));
        assertTrue(with.contains("1. Kartu Naga (Kartu), mulus, nilai sekitar Rp150.000")
                || with.contains("1. Kartu Naga (Kartu), mulus, nilai sekitar Rp 150.000"));
        assertTrue(with.contains("Yang lagi aku cari (1)"));
        assertTrue(with.contains("1. Kartu Phoenix"));
        String without = TradeText.build(Collections.singletonList(a), new ArrayList<>(), false);
        assertFalse(without.contains("Rp"));
        assertFalse(without.contains("Yang lagi aku cari"));
    }

    // ---------------------------------------------------------------- kerusakan

    @Test
    public void kerusakanHanyaMenurunkanKondisi() {
        assertTrue(Damages.worse("BEKAS", "MULUS"));
        assertFalse(Damages.worse("BARU", "MULUS"));
        assertFalse(Damages.worse("MULUS", "MULUS"));
        assertFalse(Damages.worse("RUSAK", "MULUS"));
        assertEquals(Arrays.asList("BAGUS", "BEKAS"), Damages.options("MULUS"));
        assertTrue(Damages.options("BEKAS").isEmpty());
        assertEquals(Arrays.asList("MULUS", "BAGUS", "BEKAS"), Damages.options("BARU"));
    }

    // ---------------------------------------------------------------- kalender

    @Test
    public void kalenderMengumpulkanKejadianSebulan() {
        Item bought = new Item();
        bought.id = 1;
        bought.name = "Lampu";
        bought.status = Models.S_OWNED;
        bought.acquiredAt = at(2026, 12, 3, 10);
        bought.warrantyUntil = at(2026, 12, 20, 0);
        Item sold = new Item();
        sold.id = 2;
        sold.name = "Kamera";
        sold.status = Models.S_SOLD;
        sold.acquiredAt = at(2025, 1, 1, 10);
        sold.soldAt = at(2026, 12, 5, 10);
        Item traded = new Item();
        traded.id = 3;
        traded.name = "Kartu";
        traded.status = Models.S_SOLD;
        traded.tradeWith = "Komik";
        traded.soldAt = at(2026, 12, 6, 10);
        Item wish = new Item();
        wish.status = Models.S_WISHLIST;
        wish.acquiredAt = at(2026, 12, 7, 10);
        Loan open = new Loan();
        open.itemId = 1;
        open.itemName = "Lampu";
        open.borrower = "Budi";
        open.dueAt = at(2026, 12, 15, 12);
        Loan back = new Loan();
        back.dueAt = at(2026, 12, 16, 12);
        back.returnedAt = at(2026, 12, 2, 12);
        Care water = new Care();
        water.itemId = 1;
        water.name = "Siram";
        water.itemName = "Monstera";
        water.everyDays = 10;
        water.lastDone = at(2026, 11, 25, 8);

        List<CalendarEvents.Event> e = CalendarEvents.forMonth(2026, 11, Arrays.asList(bought, sold, traded, wish),
                Arrays.asList(open, back), Collections.singletonList(water), JKT);
        List<CalendarEvents.Kind> kinds = new ArrayList<>();
        List<Integer> days = new ArrayList<>();
        for (CalendarEvents.Event x : e) {
            kinds.add(x.kind);
            days.add(CalendarEvents.dayOfMonth(x.at, JKT));
        }
        assertEquals(Arrays.asList(CalendarEvents.Kind.BUY, CalendarEvents.Kind.CARE, CalendarEvents.Kind.SELL,
                CalendarEvents.Kind.TRADE, CalendarEvents.Kind.CARE, CalendarEvents.Kind.LOAN_DUE,
                CalendarEvents.Kind.WARRANTY, CalendarEvents.Kind.CARE), kinds);
        assertEquals(Arrays.asList(3, 5, 5, 6, 15, 15, 20, 25), days);
        assertEquals("Lampu · Budi", e.get(5).title);
    }

    @Test
    public void jadwalRawatYangTerlambatDilanjutkanKeBulanItu() {
        Care t = new Care();
        t.name = "Lap";
        t.itemName = "Rak";
        t.everyDays = 30;
        t.lastDone = at(2026, 8, 1, 8);
        List<CalendarEvents.Event> e = CalendarEvents.forMonth(2026, 11, new ArrayList<>(), new ArrayList<>(),
                Collections.singletonList(t), JKT);
        assertEquals(1, e.size());
        assertEquals(at(2026, 12, 29, 8), e.get(0).at);
    }

    @Test
    public void jadwalHarianDibatasi() {
        Care t = new Care();
        t.everyDays = 1;
        t.createdAt = at(2026, 1, 1, 8);
        assertEquals(31, CalendarEvents.forMonth(2026, 11, new ArrayList<>(), new ArrayList<>(),
                Collections.singletonList(t), JKT).size());
    }

    // ---------------------------------------------------------------- label lokasi

    @Test
    public void qrLokasiDibacaBalik() {
        assertEquals("kurasi-lokasi:Rak buku atas", QrUtil.locationPayload("  Rak buku atas "));
        assertEquals("Rak buku atas", QrUtil.parseLocation(QrUtil.locationPayload("Rak buku atas")));
        assertNull(QrUtil.parseLocation("kurasi-lokasi:   "));
        assertNull(QrUtil.parseLocation("kurasi:KRT-001"));
        assertNull(QrUtil.parse("kurasi-lokasi:Rak"));
    }
}
