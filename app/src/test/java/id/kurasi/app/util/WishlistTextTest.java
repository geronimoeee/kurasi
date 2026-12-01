package id.kurasi.app.util;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;

import id.kurasi.app.data.Models.Item;

public class WishlistTextTest {
    private static Item item() {
        Item it = new Item();
        it.name = "Nikon FM2";
        it.price = 4_800_000;
        it.targetPrice = 4_000_000;
        return it;
    }

    @Test
    public void denganAngka() {
        assertEquals("Wishlist koleksiku (1 barang)\n1. Nikon FM2, sekarang Rp 4.800.000, target Rp 4.000.000",
                WishlistText.build(Arrays.asList(item()), true));
    }

    @Test
    public void tanpaAngka() {
        assertEquals("Wishlist koleksiku (1 barang)\n1. Nikon FM2",
                WishlistText.build(Arrays.asList(item()), false));
    }
}
