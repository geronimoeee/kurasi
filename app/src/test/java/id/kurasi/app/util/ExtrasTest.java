package id.kurasi.app.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;

import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;

public class ExtrasTest {
    private static final long DAY = 24L * 3600 * 1000;

    @Test
    public void saranPeminjam() {
        List<String> recent = Arrays.asList("Rina", "Dimas", "rina", " Sari ", "Rini");
        assertEquals(Arrays.asList("Rina", "Dimas", "Sari"), Borrowers.suggest(recent, "", 3));
        // "Sari" ikut karena mengandung "ri" di tengah
        assertEquals(Arrays.asList("Rina", "Sari", "Rini"), Borrowers.suggest(recent, "ri", 5));
        // yang sudah diketik utuh tidak disarankan lagi
        assertEquals(new ArrayList<String>(), Borrowers.suggest(recent, "dimas", 5));
    }

    private static Item warranty(String name, long until, String status) {
        Item it = new Item();
        it.name = name;
        it.warrantyUntil = until;
        it.status = status;
        return it;
    }

    @Test
    public void garansiDikelompokkan() {
        long now = 1000 * DAY;
        Warranty.Groups g = Warranty.group(Arrays.asList(
                warranty("jauh", now + 200 * DAY, Models.S_OWNED),
                warranty("dekat", now + 30 * DAY, Models.S_OWNED),
                warranty("besok", now + DAY, Models.S_OWNED),
                warranty("lama", now - 90 * DAY, Models.S_OWNED),
                warranty("baru habis", now, Models.S_OWNED),
                warranty("terjual", now + DAY, Models.S_SOLD),
                warranty("tanpa", 0, Models.S_OWNED)), now);
        assertEquals("besok", g.soon.get(0).name);
        assertEquals("dekat", g.soon.get(1).name);
        assertEquals(2, g.soon.size());
        assertEquals("jauh", g.active.get(0).name);
        assertEquals("baru habis", g.expired.get(0).name);
        assertEquals(2, g.expired.size());
    }

    private static Item bought(int year, String col, long price, int score, String status) {
        Calendar c = Calendar.getInstance();
        c.set(year, Calendar.MAY, 10);
        Item it = new Item();
        it.acquiredAt = c.getTimeInMillis();
        it.collectionName = col;
        it.price = price;
        it.value = price + 10;
        it.score = score;
        it.status = status;
        return it;
    }

    @Test
    public void rangkumanTahun() {
        Item sold = bought(2025, "Buku", 100, 10, Models.S_SOLD);
        sold.soldAt = bought(2026, "", 0, 0, Models.S_OWNED).acquiredAt;
        sold.soldPrice = 150;
        Recap r = Recap.of(Arrays.asList(sold,
                bought(2026, "Buku", 200, 90, Models.S_OWNED),
                bought(2026, "Vinyl", 500, 55, Models.S_OWNED),
                bought(2026, "Buku", 300, 10, Models.S_SOLD),
                bought(2026, "Buku", 999, 99, Models.S_WISHLIST)), 2026);
        assertEquals(3, r.bought);
        assertEquals(1000, r.spend);
        assertEquals(720, r.keptValue);
        assertEquals(500, r.priciest.price);
        assertEquals("Buku", r.busiest);
        assertEquals(2, r.busiestCount);
        assertEquals(1, r.sold);
        assertEquals(150, r.proceeds);
        assertEquals(1, r.tiers[Rarity.LEGENDARY.ordinal()]);
        assertNull(Recap.of(new ArrayList<>(), 2026).priciest);
    }

    @Test
    public void tempoDariTanggalDipilih() {
        long due = DueDate.onDay(2026, Calendar.MARCH, 5);
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(due);
        assertEquals(5, c.get(Calendar.DAY_OF_MONTH));
        assertEquals(23, c.get(Calendar.HOUR_OF_DAY));
        // dipilih hari ini tidak langsung dianggap terlambat
        c.set(Calendar.HOUR_OF_DAY, 21);
        assertEquals("Jatuh tempo hari ini", DueDate.status(due, c.getTimeInMillis()));
    }
}
