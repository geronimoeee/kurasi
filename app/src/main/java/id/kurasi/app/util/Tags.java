package id.kurasi.app.util;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Tag bebas barang, misalnya "langka" atau "edisi terbatas". Disimpan sebagai teks dipisah koma, huruf kecil. */
public final class Tags {
    private Tags() {}

    public static final int MAX_TAGS = 12;
    public static final int MAX_LENGTH = 24;

    /** Rapikan isian: pisah di koma atau baris baru, buang tanda pagar dan spasi ganda, tanpa tag kembar. */
    public static String normalize(String raw) {
        return join(list(raw));
    }

    /** Tag dari teks tersimpan atau isian pengguna, urut seperti ditulis. */
    public static List<String> list(String raw) {
        Set<String> out = new LinkedHashSet<>();
        if (raw == null) return new ArrayList<>();
        for (String part : raw.split("[,\\n;|]")) {
            String t = clean(part);
            if (!t.isEmpty() && out.size() < MAX_TAGS) out.add(t);
        }
        return new ArrayList<>(out);
    }

    /** Satu tag yang sudah dirapikan; kosong kalau tidak ada isinya. */
    public static String clean(String part) {
        if (part == null) return "";
        String t = part.replace("#", " ").trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        if (t.length() > MAX_LENGTH) t = t.substring(0, MAX_LENGTH).trim();
        return t;
    }

    public static String join(List<String> tags) {
        StringBuilder sb = new StringBuilder();
        for (String t : tags) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(t);
        }
        return sb.toString();
    }

    public static boolean has(String stored, String tag) {
        String want = clean(tag);
        return !want.isEmpty() && list(stored).contains(want);
    }

    /** Tambahkan [tag] ke isian [raw] kalau belum ada. */
    public static String add(String raw, String tag) {
        List<String> tags = list(raw);
        String t = clean(tag);
        if (!t.isEmpty() && !tags.contains(t) && tags.size() < MAX_TAGS) tags.add(t);
        return join(tags);
    }

    /** "#langka #edisi terbatas" untuk tampilan. */
    public static String display(String stored) {
        StringBuilder sb = new StringBuilder();
        for (String t : list(stored)) {
            if (sb.length() > 0) sb.append("  ");
            sb.append('#').append(t);
        }
        return sb.toString();
    }
}
