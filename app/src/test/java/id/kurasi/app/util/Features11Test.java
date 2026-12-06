package id.kurasi.app.util;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Cost;
import id.kurasi.app.data.Models.Item;

/** Biaya perawatan, cadangan terkunci, dan isi seri untuk kartu bayangan. */
public class Features11Test {

    // ------------------------------------------------------------------ biaya perawatan

    private static Cost cost(long amount) {
        Cost c = new Cost();
        c.amount = amount;
        return c;
    }

    @Test
    public void costTotalIgnoresNegativeAndNull() {
        assertEquals(0, Costs.total(null));
        assertEquals(150_000, Costs.total(Arrays.asList(cost(100_000), cost(50_000), cost(-20_000))));
    }

    @Test
    public void costOfMissingItemIsZero() {
        Map<Long, Long> m = new HashMap<>();
        m.put(3L, 75_000L);
        assertEquals(75_000, Costs.of(m, 3));
        assertEquals(0, Costs.of(m, 4));
        assertEquals(0, Costs.of(null, 3));
    }

    @Test
    public void profitSubtractsCosts() {
        assertEquals(200_000, Costs.profit(1_200_000, 1_000_000, 0));
        assertEquals(-50_000, Costs.profit(1_200_000, 1_000_000, 250_000));
        // biaya negatif dari data aneh tidak menambah untung
        assertEquals(200_000, Costs.profit(1_200_000, 1_000_000, -10));
    }

    @Test
    public void suggestionsFollowTemplate() {
        assertTrue(Costs.suggestions("KAMERA").contains("Servis CLA"));
        assertTrue(Costs.suggestions("SNEAKERS").contains("Unyellowing"));
        assertFalse(Costs.suggestions(null).isEmpty());
        assertFalse(Costs.suggestions("TIDAK_ADA").isEmpty());
    }

    private static Item sold(long id, long price, long soldPrice, long soldAt) {
        Item it = new Item();
        it.id = id;
        it.status = Models.S_SOLD;
        it.price = price;
        it.soldPrice = soldPrice;
        it.soldAt = soldAt;
        return it;
    }

