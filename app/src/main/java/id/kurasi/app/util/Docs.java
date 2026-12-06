package id.kurasi.app.util;

import java.util.Locale;

/** Dokumen terlampir pada barang: jenis yang diterima, batas ukuran, dan nama tampilan. */
public final class Docs {
    private Docs() {}

    public static final String KIND_PDF = "PDF", KIND_IMAGE = "IMG";
    /** Batas ukuran satu dokumen dan jumlah dokumen per barang, supaya cadangan tidak membengkak. */
    public static final long MAX_BYTES = 25L * 1024 * 1024;
    public static final int MAX_PER_ITEM = 30;
    private static final int MAX_NAME = 60;

    /** KIND_PDF, KIND_IMAGE, atau null kalau jenisnya tidak diterima. [mime] boleh kosong; namanya jadi petunjuk. */
    public static String kindOf(String mime, String name) {
        String m = mime == null ? "" : mime.toLowerCase(Locale.ROOT);
        String n = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if (m.equals("application/pdf") || (m.isEmpty() || m.equals("application/octet-stream")) && n.endsWith(".pdf")) {
            return KIND_PDF;
        }
        if (m.startsWith("image/")) return KIND_IMAGE;
        if (m.isEmpty() && (n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") || n.endsWith(".webp"))) {
            return KIND_IMAGE;
        }
        return null;
    }

    /** Nama tampilan dari nama berkas: tanpa akhiran, spasi dirapikan, paling panjang 60 huruf. */
    public static String displayName(String fileName) {
        String n = fileName == null ? "" : fileName.trim();
        int dot = n.lastIndexOf('.');
        if (dot >= 0 && n.length() - dot <= 5) n = n.substring(0, dot);
        n = n.replaceAll("[\s_]+", " ").trim();
        if (n.length() > MAX_NAME) n = n.substring(0, MAX_NAME).trim();
        return n.isEmpty() ? "Dokumen" : n;
    }

    /** Ukuran yang enak dibaca: "850 KB" atau "2,4 MB". */
    public static String sizeText(long bytes) {
        if (bytes < 1024) return Math.max(0, bytes) + " B";
        if (bytes < 1024 * 1024) return Math.round(bytes / 1024f) + " KB";
        return String.format(new Locale("id", "ID"), "%.1f MB", bytes / 1048576f);
    }
}
