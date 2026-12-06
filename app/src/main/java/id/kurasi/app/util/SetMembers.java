package id.kurasi.app.util;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Daftar isi seri: nama barang yang termasuk satu seri, disimpan satu per baris. Anggota yang belum punya tampil
 * sebagai kartu bayangan.
 */
public final class SetMembers {
    private SetMembers() {}

    /** Batas anggota satu seri, supaya tempelan teks panjang tidak membuat ribuan kartu. */
    public static final int MAX = 200;

    /** Baris yang kosong dan nama dobel (huruf besar kecil dan spasi tidak dibedakan) dibuang. */
    public static List<String> parse(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        Set<String> seen = new HashSet<>();
        for (String line : text.split("\\r?\\n")) {
            String name = line.trim().replaceAll("\\s+", " ");
            if (name.isEmpty() || !seen.add(key(name))) continue;
            out.add(name);
            if (out.size() >= MAX) break;
        }
        return out;
    }

    public static String join(List<String> members) {
        return String.join("\n", parse(String.join("\n", members)));
    }

    /** Kunci pembanding: tanpa beda huruf besar kecil, spasi, dan tanda baca. */
    public static String key(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", "");
    }

    public static boolean same(String a, String b) {
        String ka = key(a);
        return !ka.isEmpty() && ka.equals(key(b));
    }

    /**
     * Anggota yang belum ada di [have], urut seperti daftarnya. Nama yang sama persis dicocokkan dulu, lalu nama
     * barang yang diawali nama anggota, yang terpanjang dulu (misalnya "Dune, cetakan pertama" untuk "Dune").
     * Tiap barang hanya menutup satu anggota.
     */
    public static List<String> missing(List<String> members, Collection<String> have) {
        List<String> left = new ArrayList<>();
        for (String h : have) left.add(words(h));
        boolean[] found = new boolean[members.size()];
        for (int i = 0; i < members.size(); i++) found[i] = left.remove(words(members.get(i)));
        // nama anggota terpanjang dulu, supaya "Dune Messiah 2" menutup "Dune Messiah", bukan "Dune"
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < members.size(); i++) order.add(i);
        java.util.Collections.sort(order, (x, y) ->
                Integer.compare(words(members.get(y)).length(), words(members.get(x)).length()));
        for (int i : order) {
            if (found[i]) continue;
            String m = words(members.get(i));
            if (m.isEmpty()) continue;
            for (int k = 0; k < left.size(); k++) {
                if (left.get(k).startsWith(m + " ")) {
                    left.remove(k);
                    found[i] = true;
                    break;
                }
            }
        }
        List<String> out = new ArrayList<>();
        for (int i = 0; i < members.size(); i++) if (!found[i]) out.add(members.get(i));
        return out;
    }

    /** Kata-kata nama dalam huruf kecil, dipisah satu spasi, tanpa tanda baca. */
    static String words(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    /** Target seri setelah daftarnya diisi: tidak pernah lebih kecil dari jumlah anggota yang didaftar. */
    public static int target(int current, List<String> members) {
        return Math.max(current, members.size());
    }
}
