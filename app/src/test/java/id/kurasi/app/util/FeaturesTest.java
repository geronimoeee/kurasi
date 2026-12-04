package id.kurasi.app.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Care;
import id.kurasi.app.data.Models.Item;

/** Jadwal perawatan, kirim kartu lewat QR, tebak harga, katalog jual, jarak waktu, dan bingkai kartu. */
public class FeaturesTest {
    private static final long DAY = 24L * 3600 * 1000;
    private static final TimeZone JKT = TimeZone.getTimeZone("Asia/Jakarta");

    private static long at(int y, int m, int d, int h) {
        Calendar c = Calendar.getInstance(JKT);
        c.clear();
        c.set(y, m - 1, d, h, 0, 0);
        return c.getTimeInMillis();
    }

    private static Care care(long created, long last, int every) {
        Care t = new Care();
        t.createdAt = created;
        t.lastDone = last;
        t.everyDays = every;
        return t;
    }

    // ---------------------------------------------------------------- perawatan

    @Test
    public void jatuhTempoDihitungDariPerawatanTerakhir() {
        long made = at(2026, 12, 1, 9);
        assertEquals(made + 3 * DAY, CareDue.dueAt(care(made, 0, 3)));
        long done = at(2026, 12, 3, 20);
        assertEquals(done + 7 * DAY, CareDue.dueAt(care(made, done, 7)));
    }

    @Test
    public void sisaHariMemakaiHariKalender() {
        // jatuh tempo jam 08.00 besok tetap "besok" walau sekarang sudah jam 23.00
        assertEquals(1, CareDue.daysLeft(at(2026, 12, 5, 8), at(2026, 12, 4, 23), JKT));
        assertEquals(0, CareDue.daysLeft(at(2026, 12, 4, 23), at(2026, 12, 4, 1), JKT));
        assertEquals(-2, CareDue.daysLeft(at(2026, 12, 2, 10), at(2026, 12, 4, 9), JKT));
    }

    @Test
    public void jadwalSudahWaktunyaMulaiHariJatuhTempo() {
        long made = at(2026, 12, 1, 9);
        Care t = care(made, 0, 3);
        assertFalse(CareDue.isDue(t, at(2026, 12, 3, 23), JKT));
        assertTrue(CareDue.isDue(t, at(2026, 12, 4, 0), JKT));
        assertTrue(CareDue.isDue(t, at(2026, 12, 10, 12), JKT));
    }

    @Test
    public void sudahDirawatHariIniTidakDihitungDuaKali() {
        long made = at(2026, 12, 1, 9);
        assertFalse(CareDue.doneToday(care(made, 0, 7), at(2026, 12, 4, 10), JKT));
        Care t = care(made, at(2026, 12, 4, 8), 7);
        assertTrue(CareDue.doneToday(t, at(2026, 12, 4, 23), JKT));
        assertFalse(CareDue.doneToday(t, at(2026, 12, 5, 0), JKT));
    }

    @Test
    public void tulisanJadwalPerawatan() {
        assertEquals("hari ini", CareDue.when(0));
        assertEquals("besok", CareDue.when(1));
        assertEquals("4 hari lagi", CareDue.when(4));
        assertEquals("terlambat 2 hari", CareDue.when(-2));
        assertEquals("tiap hari", CareDue.every(1));
        assertEquals("tiap bulan", CareDue.every(30));
        assertEquals("tiap 10 hari", CareDue.every(10));
        for (int d : CareDue.PRESETS) assertFalse(CareDue.every(d).isEmpty());
    }

    @Test
    public void jadwalTerdekatDiDepan() {
        long made = at(2026, 12, 1, 9);
        Care later = care(made, 0, 30), soon = care(made, 0, 1), mid = care(made, 0, 7);
        List<Care> sorted = CareDue.byDue(Arrays.asList(later, soon, mid));
        assertEquals(Arrays.asList(soon, mid, later), sorted);
    }

