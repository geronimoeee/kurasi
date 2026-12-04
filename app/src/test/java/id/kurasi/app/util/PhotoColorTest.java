package id.kurasi.app.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

public class PhotoColorTest {
    @Test
    public void warnaBarangMengalahkanLatarPutih() {
        int[] px = new int[100];
        // 70% latar putih, 30% sepatu merah
        Arrays.fill(px, 0, 70, 0xFFF8F8F8);
        Arrays.fill(px, 70, 100, 0xFFD03030);
        assertEquals(0xFFD03030, PhotoColor.dominant(px));
    }

    @Test
    public void bendaBergradasiDiTengahMengalahkanMejaPolos() {
        int w = 10, h = 10;
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                // dinding krem di atas, meja cokelat polos di tiga baris bawah
                px[y * w + x] = y >= 7 ? 0xFF5C402C : 0xFFC4BAAA;
            }
        }
        // mug merah bergradasi di tengah, lebih kecil dari meja
        for (int y = 3; y < 8; y++) {
            for (int x = 3; x < 7; x++) {
                int r = 150 + (x - 3) * 28, g = 20 + (x - 3) * 15, b = 30 + (x - 3) * 12;
                px[y * w + x] = 0xFF000000 | (r << 16) | (g << 8) | b;
            }
        }
        int c = PhotoColor.dominant(px, w);
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF;
        assertTrue("warna mug harus menang, dapat " + Integer.toHexString(c), r > 2 * g);
    }

    @Test
    public void bobotTengahLebihBesarDariPojok() {
        assertTrue(PhotoColor.centerWeight(5, 5, 11, 11) > 1.4f);
        assertTrue(PhotoColor.centerWeight(0, 0, 11, 11) < 0.6f);
    }

    @Test
    public void pikselTransparanDilewati() {
        int[] px = new int[10];
        Arrays.fill(px, 0x00FF0000);
        px[9] = 0xFF2050C0;
        assertEquals(0xFF2050C0, PhotoColor.dominant(px));
        assertEquals(0, PhotoColor.dominant(new int[]{0x00000000}));
    }

    @Test
    public void nadaKartuSelaluCukupTerang() {
        int[] colors = {0xFF000000, 0xFF1A1A6E, 0xFFD03030, 0xFF808080, 0xFFFFFFFF, 0xFF2E7D32};
        for (int c : colors) {
            int tone = PhotoColor.cardTone(c);
            double l = PhotoColor.luminance((tone >> 16) & 0xFF, (tone >> 8) & 0xFF, tone & 0xFF);
            assertTrue(Integer.toHexString(c) + " terlalu gelap: " + l, l >= 0.5);
        }
    }

    @Test
    public void nadaKartuMasihMembawaWarnaAsal() {
        int tone = PhotoColor.cardTone(0xFFD03030);
        int r = (tone >> 16) & 0xFF, g = (tone >> 8) & 0xFF, b = tone & 0xFF;
        assertTrue(r > g && r > b);
    }
}
