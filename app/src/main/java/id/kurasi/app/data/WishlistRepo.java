package id.kurasi.app.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.util.ArrayList;
import java.util.List;
import id.kurasi.app.data.Models.Item;

/** Jual beli: tawaran pembeli, harga incaran, kartu bayangan seri, dan pre-order. */
class WishlistRepo extends ItemDetailRepo {
    WishlistRepo(Context c) {
        super(c);
    }

    /** Tawaran satu barang, yang tertinggi dulu. */
    public List<Models.Offer> offersOf(long itemId) {
        List<Models.Offer> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT _id, buyer, amount, at, note FROM item_offers WHERE item_id=? "
                + "ORDER BY amount DESC, at DESC, _id DESC", new String[]{"" + itemId})) {
            while (c.moveToNext()) {
                Models.Offer m = new Models.Offer();
                m.id = c.getLong(0);
                m.itemId = itemId;
                m.buyer = c.getString(1);
                m.amount = c.getLong(2);
                m.at = c.getLong(3);
                m.note = c.getString(4);
                out.add(m);
            }
        }
        return out;
    }

    public long addOffer(long itemId, String buyer, long amount, long at, String note) {
        ContentValues v = new ContentValues();
        v.put("item_id", itemId);
        v.put("buyer", buyer == null ? "" : buyer.trim());
        v.put("amount", Math.max(0, amount));
        v.put("at", at);
        v.put("note", note == null ? "" : note.trim());
        return w().insertOrThrow("item_offers", null, v);
    }

    public void deleteOffer(long id) {
        w().delete("item_offers", "_id=?", new String[]{"" + id});
    }

    /**
     * Jual barang yang dimiliki kepada penawar: status jadi terjual dengan harga sebesar tawarannya. Mengembalikan
     * false kalau barang atau tawarannya sudah tidak ada, atau barangnya bukan lagi milik. Pinjamannya ditutup.
     */
    public boolean sellToOffer(long itemId, long offerId, long now) {
        SQLiteDatabase d = w();
        d.beginTransaction();
        try {
            Item it = item(itemId);
            if (it == null || !Models.S_OWNED.equals(it.status)) return false;
            long amount = -1;
            try (Cursor c = d.rawQuery("SELECT amount FROM item_offers WHERE _id=? AND item_id=?",
                    new String[]{"" + offerId, "" + itemId})) {
                if (c.moveToFirst()) amount = c.getLong(0);
            }
            if (amount < 0) return false;
            it.status = Models.S_SOLD;
            it.soldPrice = amount;
            it.soldAt = now;
            saveItem(it);
            d.setTransactionSuccessful();
            return true;
        } finally {
            d.endTransaction();
        }
    }

    /** Harga yang pernah dicatat, dari yang paling lama. */
    public List<Models.PricePoint> pricesOf(long itemId) {
        List<Models.PricePoint> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT _id, at, price, store FROM price_log WHERE item_id=? "
                + "ORDER BY at, _id", new String[]{"" + itemId})) {
            while (c.moveToNext()) {
                Models.PricePoint m = new Models.PricePoint();
                m.id = c.getLong(0);
                m.itemId = itemId;
                m.at = c.getLong(1);
                m.price = c.getLong(2);
                m.store = c.getString(3);
                out.add(m);
            }
        }
        return out;
    }

    /**
     * Catat harga terbaru barang incaran dan jadikan harga barangnya, supaya pengingat target harga ikut berlaku.
     * Pada pencatatan pertama, harga lama barang dicatat dulu sebagai titik awal. Mengembalikan false kalau
     * barangnya bukan barang incaran atau harganya tidak valid.
     */
    public boolean recordPrice(long itemId, long price, String store, long at) {
        if (price <= 0) return false;
        SQLiteDatabase d = w();
        d.beginTransaction();
        try {
            Item it = item(itemId);
            if (it == null || !Models.S_WISHLIST.equals(it.status)) return false;
            String shop = store == null ? "" : store.trim();
            if (it.price > 0 && countRows(d, "price_log", itemId) == 0) {
                long seedAt = it.acquiredAt > 0 && it.acquiredAt < at ? it.acquiredAt : at - 1;
                insertPrice(d, itemId, seedAt, it.price, it.store == null ? "" : it.store);
            }
            insertPrice(d, itemId, at, price, shop);
            it.price = price;
            if (!shop.isEmpty()) it.store = shop;
            saveItem(it);
            d.setTransactionSuccessful();
            return true;
        } finally {
            d.endTransaction();
        }
    }

    private static void insertPrice(SQLiteDatabase d, long itemId, long at, long price, String store) {
        ContentValues v = new ContentValues();
        v.put("item_id", itemId);
        v.put("at", at);
        v.put("price", price);
        v.put("store", store);
        d.insertOrThrow("price_log", null, v);
    }

    /** Hapus satu catatan harga. Harga barangnya sendiri tidak diubah. */
    public void deletePrice(long id) {
        w().delete("price_log", "_id=?", new String[]{"" + id});
    }

    /** Nama barang yang dimiliki di satu seri (yang dihitung di progresnya). */
    public List<String> setOwnedNames(long setId) {
        List<String> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT name FROM items WHERE set_id=? AND status='OWNED'",
                new String[]{"" + setId})) {
            while (c.moveToNext()) out.add(c.getString(0));
        }
        return out;
    }

    /** Barang incaran menurut kunci namanya (util.SetMembers.key), untuk menandai kartu bayangan. */
    public java.util.Map<String, Long> wishlistByName() {
        java.util.Map<String, Long> out = new java.util.HashMap<>();
        try (Cursor c = r().rawQuery("SELECT _id, name FROM items WHERE status='WISHLIST' ORDER BY _id DESC", null)) {
            while (c.moveToNext()) out.put(id.kurasi.app.util.SetMembers.key(c.getString(1)), c.getLong(0));
        }
        return out;
    }

    /** Koleksi yang paling banyak dipakai barang di satu seri; 0 kalau serinya masih kosong. */
    public long setCollection(long setId) {
        return sum("SELECT COALESCE((SELECT collection_id FROM items WHERE set_id=" + setId
                + " GROUP BY collection_id ORDER BY COUNT(*) DESC, collection_id LIMIT 1),0)");
    }

    /** Batalkan barang incaran yang baru saja dibuat. Barang selain incaran tidak disentuh. */
    public void discardWishlist(long id) {
        w().delete("items", "_id=? AND status='WISHLIST'", new String[]{"" + id});
    }

    /** Barang yang masih dipesan: pelunasan terdekat dulu, lalu perkiraan tiba terdekat. */
    public List<Item> onOrder() {
        return readItems(ITEM_SELECT + " WHERE i.status='OWNED' AND i.on_order=1"
                + " ORDER BY i.pay_due=0, i.pay_due ASC, i.arrive_eta=0, i.arrive_eta ASC, i.name COLLATE NOCASE",
                null);
    }

    /** Pesanan yang belum lunas dan tenggat pelunasannya paling lambat [to]. */
    public List<Item> payDueBefore(long to) {
        return readItems(ITEM_SELECT + " WHERE i.status='OWNED' AND i.on_order=1 AND i.pay_due>0 AND i.pay_due<=?"
                + " AND (i.price=0 OR i.deposit<i.price) ORDER BY i.pay_due ASC", new String[]{"" + to});
    }

    /** Pesanan yang perkiraan tibanya paling lambat [to] tetapi belum ditandai datang. */
    public List<Item> arrivalsBefore(long to) {
        return readItems(ITEM_SELECT + " WHERE i.status='OWNED' AND i.on_order=1 AND i.arrive_eta>0"
                + " AND i.arrive_eta<=? ORDER BY i.arrive_eta ASC", new String[]{"" + to});
    }

    /** Pesanan sudah datang: catatan pesanannya dibersihkan, tanggal belinya tetap tanggal pesan. */
    public void markArrived(long itemId) {
        ContentValues v = new ContentValues();
        v.put("on_order", 0);
        v.put("deposit", 0);
        v.put("pay_due", 0);
        v.put("arrive_eta", 0);
        w().update("items", v, "_id=?", new String[]{"" + itemId});
    }

    /** Batalkan markArrived, untuk tombol urungkan. */
    public void restoreOrder(long itemId, long deposit, long payDue, long arriveEta) {
        ContentValues v = new ContentValues();
        v.put("on_order", 1);
        v.put("deposit", Math.max(0, deposit));
        v.put("pay_due", Math.max(0, payDue));
        v.put("arrive_eta", Math.max(0, arriveEta));
        w().update("items", v, "_id=? AND status='OWNED'", new String[]{"" + itemId});
    }

    /** Catat pembayaran pesanan sebesar [amount]. Mengembalikan jumlah yang sudah dibayar sekarang. */
    public long addPayment(long itemId, long amount) {
        Item it = item(itemId);
        if (it == null || !it.onOrder) return 0;
        long paid = id.kurasi.app.util.PreOrder.clampDeposit(it.price, it.deposit + amount);
        ContentValues v = new ContentValues();
        v.put("deposit", paid);
        w().update("items", v, "_id=?", new String[]{"" + itemId});
        return paid;
    }

    /** Pasang jumlah yang sudah dibayar, untuk tombol urungkan. */
    public void setDeposit(long itemId, long deposit) {
        ContentValues v = new ContentValues();
        v.put("deposit", Math.max(0, deposit));
        w().update("items", v, "_id=? AND on_order=1", new String[]{"" + itemId});
    }
}
