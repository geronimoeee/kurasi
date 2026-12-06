package id.kurasi.app.util;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TimeZone;
import java.util.concurrent.atomic.AtomicReference;

import id.kurasi.app.data.Models.Collection;
import id.kurasi.app.data.Models.Item;

/** Pre-order, kelengkapan, penyusutan, masa tunggu, tidak belanja, sidik foto, label foto, batas isi, pindah HP. */
public class Features10Test {
    private static final long DAY = 24L * 3600 * 1000;
    private static final TimeZone TZ = TimeZone.getTimeZone("Asia/Jakarta");

    private static long at(int y, int m, int d, int h) {
        Calendar c = Calendar.getInstance(TZ);
        c.clear();
        c.set(y, m - 1, d, h, 0, 0);
        return c.getTimeInMillis();
    }

    // ------------------------------------------------------------ kelengkapan

    @Test
    public void kelengkapanDisimpanRapi() {
        String s = Extras.add("", "Dus", true);
        s = Extras.add(s, "nota", false);
        assertEquals("Dus=1;nota=0", s);
        // nama yang sama (beda huruf besar) tidak ditambah dua kali
        assertEquals(s, Extras.add(s, "DUS", false));
        // pemisah di dalam nama dibuang supaya formatnya tidak rusak
        assertEquals("Dus=1;nota=0;Tali a b=1", Extras.add(s, "Tali;a=b", true));
        s = Extras.set(s, "NOTA", true);
        assertEquals("Dus=1;nota=1", s);
        assertEquals("nota=1", Extras.remove(s, "dus"));
        assertEquals("", Extras.add("", "   ", true));
    }

    @Test
    public void kelengkapanTeksRusakTetapTerbaca() {
        List<Extras.Part> p = Extras.parse(" Dus = 1 ;;=1;Nota;Dus=0;Tali=x");
        assertEquals(3, p.size());
        assertEquals("Dus", p.get(0).name);
        assertTrue(p.get(0).have);
        assertEquals("Nota", p.get(1).name);
        assertFalse(p.get(1).have);
        assertFalse(p.get(2).have);
        StringBuilder many = new StringBuilder();
        for (int i = 0; i < 20; i++) many.append("Bagian").append(i).append("=1;");
        assertEquals(Extras.MAX, Extras.parse(many.toString()).size());
        assertEquals(Extras.NAME_MAX, Extras.clean("x".repeat(50)).length());
    }

    @Test
    public void kelengkapanSkorRingkasanIklan() {
        assertEquals(0, Extras.bonus(""));
        assertEquals(Extras.BONUS, Extras.bonus("Dus=1;Nota=1"));
        assertEquals(3, Extras.bonus("Dus=1;Nota=0"));
        assertEquals(0, Extras.bonus("Dus=0;Nota=0"));
        assertArrayEquals(new int[]{1, 3}, Extras.count("Dus=1;Nota=0;Tali=0"));
        assertEquals("", Extras.summary(""));
        assertEquals("Lengkap 2 dari 2", Extras.summary("Dus=1;Nota=1"));
        assertEquals("1 dari 3 ada", Extras.summary("Dus=1;Nota=0;Tali=0"));
        assertEquals("", Extras.adText(""));
        assertEquals("lengkap: dus dan nota", Extras.adText("Dus=1;Nota=1"));
        assertEquals("dus (tanpa nota dan tali)", Extras.adText("Dus=1;Nota=0;Tali=0"));
        assertEquals("barang saja (tanpa dus)", Extras.adText("Dus=0"));
        assertTrue(Extras.suggestions("KAMERA").contains("Tutup lensa"));
        assertTrue(Extras.suggestions(null).contains("Dus"));
    }

