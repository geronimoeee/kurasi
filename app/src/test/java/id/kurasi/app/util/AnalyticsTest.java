package id.kurasi.app.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Models.ValueRecord;

public class AnalyticsTest {
    private static final long DAY = 24L * 3600 * 1000;
    private static final long NOW = 1000 * DAY;

    private final Map<Long, List<ValueRecord>> history = new HashMap<>();
    private final List<Item> owned = new ArrayList<>();

    /** Barang dengan riwayat berupa pasangan (hari lalu, nilai), urut dari yang terlama. */
    private Item add(long id, long price, long... daysAgoAndValue) {
        Item it = new Item();
        it.id = id;
        it.price = price;
        it.name = "barang" + id;
        it.collectionId = 1;
        it.collectionName = "Satu";
        List<ValueRecord> h = new ArrayList<>();
        for (int i = 0; i + 1 < daysAgoAndValue.length; i += 2) {
            ValueRecord r = new ValueRecord();
            r.at = NOW - daysAgoAndValue[i] * DAY;
            r.value = daysAgoAndValue[i + 1];
            h.add(r);
        }
        it.acquiredAt = h.get(0).at;
        it.value = h.get(h.size() - 1).value;
        history.put(id, h);
        owned.add(it);
        return it;
    }

    @Test
    public void nilaiPadaSuatuWaktu() {
        Item it = add(1, 100, 50, 100, 20, 150, 5, 130);
        List<ValueRecord> h = history.get(1L);
        assertEquals(0, Analytics.valueAt(it, h, NOW - 60 * DAY, NOW));
        assertEquals(100, Analytics.valueAt(it, h, NOW - 50 * DAY, NOW));
        assertEquals(100, Analytics.valueAt(it, h, NOW - 21 * DAY, NOW));
        assertEquals(150, Analytics.valueAt(it, h, NOW - 10 * DAY, NOW));
        assertEquals(130, Analytics.valueAt(it, h, NOW, NOW));
    }

    @Test
    public void tanggalBeliDiDepanJamSekarangDianggapSekarang() {
        Item it = add(1, 100, 0, 100);
        it.acquiredAt = NOW + 3600_000;
        assertEquals(NOW, Analytics.ownedSince(it, history.get(1L), NOW));
        assertEquals(100, Analytics.valueAt(it, history.get(1L), NOW, NOW));
    }

    @Test
    public void deretMenjumlahkanBarangYangSudahDimiliki() {
        add(1, 100, 100, 100, 10, 200);
        add(2, 50, 40, 50);
        List<Analytics.Point> s = Analytics.series(owned, history, NOW - 100 * DAY, NOW, 3);
        assertEquals(3, s.size());
        assertEquals(100, s.get(0).value);
        assertEquals(1, s.get(0).count);
        assertEquals(100, s.get(1).value); // hari ke-50: barang kedua belum ada
        assertEquals(250, s.get(2).value);
        assertEquals(150, s.get(2).cost);
        assertEquals(NOW, s.get(2).at);
    }

    @Test
    public void ringkasanPeriodeSelaluCocok() {
        add(1, 100, 100, 100, 10, 200);   // naik 100 selama periode
        add(2, 500, 90, 500, 5, 400);     // turun 100
        add(3, 50, 20, 50, 2, 80);        // baru, naik 30
        add(4, 70, 200, 70);              // tetap
        Analytics.Period p = Analytics.period(owned, history, NOW - 60 * DAY, NOW, 5);
        assertEquals(670, p.startValue);
        assertEquals(750, p.endValue);
        assertEquals(50, p.fromNewItems);
        assertEquals(1, p.newItems);
        assertEquals(30, p.fromValueChange);
        assertEquals(p.endValue, p.startValue + p.fromNewItems + p.fromValueChange);
        assertEquals("barang1", p.up.get(0).item.name);
        assertEquals("barang3", p.up.get(1).item.name);
        assertEquals(60, p.up.get(1).percent());
        assertEquals(1, p.down.size());
        assertEquals(-100, p.down.get(0).change());
    }

    @Test
    public void daftarNaikDibatasi() {
        for (int i = 1; i <= 8; i++) add(i, 10, 90, 10, 1, 10 + i);
        Analytics.Period p = Analytics.period(owned, history, NOW - 60 * DAY, NOW, 3);
        assertEquals(3, p.up.size());
        assertEquals(8, p.up.get(0).change());
    }

