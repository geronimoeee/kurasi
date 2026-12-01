package id.kurasi.app.data;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import id.kurasi.app.data.Models.FieldDef;

/** Memindahkan isian detail antar koleksi, karena tiap koleksi punya daftar detailnya sendiri. */
public final class FieldMap {
    private FieldMap() {}

    /**
     * Isian untuk koleksi tujuan. Sebuah isian ikut kalau tujuan punya detail dengan nama (huruf besar kecil
     * diabaikan) dan jenis yang sama; untuk jenis pilihan, isinya juga harus ada di daftar pilihan tujuan.
     */
    public static Map<Long, String> move(Map<Long, String> values, List<FieldDef> from, List<FieldDef> to) {
        Map<Long, String> out = new HashMap<>();
        for (FieldDef source : from) {
            String value = values.get(source.id);
            if (value == null || value.trim().isEmpty()) continue;
            for (FieldDef target : to) {
                if (!target.name.trim().equalsIgnoreCase(source.name.trim()) || !target.type.equals(source.type)) {
                    continue;
                }
                if (Models.T_CHOICE.equals(target.type) && !target.optionList().contains(value)) continue;
                out.put(target.id, value);
                break;
            }
        }
        return out;
    }

    /** Berapa isian yang akan hilang kalau item dengan [values] dipindah. */
    public static int lost(Map<Long, String> values, List<FieldDef> from, List<FieldDef> to) {
        int filled = 0;
        for (FieldDef f : from) {
            String v = values.get(f.id);
            if (v != null && !v.trim().isEmpty()) filled++;
        }
        return filled - move(values, from, to).size();
    }
}
