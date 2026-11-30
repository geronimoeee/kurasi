package id.kurasi.app.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;

import org.junit.Test;

import id.kurasi.app.data.Models.Item;

public class ItemCopyTest {
    private static Item source() {
        Item s = new Item();
        s.id = 7;
        s.collectionId = 2;
        s.code = "SNK-007";
        s.name = "Sepatu";
        s.photo = "/foto.jpg";
        s.price = 500_000;
        s.value = 900_000;
        s.condition = "BAGUS";
        s.status = Models.S_SOLD;
        s.soldPrice = 800_000;
        s.store = "Toko A";
        s.receiptPhoto = "/nota.jpg";
        s.warrantyUntil = 99;
        s.createdAt = 5;
        s.acquiredAt = 4;
        s.setId = 3;
        s.tierOverride = 1;
        s.note = "catatan";
        s.loaned = true;
        s.values.put(11L, "42");
        return s;
    }

    @Test
    public void isiBarangIkutDisalin() {
        Item c = ItemCopy.of(source(), 1000);
        assertEquals(2, c.collectionId);
        assertEquals("Sepatu", c.name);
        assertEquals("/foto.jpg", c.photo);
        assertEquals(500_000, c.price);
        assertEquals("BAGUS", c.condition);
        assertEquals(3, c.setId);
        assertEquals(1, c.tierOverride);
        assertEquals("catatan", c.note);
        assertEquals("42", c.values.get(11L));
        assertEquals(1000, c.acquiredAt);
    }

    @Test
    public void riwayatPembelianTidakIkut() {
        Item s = source();
        Item c = ItemCopy.of(s, 1000);
        assertEquals(0, c.id);
        assertEquals("", c.code);
        assertEquals(0, c.value);
        assertEquals(0, c.soldPrice);
        assertEquals("", c.store);
        assertEquals("", c.receiptPhoto);
        assertEquals(0, c.warrantyUntil);
        assertEquals(0, c.createdAt);
        assertEquals(false, c.loaned);
        assertEquals(Models.S_OWNED, c.status);
        assertNotSame(s.values, c.values);
    }

    @Test
    public void incaranTetapIncaran() {
        Item s = source();
        s.status = Models.S_WISHLIST;
        s.targetPrice = 400_000;
        Item c = ItemCopy.of(s, 1000);
        assertEquals(Models.S_WISHLIST, c.status);
        assertEquals(400_000, c.targetPrice);
    }
}
