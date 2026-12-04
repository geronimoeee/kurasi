package id.kurasi.app.util;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Membaca total belanja, tanggal, dan nama toko dari teks nota hasil OCR. Tidak memakai Android, jadi bisa dites.
 * Hasilnya hanya usulan: pengguna selalu melihatnya dulu sebelum dipakai.
 */
public final class ReceiptReader {
    private ReceiptReader() {}

    public static final class Result {
        /** Rupiah, 0 kalau tidak ketemu. */
        public long total;
        /** Tengah hari pada tanggal nota (ms), 0 kalau tidak ketemu. */
        public long date;
        public String store = "";

        public boolean isEmpty() {
            return total == 0 && date == 0 && store.isEmpty();
        }
    }

    /** Satu potong teks beserta kotaknya di gambar. */
    public static final class Piece {
        final String text;
        final float left, top, bottom;

        public Piece(String text, float left, float top, float bottom) {
            this.text = text == null ? "" : text;
            this.left = left;
            this.top = top;
            this.bottom = bottom;
        }

        float centerY() {
            return (top + bottom) / 2f;
        }

        float height() {
            return Math.max(1f, bottom - top);
        }
    }

    /**
     * Susun potongan teks menjadi baris. OCR sering memisahkan kolom kiri ("TOTAL") dan kanan ("125.000") menjadi
     * blok sendiri; potongan yang tengahnya sejajar digabung lagi dari kiri ke kanan.
     */
    public static List<String> rows(List<Piece> pieces) {
        List<Piece> sorted = new ArrayList<>(pieces);
        sorted.sort((a, b) -> Float.compare(a.centerY(), b.centerY()));
        List<List<Piece>> groups = new ArrayList<>();
        for (Piece p : sorted) {
            if (p.text.trim().isEmpty()) continue;
            List<Piece> last = groups.isEmpty() ? null : groups.get(groups.size() - 1);
            if (last != null && sameRow(last, p)) {
                last.add(p);
            } else {
                List<Piece> row = new ArrayList<>();
                row.add(p);
                groups.add(row);
            }
        }
        List<String> out = new ArrayList<>();
        for (List<Piece> row : groups) {
            row.sort((a, b) -> Float.compare(a.left, b.left));
            StringBuilder sb = new StringBuilder();
            for (Piece p : row) {
                if (sb.length() > 0) sb.append(' ');
                sb.append(p.text.trim());
            }
            out.add(sb.toString());
        }
        return out;
    }

    private static boolean sameRow(List<Piece> row, Piece p) {
        float cy = 0, h = 0;
        for (Piece q : row) {
            cy += q.centerY();
            h += q.height();
        }
        cy /= row.size();
        h /= row.size();
        return Math.abs(p.centerY() - cy) < Math.min(h, p.height()) * 0.6f;
    }

    // ------------------------------------------------------------------ total

    /** Kata kunci total, dari yang paling meyakinkan. */
    private static final String[][] TOTAL_WORDS = {
            {"GRAND TOTAL", "TOTAL BAYAR", "TOTAL BELANJA", "TOTAL HARGA", "TOTAL PEMBAYARAN", "TOTAL TAGIHAN",
                    "JUMLAH BAYAR", "TOTAL PEMBELIAN", "AMOUNT DUE"},
            {"TOTAL", "JUMLAH", "TAGIHAN", "NETTO"},
            {"SUBTOTAL", "SUB TOTAL"},
    };
    /** Baris yang menyebut kata ini bukan total belanja, misalnya uang yang dibayarkan atau kembalian. */
    private static final String[] NOT_TOTAL = {"TUNAI", "CASH", "KEMBALI", "CHANGE", "DISKON", "DISC", "HEMAT",
            "PPN", "PAJAK", "TAX", "QTY", "ITEM", "POIN", "POINT", "DEBIT", "KARTU", "SAVING", "VOUCHER"};

    private static final Pattern MONEY = Pattern.compile(
            "(?i)(rp\\.?\\s*)?(?<!\\d)(?<!\\d[.,])(\\d{1,3}(?:[.,]\\d{3})+(?:[.,]\\d{1,2})?|\\d+(?:[.,]\\d{1,2})?)(?![\\d])");

