package id.kurasi.app.data;

import java.util.HashMap;

import id.kurasi.app.data.Models.Item;

/** Bahan item baru dari item yang sudah ada, untuk mencatat barang yang mirip tanpa mengisi ulang. */
public final class ItemCopy {
    private ItemCopy() {}

    /**
     * Yang menggambarkan barangnya ikut disalin. Yang menempel pada satu pembelian (kode, riwayat nilai, toko, nota,
     * garansi, harga jual, pinjaman, pesanan, penerima warisan) tidak ikut. Salinan barang terjual dianggap dimiliki,
     * dan tanggal belinya [now].
     */
    public static Item of(Item src, long now) {
        Item it = new Item();
        it.collectionId = src.collectionId;
        it.name = src.name;
        it.photo = src.photo;
        it.price = src.price;
        it.condition = src.condition;
        it.status = Models.S_WISHLIST.equals(src.status) ? Models.S_WISHLIST : Models.S_OWNED;
        it.targetPrice = src.targetPrice;
        it.note = src.note;
        it.setId = src.setId;
        it.tierOverride = src.tierOverride;
        it.acquiredAt = now;
        it.location = src.location;
        it.barcode = src.barcode;
        it.tags = src.tags;
        // daftar kelengkapan barang sejenis biasanya sama; centangnya diperiksa lagi di form
        it.extras = src.extras;
        it.values = new HashMap<>(src.values);
        return it;
    }
}
