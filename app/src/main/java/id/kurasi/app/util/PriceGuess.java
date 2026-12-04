package id.kurasi.app.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import id.kurasi.app.data.Models.Item;

/** Permainan tebak harga: kartu tampil tanpa angka, pemain menebak nilainya. */
public final class PriceGuess {
    private PriceGuess() {}

    public static final int ROUNDS = 5;
    /** Kartu bernilai yang dibutuhkan supaya permainannya tidak terlalu mudah ditebak. */
    public static final int MIN_CARDS = 3;

    /** 100 untuk tebakan tepat, turun sebanding dengan selisihnya, 0 kalau meleset sejauh nilainya sendiri. */
    public static int points(long guess, long actual) {
        if (actual <= 0 || guess <= 0) return 0;
        double miss = Math.abs(guess - actual) / (double) actual;
        return (int) Math.round(100 * Math.max(0, 1 - miss));
    }

    public static String verdict(int points) {
        if (points >= 95) return "Tepat sekali!";
        if (points >= 85) return "Dekat sekali";
        if (points >= 65) return "Lumayan dekat";
        if (points >= 30) return "Masih jauh";
        return "Meleset jauh";
    }

    /** Kartu untuk satu permainan: hanya yang punya nilai, diacak, paling banyak ROUNDS. */
    public static List<Item> deck(List<Item> items, long seed) {
        List<Item> out = new ArrayList<>();
        for (Item it : items) if (it.value > 0) out.add(it);
        Collections.shuffle(out, new Random(seed));
        return out.size() > ROUNDS ? new ArrayList<>(out.subList(0, ROUNDS)) : out;
    }
}