    static long total(List<String> rows) {
        for (int tier = 0; tier < TOTAL_WORDS.length; tier++) {
            long best = 0;
            for (int i = 0; i < rows.size(); i++) {
                String up = rows.get(i).toUpperCase(Locale.ROOT);
                if (!mentions(up, TOTAL_WORDS[tier]) || (tier > 0 && mentions(up, TOTAL_WORDS[0]))) continue;
                if (tier == 1 && mentions(up, TOTAL_WORDS[2])) continue;
                if (mentions(up, NOT_TOTAL)) continue;
                long amount = lastAmount(rows.get(i));
                // angkanya kadang tercetak di baris bawahnya
                if (amount < 100 && i + 1 < rows.size() && !hasLetters(rows.get(i + 1))) amount = lastAmount(rows.get(i + 1));
                if (amount >= 100) best = Math.max(best, amount);
            }
            if (best > 0) return best;
        }
        // tanpa kata kunci: angka berformat uang terbesar yang bukan uang bayar atau kembalian
        long best = 0;
        for (String row : rows) {
            if (mentions(row.toUpperCase(Locale.ROOT), NOT_TOTAL)) continue;
            Matcher m = MONEY.matcher(row);
            while (m.find()) {
                boolean looksLikeMoney = m.group(1) != null || m.group(2).matches("\\d{1,3}(?:[.,]\\d{3})+.*");
                long v = parseAmount(m.group(2));
                if (looksLikeMoney && v >= 1000) best = Math.max(best, v);
            }
        }
        return best;
    }

    private static boolean mentions(String upper, String[] words) {
        for (String w : words) {
            int at = upper.indexOf(w);
            while (at >= 0) {
                boolean startOk = at == 0 || !Character.isLetter(upper.charAt(at - 1));
                int end = at + w.length();
                boolean endOk = end >= upper.length() || !Character.isLetter(upper.charAt(end));
                if (startOk && endOk) return true;
                at = upper.indexOf(w, at + 1);
            }
        }
        return false;
    }

    /** Ada huruf selain "Rp". */
    private static boolean hasLetters(String s) {
        String rest = s.replaceAll("(?i)rp", "");
        for (int i = 0; i < rest.length(); i++) if (Character.isLetter(rest.charAt(i))) return true;
        return false;
    }

    private static long lastAmount(String row) {
        Matcher m = MONEY.matcher(row);
        long last = 0;
        while (m.find()) last = parseAmount(m.group(2));
        return last;
    }

    /** "125.000", "125,000", "125.000,00", "1.250.000", "125000" menjadi rupiah utuh. */
    static long parseAmount(String token) {
        String t = token.trim();
        Matcher dec = Pattern.compile("^(.*?)[.,](\\d{1,2})$").matcher(t);
        // dua angka terakhir setelah titik atau koma adalah sen, kecuali bagian depannya kosong
        if (dec.matches() && !dec.group(1).isEmpty()) t = dec.group(1);
        String digits = t.replaceAll("[^0-9]", "");
        if (digits.isEmpty() || digits.length() > 12) return 0;
        return Long.parseLong(digits);
    }

    // ------------------------------------------------------------------ tanggal

    /** Nama bulan yang dikenali, harus utuh satu kata supaya "MARGARIN" tidak dibaca Maret. */
    private static final String[] MONTHS = {"JAN|JANUARI|JANUARY", "FEB|FEBRUARI|FEBRUARY", "MAR|MARET|MARCH",
            "APR|APRIL", "MEI|MAY", "JUN|JUNI|JUNE", "JUL|JULI|JULY", "AGU|AGS|AGT|AUG|AGUSTUS|AUGUST",
            "SEP|SEPT|SEPTEMBER", "OKT|OCT|OKTOBER|OCTOBER", "NOV|NOVEMBER", "DES|DEC|DESEMBER|DECEMBER"};
    private static final Pattern DMY = Pattern.compile("(?<!\\d)(\\d{1,2})[/\\-.](\\d{1,2})[/\\-.](\\d{4}|\\d{2})(?!\\d)");
    private static final Pattern YMD = Pattern.compile("(?<!\\d)(\\d{4})[/\\-.](\\d{1,2})[/\\-.](\\d{1,2})(?!\\d)");
    private static final Pattern WORDY = Pattern.compile(
            "(?i)(?<!\\d)(\\d{1,2})[\\s\\-.]*([A-Z]{3,9})\\.?[\\s\\-.,]*(\\d{4}|\\d{2})(?!\\d)");

