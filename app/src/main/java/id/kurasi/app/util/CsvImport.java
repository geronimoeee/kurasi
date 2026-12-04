package id.kurasi.app.util;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Collection;
import id.kurasi.app.data.Models.FieldDef;
import id.kurasi.app.data.Models.Item;

/**
 * Impor barang dari CSV: hasil Ekspor CSV Kurasi sendiri, atau tabel buatan sendiri di Excel / Google Sheets.
 * Cukup ada kolom nama; kolom lain dikenali dari judulnya dan boleh tidak ada.
 */
public final class CsvImport {
    private CsvImport() {}

    /** Batas baris yang dibaca sekali impor, supaya berkas yang salah pilih tidak membuat aplikasi macet. */
    public static final int MAX_ROWS = 2000;

    /** Satu baris yang sudah diterjemahkan. Angka 0 dan teks kosong berarti kolomnya tidak diisi. */
    public static final class Row {
        public int line;
        public String name = "", collection = "", status = Models.S_OWNED, condition = "", note = "",
                location = "", barcode = "", tags = "", giftFrom = "", giftNote = "", tradeWith = "", tradeFrom = "";
        public long price, value, soldPrice, targetPrice, acquiredAt, soldAt, expiresAt, saved;
        public boolean tradeable;
        /** Isian detail koleksi dari kolom "detail" (format ekspor Kurasi: Nama=isi; Nama=isi). */
        public final Map<String, String> details = new LinkedHashMap<>();
    }

    public static final class Result {
        public final List<Row> rows = new ArrayList<>();
        /** Baris berisi tetapi tanpa nama barang. */
        public int skipped;
        /** Ada kolom nama barang di baris judul. */
        public boolean hasName;
        /** Baris yang tidak dibaca karena melewati MAX_ROWS. */
        public int cut;
    }

    private static final Map<String, String> HEADERS = new HashMap<>();

    static {
        alias("name", "nama", "name", "nama_barang", "barang", "item", "judul");
        alias("collection", "koleksi", "collection", "kategori", "jenis");
        alias("status", "status");
        alias("condition", "kondisi", "condition");
        alias("price", "harga_beli", "harga", "price", "harga_pembelian", "modal");
        alias("value", "nilai_sekarang", "nilai", "value", "harga_pasar");
        alias("sold", "harga_jual");
        alias("target", "target_harga", "target");
        alias("acquired", "tanggal_beli", "tanggal", "tgl_beli", "dibeli", "date");
        alias("soldAt", "tanggal_jual", "tgl_jual");
        alias("note", "catatan", "note", "notes", "keterangan");
        alias("location", "lokasi_simpan", "lokasi", "location");
        alias("barcode", "barcode", "isbn", "ean", "upc");
        alias("tags", "tag", "tags", "label");
        alias("expires", "kedaluwarsa", "kadaluarsa", "kadaluwarsa", "expired", "exp");
        alias("giftFrom", "hadiah_dari", "dari");
        alias("giftNote", "acara_hadiah", "acara");
        alias("tradeWith", "ditukar_dengan");
        alias("tradeFrom", "teman_tukar");
        alias("tradeable", "siap_tukar");
        alias("saved", "tabungan");
        alias("details", "detail", "details", "rincian");
    }

    private static void alias(String key, String... names) {
        for (String n : names) HEADERS.put(n, key);
    }

    /** Judul kolom dirapikan: huruf kecil, spasi dan tanda hubung jadi garis bawah. */
    static String headerKey(String raw) {
        String h = raw.trim().toLowerCase(Locale.ROOT).replaceAll("[\\s\\-]+", "_");
        return HEADERS.get(h);
    }