    @Test
    public void skorMendapatBonusKelengkapan() {
        long now = System.currentTimeMillis();
        int base = Rarity.score(1_000_000, "baik", now - 400 * DAY);
        assertEquals(Math.min(100, base + 5), Rarity.score(1_000_000, "baik", now - 400 * DAY, 5));
        assertEquals(base, Rarity.score(1_000_000, "baik", now - 400 * DAY, -3));
        // bonus tidak pernah membuat skor lewat 100
        assertEquals(100, Rarity.score(900_000_000, "baik", now - 40 * 365 * DAY, 200));
    }

    @Test
    public void iklanJualMemuatKelengkapan() {
        SaleAd.Input in = new SaleAd.Input();
        in.name = "Kamera";
        in.condition = "baik";
        in.extras = "Dus=1;Charger=0";
        String text = SaleAd.text(in, System.currentTimeMillis());
        assertTrue(text, text.contains("Kelengkapan: dus (tanpa charger)\n"));
        in.extras = "";
        assertFalse(SaleAd.text(in, System.currentTimeMillis()).contains("Kelengkapan"));
    }

    // ------------------------------------------------------------ pre-order

    @Test
    public void preOrderSisaDanTahap() {
        assertEquals(700_000, PreOrder.remaining(1_000_000, 300_000));
        assertEquals(0, PreOrder.remaining(1_000_000, 2_000_000));
        assertEquals(1_000_000, PreOrder.remaining(1_000_000, -5));
        assertTrue(PreOrder.paid(1_000_000, 1_000_000));
        assertFalse(PreOrder.paid(0, 0));
        assertEquals(1_000_000, PreOrder.clampDeposit(1_000_000, 3_000_000));
        assertEquals(500, PreOrder.clampDeposit(0, 500));
        assertEquals(0, PreOrder.clampDeposit(10, -1));
        assertNull(PreOrder.payStage(4));
        assertEquals("3", PreOrder.payStage(3));
        assertEquals("3", PreOrder.payStage(1));
        assertEquals("0", PreOrder.payStage(0));
        assertEquals("late", PreOrder.payStage(-1));
        assertEquals("lunasi besok", PreOrder.payText(1));
        assertEquals("pelunasan lewat 2 hari", PreOrder.payText(-2));
        assertEquals("perkiraan tiba hari ini", PreOrder.arriveText(0));
        // dihitung per tanggal kalender, bukan per 24 jam
        assertEquals(1, PreOrder.daysLeft(at(2026, 12, 6, 1), at(2026, 12, 5, 23), TZ));
    }

    // ------------------------------------------------------------ penyusutan

    @Test
    public void penyusutanPerTahun() {
        long from = at(2025, 1, 1, 12);
        long year = at(2026, 1, 1, 12);
        long v = Depreciation.next(10_000_000, 20, from, year);
        assertEquals(8_000_000, v, 10_000);
        assertEquals(0, v % 1000);
        // belum sebulan: tidak berubah
        assertEquals(-1, Depreciation.next(10_000_000, 20, from, from + 29 * DAY));
        assertEquals(-1, Depreciation.next(10_000_000, 0, from, year));
        assertEquals(-1, Depreciation.next(10_000_000, 100, from, year));
        assertEquals(-1, Depreciation.next(0, 20, from, year));
        assertEquals(-1, Depreciation.next(10_000_000, 20, 0, year));
        // perubahan terlalu kecil setelah dibulatkan ke ribuan dianggap belum berubah
        assertEquals(-1, Depreciation.next(50_000, 5, from, from + 31 * DAY));
        // dua langkah berturut-turut sama dengan satu langkah panjang (selisih pembulatan saja)
        long half = at(2025, 7, 2, 12);
        long twoSteps = Depreciation.next(Depreciation.next(10_000_000, 20, from, half), 20, half, year);
        assertEquals(v, twoSteps, 2_000);
        assertTrue(Depreciation.next(5_000, 30, from, year) < 5_000);
        assertEquals("Tidak menyusut", Depreciation.label(0));
    }

    // ------------------------------------------------------------ masa tunggu

