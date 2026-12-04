package id.kurasi.app.util;

import java.util.ArrayList;
import java.util.List;

import id.kurasi.app.data.Models;

/** Aturan kondisi untuk catatan kerusakan: kerusakan hanya bisa menurunkan kondisi barang. */
public final class Damages {
    private Damages() {}

    private static int rank(String condition) {
        for (int i = 0; i < Models.CONDITIONS.length; i++) {
            if (Models.CONDITIONS[i].equals(condition)) return i;
        }
        return -1;
    }

    /** [next] adalah kondisi yang dikenal dan lebih buruk dari [current]. */
    public static boolean worse(String next, String current) {
        int n = rank(next);
        return n >= 0 && n > Math.max(0, rank(current));
    }

    /** Kondisi yang bisa dipilih setelah barang rusak: yang lebih buruk dari sekarang saja. */
    public static List<String> options(String current) {
        List<String> out = new ArrayList<>();
        for (String c : Models.CONDITIONS) if (worse(c, current)) out.add(c);
        return out;
    }
}
