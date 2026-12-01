package id.kurasi.app.util;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import id.kurasi.app.data.Models.Item;

public class ItemRankTest {
    private static Item item(String name, long price, long value) {
        Item it = new Item();
        it.name = name;
        it.price = price;
        it.value = value;
        return it;
    }

    private static String names(List<Item> items) {
        List<String> out = new ArrayList<>();
        for (Item it : items) out.add(it.name);
        return String.join(",", out);
    }

    private final List<Item> items = Arrays.asList(
            item("a", 100, 150), item("b", 500, 400), item("c", 200, 900), item("d", 0, 300), item("e", 0, 0));

    @Test
    public void palingMahalDiurutkanDariNilai() {
        assertEquals("c,b,d", names(ItemRank.mostValuable(items, 3)));
        assertEquals("c,b,d,a", names(ItemRank.mostValuable(items, 10)));
    }

    @Test
    public void kenaikanHanyaUntukYangNaikDanPunyaHargaBeli() {
        assertEquals("c,a", names(ItemRank.biggestGain(items, 5)));
        assertEquals("c", names(ItemRank.biggestGain(items, 1)));
    }
}
