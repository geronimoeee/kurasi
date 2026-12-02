package id.kurasi.app.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;

import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Models.Loan;
import id.kurasi.app.data.Models.ValueRecord;

public class ToolsTest {
    private static final long DAY = 24L * 3600 * 1000;

    private static ValueRecord value(long at, long amount) {
        ValueRecord v = new ValueRecord();
        v.at = at;
        v.value = amount;
        return v;
    }

    @Test
    public void linimasaUrutDariTerbaru() {
        Item it = new Item();
        it.acquiredAt = 10 * DAY;
        it.price = 100;
        it.status = Models.S_SOLD;
        it.soldAt = 90 * DAY;
        it.soldPrice = 150;
        it.warrantyUntil = 50 * DAY;
        Loan l = new Loan();
        l.borrower = "Rina";
        l.loanedAt = 20 * DAY;
        l.returnedAt = 30 * DAY;
        List<Timeline.Event> e = Timeline.of(it, Arrays.asList(value(10 * DAY, 100), value(40 * DAY, 130)),
                Arrays.asList(l), 100 * DAY);
        List<Timeline.Kind> kinds = new ArrayList<>();
        for (Timeline.Event x : e) kinds.add(x.kind);
        assertEquals(Arrays.asList(Timeline.Kind.SOLD, Timeline.Kind.WARRANTY, Timeline.Kind.VALUE,
                Timeline.Kind.RETURN, Timeline.Kind.LOAN, Timeline.Kind.ACQUIRED), kinds);
        assertEquals(130, e.get(2).amount);
        it.status = Models.S_WISHLIST;
        assertTrue(Timeline.of(it, new ArrayList<>(), new ArrayList<>(), 100 * DAY).isEmpty());
    }

    private static Item sold(long price, long soldPrice, long soldAt, String store) {
        Item it = new Item();
        it.status = Models.S_SOLD;
        it.price = price;
        it.soldPrice = soldPrice;
        it.soldAt = soldAt;
        it.store = store;
        return it;
    }

    @Test
    public void ringkasanPenjualan() {
        Calendar c = Calendar.getInstance();
        c.set(2026, Calendar.DECEMBER, 15);
        long now = c.getTimeInMillis();
        c.set(2026, Calendar.NOVEMBER, 3);
        long november = c.getTimeInMillis();
        Sales.Summary s = Sales.summary(Arrays.asList(
                sold(100, 150, november, ""), sold(300, 200, now, ""),
                sold(50, 0, now - DAY, ""), sold(10, 30, 0, ""), new Item()), 3, now);
        assertEquals(4, s.sold.size());
        assertEquals(3, s.priced);
        assertEquals(380, s.proceeds);
        assertEquals(-30, s.profit);
        assertEquals(50, s.monthly[1]);
        assertEquals(-100, s.monthly[2]);
        assertEquals(0, s.sold.get(3).soldAt);
    }

    @Test
    public void belanjaPerToko() {
        List<Sales.Store> out = Sales.stores(Arrays.asList(
                sold(100, 0, 0, "Toko A"), sold(500, 0, 0, "Toko B"), sold(450, 0, 0, " toko a "),
                sold(900, 0, 0, "")));
        assertEquals(2, out.size());
        assertEquals("Toko A", out.get(0).name);
        assertEquals(550, out.get(0).spend);
        assertEquals(2, out.get(0).count);
    }

    @Test
    public void saringanLanjutan() {
        ItemFilter f = new ItemFilter();
        Item it = new Item();
        it.price = 100;
        it.condition = "BAGUS";
        assertFalse(f.active());
        assertTrue(f.matches(it, 0));
        f.condition = "BARU";
        assertFalse(f.matches(it, 0));
        f.condition = "BAGUS";
        f.minPrice = 100;
        f.maxPrice = 100;
        assertTrue(f.matches(it, 0));
        f.withPhoto = true;
        assertFalse(f.matches(it, 0));
        it.photo = "x";
        f.underWarranty = true;
        assertFalse(f.matches(it, 10));
        it.warrantyUntil = 11;
        assertTrue(f.matches(it, 10));
        f.clear();
        assertFalse(f.active());
    }

    @Test
    public void keranjangScan() {
        Item shelf = new Item();
        shelf.id = 1;
        Item lent = new Item();
        lent.id = 2;
        lent.loaned = true;
        Item wished = new Item();
        wished.id = 3;
        wished.status = Models.S_WISHLIST;
        ScanBasket lend = new ScanBasket(false);
        assertEquals(ScanBasket.Result.ADDED, lend.add(shelf));
        assertEquals(ScanBasket.Result.ALREADY, lend.add(shelf));
        assertEquals(ScanBasket.Result.ON_LOAN, lend.add(lent));
        assertEquals(ScanBasket.Result.NOT_OWNED, lend.add(wished));
        assertEquals(1, lend.size());
        ScanBasket back = new ScanBasket(true);
        assertEquals(ScanBasket.Result.NOT_ON_LOAN, back.add(shelf));
        assertEquals(ScanBasket.Result.ADDED, back.add(lent));
        assertEquals(Arrays.asList(2L), back.ids());
    }
}
