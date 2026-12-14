package id.kurasi.app.data;

import android.content.Context;
import android.database.Cursor;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import id.kurasi.app.data.Models.Stat;
import id.kurasi.app.util.Rarity;

/** Statistik dan belanja per tahun. */
class StatsRepo extends WishlistRepo {
    StatsRepo(Context c) {
        super(c);
    }

    /**
     * Belanja (harga beli menurut tanggal beli) dan hasil jual (harga jual menurut tanggal jual, tanpa barang
     * yang ditukar) tiap bulan di tahun [year]. Indeks 0 = Januari.
     */
    public long[][] yearMoney(int year) {
        long[][] out = new long[2][12];
        java.util.TimeZone tz = java.util.TimeZone.getDefault();
        long from = id.kurasi.app.util.CalendarEvents.monthStart(year, 0, tz);
        long to = id.kurasi.app.util.CalendarEvents.monthStart(year + 1, 0, tz);
        Calendar cal = Calendar.getInstance(tz);
        try (Cursor c = r().rawQuery("SELECT acquired_at, price FROM items WHERE status<>'WISHLIST' "
                + "AND acquired_at>=? AND acquired_at<?", new String[]{"" + from, "" + to})) {
            while (c.moveToNext()) {
                cal.setTimeInMillis(c.getLong(0));
                out[0][cal.get(Calendar.MONTH)] += c.getLong(1);
            }
        }
        try (Cursor c = r().rawQuery("SELECT sold_at, sold_price FROM items WHERE status='SOLD' AND trade_with='' "
                + "AND sold_at>=? AND sold_at<?", new String[]{"" + from, "" + to})) {
            while (c.moveToNext()) {
                cal.setTimeInMillis(c.getLong(0));
                out[1][cal.get(Calendar.MONTH)] += c.getLong(1);
            }
        }
        return out;
    }

