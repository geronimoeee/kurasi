package id.kurasi.app.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import id.kurasi.app.data.Models.Offer;
import id.kurasi.app.data.Models.PricePoint;

/** Lampiran dokumen, tawaran pembeli, dan riwayat harga incaran. */
public class Features12Test {

    // ------------------------------------------------------------------ dokumen

    @Test
    public void docKindFromMimeOrName() {
        assertEquals(Docs.KIND_PDF, Docs.kindOf("application/pdf", "manual.bin"));
        assertEquals(Docs.KIND_PDF, Docs.kindOf(null, "Sertifikat.PDF"));
        assertEquals(Docs.KIND_PDF, Docs.kindOf("application/octet-stream", "garansi.pdf"));
        assertEquals(Docs.KIND_IMAGE, Docs.kindOf("image/jpeg", "x"));
        assertEquals(Docs.KIND_IMAGE, Docs.kindOf("", "kartu.PNG"));
        assertNull(Docs.kindOf("application/zip", "a.zip"));
        assertNull(Docs.kindOf("text/plain", "catatan.txt"));
        assertNull(Docs.kindOf(null, null));
        // nama .pdf tidak mengalahkan jenis yang jelas bukan PDF
        assertNull(Docs.kindOf("application/zip", "palsu.pdf"));
    }

    @Test
    public void docDisplayName() {
        assertEquals("Buku manual Canon", Docs.displayName("Buku_manual   Canon.pdf"));
        assertEquals("Dokumen", Docs.displayName(null));
        assertEquals("Dokumen", Docs.displayName("   "));
        assertEquals("Dokumen", Docs.displayName(".pdf"));
        assertEquals("tanpa akhiran", Docs.displayName("tanpa akhiran"));
        assertEquals(60, Docs.displayName(new String(new char[200]).replace('\0', 'a') + ".pdf").length());
    }

    @Test
    public void docSizeText() {
        assertEquals("0 B", Docs.sizeText(-5));
        assertEquals("512 B", Docs.sizeText(512));
        assertEquals("850 KB", Docs.sizeText(850 * 1024));
        assertTrue(Docs.sizeText(2_516_582).contains("2,4"));
    }

    // ------------------------------------------------------------------ tawaran

    private static Offer offer(long amount, long at) {
        Offer o = new Offer();
        o.amount = amount;
        o.at = at;
        return o;
    }

    @Test
    public void topOfferPrefersHigherThenNewer() {
        assertNull(Offers.top(null));
        assertNull(Offers.top(Collections.emptyList()));
        Offer low = offer(900_000, 3), high = offer(1_200_000, 1), sameNewer = offer(1_200_000, 5);
        assertEquals(high, Offers.top(Arrays.asList(low, high)));
        assertEquals(sameNewer, Offers.top(Arrays.asList(low, high, sameNewer)));
    }

    @Test
    public void offerGainUsesCostsAndPercent() {
        assertEquals(150_000, Offers.gain(1_150_000, 1_000_000, 0));
        assertEquals(-50_000, Offers.gain(1_150_000, 1_000_000, 200_000));
        assertNull(Offers.percentOfAsk(900_000, 0));
        assertEquals(-10, (int) Offers.percentOfAsk(900_000, 1_000_000));
        assertEquals(5, (int) Offers.percentOfAsk(1_050_000, 1_000_000));
    }

    // ------------------------------------------------------------------ riwayat harga

    private static PricePoint price(long at, long price, String store) {
        PricePoint p = new PricePoint();
        p.at = at;
        p.price = price;
        p.store = store;
        return p;
    }

    private static List<PricePoint> log() {
        return Arrays.asList(price(1, 2_000_000, "Toko A"), price(2, 1_800_000, "Toko B"),
                price(3, 1_900_000, "toko a"));
    }

    @Test
    public void priceLowestAndLatest() {
        assertNull(PriceLog.lowest(null));
        assertNull(PriceLog.latest(Collections.emptyList()));
        assertEquals(1_800_000, PriceLog.lowest(log()).price);
        assertEquals("Toko B", PriceLog.lowest(log()).store);
        assertEquals(1_900_000, PriceLog.latest(log()).price);
        // harga terendah sama: yang terbaru dipilih
        List<PricePoint> tie = Arrays.asList(price(1, 100, "A"), price(5, 100, "B"));
        assertEquals("B", PriceLog.lowest(tie).store);
    }

    @Test
    public void priceChangeAndPercent() {
        assertEquals(0, PriceLog.lastChange(null));
        assertEquals(0, PriceLog.lastChange(Collections.singletonList(price(1, 100, ""))));
        assertEquals(100_000, PriceLog.lastChange(log()));
        assertEquals(-5, PriceLog.percentSinceFirst(log()));
        assertEquals(0, PriceLog.percentSinceFirst(Collections.singletonList(price(1, 100, ""))));
    }

    @Test
    public void priceChartDashedLineFollowsTarget() {
        List<Analytics.Point> withTarget = PriceLog.chart(log(), 1_700_000);
        assertEquals(3, withTarget.size());
        assertEquals(1_700_000, withTarget.get(0).cost);
        assertEquals(1_800_000, withTarget.get(1).value);
        List<Analytics.Point> noTarget = PriceLog.chart(log(), 0);
        assertEquals(noTarget.get(2).value, noTarget.get(2).cost);
        assertTrue(PriceLog.chart(null, 5).isEmpty());
    }

    @Test
    public void priceStoresDedupeNewestFirst() {
        assertEquals(Arrays.asList("Toko Z", "toko a", "Toko B"), PriceLog.stores(log(), "Toko Z", 6));
        assertEquals(Arrays.asList("toko a"), PriceLog.stores(log(), "", 1));
        assertTrue(PriceLog.stores(null, null, 6).isEmpty());
        List<PricePoint> blanks = new ArrayList<>(Arrays.asList(price(1, 1, " "), price(2, 1, "")));
        assertTrue(PriceLog.stores(blanks, null, 6).isEmpty());
    }

    @Test
    public void targetCheck() {
        assertTrue(PriceLog.atOrBelowTarget(1_000_000, 1_000_000));
        assertTrue(PriceLog.atOrBelowTarget(900_000, 1_000_000));
        assertFalse(PriceLog.atOrBelowTarget(1_100_000, 1_000_000));
        assertFalse(PriceLog.atOrBelowTarget(900_000, 0));
        assertFalse(PriceLog.atOrBelowTarget(0, 1_000_000));
        assertNotNull(PriceLog.lowest(log()));
    }
}
