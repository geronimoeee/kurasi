package id.kurasi.app.util;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import id.kurasi.app.data.Models.Item;

/** Rencana pewarisan: barang dikelompokkan menurut penerimanya. */
public final class Heirs {
    private Heirs() {}

    /**
     * Kelompok per penerima (huruf besar kecil disamakan, ejaan pertama yang dipakai), yang barangnya paling
     * banyak dulu. Barang tanpa penerima dikumpulkan di kunci kosong, selalu paling akhir.
     */
    public static Map<String, List<Item>> group(List<Item> items) {
        Map<String, String> spelling = new LinkedHashMap<>();
        Map<String, List<Item>> byKey = new LinkedHashMap<>();
        List<Item> none = new ArrayList<>();
        for (Item it : items) {
            String heir = it.heir == null ? "" : it.heir.trim();
            if (heir.isEmpty()) {
                none.add(it);
                continue;
            }
            String key = heir.toLowerCase(Locale.ROOT);
            if (!spelling.containsKey(key)) spelling.put(key, heir);
            List<Item> list = byKey.get(key);
            if (list == null) {
                list = new ArrayList<>();
                byKey.put(key, list);
            }
            list.add(it);
        }
        List<String> keys = new ArrayList<>(byKey.keySet());
        java.util.Collections.sort(keys, (a, b) -> {
            int byCount = Integer.compare(byKey.get(b).size(), byKey.get(a).size());
            return byCount != 0 ? byCount : a.compareTo(b);
        });
        Map<String, List<Item>> out = new LinkedHashMap<>();
        for (String k : keys) out.put(spelling.get(k), byKey.get(k));
        if (!none.isEmpty()) out.put("", none);
        return out;
    }

    /** Jumlah nilai barang di satu kelompok. */
    public static long value(List<Item> items) {
        long sum = 0;
        for (Item it : items) sum += Math.max(0, it.value);
        return sum;
    }
}