    @Test
    public void masaTungguWishlist() {
        long now = at(2026, 12, 5, 20);
        assertEquals(0, WishWait.until(now, 0));
        long until = WishWait.until(now, 7);
        assertTrue(WishWait.waiting(until, now, TZ));
        assertFalse(WishWait.done(until, now, TZ));
        assertTrue(WishWait.waiting(until, now + 6 * DAY, TZ));
        assertTrue(WishWait.done(until, now + 7 * DAY, TZ));
        assertFalse(WishWait.waiting(0, now, TZ));
        assertFalse(WishWait.done(0, now, TZ));
        assertEquals("", WishWait.text(0, now, TZ));
        assertEquals("masa tunggu selesai", WishWait.text(until, now + 8 * DAY, TZ));
        assertEquals("2 minggu", WishWait.label(14));
        assertEquals("Tanpa tunggu", WishWait.label(0));
    }

    // ------------------------------------------------------------ tidak belanja

    @Test
    public void tantanganTidakBelanja() {
        long now = at(2026, 12, 20, 9);
        assertArrayEquals(new int[]{-1, 0}, NoBuy.streak(new ArrayList<>(), now, TZ));
        List<Long> buys = Arrays.asList(at(2026, 10, 1, 10), at(2026, 11, 15, 22), at(2026, 12, 10, 8),
                at(2027, 1, 5, 8), 0L, null);
        int[] s = NoBuy.streak(buys, now, TZ);
        assertEquals(10, s[0]);
        // 1 Oktober sampai 15 November
        assertEquals(45, s[1]);
        assertArrayEquals(new int[]{0, 0}, NoBuy.streak(Collections.singletonList(now - 3600_000), now, TZ));
        assertEquals(50, NoBuy.progress(15, 30));
        assertEquals(100, NoBuy.progress(45, 30));
        assertEquals(0, NoBuy.progress(10, 0));
        assertEquals("Belanja hari ini", NoBuy.text(0));
        assertEquals("12 hari tanpa belanja", NoBuy.text(12));
    }

    // ------------------------------------------------------------ sidik foto

    private static int[] gradient(int seed, boolean flip) {
        int[] g = new int[PhotoHash.W * PhotoHash.H];
        Random r = new Random(seed);
        for (int i = 0; i < g.length; i++) g[i] = r.nextInt(256);
        if (flip) for (int i = 0; i < g.length; i++) g[i] = 255 - g[i];
        return g;
    }

    @Test
    public void sidikFotoMirip() {
        int[] a = gradient(1, false);
        long ha = PhotoHash.of(a);
        assertEquals(0, PhotoHash.distance(ha, ha));
        // terang sedikit berubah: sidiknya tetap
        int[] brighter = a.clone();
        for (int i = 0; i < brighter.length; i++) brighter[i] = Math.min(255, brighter[i] + 3);
        assertTrue(PhotoHash.similar(ha, PhotoHash.of(brighter)));
        // gambar terbalik terangnya jauh berbeda
        assertFalse(PhotoHash.similar(ha, PhotoHash.of(gradient(1, true))));
        assertFalse(PhotoHash.similar(ha, PhotoHash.of(gradient(99, false))));
        assertEquals(64, PhotoHash.distance(0L, -1L));
        // putih bening dianggap putih
        assertEquals(255, PhotoHash.luma(0x00000000));
        assertEquals(0, PhotoHash.luma(0xFF000000));
        assertEquals(255, PhotoHash.luma(0xFFFFFFFF));
    }

    // ------------------------------------------------------------ label foto

