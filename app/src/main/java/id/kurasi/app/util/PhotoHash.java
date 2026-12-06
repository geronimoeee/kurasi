package id.kurasi.app.util;

/**
 * Sidik foto (difference hash) untuk mengenali foto yang sama atau hampir sama: foto diperkecil jadi 9 x 8 titik
 * abu-abu, lalu tiap titik dibandingkan dengan tetangga kanannya. Foto hasil kirim ulang, potongan tipis, atau
 * kompresi berbeda tetap menghasilkan sidik yang dekat. Foto lain dari barang yang sama belum tentu dekat.
 */
public final class PhotoHash {
    private PhotoHash() {}

    public static final int W = 9, H = 8;
    /** Jarak bit paling jauh yang masih dianggap mirip (dari 64 bit). */
    public static final int SIMILAR = 10;

    /** Sidik 64 bit dari [gray] berukuran W x H (baris demi baris, nilai 0..255). */
    public static long of(int[] gray) {
        if (gray == null || gray.length < W * H) throw new IllegalArgumentException("Butuh " + W * H + " titik");
        long hash = 0;
        int bit = 0;
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W - 1; x++) {
                if (gray[y * W + x] < gray[y * W + x + 1]) hash |= 1L << bit;
                bit++;
            }
        }
        return hash;
    }

    /** Jumlah bit yang berbeda, 0 (sama persis) sampai 64. */
    public static int distance(long a, long b) {
        return Long.bitCount(a ^ b);
    }

    public static boolean similar(long a, long b) {
        return distance(a, b) <= SIMILAR;
    }

    /** Kecerahan satu warna ARGB; bagian transparan dianggap putih, seperti latar kartu. */
    public static int luma(int argb) {
        int a = argb >>> 24;
        int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
        r = (r * a + 255 * (255 - a)) / 255;
        g = (g * a + 255 * (255 - a)) / 255;
        b = (b * a + 255 * (255 - a)) / 255;
        return (r * 299 + g * 587 + b * 114) / 1000;
    }
}