    @Test
    public void awalSemuaPeriodeMinimalSebulan() {
        add(1, 10, 2, 10);
        assertEquals(NOW - 30 * DAY, Analytics.rangeStart(Analytics.RANGE_ALL, owned, history, NOW));
        add(2, 10, 400, 10);
        assertEquals(NOW - 400 * DAY, Analytics.rangeStart(Analytics.RANGE_ALL, owned, history, NOW));
        assertTrue(Analytics.rangeStart(Analytics.RANGE_3_MONTHS, owned, history, NOW) > NOW - 95 * DAY);
    }

    private static Item bought(int year, long price, long value, String status) {
        Calendar c = Calendar.getInstance();
        c.set(year, Calendar.JUNE, 15);
        Item it = new Item();
        it.acquiredAt = c.getTimeInMillis();
        it.price = price;
        it.value = value;
        it.status = status;
        return it;
    }

    @Test
    public void ringkasanTahunan() {
        List<Analytics.Year> y = Analytics.years(Arrays.asList(
                bought(2025, 100, 120, Models.S_OWNED),
                bought(2026, 300, 300, Models.S_SOLD),
                bought(2026, 200, 250, Models.S_OWNED),
                bought(2026, 999, 999, Models.S_WISHLIST)));
        assertEquals(2, y.size());
        assertEquals(2026, y.get(0).year);
        assertEquals(2, y.get(0).count);
        assertEquals(500, y.get(0).spend);
        assertEquals(250, y.get(0).keptValue);
        assertEquals(300, y.get(0).priciest.price);
        assertEquals(2025, y.get(1).year);
    }

    @Test
    public void barangTerjualDihitungSampaiHariDijual() {
        add(1, 100, 100, 100);
        Item sold = add(2, 200, 90, 200, 40, 260);
        sold.status = Models.S_SOLD;
        sold.soldAt = NOW - 30 * DAY;
        Item undated = add(3, 999, 90, 999);
        undated.status = Models.S_SOLD;

        List<Item> tracked = Analytics.tracked(owned);
        assertEquals(2, tracked.size());
        List<Analytics.Point> s = Analytics.series(tracked, history, NOW - 60 * DAY, NOW, 3);
        assertEquals(300, s.get(0).value);
        assertEquals(100, s.get(1).value); // hari ke-30: sudah dijual
        assertEquals(100, s.get(2).value);
        assertEquals(100, s.get(2).cost);

        Analytics.Period p = Analytics.period(tracked, history, NOW - 60 * DAY, NOW, 5);
        assertEquals(300, p.startValue);
        assertEquals(60, p.fromValueChange);
        assertEquals(260, p.soldValue);
        assertEquals(1, p.soldItems);
        assertEquals(100, p.endValue);
        assertEquals(p.endValue, p.startValue + p.fromNewItems + p.fromValueChange - p.soldValue);
        assertTrue(p.up.isEmpty());

        // dijual sebelum periode: tidak ikut sama sekali
        Analytics.Period later = Analytics.period(tracked, history, NOW - 10 * DAY, NOW, 5);
        assertEquals(0, later.soldItems);
        assertEquals(100, later.startValue);
    }

    @Test
    public void penjualanMasukTahunDijual() {
        Item it = bought(2025, 100, 150, Models.S_SOLD);
        it.soldAt = bought(2026, 0, 0, Models.S_OWNED).acquiredAt;
        it.soldPrice = 180;
        List<Analytics.Year> y = Analytics.years(Arrays.asList(it));
        assertEquals(2, y.size());
        assertEquals(1, y.get(0).soldCount);
        assertEquals(180, y.get(0).proceeds);
        assertEquals(80, y.get(0).profit);
        assertEquals(0, y.get(0).count);
        assertEquals(1, y.get(1).count);
    }

    @Test
    public void komposisiDanPemusatan() {
        add(1, 10, 5, 600);
        add(2, 10, 5, 300).collectionId = 2;
        add(3, 10, 5, 100);
        List<Analytics.Share> s = Analytics.shares(owned);
        assertEquals(2, s.size());
        assertEquals(700, s.get(0).value);
        assertEquals(70, s.get(0).percent);
        assertEquals(30, s.get(1).percent);
        assertEquals(60, Analytics.concentration(owned, 1));
        assertEquals(0, Analytics.concentration(new ArrayList<>(), 3));
    }
}
