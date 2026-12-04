package id.kurasi.app.util;

import id.kurasi.app.data.Models.Item;

/** Saringan lanjutan di Binder. Isian kosong berarti tidak membatasi. */
public final class ItemFilter {
    /** Salah satu Models.CONDITIONS, atau kosong. */
    public String condition = "";
    public long minPrice, maxPrice;
    public boolean withPhoto, underWarranty;
    /** Satu tag (lihat Tags), atau kosong. */
    public String tag = "";

    public boolean active() {
        return !condition.isEmpty() || minPrice > 0 || maxPrice > 0 || withPhoto || underWarranty || !tag.isEmpty();
    }

    public void clear() {
        condition = "";
        minPrice = maxPrice = 0;
        withPhoto = underWarranty = false;
        tag = "";
    }

    public boolean matches(Item it, long now) {
        if (!condition.isEmpty() && !condition.equals(it.condition)) return false;
        if (minPrice > 0 && it.price < minPrice) return false;
        if (maxPrice > 0 && it.price > maxPrice) return false;
        if (withPhoto && it.photo.isEmpty()) return false;
        if (!tag.isEmpty() && !Tags.has(it.tags, tag)) return false;
        return !underWarranty || it.warrantyUntil > now;
    }
}
