package id.kurasi.app.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Kartu yang dikirim ke teman lewat QR. Isinya teks biasa, jadi kamera HP mana pun bisa membacanya tanpa
 * aplikasi dan tanpa internet. Kurasi di HP teman membaca balik isinya dan bisa menyimpannya ke wishlist.
 */
public final class CardCode {
    private CardCode() {}

    public static final String HEADER = "KARTU KURASI";
    /** Rincian yang ikut paling banyak sekian, supaya QR tidak terlalu rapat untuk dipindai. */
    static final int MAX_DETAILS = 6;
    static final int MAX_TEXT = 60;

    private static final String NAME = "Nama: ", COLLECTION = "Koleksi: ", CONDITION = "Kondisi: ",
            VALUE = "Nilai: ", FROM = "Dari: ", DETAIL = "- ";

    /** Isi satu kartu yang terbaca dari QR. */
    public static final class Card {
        public String name = "";
        public String collection = "";
        public String condition = "";
        /** 0 kalau nilainya tidak ikut dikirim. */
        public long value;
        public String from = "";
        /** Rincian {nama, isi}. */
        public final List<String[]> details = new ArrayList<>();
    }

    /** [value] 0 = nilainya tidak ditulis, misalnya saat angka rupiah disamarkan. */
    public static String text(Card c) {
        StringBuilder b = new StringBuilder(HEADER);
        line(b, NAME + clean(c.name));
        if (!clean(c.collection).isEmpty()) line(b, COLLECTION + clean(c.collection));
        if (!clean(c.condition).isEmpty()) line(b, CONDITION + Fmt.cap(clean(c.condition)));
        if (c.value > 0) line(b, VALUE + Fmt.rp(c.value));
        int shown = 0;
        for (String[] d : c.details) {
            if (shown == MAX_DETAILS) break;
            String k = clean(d[0]), v = clean(d[1]);
            if (k.isEmpty() || v.isEmpty()) continue;
            line(b, DETAIL + k + ": " + v);
            shown++;
        }
        if (!clean(c.from).isEmpty()) line(b, FROM + clean(c.from));
        return b.toString();
    }

    /** Kebalikan text(). Null kalau [raw] bukan kartu Kurasi atau tidak punya nama. */
    public static Card parse(String raw) {
        if (raw == null) return null;
        String t = raw.replace("\r", "").trim();
        if (!t.startsWith(HEADER)) return null;
        Card c = new Card();
        for (String line : t.split("\n")) {
            String s = line.trim();
            if (s.startsWith(NAME)) c.name = s.substring(NAME.length()).trim();
            else if (s.startsWith(COLLECTION)) c.collection = s.substring(COLLECTION.length()).trim();
            else if (s.startsWith(CONDITION)) c.condition = s.substring(CONDITION.length()).trim().toUpperCase(Locale.ROOT);
            else if (s.startsWith(VALUE)) c.value = Fmt.parseMoney(s.substring(VALUE.length()));
            else if (s.startsWith(FROM)) c.from = s.substring(FROM.length()).trim();
            else if (s.startsWith(DETAIL)) {
                String rest = s.substring(DETAIL.length());
                int colon = rest.indexOf(": ");
                if (colon > 0) c.details.add(new String[]{rest.substring(0, colon).trim(), rest.substring(colon + 2).trim()});
            }
        }
        return c.name.isEmpty() ? null : c;
    }

    /** Satu baris dan tidak terlalu panjang: pindah baris di dalam isian akan merusak susunannya. */
    static String clean(String s) {
        String out = s == null ? "" : s.replaceAll("\\s+", " ").trim();
        return out.length() > MAX_TEXT ? out.substring(0, MAX_TEXT).trim() : out;
    }

    private static void line(StringBuilder b, String s) {
        b.append('\n').append(s);
    }
}