    static long date(List<String> rows, long now, TimeZone tz) {
        for (String row : rows) {
            String up = row.toUpperCase(Locale.ROOT);
            Matcher m = YMD.matcher(up);
            while (m.find()) {
                long at = valid(num(m.group(1)), num(m.group(2)), num(m.group(3)), now, tz);
                if (at > 0) return at;
            }
            m = DMY.matcher(up);
            while (m.find()) {
                int a = num(m.group(1)), b = num(m.group(2)), y = num(m.group(3));
                long at = valid(y, b, a, now, tz);
                // format bulan di depan (nota luar negeri)
                if (at == 0) at = valid(y, a, b, now, tz);
                if (at > 0) return at;
            }
            m = WORDY.matcher(up);
            while (m.find()) {
                int month = month(m.group(2));
                if (month == 0) continue;
                long at = valid(num(m.group(3)), month, num(m.group(1)), now, tz);
                if (at > 0) return at;
            }
        }
        return 0;
    }

    private static int month(String word) {
        for (int i = 0; i < MONTHS.length; i++) {
            for (String m : MONTHS[i].split("\\|")) if (word.equals(m)) return i + 1;
        }
        return 0;
    }

    private static int num(String s) {
        return Integer.parseInt(s);
    }

    /** Tanggal masuk akal yang tidak di masa depan, sebagai tengah hari; 0 kalau tidak sah. */
    private static long valid(int year, int month, int day, long now, TimeZone tz) {
        if (year < 100) year += 2000;
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(now);
        int thisYear = c.get(Calendar.YEAR);
        if (year < 2000 || year > thisYear || month < 1 || month > 12 || day < 1) return 0;
        c.clear();
        c.set(year, month - 1, 1, 12, 0, 0);
        if (day > c.getActualMaximum(Calendar.DAY_OF_MONTH)) return 0;
        c.set(Calendar.DAY_OF_MONTH, day);
        long at = c.getTimeInMillis();
        return at > now + 24L * 3600 * 1000 ? 0 : at;
    }

    // ------------------------------------------------------------------ toko

    private static final String[] NOT_STORE = {"JL", "JLN", "JALAN", "TELP", "TLP", "TEL", "PHONE", "HP", "WA",
            "NPWP", "NO", "KASIR", "CASHIER", "STRUK", "NOTA", "INVOICE", "TANGGAL", "TGL", "WWW", "HTTP", "RT", "RW",
            "KEC", "KOTA", "KAB", "TOTAL", "SELAMAT", "WELCOME", "TERIMA"};

    static String store(List<String> rows) {
        for (int i = 0; i < Math.min(5, rows.size()); i++) {
            String row = rows.get(i).replaceAll("\\s+", " ").trim();
            String up = row.toUpperCase(Locale.ROOT);
            if (mentions(up, NOT_STORE) || up.contains("@") || DMY.matcher(up).find()) continue;
            int letters = 0;
            for (int k = 0; k < row.length(); k++) if (Character.isLetter(row.charAt(k))) letters++;
            if (letters < 3 || letters < row.length() * 0.5f) continue;
            if (row.length() > 40) row = row.substring(0, 40).trim();
            return row.equals(up) ? titleCase(row) : row;
        }
        return "";
    }

    /** "TOKO SINAR JAYA" menjadi "Toko Sinar Jaya". Kata pendek (PT, CV, ABC) dibiarkan kapital. */
    static String titleCase(String s) {
        StringBuilder sb = new StringBuilder();
        for (String w : s.split(" ")) {
            if (sb.length() > 0) sb.append(' ');
            int letters = 0;
            for (int i = 0; i < w.length(); i++) if (Character.isLetter(w.charAt(i))) letters++;
            if (letters <= 3) sb.append(w);
            else sb.append(w.charAt(0)).append(w.substring(1).toLowerCase(Locale.ROOT));
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ semua

    public static Result read(List<String> rows, long now, TimeZone tz) {
        Result r = new Result();
        r.total = total(rows);
        r.date = date(rows, now, tz);
        r.store = store(rows);
        return r;
    }
}
