package id.kurasi.app.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;

import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Borrowed;
import id.kurasi.app.data.Models.Collection;
import id.kurasi.app.data.Models.FieldDef;
import id.kurasi.app.data.Models.Item;

/** Tag, kedaluwarsa, sinyal jual, batas belanja, impor CSV, hadiah, dan kalender versi 9. */
public class Features9Test {
    private static final TimeZone JKT = TimeZone.getTimeZone("Asia/Jakarta");

    private static long at(int y, int m, int d, int h) {
        Calendar c = Calendar.getInstance(JKT);
        c.clear();
        c.set(y, m - 1, d, h, 0, 0);
        return c.getTimeInMillis();
    }

    // ---------------------------------------------------------------- tag

    @Test
    public void tagDirapikanTanpaKembar() {
        assertEquals("langka, edisi terbatas", Tags.normalize(" #Langka,  Edisi   Terbatas ,langka,, "));
        assertEquals("", Tags.normalize(null));
        assertEquals(Arrays.asList("a", "b"), Tags.list("a;b\na"));
        assertTrue(Tags.has("langka, mau dijual", "#Mau Dijual"));
        assertFalse(Tags.has("langka", ""));
        assertEquals("langka, baru", Tags.add("langka", "BARU"));
        assertEquals("langka", Tags.add("langka", "Langka"));
        assertEquals("#langka  #mau dijual", Tags.display("langka, mau dijual"));
    }

    @Test
    public void tagDibatasiJumlahDanPanjangnya() {
        StringBuilder many = new StringBuilder();
        for (int i = 0; i < 20; i++) many.append("t").append(i).append(',');
        assertEquals(Tags.MAX_TAGS, Tags.list(many.toString()).size());
        assertEquals(Tags.MAX_LENGTH, Tags.clean("abcdefghijklmnopqrstuvwxyz0123").length());
    }

    @Test
    public void saringanTagDiBinder() {
        Item it = new Item();
        it.tags = "langka, edisi terbatas";
        ItemFilter f = new ItemFilter();
        assertFalse(f.active());
        f.tag = "langka";
        assertTrue(f.active());
        assertTrue(f.matches(it, 0));
        f.tag = "mau dijual";
        assertFalse(f.matches(it, 0));
        f.clear();
        assertEquals("", f.tag);
    }

    @Test
    public void koleksiPintarMenyimpanTagDanMembacaVersiLama() {
        SmartFilter f = new SmartFilter();
        f.advanced.tag = "langka";
        f.query = "a|b";
        SmartFilter back = SmartFilter.decode(f.encode());
        assertEquals("langka", back.advanced.tag);
        assertEquals("a|b", back.query);
        assertTrue(f.encode().startsWith("2|"));
        // teks versi 1 (sebelum ada tag) tetap terbaca
        SmartFilter old = SmartFilter.decode("1|3|0|1|2|MULUS|0|0|1|0|kamera");
        assertEquals(3, old.collection);
        assertEquals("MULUS", old.advanced.condition);
        assertTrue(old.advanced.withPhoto);
        assertEquals("", old.advanced.tag);
        assertEquals("kamera", old.query);
    }

    // ---------------------------------------------------------------- kedaluwarsa

    @Test
    public void kedaluwarsaDihitungPerTanggal() {
        long now = at(2026, 12, 5, 21);
        assertEquals(0, Expiry.daysLeft(at(2026, 12, 5, 8), now, JKT));
        assertEquals(1, Expiry.daysLeft(at(2026, 12, 6, 1), now, JKT));
        assertEquals(-3, Expiry.daysLeft(at(2026, 12, 2, 12), now, JKT));
        assertEquals("kedaluwarsa hari ini", Expiry.text(0));
        assertEquals("besok", Expiry.text(1));
        assertEquals("10 hari lagi", Expiry.text(10));
        assertEquals("sudah lewat 3 hari", Expiry.text(-3));
        assertEquals("0", Expiry.stage(-2));
        assertEquals("0", Expiry.stage(0));
        assertEquals("7", Expiry.stage(7));
        assertEquals("30", Expiry.stage(8));
        assertEquals("30", Expiry.stage(30));
        assertEquals(null, Expiry.stage(31));
    }

    // ---------------------------------------------------------------- sinyal jual

    @Test
    public void sinyalJualMemakaiAmbangPersen() {
        assertTrue(SellSignal.hit(1_000_000, 1_500_000, 50));
        assertFalse(SellSignal.hit(1_000_000, 1_499_999, 50));
        assertFalse(SellSignal.hit(1_000_000, 3_000_000, 0));
        assertFalse(SellSignal.hit(0, 3_000_000, 50));
        assertTrue(SellSignal.hit(300, 900, 200));
        assertEquals(50, SellSignal.gainPct(1_000_000, 1_500_000));
        assertEquals(-20, SellSignal.gainPct(1_000_000, 800_000));
        assertEquals(0, SellSignal.gainPct(0, 800_000));
        assertEquals("Mati", SellSignal.label(0));
        assertEquals("Naik 100%", SellSignal.label(100));
    }

