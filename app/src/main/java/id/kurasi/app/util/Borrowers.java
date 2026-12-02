package id.kurasi.app.util;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Saran nama peminjam dari riwayat. */
public final class Borrowers {
    private Borrowers() {}

    /**
     * Paling banyak [limit] nama dari [recent] (urut dari yang terbaru) yang mengandung [typed]. Nama yang hanya
     * beda huruf besar kecil dianggap sama, dan nama yang sudah diketik utuh tidak disarankan lagi.
     */
    public static List<String> suggest(List<String> recent, String typed, int limit) {
        String q = typed.trim().toLowerCase(Locale.ROOT);
        Set<String> seen = new HashSet<>();
        List<String> out = new ArrayList<>();
        for (String name : recent) {
            String key = name.trim().toLowerCase(Locale.ROOT);
            if (key.isEmpty() || key.equals(q) || !key.contains(q) || !seen.add(key)) continue;
            out.add(name.trim());
            if (out.size() == limit) break;
        }
        return out;
    }
}