    @Test
    public void saranPerawatanMengikutiKoleksi() {
        assertEquals("Siram", CareDue.suggestions("Tanaman Hias")[0]);
        assertEquals("Cuci", CareDue.suggestions("Sepatu")[0]);
        assertTrue(CareDue.suggestions(null).length > 0);
    }

    // ---------------------------------------------------------------- kirim kartu lewat QR

    @Test
    public void kartuQrBisaDibacaBalik() {
        CardCode.Card c = new CardCode.Card();
        c.name = "Nikon FM2";
        c.collection = "Kamera";
        c.condition = "MULUS";
        c.value = 3_500_000;
        c.from = "Kaka";
        c.details.add(new String[]{"Lensa", "50mm f/1.8"});
        c.details.add(new String[]{"Tahun", "1984"});
        String text = CardCode.text(c);
        assertTrue(text.startsWith(CardCode.HEADER));

        CardCode.Card back = CardCode.parse(text);
        assertEquals("Nikon FM2", back.name);
        assertEquals("Kamera", back.collection);
        assertEquals("MULUS", back.condition);
        assertEquals(3_500_000, back.value);
        assertEquals("Kaka", back.from);
        assertEquals(2, back.details.size());
        assertEquals("Lensa", back.details.get(0)[0]);
        assertEquals("50mm f/1.8", back.details.get(0)[1]);
    }

    @Test
    public void kartuQrTanpaNilaiDanBarisDirapikan() {
        CardCode.Card c = new CardCode.Card();
        c.name = "Monstera\nVariegata";
        c.details.add(new String[]{"Catatan", ""});
        String text = CardCode.text(c);
        assertFalse(text.contains("Nilai"));
        assertFalse(text.contains("Catatan"));
        CardCode.Card back = CardCode.parse(text);
        assertEquals("Monstera Variegata", back.name);
        assertEquals(0, back.value);
        assertEquals("", back.from);
    }

    @Test
    public void bukanKartuKurasiDitolak() {
        assertNull(CardCode.parse(null));
        assertNull(CardCode.parse("kurasi:KRS-0001"));
        assertNull(CardCode.parse("https://contoh.id"));
        assertNull(CardCode.parse(CardCode.HEADER + "\nKoleksi: Buku"));
    }

    @Test
    public void rincianKartuQrDibatasi() {
        CardCode.Card c = new CardCode.Card();
        c.name = "Buku";
        for (int i = 0; i < 10; i++) c.details.add(new String[]{"K" + i, "isi " + i});
        assertEquals(CardCode.MAX_DETAILS, CardCode.parse(CardCode.text(c)).details.size());
        c.name = new String(new char[200]).replace('\0', 'a');
        assertEquals(CardCode.MAX_TEXT, CardCode.parse(CardCode.text(c)).name.length());
    }

    // ---------------------------------------------------------------- tebak harga

    @Test
    public void poinTebakHarga() {
        assertEquals(100, PriceGuess.points(1_000_000, 1_000_000));
        assertEquals(90, PriceGuess.points(900_000, 1_000_000));
        assertEquals(50, PriceGuess.points(1_500_000, 1_000_000));
        assertEquals(0, PriceGuess.points(3_000_000, 1_000_000));
        assertEquals(0, PriceGuess.points(0, 1_000_000));
        assertEquals(0, PriceGuess.points(500, 0));
    }

    @Test
    public void tulisanHasilTebakan() {
        assertEquals("Tepat sekali!", PriceGuess.verdict(100));
        assertEquals("Lumayan dekat", PriceGuess.verdict(70));
        assertEquals("Meleset jauh", PriceGuess.verdict(0));
    }