    // ---------------------------------------------------------------- batas belanja

    @Test
    public void tambahanBelanjaBulanIni() {
        long now = at(2026, 12, 20, 10);
        Item fresh = new Item();
        fresh.price = 400_000;
        fresh.acquiredAt = at(2026, 12, 3, 12);
        assertEquals(400_000, Budget.added(null, fresh, now, JKT));
        Item before = new Item();
        before.price = 300_000;
        before.acquiredAt = at(2026, 12, 3, 12);
        assertEquals(100_000, Budget.added(before, fresh, now, JKT));
        // dibeli bulan lalu: tidak mengubah belanja bulan ini
        Item old = new Item();
        old.price = 900_000;
        old.acquiredAt = at(2026, 11, 30, 12);
        assertEquals(0, Budget.added(null, old, now, JKT));
        Item wish = new Item();
        wish.status = Models.S_WISHLIST;
        wish.price = 900_000;
        wish.acquiredAt = now;
        assertEquals(0, Budget.added(null, wish, now, JKT));
        // wishlist dibeli bulan ini: harganya ikut dihitung
        Item bought = new Item();
        bought.price = 900_000;
        bought.acquiredAt = now;
        assertEquals(900_000, Budget.added(wish, bought, now, JKT));
    }

    @Test
    public void melewatiBatas() {
        assertTrue(Budget.over(800_000, 1_000_000, 300_000));
        assertFalse(Budget.over(800_000, 1_000_000, 200_000));
        assertFalse(Budget.over(800_000, 0, 300_000));
        assertFalse(Budget.over(1_200_000, 1_000_000, 0));
        assertFalse(Budget.over(1_200_000, 1_000_000, -50_000));
        assertTrue(Budget.over(1_200_000, 1_000_000, 1));
    }

    // ---------------------------------------------------------------- impor CSV

    @Test
    public void csvDenganKutipKomaDanBarisBaru() {
        List<List<String>> rows = CsvImport.parse("\uFEFFnama,catatan\r\n\"Kamera, Canon\",\"kata \"\"bagus\"\"\nbaris dua\"\r\nLensa,\n");
        assertEquals(3, rows.size());
        assertEquals(Arrays.asList("Kamera, Canon", "kata \"bagus\"\nbaris dua"), rows.get(1));
        assertEquals(Arrays.asList("Lensa", ""), rows.get(2));
    }

    @Test
    public void csvTitikKomaDariExcelIndonesia() {
        CsvImport.Result res = CsvImport.read("Nama;Harga Beli;Tanggal Beli;Kondisi\nVinyl;Rp 1.250.000,00;5/12/2026;mulus\n"
                + ";200000;;\n\n", JKT);
        assertTrue(res.hasName);
        assertEquals(1, res.rows.size());
        assertEquals(1, res.skipped);
        CsvImport.Row r = res.rows.get(0);
        assertEquals("Vinyl", r.name);
        assertEquals(1_250_000, r.price);
        assertEquals(at(2026, 12, 5, 12), r.acquiredAt);
        assertEquals("MULUS", r.condition);
        assertEquals(2, r.line);
    }

    @Test
    public void csvTanpaKolomNama() {
        CsvImport.Result res = CsvImport.read("harga,kondisi\n100,baru\n", JKT);
        assertFalse(res.hasName);
        assertTrue(res.rows.isEmpty());
        assertTrue(CsvImport.read("", JKT).rows.isEmpty());
    }

    @Test
    public void tanggalDanUangDariBerbagaiBentuk() {
        assertEquals(at(2026, 8, 17, 12), CsvImport.date("2026-08-17", JKT));
        assertEquals(at(2026, 8, 17, 12), CsvImport.date("17 Agu 2026", JKT));
        assertEquals(at(2026, 8, 17, 12), CsvImport.date("17 Agustus 2026", JKT));
        assertEquals(at(2026, 5, 1, 12), CsvImport.date("1 May 2026", JKT));
        assertEquals(at(2026, 12, 25, 12), CsvImport.date("25-12-2026", JKT));
        assertEquals(0, CsvImport.date("31/02/2026", JKT));
        assertEquals(0, CsvImport.date("kemarin", JKT));
        assertEquals(0, CsvImport.date("13/13/2026", JKT));
        assertEquals(1_500_000, CsvImport.money("Rp 1.500.000"));
        assertEquals(1_500_000, CsvImport.money("1500000.5"));
        assertEquals(1_500, CsvImport.money("1.500"));
        assertEquals(Models.S_SOLD, CsvImport.status("Terjual"));
        assertEquals(Models.S_WISHLIST, CsvImport.status("incaran"));
        assertEquals(Models.S_OWNED, CsvImport.status("???"));
        assertEquals("", CsvImport.condition("lumayan"));
        assertTrue(CsvImport.yes("Ya"));
        assertFalse(CsvImport.yes("tidak"));
    }

