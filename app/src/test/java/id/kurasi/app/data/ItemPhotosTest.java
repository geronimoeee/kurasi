package id.kurasi.app.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

import id.kurasi.app.data.Models.Item;

public class ItemPhotosTest {
    private static Item with(String... paths) {
        Item it = new Item();
        for (String p : paths) ItemPhotos.add(it, p);
        return it;
    }

    @Test
    public void fotoPertamaJadiSampul() {
        Item it = with("a", "b", "c");
        assertEquals("a", it.photo);
        assertEquals(Arrays.asList("a", "b", "c"), ItemPhotos.all(it));
    }

    @Test
    public void dibatasi() {
        Item it = new Item();
        for (int i = 0; i < ItemPhotos.MAX; i++) assertTrue(ItemPhotos.add(it, "f" + i));
        assertFalse(ItemPhotos.add(it, "lebih"));
        assertEquals(0, ItemPhotos.room(it));
    }

    @Test
    public void sampulDibuangYangBerikutnyaNaik() {
        Item it = with("a", "b");
        ItemPhotos.removeCover(it);
        assertEquals(Arrays.asList("b"), ItemPhotos.all(it));
        ItemPhotos.removeCover(it);
        assertEquals("", it.photo);
    }

    @Test
    public void tukarSampul() {
        Item it = with("a", "b", "c");
        ItemPhotos.makeCover(it, 1);
        assertEquals(Arrays.asList("c", "b", "a"), ItemPhotos.all(it));
    }
}