    /** Belanja per koleksi di tahun [year]; koleksi tanpa belanja tidak ikut. */
    public List<Stat> yearSpendByCollection(int year) {
        java.util.TimeZone tz = java.util.TimeZone.getDefault();
        long from = id.kurasi.app.util.CalendarEvents.monthStart(year, 0, tz);
        long to = id.kurasi.app.util.CalendarEvents.monthStart(year + 1, 0, tz);
        List<Stat> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT c.name, c.color, SUM(i.price) AS total, COUNT(i._id) FROM items i "
                + "JOIN collections c ON c._id=i.collection_id WHERE i.status<>'WISHLIST' AND i.acquired_at>=? "
                + "AND i.acquired_at<? GROUP BY c._id HAVING COUNT(i._id)>0 ORDER BY total DESC",
                new String[]{"" + from, "" + to})) {
            while (c.moveToNext()) {
                Stat s = new Stat();
                s.label = c.getString(0);
                s.color = id.kurasi.app.util.Neo.soften(c.getInt(1));
                s.amount = c.getLong(2);
                s.count = c.getInt(3);
                out.add(s);
            }
        }
        return out;
    }

    /** Tahun pertama ada catatan beli atau jual; tahun ini kalau belum ada. */
    public int firstMoneyYear() {
        long first = sum("SELECT COALESCE(MIN(at),0) FROM (SELECT acquired_at AS at FROM items WHERE "
                + "status<>'WISHLIST' AND acquired_at>0 UNION ALL SELECT sold_at FROM items WHERE sold_at>0)");
        Calendar c = Calendar.getInstance();
        if (first > 0) c.setTimeInMillis(first);
        return c.get(Calendar.YEAR);
    }

    public long totalSpend() {
        return sum("SELECT COALESCE(SUM(price),0) FROM items WHERE status<>'WISHLIST'");
    }

    /** Nilai koleksi saat ini. Barang yang sudah terjual tidak dihitung lagi. */
    public long totalValue() {
        return sum("SELECT COALESCE(SUM(value),0) FROM items WHERE status='OWNED'");
    }

    /** Jumlah item berstatus Terjual. */
    public int soldCount() {
        return (int) sum("SELECT COUNT(*) FROM items WHERE status='SOLD'");
    }

    /** Jumlah item terjual yang harga jualnya sudah dicatat. */
    public int soldPricedCount() {
        return (int) sum("SELECT COUNT(*) FROM items WHERE status='SOLD' AND sold_price>0");
    }

    /**
     * Untung (positif) atau rugi (negatif) dari item terjual yang harga jualnya sudah dicatat, setelah dikurangi
     * biaya perawatannya.
     */
    public long soldProfit() {
        return sum("SELECT COALESCE(SUM(i.sold_price - i.price - COALESCE((SELECT SUM(k.amount) FROM item_costs k "
                + "WHERE k.item_id=i._id),0)),0) FROM items i WHERE i.status='SOLD' AND i.sold_price>0");
    }

    /** Modal barang yang masih dimiliki, pembanding yang adil untuk totalValue(). */
    public long ownedSpend() {
        return sum("SELECT COALESCE(SUM(price),0) FROM items WHERE status='OWNED'");
    }

    public int ownedCount() {
        return (int) sum("SELECT COUNT(*) FROM items WHERE status<>'WISHLIST'");
    }

    public int wishlistCount() {
        return (int) sum("SELECT COUNT(*) FROM items WHERE status='WISHLIST'");
    }

    public long wishlistTarget() {
        return sum("SELECT COALESCE(SUM(CASE WHEN target_price>0 THEN target_price ELSE price END),0) "
                + "FROM items WHERE status='WISHLIST'");
    }

    public List<Stat> spendByCollection() {
        List<Stat> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT c.name, c.color, COALESCE(SUM(i.price),0) AS total, COUNT(i._id) AS cnt "
                + "FROM collections c LEFT JOIN items i ON i.collection_id=c._id AND i.status<>'WISHLIST' "
                + "GROUP BY c._id ORDER BY total DESC", null)) {
            while (c.moveToNext()) {
                Stat s = new Stat();
                s.label = c.getString(0);
                s.color = id.kurasi.app.util.Neo.soften(c.getInt(1));
                s.amount = c.getLong(2);
                s.count = c.getInt(3);
                out.add(s);
            }
        }
        return out;
    }

    /** Pengeluaran per bulan untuk [months] bulan terakhir, indeks terakhir = bulan ini. */
    public long[] monthlySpend(int months) {
        long[] out = new long[months];
        Calendar start = Calendar.getInstance();
        start.set(Calendar.DAY_OF_MONTH, 1);
        start.set(Calendar.HOUR_OF_DAY, 0);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);
        start.add(Calendar.MONTH, -(months - 1));
        long from = start.getTimeInMillis();
        try (Cursor c = r().rawQuery("SELECT acquired_at, price FROM items WHERE status<>'WISHLIST' AND acquired_at>=?",
                new String[]{"" + from})) {
            Calendar cal = Calendar.getInstance();
            while (c.moveToNext()) {
                cal.setTimeInMillis(c.getLong(0));
                int idx = (cal.get(Calendar.YEAR) - start.get(Calendar.YEAR)) * 12
                        + cal.get(Calendar.MONTH) - start.get(Calendar.MONTH);
                if (idx >= 0 && idx < months) out[idx] += c.getLong(1);
            }
        }
        return out;
    }

    public long spendThisMonth() {
        long[] m = monthlySpend(1);
        return m[0];
    }

    /** Jumlah item per tier: indeks sesuai urutan enum Rarity. */
    public int[] tierCounts() {
        int[] out = new int[Rarity.values().length];
        try (Cursor c = r().rawQuery("SELECT score FROM items WHERE status<>'WISHLIST'", null)) {
            while (c.moveToNext()) out[Rarity.of(c.getInt(0)).ordinal()]++;
        }
        return out;
    }

    /** Total XP: 10 per item, 5 per foto, 2 per catatan nilai, 3 per peminjaman. */
    public int xp() {
        long items = sum("SELECT COUNT(*) FROM items WHERE status<>'WISHLIST'");
        long photos = sum("SELECT COUNT(*) FROM items WHERE status<>'WISHLIST' AND photo<>''");
        long values = sum("SELECT COUNT(*) FROM value_history");
        long loans = sum("SELECT COUNT(*) FROM loans");
        return (int) (items * 10 + photos * 5 + values * 2 + loans * 3);
    }

    /** Waktu item paling lama dibuat, 0 kalau belum ada item. */
    public long firstItemAt() {
        return sum("SELECT COALESCE(MIN(created_at),0) FROM items");
    }

    public boolean isEmpty() {
        return countRows("items") == 0;
    }
}
