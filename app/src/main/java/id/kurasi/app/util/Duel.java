package id.kurasi.app.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;

/** Adu kartu: membandingkan atribut dua barang, dan permainan berdua di satu HP. */
public final class Duel {
    private Duel() {}

    private static final long DAY = 24L * 3600 * 1000;

    /** Atribut yang diadu. Semuanya: angka lebih besar menang. */
    public enum Stat {
        SCORE("Skor", false),
        VALUE("Nilai", true),
        AGE("Lama dimiliki", false),
        CONDITION("Kondisi", false),
        PRICE("Harga beli", true);

        public final String label;
        /** Angka rupiah, disembunyikan saat tombol mata aktif. */
        public final boolean money;

        Stat(String label, boolean money) {
            this.label = label;
            this.money = money;
        }
    }

    /** Atribut yang boleh dipakai. Saat angka rupiah disamarkan, atribut uang tidak ikut. */
    public static List<Stat> stats(boolean hideMoney) {
        List<Stat> out = new ArrayList<>();
        for (Stat s : Stat.values()) if (!hideMoney || !s.money) out.add(s);
        return out;
    }

    public static long of(Stat s, Item it, long now) {
        switch (s) {
            case SCORE: return it.score;
            case VALUE: return it.value;
            case AGE: return it.acquiredAt > 0 ? Math.max(0, (now - it.acquiredAt) / DAY) : 0;
            case CONDITION: return conditionRank(it.condition);
            default: return it.price;
        }
    }

    /** BARU paling tinggi, BEKAS paling rendah. */
    static int conditionRank(String condition) {
        for (int i = 0; i < Models.CONDITIONS.length; i++) {
            if (Models.CONDITIONS[i].equals(condition)) return Models.CONDITIONS.length - i;
        }
        return 0;
    }

    /** 0 kalau [a] menang, 1 kalau [b] menang, -1 kalau seri. */
    public static int winner(Stat s, Item a, Item b, long now) {
        long x = of(s, a, now), y = of(s, b, now);
        return x > y ? 0 : y > x ? 1 : -1;
    }

    /** Nilai atribut untuk ditampilkan. */
    public static String show(Stat s, Item it, long now, boolean hideMoney) {
        long v = of(s, it, now);
        switch (s) {
            case VALUE:
            case PRICE: return hideMoney ? "Rp ••••" : Fmt.rpJt(v);
            case AGE: return age(v);
            case CONDITION: return Fmt.cap(it.condition);
            default: return String.valueOf(v);
        }
    }

    /** Lama dalam hari menjadi "12 hari", "5 bln", atau "2 th 3 bln". */
    static String age(long days) {
        if (days < 31) return days + " hari";
        long months = days * 12 / 365;
        if (months < 12) return months + " bln";
        long years = months / 12, rest = months % 12;
        return years + " th" + (rest > 0 ? " " + rest + " bln" : "");
    }

    /** Permainan: kartu dibagi bergantian, tiap ronde satu pemain memilih atribut, lalu kartu lawan dibuka. */
    public static final class Game {
        public static final int MAX_ROUNDS = 5;

        public final List<Item> deck;
        public final int rounds;
        public final int[] score = new int[2];
        public int round;
        /** Pemain yang memilih atribut di ronde ini (0 atau 1). */
        public int chooser;

        public Game(List<Item> cards, long seed) {
            deck = new ArrayList<>(cards);
            Collections.shuffle(deck, new Random(seed));
            rounds = Math.min(MAX_ROUNDS, deck.size() / 2);
        }

        public Item card(int player) {
            return deck.get(round * 2 + player);
        }

        /** Mainkan ronde ini dengan atribut [s]. Mengembalikan pemenangnya (0, 1) atau -1 kalau seri. */
        public int play(Stat s, long now) {
            int w = winner(s, card(0), card(1), now);
            if (w >= 0) score[w]++;
            return w;
        }

        /** Lanjut ke ronde berikutnya. False kalau permainan sudah selesai. */
        public boolean next() {
            round++;
            chooser = 1 - chooser;
            return round < rounds;
        }

        public boolean over() {
            return round >= rounds;
        }

        /** Pemenang akhir (0, 1) atau -1 kalau seri. */
        public int champion() {
            return score[0] > score[1] ? 0 : score[1] > score[0] ? 1 : -1;
        }
    }
}
