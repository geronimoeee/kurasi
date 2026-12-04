package id.kurasi.app.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import id.kurasi.app.data.Models.Collection;
import id.kurasi.app.data.Models.FieldDef;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.util.CardCode;

public class SharedCardTest {
    private static FieldDef field(long id, String name, String type) {
        FieldDef f = new FieldDef();
        f.id = id;
        f.name = name;
        f.type = type;
        return f;
    }

    @Test
    public void kartuTemanMasukWishlistDenganDetailYangCocok() {
        Collection col = new Collection();
        col.id = 4;
        col.fields.add(field(11, "Lensa", Models.T_TEXT));
        col.fields.add(field(12, "Tanggal rilis", Models.T_DATE));

        CardCode.Card c = new CardCode.Card();
        c.name = "Nikon FM2";
        c.condition = "MULUS";
        c.value = 3_500_000;
        c.from = "Budi";
        c.details.add(new String[]{"lensa", "50mm"});
        c.details.add(new String[]{"Tanggal rilis", "1 Jan 1984"});
        c.details.add(new String[]{"Warna", "Hitam"});

        Item it = SharedCard.toWishlist(c, col, 1000);
        assertEquals(Models.S_WISHLIST, it.status);
        assertEquals(4, it.collectionId);
        assertEquals("Nikon FM2", it.name);
        assertEquals("MULUS", it.condition);
        assertEquals(3_500_000, it.price);
        assertEquals(1000, it.acquiredAt);
        assertEquals("50mm", it.values.get(11L));
        // tanggal berupa teks tidak boleh masuk detail tanggal yang menyimpan angka
        assertFalse(it.values.containsKey(12L));
        assertTrue(it.note.contains("Tanggal rilis: 1 Jan 1984"));
        assertTrue(it.note.contains("Warna: Hitam"));
        assertTrue(it.note.endsWith("Kartu dari Budi"));
    }

    @Test
    public void kondisiAsingDiabaikan() {
        CardCode.Card c = new CardCode.Card();
        c.name = "Komik";
        c.condition = "LECEK";
        Item it = SharedCard.toWishlist(c, null, 0);
        assertEquals(new Item().condition, it.condition);
        assertEquals("", it.note);
        assertEquals(0, it.collectionId);
    }
}
