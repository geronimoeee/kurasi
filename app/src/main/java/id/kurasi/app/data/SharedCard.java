package id.kurasi.app.data;

import id.kurasi.app.data.Models.Collection;
import id.kurasi.app.data.Models.FieldDef;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.util.CardCode;

/** Kartu kiriman teman (lewat QR) yang disimpan sebagai barang incaran. */
public final class SharedCard {
    private SharedCard() {}

    /** Item wishlist baru di [col]. Rincian masuk ke detail koleksi yang namanya sama; sisanya ke catatan. */
    public static Item toWishlist(CardCode.Card c, Collection col, long now) {
        Item it = new Item();
        it.collectionId = col == null ? 0 : col.id;
        it.name = c.name;
        it.status = Models.S_WISHLIST;
        it.price = Math.max(0, c.value);
        for (String cond : Models.CONDITIONS) {
            if (cond.equalsIgnoreCase(c.condition)) it.condition = cond;
        }
        StringBuilder note = new StringBuilder();
        for (String[] d : c.details) {
            FieldDef match = null;
            if (col != null) {
                for (FieldDef f : col.fields) {
                    // detail tanggal disimpan sebagai angka, jadi teks tanggal dari kartu masuk catatan saja
                    if (f.name.trim().equalsIgnoreCase(d[0].trim()) && !Models.T_DATE.equals(f.type)) match = f;
                }
            }
            if (match != null) {
                it.values.put(match.id, d[1]);
            } else {
                if (note.length() > 0) note.append('\n');
                note.append(d[0]).append(": ").append(d[1]);
            }
        }
        if (!c.from.isEmpty()) {
            if (note.length() > 0) note.append('\n');
            note.append("Kartu dari ").append(c.from);
        }
        it.note = note.toString().trim();
        it.acquiredAt = now;
        return it;
    }
}