    /** Pemisah kolom dari baris pertama: koma, titik koma (Excel berbahasa Indonesia), atau tab. */
    static char delimiter(String text) {
        int comma = 0, semi = 0, tab = 0;
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '"') quoted = !quoted;
            else if (!quoted && (c == '\n' || c == '\r')) break;
            else if (!quoted && c == ',') comma++;
            else if (!quoted && c == ';') semi++;
            else if (!quoted && c == '\t') tab++;
        }
        if (tab > comma && tab > semi) return '\t';
        return semi > comma ? ';' : ',';
    }

    /** Pecah teks CSV menjadi baris dan sel. Tanda kutip ganda di dalam sel ditulis dua kali (""). */
    public static List<List<String>> parse(String text) {
        List<List<String>> out = new ArrayList<>();
        if (text == null) return out;
        if (!text.isEmpty() && text.charAt(0) == 0xFEFF) text = text.substring(1);
        char sep = delimiter(text);
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        cell.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    cell.append(c);
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == sep) {
                row.add(cell.toString());
                cell.setLength(0);
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                row.add(cell.toString());
                cell.setLength(0);
                out.add(row);
                row = new ArrayList<>();
            } else {
                cell.append(c);
            }
        }
        if (cell.length() > 0 || !row.isEmpty()) {
            row.add(cell.toString());
            out.add(row);
        }
        return out;
    }

    public static Result read(String text, TimeZone tz) {
        Result res = new Result();
        List<List<String>> table = parse(text);
        if (table.isEmpty()) return res;
        List<String> head = table.get(0);
        String[] keys = new String[head.size()];
        for (int i = 0; i < head.size(); i++) {
            keys[i] = headerKey(head.get(i));
            if ("name".equals(keys[i])) res.hasName = true;
        }
        if (!res.hasName) return res;
        for (int r = 1; r < table.size(); r++) {
            List<String> cells = table.get(r);
            if (blank(cells)) continue;
            if (res.rows.size() >= MAX_ROWS) {
                res.cut++;
                continue;
            }
            Row row = new Row();
            row.line = r + 1;
            for (int i = 0; i < cells.size() && i < keys.length; i++) {
                if (keys[i] != null) put(row, keys[i], cells.get(i).trim(), tz);
            }
            if (row.name.isEmpty()) res.skipped++;
            else res.rows.add(row);
        }
        return res;
    }

    private static boolean blank(List<String> cells) {
        for (String c : cells) if (!c.trim().isEmpty()) return false;
        return true;
    }

    private static void put(Row row, String key, String v, TimeZone tz) {
        if (v.isEmpty()) return;
        switch (key) {
            case "name": row.name = v; break;
            case "collection": row.collection = v; break;
            case "status": row.status = status(v); break;
            case "condition": row.condition = condition(v); break;
            case "price": row.price = money(v); break;
            case "value": row.value = money(v); break;
            case "sold": row.soldPrice = money(v); break;
            case "target": row.targetPrice = money(v); break;
            case "acquired": row.acquiredAt = date(v, tz); break;
            case "soldAt": row.soldAt = date(v, tz); break;
            case "note": row.note = v; break;
            case "location": row.location = v; break;
            case "barcode": row.barcode = Barcodes.normalize(v); break;
            case "tags": row.tags = Tags.normalize(v); break;
            case "expires": row.expiresAt = date(v, tz); break;
            case "giftFrom": row.giftFrom = v; break;
            case "giftNote": row.giftNote = v; break;
            case "tradeWith": row.tradeWith = v; break;
            case "tradeFrom": row.tradeFrom = v; break;
            case "tradeable": row.tradeable = yes(v); break;
            case "saved": row.saved = money(v); break;
            case "details":
                for (String part : v.split(";")) {
                    int eq = part.indexOf('=');
                    if (eq <= 0) continue;
                    String name = part.substring(0, eq).trim();
                    String value = part.substring(eq + 1).trim();
                    if (!name.isEmpty() && !value.isEmpty()) row.details.put(name, value);
                }
                break;
            default:
        }
    }

    static boolean yes(String v) {
        String s = v.trim().toLowerCase(Locale.ROOT);
        return s.equals("ya") || s.equals("y") || s.equals("yes") || s.equals("1") || s.equals("true");
    }

    /** Status Kurasi dari tulisan bebas. Yang tidak dikenali dianggap dimiliki. */
    static String status(String v) {
        String s = v.trim().toLowerCase(Locale.ROOT);
        if (s.equals("wishlist") || s.contains("incar") || s.equals("ingin")) return Models.S_WISHLIST;
        if (s.equals("sold") || s.contains("jual") || s.contains("tukar")) return Models.S_SOLD;
        return Models.S_OWNED;
    }

    /** Salah satu Models.CONDITIONS, atau kosong kalau tidak dikenali. */
    static String condition(String v) {
        String s = v.trim().toUpperCase(Locale.ROOT);
        for (String c : Models.CONDITIONS) if (c.equals(s)) return c;
        return "";
    }

    /** "Rp 1.500.000", "1500000", "1.500.000,00", atau "1500000.5" jadi rupiah tanpa sen. */
    static long money(String v) {
        String s = v.trim();
        Matcher cents = Pattern.compile("[.,]\\d{1,2}$").matcher(s);
        if (cents.find()) s = s.substring(0, cents.start());
        return Fmt.parseMoney(s);
    }

    private static final Pattern ISO = Pattern.compile("^(\\d{4})-(\\d{1,2})-(\\d{1,2})(?:[T ].*)?$");
    private static final Pattern DMY = Pattern.compile("^(\\d{1,2})[/.\\-](\\d{1,2})[/.\\-](\\d{4})$");
    private static final Pattern WORDS = Pattern.compile("^(\\d{1,2})\\s+([A-Za-z]+)\\.?\\s+(\\d{4})$");
    private static final String[][] MONTHS = {{"jan"}, {"feb", "peb"}, {"mar"}, {"apr"}, {"mei", "may"}, {"jun"},
            {"jul"}, {"agu", "agt", "aug"}, {"sep"}, {"okt", "oct"}, {"nov", "nop"}, {"des", "dec"}};

    /** Tanggal "2026-12-05", "5/12/2026" (hari dulu), atau "5 Des 2026" jadi jam 12 siang hari itu. 0 kalau gagal. */
    public static long date(String v, TimeZone tz) {
        String s = v.trim();
        int y, m, d;
        Matcher x = ISO.matcher(s);
        if (x.matches()) {
            y = Integer.parseInt(x.group(1));
            m = Integer.parseInt(x.group(2));
            d = Integer.parseInt(x.group(3));
        } else if ((x = DMY.matcher(s)).matches()) {
            d = Integer.parseInt(x.group(1));
            m = Integer.parseInt(x.group(2));
            y = Integer.parseInt(x.group(3));
        } else if ((x = WORDS.matcher(s)).matches()) {
            d = Integer.parseInt(x.group(1));
            m = month(x.group(2));
            y = Integer.parseInt(x.group(3));
        } else {
            return 0;
        }
        if (m < 1 || m > 12 || d < 1 || d > 31 || y < 1900 || y > 2200) return 0;
        Calendar c = Calendar.getInstance(tz);
        c.clear();
        c.setLenient(false);
        c.set(y, m - 1, d, 12, 0, 0);
        try {
            return c.getTimeInMillis();
        } catch (IllegalArgumentException e) {
            return 0;
        }
    }

    private static int month(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        for (int i = 0; i < MONTHS.length; i++) {
            for (String p : MONTHS[i]) if (n.startsWith(p)) return i + 1;
        }
        return 0;
    }

    /** Barang baru dari satu baris, untuk disimpan ke [col]. Isian detail dicocokkan dengan nama detail koleksi. */
    public static Item toItem(Row r, Collection col) {
        Item it = new Item();
        it.collectionId = col.id;
        it.name = r.name;
        it.status = r.status;
        it.condition = r.condition.isEmpty() ? "BARU" : r.condition;
        it.price = r.price;
        it.value = r.value;
        it.targetPrice = Models.S_WISHLIST.equals(r.status) ? r.targetPrice : 0;
        it.soldPrice = r.soldPrice;
        it.acquiredAt = Models.S_WISHLIST.equals(r.status) ? 0 : r.acquiredAt;
        it.soldAt = r.soldAt;
        it.note = r.note;
        it.location = r.location;
        it.barcode = r.barcode;
        it.tags = r.tags;
        it.expiresAt = r.expiresAt;
        it.giftFrom = r.giftFrom;
        it.giftNote = r.giftFrom.isEmpty() ? "" : r.giftNote;
        // hadiah yang sudah lama dicatat tidak perlu ditagih ucapan terima kasih lagi
        it.giftThanked = !r.giftFrom.isEmpty();
        it.tradeWith = r.tradeWith;
        it.tradeFrom = r.tradeFrom;
        it.tradeable = r.tradeable;
        it.saved = r.saved;
        for (Map.Entry<String, String> e : r.details.entrySet()) {
            for (FieldDef f : col.fields) {
                if (!f.name.trim().equalsIgnoreCase(e.getKey())) continue;
                if (Models.T_DATE.equals(f.type)) {
                    long ms = date(e.getValue(), TimeZone.getDefault());
                    if (ms > 0) it.values.put(f.id, String.valueOf(ms));
                } else {
                    it.values.put(f.id, e.getValue());
                }
                break;
            }
        }
        return it;
    }
}
