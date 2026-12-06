package id.kurasi.app.util;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import id.kurasi.app.data.Models.Collection;

/**
 * Terjemahkan label benda dari ML Kit (bahasa Inggris) menjadi saran tag dan koleksi. Label yang tidak dikenal
 * dilewati, supaya tag tidak tercampur bahasa Inggris.
 */
public final class PhotoLabels {
    private PhotoLabels() {}

    /** {kata dalam label (huruf kecil), tag Indonesia, kunci template atau kosong}. Dicocokkan berurutan. */
    private static final String[][] MAP = {
            {"sneaker", "sepatu", "SNEAKERS"}, {"shoe", "sepatu", "SNEAKERS"}, {"footwear", "sepatu", "SNEAKERS"},
            {"boot", "sepatu", "SNEAKERS"}, {"sandal", "sandal", ""},
            {"comic", "komik", "BUKU"}, {"book", "buku", "BUKU"}, {"magazine", "majalah", "BUKU"},
            {"novel", "buku", "BUKU"},
            {"houseplant", "tanaman", "TANAMAN"}, {"cactus", "kaktus", "TANAMAN"}, {"flowerpot", "tanaman", "TANAMAN"},
            {"bonsai", "bonsai", "TANAMAN"}, {"plant", "tanaman", "TANAMAN"}, {"flower", "bunga", "TANAMAN"},
            {"leaf", "tanaman", "TANAMAN"},
            {"vinyl", "piringan hitam", "VINYL"}, {"gramophone", "piringan hitam", "VINYL"},
            {"turntable", "piringan hitam", "VINYL"}, {"musical instrument", "musik", ""}, {"guitar", "gitar", ""},
            {"camera", "kamera", "KAMERA"}, {"lens", "lensa", "KAMERA"},
            {"action figure", "figur", "FIGUR"}, {"figurine", "figur", "FIGUR"}, {"toy", "mainan", "FIGUR"},
            {"doll", "boneka", "FIGUR"}, {"lego", "lego", "FIGUR"}, {"stuffed", "boneka", "FIGUR"},
            {"teddy", "boneka", "FIGUR"},
            {"wristwatch", "jam tangan", "JAM"}, {"watch", "jam tangan", "JAM"}, {"clock", "jam", ""},
            {"trading card", "kartu", "KARTU"}, {"playing card", "kartu", "KARTU"},
            {"perfume", "parfum", "PARFUM"}, {"cosmetics", "kosmetik", "PARFUM"},
            {"handbag", "tas", ""}, {"bag", "tas", ""}, {"backpack", "tas", ""}, {"jacket", "pakaian", ""},
            {"shirt", "pakaian", ""}, {"jersey", "jersey", ""}, {"hat", "topi", ""}, {"cap", "topi", ""},
            {"sunglasses", "kacamata", ""}, {"glasses", "kacamata", ""}, {"jewelry", "perhiasan", ""},
            {"necklace", "perhiasan", ""}, {"ring", "perhiasan", ""}, {"coin", "koin", ""}, {"stamp", "perangko", ""},
            {"mug", "gelas", ""}, {"cup", "gelas", ""}, {"pottery", "keramik", ""}, {"vase", "keramik", ""},
            {"painting", "lukisan", ""}, {"poster", "poster", ""}, {"bicycle", "sepeda", ""}, {"car", "otomotif", ""},
            {"motorcycle", "otomotif", ""}, {"laptop", "elektronik", ""}, {"computer", "elektronik", ""},
            {"mobile phone", "elektronik", ""}, {"headphones", "audio", ""}, {"joystick", "gim", ""},
            {"video game", "gim", ""}, {"ball", "olahraga", ""}, {"knife", "pisau", ""},
    };

    /** Kata Indonesia di nama koleksi buatan sendiri yang cocok dengan tiap template. */
    private static final String[][] NAME_HINTS = {
            {"SNEAKERS", "sepatu", "sneaker"}, {"BUKU", "buku", "komik"}, {"TANAMAN", "tanaman", "bunga"},
            {"VINYL", "vinyl", "piringan"}, {"KAMERA", "kamera", "lensa"}, {"FIGUR", "figur", "mainan"},
            {"JAM", "jam", "arloji"}, {"KARTU", "kartu", "card"}, {"PARFUM", "parfum", "wangi"},
    };

    public static final class Suggestion {
        /** Tag Indonesia, tanpa duplikat, urut keyakinan labelnya. */
        public final List<String> tags = new ArrayList<>();
        /** Kunci template yang paling cocok, kosong kalau tidak ada. */
        public String template = "";
    }

    /** [labels] urut dari yang paling yakin. */
    public static Suggestion suggest(List<String> labels) {
        Suggestion s = new Suggestion();
        Set<String> tags = new LinkedHashSet<>();
        for (String raw : labels) {
            if (raw == null) continue;
            String label = raw.toLowerCase(Locale.ROOT).trim();
            for (String[] m : MAP) {
                if (!matches(label, m[0])) continue;
                tags.add(m[1]);
                if (s.template.isEmpty() && !m[2].isEmpty()) s.template = m[2];
                break;
            }
        }
        s.tags.addAll(tags);
        return s;
    }

    /** Kata utuh: "car" cocok dengan "car" dan "sports car", tidak dengan "card" atau "carpet". */
    static boolean matches(String label, String word) {
        int at = label.indexOf(word);
        while (at >= 0) {
            boolean startOk = at == 0 || !Character.isLetter(label.charAt(at - 1));
            int end = at + word.length();
            // jamak bahasa Inggris tetap cocok: "books", "watches"
            boolean endOk = end == label.length() || !Character.isLetter(label.charAt(end))
                    || label.substring(end).matches("(s|es)(\\W.*)?");
            if (startOk && endOk) return true;
            at = label.indexOf(word, at + 1);
        }
        return false;
    }

    /** Koleksi yang cocok dengan [template]: dari template yang sama, atau namanya memuat kata yang sesuai. */
    public static Collection collectionFor(String template, List<Collection> cols) {
        if (template == null || template.isEmpty()) return null;
        for (Collection c : cols) if (template.equals(c.template)) return c;
        for (String[] h : NAME_HINTS) {
            if (!h[0].equals(template)) continue;
            for (Collection c : cols) {
                String name = c.name.toLowerCase(Locale.ROOT);
                for (int i = 1; i < h.length; i++) if (name.contains(h[i])) return c;
            }
        }
        return null;
    }
}
