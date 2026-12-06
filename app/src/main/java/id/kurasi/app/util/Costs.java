package id.kurasi.app.util;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import id.kurasi.app.data.Models.Cost;

/** Biaya perawatan dan servis: jumlah, modal total, dan saran keterangan per jenis koleksi. */
public final class Costs {
    private Costs() {}

    public static long total(List<Cost> costs) {
        long sum = 0;
        if (costs != null) for (Cost c : costs) sum += Math.max(0, c.amount);
        return sum;
    }

    /** Biaya satu barang dari peta id ke total; 0 kalau tidak ada. */
    public static long of(Map<Long, Long> totals, long itemId) {
        if (totals == null) return 0;
        Long v = totals.get(itemId);
        return v == null ? 0 : Math.max(0, v);
    }

    /** Untung rugi penjualan setelah dikurangi harga beli dan semua biaya perawatannya. */
    public static long profit(long soldPrice, long price, long costs) {
        return soldPrice - price - Math.max(0, costs);
    }

    /** Saran keterangan biaya, mengikuti template koleksi. */
    public static List<String> suggestions(String template) {
        String t = template == null ? "" : template;
        switch (t) {
            case "SNEAKERS": return java.util.Arrays.asList("Cuci sepatu", "Unyellowing", "Ganti tali", "Sol");
            case "BUKU": return java.util.Arrays.asList("Sampul plastik", "Jilid ulang", "Silica gel");
            case "TANAMAN": return java.util.Arrays.asList("Pupuk", "Media tanam", "Ganti pot", "Obat hama");
            case "VINYL": return java.util.Arrays.asList("Sleeve dalam", "Cuci piringan", "Jarum");
            case "KAMERA": return java.util.Arrays.asList("Servis CLA", "Ganti seal", "Bersihkan jamur", "Baterai");
            case "JAM": return java.util.Arrays.asList("Servis mesin", "Ganti baterai", "Ganti tali", "Poles");
            case "FIGUR": return java.util.Arrays.asList("Display case", "Perbaikan cat", "Aksesori");
            case "KARTU": return java.util.Arrays.asList("Sleeve", "Toploader", "Grading");
            case "PARFUM": return Collections.singletonList("Kotak simpan");
            default: return java.util.Arrays.asList("Servis", "Suku cadang", "Pembersihan");
        }
    }
}