    @Test
    public void labelFotoJadiSaran() {
        PhotoLabels.Suggestion s = PhotoLabels.suggest(Arrays.asList("Shoe", "Sneakers", "Footwear", "Car", "Fun"));
        assertEquals("SNEAKERS", s.template);
        assertEquals(Arrays.asList("sepatu", "otomotif"), s.tags);
        assertEquals("", PhotoLabels.suggest(Arrays.asList("Fun", "Smile")).template);
        assertTrue(PhotoLabels.suggest(new ArrayList<>()).tags.isEmpty());
        assertTrue(PhotoLabels.matches("sports car", "car"));
        assertFalse(PhotoLabels.matches("card", "car"));
        assertFalse(PhotoLabels.matches("carpet", "car"));
        assertTrue(PhotoLabels.matches("books", "book"));
        assertTrue(PhotoLabels.matches("watches", "watch"));
        assertFalse(PhotoLabels.matches("houseplant", "plant"));
        assertEquals("TANAMAN", PhotoLabels.suggest(Collections.singletonList("Houseplant")).template);
        assertEquals("KAMERA", PhotoLabels.suggest(Arrays.asList("Bag", "Camera")).template);
    }

    @Test
    public void koleksiYangCocokDenganFoto() {
        Collection buku = new Collection();
        buku.name = "Rak Komik";
        buku.template = "";
        Collection sepatu = new Collection();
        sepatu.name = "Lemari";
        sepatu.template = "SNEAKERS";
        List<Collection> cols = Arrays.asList(buku, sepatu);
        assertEquals(sepatu, PhotoLabels.collectionFor("SNEAKERS", cols));
        assertEquals(buku, PhotoLabels.collectionFor("BUKU", cols));
        assertNull(PhotoLabels.collectionFor("KAMERA", cols));
        assertNull(PhotoLabels.collectionFor("", cols));
    }

    // ------------------------------------------------------------ batas isi

    private static Item item(long id, long acquired, boolean favorite) {
        Item it = new Item();
        it.id = id;
        it.name = "B" + id;
        it.acquiredAt = acquired;
        it.favorite = favorite;
        return it;
    }

    @Test
    public void batasIsiDanSaranDilepas() {
        assertFalse(Capacity.over(9, 10, 1));
        assertTrue(Capacity.over(10, 10, 1));
        assertFalse(Capacity.over(100, 0, 1));
        assertTrue(Capacity.full(10, 10));
        assertFalse(Capacity.full(3, 0));
        assertEquals("Tanpa batas", Capacity.label(0));

        long now = System.currentTimeMillis();
        List<Item> items = Arrays.asList(item(1, now - 10 * DAY, false), item(2, now - 300 * DAY, false),
                item(3, now - 500 * DAY, true), item(4, now - 50 * DAY, false), item(5, now - 20 * DAY, false));
        Map<Long, long[]> usage = new HashMap<>();
        usage.put(4L, new long[]{3, now - 100 * DAY});
        usage.put(5L, new long[]{9, now - DAY});
        List<Item> least = Capacity.leastUsed(items, usage, 10);
        // belum pernah dipakai (terlama dulu), lalu terlama tidak dipakai, favorit paling akhir
        List<Long> ids = new ArrayList<>();
        for (Item it : least) ids.add(it.id);
        assertEquals(Arrays.asList(2L, 1L, 4L, 5L, 3L), ids);
        assertEquals(2, Capacity.leastUsed(items, usage, 2).size());
        assertEquals(0, Capacity.leastUsed(items, null, -1).size());
    }

    // ------------------------------------------------------------ pewarisan

    @Test
    public void pewarisanDikelompokkan() {
        Item a = item(1, 0, false), b = item(2, 0, false), c = item(3, 0, false), d = item(4, 0, false);
        a.heir = "Adik";
        b.heir = " adik ";
        c.heir = "Ibu";
        a.value = 100;
        b.value = 50;
        Map<String, List<Item>> g = Heirs.group(Arrays.asList(c, a, b, d));
        assertEquals(Arrays.asList("Adik", "Ibu", ""), new ArrayList<>(g.keySet()));
        assertEquals(2, g.get("Adik").size());
        assertEquals(150, Heirs.value(g.get("Adik")));
        assertEquals(Collections.singletonList(d), g.get(""));
    }

    // ------------------------------------------------------------ pindah HP

