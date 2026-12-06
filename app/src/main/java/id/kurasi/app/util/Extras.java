package id.kurasi.app.util;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Kelengkapan barang: dus, nota, kartu garansi, aksesori, dan sejenisnya, masing-masing ada atau tidak.
 * Disimpan sebagai satu teks "Dus=1;Nota=0", urutannya mengikuti urutan dicatat.
 */
public final class Extras {
    private Extras() {}

    /** Batas jumlah kelengkapan per barang dan panjang namanya. */
    public static final int MAX = 12, NAME_MAX = 30;
    /** Tambahan skor kartu kalau semua kelengkapannya ada; sebagian ada mendapat sebagian. */
    public static final int BONUS = 5;

    public static final class Part {
        public final String name;
        public final boolean have;

        public Part(String name, boolean have) {
            this.name = name;
            this.have = have;
        }
    }

    /** Nama yang aman disimpan: tanpa pemisah, spasi dirapikan, paling panjang NAME_MAX. */
    public static String clean(String name) {
        if (name == null) return "";
        String s = name.replace(';', ' ').replace('=', ' ').replace('\n', ' ').replace('\r', ' ')
                .replaceAll("\\s+", " ").trim();
        if (s.length() > NAME_MAX) s = s.substring(0, NAME_MAX).trim();
        return s;
    }

    public static List<Part> parse(String text) {
        List<Part> out = new ArrayList<>();
        if (text == null || text.trim().isEmpty()) return out;
        Set<String> seen = new HashSet<>();
        for (String piece : text.split(";")) {
            int eq = piece.lastIndexOf('=');
            String name = clean(eq < 0 ? piece : piece.substring(0, eq));
            boolean have = eq >= 0 && "1".equals(piece.substring(eq + 1).trim());
            if (name.isEmpty() || !seen.add(name.toLowerCase(Locale.ROOT))) continue;
            out.add(new Part(name, have));
            if (out.size() == MAX) break;
        }
        return out;
    }

    public static String encode(List<Part> parts) {
        StringBuilder sb = new StringBuilder();
        Set<String> seen = new HashSet<>();
        int n = 0;
        for (Part p : parts) {
            String name = clean(p.name);
            if (name.isEmpty() || !seen.add(name.toLowerCase(Locale.ROOT))) continue;
            if (sb.length() > 0) sb.append(';');
            sb.append(name).append('=').append(p.have ? '1' : '0');
            if (++n == MAX) break;
        }
        return sb.toString();
    }

    public static String normalize(String text) {
        return encode(parse(text));
    }

    /** Tambah kelengkapan baru dengan tanda ada [have]. Nama yang sudah ada tidak ditambah lagi. */
    public static String add(String text, String name, boolean have) {
        List<Part> parts = parse(text);
        String clean = clean(name);
        if (clean.isEmpty()) return encode(parts);
        for (Part p : parts) if (p.name.equalsIgnoreCase(clean)) return encode(parts);
        parts.add(new Part(clean, have));
        return encode(parts);
    }

    /** Ganti tanda ada atau tidaknya satu kelengkapan. */
    public static String set(String text, String name, boolean have) {
        List<Part> parts = parse(text);
        for (int i = 0; i < parts.size(); i++) {
            if (parts.get(i).name.equalsIgnoreCase(name)) parts.set(i, new Part(parts.get(i).name, have));
        }
        return encode(parts);
    }

    public static String remove(String text, String name) {
        List<Part> parts = parse(text);
        List<Part> kept = new ArrayList<>();
        for (Part p : parts) if (!p.name.equalsIgnoreCase(name)) kept.add(p);
        return encode(kept);
    }

    /** {jumlah yang ada, jumlah yang dicatat}. */
    public static int[] count(String text) {
        int have = 0, total = 0;
        for (Part p : parse(text)) {
            total++;
            if (p.have) have++;
        }
        return new int[]{have, total};
    }

    /** Tambahan skor: 0 kalau belum dicatat, BONUS kalau semua ada. */
    public static int bonus(String text) {
        int[] c = count(text);
        if (c[1] == 0) return 0;
        return Math.round(BONUS * c[0] / (float) c[1]);
    }

    /** "Lengkap 5 dari 5", "3 dari 5 ada"; kosong kalau belum dicatat. */
    public static String summary(String text) {
        int[] c = count(text);
        if (c[1] == 0) return "";
        return c[0] == c[1] ? "Lengkap " + c[0] + " dari " + c[1] : c[0] + " dari " + c[1] + " ada";
    }

    /** Baris kelengkapan untuk iklan jual: "dus, nota (tanpa charger)"; kosong kalau belum dicatat. */
    public static String adText(String text) {
        List<String> have = new ArrayList<>(), missing = new ArrayList<>();
        for (Part p : parse(text)) (p.have ? have : missing).add(p.name.toLowerCase(Locale.ROOT));
        if (have.isEmpty() && missing.isEmpty()) return "";
        if (have.isEmpty()) return "barang saja (tanpa " + join(missing) + ")";
        if (missing.isEmpty()) return "lengkap: " + join(have);
        return join(have) + " (tanpa " + join(missing) + ")";
    }

    private static String join(List<String> parts) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) sb.append(i == parts.size() - 1 ? " dan " : ", ");
            sb.append(parts.get(i));
        }
        return sb.toString();
    }

    /** Saran kelengkapan sesuai jenis koleksi (kunci template), untuk diketuk saat mengisi. */
    public static List<String> suggestions(String templateKey) {
        String[] list;
        switch (templateKey == null ? "" : templateKey) {
            case "SNEAKERS": list = new String[]{"Dus", "Kertas pembungkus", "Tali cadangan", "Nota"}; break;
            case "BUKU": list = new String[]{"Sampul plastik", "Tanda tangan penulis", "Pembatas buku"}; break;
            case "TANAMAN": list = new String[]{"Pot asli", "Label nama"}; break;
            case "VINYL": list = new String[]{"Sampul dalam", "Sisipan lirik", "Poster", "Obi"}; break;
            case "KAMERA": list = new String[]{"Dus", "Tali", "Tutup lensa", "Baterai", "Charger", "Buku panduan", "Nota"};
                break;
            case "FIGUR": list = new String[]{"Dus", "Aksesori", "Stand", "Plastik segel"}; break;
            case "JAM": list = new String[]{"Dus", "Kartu garansi", "Buku panduan", "Mata rantai cadangan", "Nota"};
                break;
            case "KARTU": list = new String[]{"Sleeve", "Toploader", "Sertifikat grading"}; break;
            case "PARFUM": list = new String[]{"Dus", "Tutup", "Nota"}; break;
            default: list = new String[]{"Dus", "Nota", "Kartu garansi", "Buku panduan", "Aksesori"};
        }
        List<String> out = new ArrayList<>();
        for (String s : list) out.add(s);
        return out;
    }
}
