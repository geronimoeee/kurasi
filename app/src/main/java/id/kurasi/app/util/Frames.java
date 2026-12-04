package id.kurasi.app.util;

/** Gaya bingkai kartu yang bisa dipilih per koleksi. */
public final class Frames {
    private Frames() {}

    public static final String STANDARD = "", HOLO = "HOLO", RETRO = "RETRO", POLAROID = "POLAROID",
            MINIMAL = "MINIMAL";
    public static final String[] KEYS = {STANDARD, HOLO, RETRO, POLAROID, MINIMAL};
    public static final String[] LABELS = {"Standar", "Holo", "Retro", "Polaroid", "Minimal"};
    public static final String[] HINTS = {
            "Warna tier dengan garis tebal dan bayangan keras.",
            "Kilau pelangi di seluruh badan kartu.",
            "Kertas krem dengan garis ganda, seperti kartu lama.",
            "Badan putih dan pita warna tier di atas.",
            "Tanpa bayangan, garis tipis, warna lebih lembut."};

    /** Kunci yang dikenal; selain itu dianggap standar, misalnya dari cadangan versi lain. */
    public static String normalize(String key) {
        for (String k : KEYS) if (k.equals(key)) return k;
        return STANDARD;
    }

    public static int indexOf(String key) {
        String k = normalize(key);
        for (int i = 0; i < KEYS.length; i++) if (KEYS[i].equals(k)) return i;
        return 0;
    }
}