    @Test
    public void tiketQrBolakBalik() {
        byte[] key = Transfer.newKey();
        Transfer.Ticket t = new Transfer.Ticket("192.168.1.20", 41234, key);
        Transfer.Ticket back = Transfer.Ticket.parse(t.encode());
        assertNotNull(back);
        assertEquals("192.168.1.20", back.host);
        assertEquals(41234, back.port);
        assertArrayEquals(key, back.key);
        assertNull(Transfer.Ticket.parse(null));
        assertNull(Transfer.Ticket.parse("kurasi-pindah:2:192.168.1.20:41234:" + Transfer.hex(key)));
        assertNull(Transfer.Ticket.parse("kurasi-pindah:1:192.168.1.20:0:" + Transfer.hex(key)));
        assertNull(Transfer.Ticket.parse("kurasi-pindah:1:evil.example:80:" + Transfer.hex(key)));
        assertNull(Transfer.Ticket.parse("kurasi-pindah:1:192.168.1.20:41234:zz"));
        assertNull(Transfer.Ticket.parse("kurasi-pindah:1:192.168.1.20:41234:abcd"));
        assertNull(Transfer.Ticket.parse("KRS-001"));
        assertArrayEquals(new byte[]{0, 15, -1}, Transfer.unhex("000fff"));
        assertNull(Transfer.unhex("0g"));
        assertEquals("1 KB", Transfer.size(10));
    }

    /** Jalankan server di thread lain, kembalikan hasil serve lewat [result]. */
    private static Thread serveAsync(Transfer.Server server, byte[] payload, AtomicReference<Object> result) {
        Thread th = new Thread(() -> {
            try {
                result.set(server.serve(out -> {
                    out.write(payload);
                    out.close();
                }, 15_000, null));
            } catch (Exception e) {
                result.set(e);
            }
        });
        th.start();
        return th;
    }

    @Test
    public void pindahHpLewatJaringanLokal() throws Exception {
        byte[] payload = new byte[300_000];
        new Random(7).nextBytes(payload);
        byte[] key = Transfer.newKey();
        try (Transfer.Server server = new Transfer.Server(key)) {
            AtomicReference<Object> result = new AtomicReference<>();
            Thread th = serveAsync(server, payload, result);
            ByteArrayOutputStream got = new ByteArrayOutputStream();
            List<Long> progress = new ArrayList<>();
            long n = Transfer.receive(new Transfer.Ticket("127.0.0.1", server.port(), key), got, progress::add, 5000);
            th.join(10_000);
            assertEquals(payload.length, n);
            assertArrayEquals(payload, got.toByteArray());
            assertEquals(Boolean.TRUE, result.get());
            assertEquals(Long.valueOf(payload.length), progress.get(progress.size() - 1));
        }
    }

    @Test
    public void pindahHpIsiKosong() throws Exception {
        byte[] key = Transfer.newKey();
        try (Transfer.Server server = new Transfer.Server(key)) {
            AtomicReference<Object> result = new AtomicReference<>();
            Thread th = serveAsync(server, new byte[0], result);
            ByteArrayOutputStream got = new ByteArrayOutputStream();
            assertEquals(0, Transfer.receive(new Transfer.Ticket("127.0.0.1", server.port(), key), got, null, 5000));
            th.join(10_000);
            assertEquals(Boolean.TRUE, result.get());
        }
    }

    @Test
    public void pindahHpKunciSalahDitolak() throws Exception {
        byte[] key = Transfer.newKey();
        try (Transfer.Server server = new Transfer.Server(key)) {
            AtomicReference<Object> result = new AtomicReference<>();
            Thread th = serveAsync(server, "rahasia".getBytes(), result);
            try {
                Transfer.receive(new Transfer.Ticket("127.0.0.1", server.port(), Transfer.newKey()),
                        new ByteArrayOutputStream(), null, 5000);
                fail("kunci salah harus ditolak");
            } catch (IOException expected) {
                // ditolak
            }
            // penyusup ditolak, HP baru yang benar tetap bisa menyambung sesudahnya
            ByteArrayOutputStream got = new ByteArrayOutputStream();
            Transfer.receive(new Transfer.Ticket("127.0.0.1", server.port(), key), got, null, 5000);
            th.join(10_000);
            assertEquals("rahasia", got.toString());
            assertEquals(Boolean.TRUE, result.get());
        }
    }