    @Test
    public void kartuTebakHargaHanyaYangBernilai() {
        List<Item> items = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            Item it = new Item();
            it.id = i + 1;
            it.value = i % 3 == 0 ? 0 : 100_000L * i;
            items.add(it);
        }
        List<Item> deck = PriceGuess.deck(items, 7);
        assertEquals(PriceGuess.ROUNDS, deck.size());
        for (Item it : deck) assertTrue(it.value > 0);
        // acakan yang sama menghasilkan urutan yang sama
        assertEquals(deck, PriceGuess.deck(items, 7));
        assertEquals(1, PriceGuess.deck(items.subList(0, 2), 1).size());
    }

    // ---------------------------------------------------------------- katalog jual

    @Test
    public void teksKatalogDenganTotal() {
        List<SaleList.Entry> list = Arrays.asList(
                new SaleList.Entry("Nikon FM2", "MULUS", 3_500_000),
                new SaleList.Entry("Lensa 50mm", "BAGUS", 1_200_000));
        String t = SaleList.text("Kamera dijual", list, true);
        assertTrue(t.startsWith("Kamera dijual"));
        assertTrue(t.contains("1. Nikon FM2 (Mulus) - " + Fmt.rp(3_500_000)));
        assertTrue(t.contains("2. Lensa 50mm (Bagus) - " + Fmt.rp(1_200_000)));
        assertTrue(t.contains("Total semua: " + Fmt.rp(4_700_000)));
        assertTrue(t.contains("nego"));
    }

    @Test
    public void katalogTanpaHargaTidakMenulisTotal() {
        List<SaleList.Entry> list = Arrays.asList(
                new SaleList.Entry("Komik", "", 0),
                new SaleList.Entry("Novel", "BEKAS", 50_000));
        String t = SaleList.text("", list, false);
        assertTrue(t.startsWith("DIJUAL"));
        assertTrue(t.contains("1. Komik - tanya harga"));
        assertFalse(t.contains("Total"));
        assertTrue(t.contains("Harga pas."));
    }

    // ---------------------------------------------------------------- jarak waktu dan bingkai

    @Test
    public void jarakWaktuMudahDibaca() {
        assertEquals("hari yang sama", Span.days(0));
        assertEquals("12 hari", Span.days(12));
        assertEquals("3 bulan", Span.days(92));
        assertEquals("1 tahun", Span.days(365));
        assertEquals("1 tahun 2 bulan", Span.days(426));
    }

    @Test
    public void bingkaiTakDikenalJadiStandar() {
        assertEquals(Frames.HOLO, Frames.normalize("HOLO"));
        assertEquals(Frames.STANDARD, Frames.normalize("NEON"));
        assertEquals(Frames.STANDARD, Frames.normalize(null));
        assertEquals(3, Frames.indexOf(Frames.POLAROID));
        assertEquals(0, Frames.indexOf("?"));
        assertEquals(Frames.KEYS.length, Frames.LABELS.length);
        assertEquals(Frames.KEYS.length, Frames.HINTS.length);
    }

    // ---------------------------------------------------------------- catatan tukar

    @Test
    public void barangDitukarMasukLinimasaDanTidakDihitungUntung() {
        Item it = new Item();
        it.status = Models.S_SOLD;
        it.price = 1_000_000;
        it.acquiredAt = at(2025, 1, 1, 9);
        it.soldAt = at(2026, 12, 1, 9);
        it.tradeWith = "Lensa 35mm";
        it.tradeFrom = "Budi";
        assertTrue(it.traded());
        List<Timeline.Event> events = Timeline.of(it, new ArrayList<>(), new ArrayList<>(), at(2026, 12, 4, 9));
        assertEquals(Timeline.Kind.TRADE, events.get(0).kind);
        assertEquals("Lensa 35mm dari Budi", events.get(0).who);

        Sales.Summary s = Sales.summary(Arrays.asList(it), 6, at(2026, 12, 4, 9));
        assertEquals(1, s.sold.size());
        assertEquals(1, s.traded);
        assertEquals(0, s.priced);
        assertEquals(0, s.profit);

        it.status = Models.S_OWNED;
        assertFalse(it.traded());
    }
}