    private static long at(int y, int m, int d) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(y, m - 1, d, 12, 0, 0);
        return c.getTimeInMillis();
    }

    @Test
    public void salesProfitAfterCosts() {
        long now = at(2026, 12, 5);
        List<Item> items = Arrays.asList(sold(1, 1_000_000, 1_500_000, at(2026, 12, 1)),
                sold(2, 500_000, 400_000, at(2026, 11, 10)));
        Map<Long, Long> costs = new HashMap<>();
        costs.put(1L, 300_000L);
        costs.put(9L, 999_000L); // barang lain tidak ikut
        Sales.Summary plain = Sales.summary(items, 6, now);
        Sales.Summary withCosts = Sales.summary(items, costs, 6, now);
        assertEquals(400_000, plain.profit);
        assertEquals(100_000, withCosts.profit);
        assertEquals(200_000, withCosts.monthly[5]);
        assertEquals(-100_000, withCosts.monthly[4]);
        assertEquals(plain.proceeds, withCosts.proceeds);
    }

    @Test
    public void yearlyProfitAfterCosts() {
        Item it = sold(7, 2_000_000, 2_600_000, at(2026, 6, 1));
        it.acquiredAt = at(2025, 1, 1);
        Map<Long, Long> costs = Collections.singletonMap(7L, 450_000L);
        List<Analytics.Year> years = Analytics.years(Collections.singletonList(it), costs);
        Analytics.Year y2026 = years.get(0);
        assertEquals(2026, y2026.year);
        assertEquals(150_000, y2026.profit);
        assertEquals(600_000, Analytics.years(Collections.singletonList(it)).get(0).profit);
    }

    // ------------------------------------------------------------------ cadangan terkunci

    private static String hex(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(String.format("%02x", x));
        return s.toString();
    }

    @Test
    public void pbkdf2MatchesKnownVectors() throws Exception {
        byte[] salt = "salt".getBytes(StandardCharsets.US_ASCII);
        assertEquals("120fb6cffcf8b32c43e7225256c4f837a86548c92ccc35480805987cb70be17b",
                hex(SealedFile.key("password".toCharArray(), salt, 1)));
        assertEquals("ae4d0c95af6b46d32d0adff928f06dd02a303f8ef3c251dfd6e2d85a95474c43",
                hex(SealedFile.key("password".toCharArray(), salt, 2)));
    }

    @Test
    public void pbkdf2MatchesJdk() throws Exception {
        byte[] salt = new byte[16];
        new Random(5).nextBytes(salt);
        char[] pw = "kata sandi ünïcode".toCharArray();
        SecretKeyFactory f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        byte[] jdk = f.generateSecret(new PBEKeySpec(pw, salt, 1000, 256)).getEncoded();
        assertArrayEquals(jdk, SealedFile.key(pw, salt, 1000));
    }

    @Test
    public void sealedRoundTripAcrossChunkSizes() throws IOException {
        Random r = new Random(11);
        for (int size : new int[]{0, 1, 100, SealedFile.CHUNK - 1, SealedFile.CHUNK, SealedFile.CHUNK + 1,
                3 * SealedFile.CHUNK + 777}) {
            byte[] data = new byte[size];
            r.nextBytes(data);
            assertArrayEquals("ukuran " + size, data,
                    SealedFile.roundTrip(data, "rahasia123".toCharArray(), "rahasia123".toCharArray(), 10));
        }
    }

    @Test
    public void sealedHidesContentAndIsDetected() throws IOException {
        byte[] data = "{\"app\":\"kurasi\",\"items\":[\"Canon AE-1\"]}".getBytes(StandardCharsets.UTF_8);
        byte[] sealed = seal(data, "rahasia123", 10);
        assertTrue(SealedFile.isSealed(sealed, sealed.length));
        assertFalse(SealedFile.isSealed(data, data.length));
        assertFalse(SealedFile.isSealed("PK".getBytes(StandardCharsets.US_ASCII), 2));
        assertFalse(new String(sealed, StandardCharsets.ISO_8859_1).contains("Canon"));
        // dua kali mengunci isi yang sama memberi hasil berbeda (salt dan nonce acak)
        assertFalse(Arrays.equals(sealed, seal(data, "rahasia123", 10)));
    }

    @Test
    public void wrongPasswordIsReported() throws IOException {
        try {
            SealedFile.roundTrip(new byte[5000], "rahasia123".toCharArray(), "rahasia124".toCharArray(), 10);
            fail("kata sandi salah harus ditolak");
        } catch (SealedFile.WrongPassword expected) {
            // benar
        }
    }

    @Test
    public void truncatedOrTamperedFileIsRejected() throws IOException {
        byte[] data = new byte[3 * SealedFile.CHUNK];
        new Random(3).nextBytes(data);
        byte[] sealed = seal(data, "rahasia123", 10);

        // dipotong tepat di batas potongan: potongan terakhir hilang, harus ketahuan
        int frame = 1 + 4 + SealedFile.CHUNK + 16;
        int header = sealed.length - 3 * frame;
        assertEquals(38, header);
        byte[] cut = Arrays.copyOf(sealed, header + 2 * frame);
        assertFails(cut);
        assertFails(Arrays.copyOf(sealed, sealed.length - 7));

        byte[] flipped = sealed.clone();
        flipped[header + frame + 100] ^= 1;
        assertFails(flipped);

        // header diubah (byte terakhir nonce): potongan pertama gagal, jadi dianggap sandi salah
        byte[] header2 = sealed.clone();
        header2[header - 1] ^= 1;
        assertFails(header2);
    }

    private static void assertFails(byte[] sealed) {
        try (InputStream in = SealedFile.open(new ByteArrayInputStream(sealed), "rahasia123".toCharArray())) {
            byte[] buf = new byte[8192];
            //noinspection StatementWithEmptyBody
            while (in.read(buf) > 0) {
            }
            fail("berkas rusak harus ditolak");
        } catch (IOException expected) {
            // benar
        }
    }

    private static byte[] seal(byte[] data, String pw, int iterations) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (OutputStream o = SealedFile.seal(out, pw.toCharArray(), iterations)) {
            o.write(data);
        }
        return out.toByteArray();
    }

    // ------------------------------------------------------------------ isi seri

    @Test
    public void membersParseDropsBlankAndDuplicates() {
        List<String> m = SetMembers.parse("Dune\n\n  Dune   Messiah \r\ndune\nDUNE MESSIAH\nChildren of Dune\n");
        assertEquals(Arrays.asList("Dune", "Dune Messiah", "Children of Dune"), m);
        assertTrue(SetMembers.parse(null).isEmpty());
        assertEquals("Dune\nDune Messiah", SetMembers.join(Arrays.asList("Dune", " dune ", "Dune Messiah")));
    }

    @Test
    public void membersAreCapped() {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < 500; i++) s.append("Kartu ").append(i).append('\n');
        assertEquals(SetMembers.MAX, SetMembers.parse(s.toString()).size());
    }

    @Test
    public void missingIgnoresCaseAndPunctuation() {
        List<String> members = Arrays.asList("Dune", "Dune Messiah", "Children of Dune", "God Emperor of Dune");
        List<String> have = Arrays.asList("dune", "Dune: Messiah", "Laskar Pelangi");
        assertEquals(Arrays.asList("Children of Dune", "God Emperor of Dune"), SetMembers.missing(members, have));
        assertTrue(SetMembers.same("Air Jordan 1", "air-jordan 1"));
    }

    @Test
    public void missingMatchesEditionNamesOncePerItem() {
        List<String> members = Arrays.asList("Dune", "Dune Messiah", "Children of Dune");
        // "Dune, cetakan pertama" menutup "Dune"; "Dune Messiah" persis dipakai lebih dulu untuk anggotanya sendiri
        assertEquals(Collections.singletonList("Children of Dune"),
                SetMembers.missing(members, Arrays.asList("Dune Messiah", "Dune, cetakan pertama")));
        // satu barang tidak menutup dua anggota, nama terpanjang menang, dan "Dunes" bukan "Dune"
        assertEquals(Arrays.asList("Dune", "Children of Dune"),
                SetMembers.missing(members, Collections.singletonList("Dune Messiah 2")));
        assertEquals(members, SetMembers.missing(members, Collections.singletonList("Dunes")));
        assertFalse(SetMembers.same("", ""));
    }

    @Test
    public void targetNeverBelowMemberCount() {
        assertEquals(4, SetMembers.target(2, Arrays.asList("a", "b", "c", "d")));
        assertEquals(6, SetMembers.target(6, Arrays.asList("a", "b")));
        assertEquals(0, SetMembers.target(0, Collections.emptyList()));
    }
}
