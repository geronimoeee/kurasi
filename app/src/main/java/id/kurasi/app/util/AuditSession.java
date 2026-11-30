package id.kurasi.app.util;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Satu putaran "cek koleksi": cakupannya dan kode barang yang sudah ditemukan. Disimpan sebagai teks supaya
 * pengecekan bisa dilanjutkan setelah aplikasi ditutup. Kode barang tidak pernah dipakai ulang, jadi aman.
 */
public final class AuditSession {
    /** 0 berarti semua koleksi. */
    public final long collectionId;
    public final long startedAt;
    private final Set<String> found = new LinkedHashSet<>();

    public AuditSession(long collectionId, long startedAt) {
        this.collectionId = collectionId;
        this.startedAt = startedAt;
    }

    /** Mengembalikan false kalau kode itu sudah ditandai sebelumnya. */
    public boolean mark(String code) {
        return found.add(code);
    }

    public void unmark(String code) {
        found.remove(code);
    }

    public boolean has(String code) {
        return found.contains(code);
    }

    public Set<String> found() {
        return Collections.unmodifiableSet(found);
    }

    /** Berapa dari kode yang diharapkan sudah ditemukan. Tanda untuk barang di luar daftar tidak dihitung. */
    public int countFound(Collection<String> expected) {
        int n = 0;
        for (String code : expected) if (found.contains(code)) n++;
        return n;
    }

    /** Baris pertama cakupan, baris kedua waktu mulai, sisanya satu kode per baris. */
    public String encode() {
        StringBuilder b = new StringBuilder().append(collectionId).append('\n').append(startedAt);
        for (String code : found) b.append('\n').append(code);
        return b.toString();
    }

    /** Null kalau tidak ada pengecekan yang berjalan atau teksnya rusak. */
    public static AuditSession decode(String text) {
        if (text == null || text.isEmpty()) return null;
        String[] lines = text.split("\n");
        if (lines.length < 2) return null;
        try {
            AuditSession s = new AuditSession(Long.parseLong(lines[0]), Long.parseLong(lines[1]));
            for (int i = 2; i < lines.length; i++) if (!lines[i].isEmpty()) s.found.add(lines[i]);
            return s;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
