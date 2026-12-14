package id.kurasi.app.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.util.ArrayList;
import java.util.List;
import id.kurasi.app.data.Models.Loan;

/** Peminjaman: barang yang dipinjamkan dan barang teman yang sedang dipinjam. */
class LoanRepo extends CollectionRepo {
    LoanRepo(Context c) {
        super(c);
    }

    private boolean isOnOrder(SQLiteDatabase d, long itemId) {
        try (Cursor c = d.rawQuery("SELECT on_order FROM items WHERE _id=?", new String[]{"" + itemId})) {
            return c.moveToFirst() && c.getInt(0) != 0;
        }
    }

    String statusOf(SQLiteDatabase d, long itemId) {
        try (Cursor c = d.rawQuery("SELECT status FROM items WHERE _id=?", new String[]{"" + itemId})) {
            return c.moveToFirst() ? c.getString(0) : null;
        }
    }

    /** Barang teman yang masih di tangan kita (tenggat terdekat dulu), atau yang sudah dikembalikan (terbaru dulu). */
    public List<Models.Borrowed> borrowed(boolean active) {
        String sql = active
                ? "SELECT * FROM borrowed_items WHERE returned_at=0 ORDER BY due_at=0, due_at ASC, borrowed_at DESC"
                : "SELECT * FROM borrowed_items WHERE returned_at>0 ORDER BY returned_at DESC LIMIT 30";
        return readBorrowed(sql, null);
    }

    /** Barang teman yang tenggatnya paling lambat [to] dan belum dikembalikan. */
    public List<Models.Borrowed> borrowedDueBefore(long to) {
        return readBorrowed("SELECT * FROM borrowed_items WHERE returned_at=0 AND due_at>0 AND due_at<=?"
                + " ORDER BY due_at ASC", new String[]{"" + to});
    }

    private List<Models.Borrowed> readBorrowed(String sql, String[] args) {
        List<Models.Borrowed> out = new ArrayList<>();
        try (Cursor c = r().rawQuery(sql, args)) {
            while (c.moveToNext()) {
                Models.Borrowed b = new Models.Borrowed();
                b.id = c.getLong(c.getColumnIndexOrThrow("_id"));
                b.name = c.getString(c.getColumnIndexOrThrow("name"));
                b.owner = c.getString(c.getColumnIndexOrThrow("owner"));
                b.borrowedAt = c.getLong(c.getColumnIndexOrThrow("borrowed_at"));
                b.dueAt = c.getLong(c.getColumnIndexOrThrow("due_at"));
                b.returnedAt = c.getLong(c.getColumnIndexOrThrow("returned_at"));
                b.note = c.getString(c.getColumnIndexOrThrow("note"));
                out.add(b);
            }
        }
        return out;
    }

    public long addBorrowed(String name, String owner, long borrowedAt, long dueAt, String note) {
        ContentValues v = new ContentValues();
        v.put("name", name.trim());
        v.put("owner", owner == null ? "" : owner.trim());
        v.put("borrowed_at", borrowedAt);
        v.put("due_at", Math.max(0, dueAt));
        v.put("note", note == null ? "" : note.trim());
        return w().insertOrThrow("borrowed_items", null, v);
    }

    public void updateBorrowed(long id, String name, String owner, long dueAt, String note) {
        ContentValues v = new ContentValues();
        v.put("name", name.trim());
        v.put("owner", owner == null ? "" : owner.trim());
        v.put("due_at", Math.max(0, dueAt));
        v.put("note", note == null ? "" : note.trim());
        w().update("borrowed_items", v, "_id=?", new String[]{"" + id});
    }

    /** Tandai sudah dikembalikan ke pemiliknya; 0 berarti batal dikembalikan. */
    public void setBorrowedReturned(long id, long at) {
        ContentValues v = new ContentValues();
        v.put("returned_at", Math.max(0, at));
        w().update("borrowed_items", v, "_id=?", new String[]{"" + id});
    }

    public void deleteBorrowed(long id) {
        w().delete("borrowed_items", "_id=?", new String[]{"" + id});
    }

    /** Dipanggil saat semua data dihapus: barang teman tidak terhubung ke koleksi, jadi tidak ikut terhapus sendiri. */
    public void clearBorrowed() {
        w().delete("borrowed_items", null, null);
    }

    public Loan activeLoan(long itemId) {
        try (Cursor c = r().rawQuery("SELECT * FROM loans WHERE item_id=? AND returned_at=0 ORDER BY _id DESC LIMIT 1",
                new String[]{"" + itemId})) {
            return c.moveToFirst() ? readLoan(c) : null;
        }
    }

