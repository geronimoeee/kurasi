package id.kurasi.app.util;

/**
 * Koleksi pintar: seluruh saringan Binder (koleksi, tier, status, urutan, saringan lanjutan, dan kata pencarian)
 * yang disimpan dengan nama. Disimpan sebagai satu baris teks supaya mudah ikut dicadangkan.
 */
public final class SmartFilter {
    /** Versi 2 menambah tag; teks versi 1 tetap bisa dibaca. */
    private static final String VERSION = "2";

    public long collection;
    /** 0 = semua, selain itu urutan Rarity + 1. */
    public int tier;
    /** Indeks status di Binder: 0 semua, 1 dimiliki, 2 dipinjam, 3 terjual, 4 favorit. */
    public int status;
    public int sort;
    public String query = "";
    public final ItemFilter advanced = new ItemFilter();

    /** True kalau tidak ada yang disaring sama sekali, jadi tidak layak disimpan. */
    public boolean isEmpty() {
        return collection == 0 && tier == 0 && status == 0 && query.trim().isEmpty() && !advanced.active();
    }

    /** Saringan tier, status, dan saringan lanjutan untuk satu barang (koleksi dan kata dicari lewat Repo). */
    public boolean matches(id.kurasi.app.data.Models.Item it, long now) {
        if (tier > 0 && Rarity.of(it.score).ordinal() != tier - 1) return false;
        if (status == 1 && !id.kurasi.app.data.Models.S_OWNED.equals(it.status)) return false;
        if (status == 2 && !it.loaned) return false;
        if (status == 3 && !id.kurasi.app.data.Models.S_SOLD.equals(it.status)) return false;
        if (status == 4 && !it.favorite) return false;
        return advanced.matches(it, now);
    }

    public String encode() {
        return VERSION + "|" + collection + "|" + tier + "|" + status + "|" + sort + "|" + advanced.condition
                + "|" + advanced.minPrice + "|" + advanced.maxPrice + "|" + (advanced.withPhoto ? 1 : 0)
                + "|" + (advanced.underWarranty ? 1 : 0) + "|" + advanced.tag + "|" + query;
    }

    /** Kebalikan encode(). Teks rusak menghasilkan saringan kosong, bukan galat. */
    public static SmartFilter decode(String spec) {
        SmartFilter f = new SmartFilter();
        if (spec == null) return f;
        // versi 1 belum punya tag; kata pencarian di bagian akhir boleh berisi "|"
        boolean v1 = spec.startsWith("1|");
        int parts = v1 ? 11 : 12;
        String[] p = spec.split("\\|", parts);
        if (p.length < parts || !(v1 || VERSION.equals(p[0]))) return f;
        try {
            f.collection = Long.parseLong(p[1]);
            f.tier = Integer.parseInt(p[2]);
            f.status = Integer.parseInt(p[3]);
            f.sort = Integer.parseInt(p[4]);
            f.advanced.condition = p[5];
            f.advanced.minPrice = Long.parseLong(p[6]);
            f.advanced.maxPrice = Long.parseLong(p[7]);
            f.advanced.withPhoto = "1".equals(p[8]);
            f.advanced.underWarranty = "1".equals(p[9]);
            if (v1) {
                f.query = p[10];
            } else {
                f.advanced.tag = Tags.clean(p[10]);
                f.query = p[11];
            }
        } catch (NumberFormatException e) {
            return new SmartFilter();
        }
        return f;
    }

    /** Sama persis dengan [other], dipakai untuk mengetahui koleksi pintar mana yang sedang aktif. */
    public boolean sameAs(SmartFilter other) {
        return other != null && encode().equals(other.encode());
    }
}
