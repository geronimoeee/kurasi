package id.kurasi.app.util;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;

import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;

/** Keranjang scan beruntun: barang yang akan dipinjamkan atau dikembalikan sekaligus. */
public final class ScanBasket {
    public enum Result { ADDED, ALREADY, NOT_OWNED, ON_LOAN, NOT_ON_LOAN }

    private final boolean returning;
    private final Map<Long, Item> items = new LinkedHashMap<>();

    /** [returning] true untuk mengembalikan, false untuk meminjamkan. */
    public ScanBasket(boolean returning) {
        this.returning = returning;
    }

    public Result add(Item it) {
        if (items.containsKey(it.id)) return Result.ALREADY;
        if (returning) {
            if (!it.loaned) return Result.NOT_ON_LOAN;
        } else {
            if (!Models.S_OWNED.equals(it.status)) return Result.NOT_OWNED;
            if (it.loaned) return Result.ON_LOAN;
        }
        items.put(it.id, it);
        return Result.ADDED;
    }

    public List<Long> ids() {
        return new ArrayList<>(items.keySet());
    }

    public int size() {
        return items.size();
    }
}