    @Test
    public void hasilEksporKurasiBisaDiimporLagi() {
        String csv = "\uFEFFkode,koleksi,nama,status,kondisi,harga_beli,nilai_sekarang,harga_jual,tanggal_jual,"
                + "tanggal_beli,skor,tier,detail,catatan,lokasi_simpan,ditukar_dengan,teman_tukar,barcode,siap_tukar,"
                + "tabungan,tag,kedaluwarsa,hadiah_dari,acara_hadiah\n"
                + "\"KAM-001\",\"Kamera\",\"Canon AE-1\",\"OWNED\",\"BAGUS\",\"3100000\",\"3500000\",\"\",\"\","
                + "\"10 Apr 2026\",\"80\",\"EPIC\",\"Merek=Canon; Tahun=10 Apr 1981\",\"catatan\",\"Rak\",\"\",\"\","
                + "\"9786020332956\",\"ya\",\"\",\"langka, film\",\"1 Jan 2027\",\"Ayah\",\"Wisuda\"\n";
        CsvImport.Result res = CsvImport.read(csv, JKT);
        assertEquals(1, res.rows.size());
        CsvImport.Row r = res.rows.get(0);
        assertEquals("Kamera", r.collection);
        assertEquals(3_500_000, r.value);
        assertEquals("Rak", r.location);
        assertEquals("9786020332956", r.barcode);
        assertTrue(r.tradeable);
        assertEquals("langka, film", r.tags);
        assertEquals(at(2027, 1, 1, 12), r.expiresAt);
        assertEquals("Ayah", r.giftFrom);
        assertEquals("Canon", r.details.get("Merek"));

        Collection col = new Collection();
        col.id = 7;
        FieldDef brand = new FieldDef();
        brand.id = 70;
        brand.name = "merek";
        brand.type = Models.T_TEXT;
        FieldDef year = new FieldDef();
        year.id = 71;
        year.name = "Tahun";
        year.type = Models.T_DATE;
        col.fields = new ArrayList<>(Arrays.asList(brand, year));
        Item it = CsvImport.toItem(r, col);
        assertEquals(7, it.collectionId);
        assertEquals("BAGUS", it.condition);
        assertEquals("Canon", it.values.get(70L));
        assertTrue(it.values.containsKey(71L));
        assertEquals("Wisuda", it.giftNote);
        assertTrue(it.giftThanked);
    }

    @Test
    public void barisWishlistTidakMembawaTanggalBeli() {
        CsvImport.Result res = CsvImport.read("nama,status,tanggal_beli,target\nLensa,wishlist,1/1/2026,500000\n", JKT);
        Collection col = new Collection();
        col.id = 1;
        Item it = CsvImport.toItem(res.rows.get(0), col);
        assertEquals(Models.S_WISHLIST, it.status);
        assertEquals(0, it.acquiredAt);
        assertEquals(500_000, it.targetPrice);
        assertEquals("BARU", it.condition);
    }

    // ---------------------------------------------------------------- hadiah

    @Test
    public void pesanTerimaKasih() {
        assertEquals("Makasih banyak Kakak buat Polaroid Now-nya untuk ulang tahun. Aku suka banget, sekarang sudah "
                + "masuk koleksiku dan aku simpan baik-baik.", GiftText.thanks("Kakak", "Polaroid Now", "Ulang tahun"));
        assertTrue(GiftText.thanks("", "", "").startsWith("Makasih banyak buat hadiahnya."));
    }

    // ---------------------------------------------------------------- kalender

    @Test
    public void kalenderMemuatKedaluwarsaDanBarangTeman() {
        Item film = new Item();
        film.id = 5;
        film.name = "Roll film";
        film.status = Models.S_OWNED;
        film.expiresAt = at(2026, 12, 9, 12);
        Item sold = new Item();
        sold.status = Models.S_SOLD;
        sold.expiresAt = at(2026, 12, 10, 12);
        Borrowed b = new Borrowed();
        b.name = "Buku";
        b.owner = "Rina";
        b.dueAt = at(2026, 12, 12, 12);
        Borrowed back = new Borrowed();
        back.dueAt = at(2026, 12, 13, 12);
        back.returnedAt = at(2026, 12, 1, 12);
        List<CalendarEvents.Event> e = CalendarEvents.forMonth(2026, 11, Arrays.asList(film, sold),
                new ArrayList<>(), new ArrayList<>(), Arrays.asList(b, back), JKT);
        assertEquals(2, e.size());
        assertEquals(CalendarEvents.Kind.EXPIRY, e.get(0).kind);
        assertEquals(5, e.get(0).itemId);
        assertEquals(CalendarEvents.Kind.BORROW_DUE, e.get(1).kind);
        assertEquals("Buku · Rina", e.get(1).title);
        assertEquals("Kembalikan", CalendarEvents.label(CalendarEvents.Kind.BORROW_DUE));
        assertEquals(Collections.emptyList(), CalendarEvents.forMonth(2026, 10, Arrays.asList(film, sold),
                new ArrayList<>(), new ArrayList<>(), Arrays.asList(b, back), JKT));
    }
}