    public long startLoan(long itemId, String borrower, long dueAt) {
        ContentValues v = new ContentValues();
        v.put("item_id", itemId);
        v.put("borrower", borrower);
        v.put("loaned_at", System.currentTimeMillis());
        v.put("due_at", dueAt);
        v.put("returned_at", 0);
        return w().insertOrThrow("loans", null, v);
    }

    public void returnLoan(long loanId) {
        ContentValues v = new ContentValues();
        v.put("returned_at", System.currentTimeMillis());
        w().update("loans", v, "_id=?", new String[]{"" + loanId});
    }

    /** Barang yang sudah terjual atau di wishlist tidak ada di tangan siapa pun lagi: tutup pinjamannya. */
    void closeStrayLoans(SQLiteDatabase d) {
        ContentValues v = new ContentValues();
        v.put("returned_at", System.currentTimeMillis());
        d.update("loans", v, "returned_at=0 AND item_id IN (SELECT _id FROM items WHERE status<>'OWNED')", null);
    }

    /** Pinjamkan beberapa barang sekaligus. Yang tidak di tangan (sudah dipinjam atau bukan milik) dilewati. */
    public int startLoans(java.util.Collection<Long> ids, String borrower, long dueAt) {
        SQLiteDatabase d = w();
        int count = 0;
        d.beginTransaction();
        try {
            for (long id : ids) {
                if (!Models.S_OWNED.equals(statusOf(d, id)) || isOnOrder(d, id) || activeLoan(id) != null) continue;
                startLoan(id, borrower, dueAt);
                count++;
            }
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
        return count;
    }

    /** Nama peminjam yang pernah dicatat, dari yang paling baru. */
    public List<String> borrowers() {
        List<String> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT borrower FROM loans GROUP BY borrower ORDER BY MAX(loaned_at) DESC",
                null)) {
            while (c.moveToNext()) out.add(c.getString(0));
        }
        return out;
    }

    /** Pinjaman yang belum kembali dan jatuh tempo sebelum waktu tertentu. */
    public List<Loan> loansDueBefore(long ms) {
        return namedLoans("l.returned_at=0 AND l.due_at<=? ORDER BY l.due_at", new String[]{"" + ms});
    }

    /** Semua pinjaman yang belum kembali, dari yang paling mendesak. */
    public List<Loan> activeLoans() {
        return namedLoans("l.returned_at=0 ORDER BY l.due_at", null);
    }

    /** Semua pinjaman yang sudah kembali, dari yang terbaru. */
    public List<Loan> returnedLoans() {
        return namedLoans("l.returned_at>0 ORDER BY l.returned_at DESC, l._id DESC", null);
    }

    public void extendLoan(long loanId, long dueAt) {
        ContentValues v = new ContentValues();
        v.put("due_at", dueAt);
        w().update("loans", v, "_id=? AND returned_at=0", new String[]{"" + loanId});
    }

    /** Pinjaman beserta nama, kode, dan foto barangnya. */
    private List<Loan> namedLoans(String where, String[] args) {
        List<Loan> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT l.*, i.name AS iname, i.code AS icode, i.photo AS iphoto FROM loans l "
                + "JOIN items i ON i._id=l.item_id WHERE " + where, args)) {
            while (c.moveToNext()) {
                Loan l = readLoan(c);
                l.itemName = c.getString(c.getColumnIndexOrThrow("iname"));
                l.itemCode = c.getString(c.getColumnIndexOrThrow("icode"));
                l.itemPhoto = c.getString(c.getColumnIndexOrThrow("iphoto"));
                out.add(l);
            }
        }
        return out;
    }

    public List<Loan> loanHistory(long itemId) {
        List<Loan> out = new ArrayList<>();
        try (Cursor c = r().rawQuery("SELECT * FROM loans WHERE item_id=? ORDER BY _id DESC", new String[]{"" + itemId})) {
            while (c.moveToNext()) out.add(readLoan(c));
        }
        return out;
    }

    private Loan readLoan(Cursor c) {
        Loan l = new Loan();
        l.id = c.getLong(c.getColumnIndexOrThrow("_id"));
        l.itemId = c.getLong(c.getColumnIndexOrThrow("item_id"));
        l.borrower = c.getString(c.getColumnIndexOrThrow("borrower"));
        l.loanedAt = c.getLong(c.getColumnIndexOrThrow("loaned_at"));
        l.dueAt = c.getLong(c.getColumnIndexOrThrow("due_at"));
        l.returnedAt = c.getLong(c.getColumnIndexOrThrow("returned_at"));
        return l;
    }
}