    /**
     * Perantara yang meneruskan sambungan dan mengubah satu byte di arus balik setelah [skip] byte.
     * Penerima harus menolak isinya, bukan menulis data rusak.
     */
    @Test
    public void pindahHpDataDiubahDitolak() throws Exception {
        byte[] payload = new byte[100_000];
        new Random(3).nextBytes(payload);
        byte[] key = Transfer.newKey();
        try (Transfer.Server server = new Transfer.Server(key);
             ServerSocket relay = new ServerSocket()) {
            relay.bind(new InetSocketAddress("127.0.0.1", 0));
            AtomicReference<Object> result = new AtomicReference<>();
            serveAsync(server, payload, result);
            Thread mitm = new Thread(() -> {
                try (Socket in = relay.accept(); Socket out = new Socket("127.0.0.1", server.port())) {
                    Thread up = pipe(in.getInputStream(), out.getOutputStream(), -1);
                    pipe(out.getInputStream(), in.getOutputStream(), 5000).join();
                    up.join(1000);
                } catch (Exception ignored) {
                    // sambungan ditutup salah satu pihak
                }
            });
            mitm.start();
            try {
                Transfer.receive(new Transfer.Ticket("127.0.0.1", relay.getLocalPort(), key),
                        new ByteArrayOutputStream(), null, 5000);
                fail("data yang diubah harus ditolak");
            } catch (IOException expected) {
                assertTrue(expected.getMessage(), expected.getMessage().contains("rusak"));
            }
            server.close();
        }
    }

    /** Salin arus; byte ke-[flipAt] dibalik bitnya (-1 = tidak ada). */
    private static Thread pipe(InputStream in, OutputStream out, int flipAt) {
        Thread t = new Thread(() -> {
            byte[] buf = new byte[4096];
            long pos = 0;
            try {
                int n;
                while ((n = in.read(buf)) > 0) {
                    if (flipAt >= pos && flipAt < pos + n) buf[(int) (flipAt - pos)] ^= 1;
                    pos += n;
                    out.write(buf, 0, n);
                    out.flush();
                }
            } catch (IOException ignored) {
                // selesai
            }
            try {
                out.close();
            } catch (IOException ignored) {
            }
        });
        t.start();
        return t;
    }

    /** Potongan terakhir yang dibuang perantara membuat penerima tahu isinya belum utuh. */
    @Test
    public void pindahHpTerpotongDitolak() throws Exception {
        byte[] key = Transfer.newKey();
        try (Transfer.Server server = new Transfer.Server(key);
             ServerSocket relay = new ServerSocket()) {
            relay.bind(new InetSocketAddress("127.0.0.1", 0));
            AtomicReference<Object> result = new AtomicReference<>();
            byte[] payload = new byte[200_000];
            serveAsync(server, payload, result);
            Thread mitm = new Thread(() -> {
                try (Socket in = relay.accept(); Socket out = new Socket("127.0.0.1", server.port())) {
                    pipe(in.getInputStream(), out.getOutputStream(), -1);
                    // teruskan hanya 100 KB pertama, lalu putus
                    DataInputStream from = new DataInputStream(out.getInputStream());
                    DataOutputStream to = new DataOutputStream(in.getOutputStream());
                    byte[] buf = new byte[100_000];
                    from.readFully(buf);
                    to.write(buf);
                    to.flush();
                } catch (Exception ignored) {
                    // putus
                }
            });
            mitm.start();
            try {
                Transfer.receive(new Transfer.Ticket("127.0.0.1", relay.getLocalPort(), key),
                        new ByteArrayOutputStream(), null, 5000);
                fail("isi yang terpotong harus ditolak");
            } catch (IOException expected) {
                // ditolak
            }
            mitm.join(5000);
            server.close();
        }
    }
}
