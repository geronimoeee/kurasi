package id.kurasi.app.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class AutoBackupTest {
    @Test
    public void jatuhTempoTiapTujuhHari() {
        long now = 100 * AutoBackup.EVERY;
        assertTrue(AutoBackup.isDue(now, 0));
        assertFalse(AutoBackup.isDue(now, now - AutoBackup.EVERY + 1));
        assertTrue(AutoBackup.isDue(now, now - AutoBackup.EVERY));
        assertTrue(AutoBackup.isDue(now, now + 1000));
    }

    @Test
    public void hanyaCadanganOtomatisLamaYangDibuang() {
        List<String> names = Arrays.asList(
                "kurasi_otomatis_20260101_080000.zip",
                "kurasi_otomatis_20260301_080000.zip",
                "kurasi_otomatis_20260201_080000 (1).zip",
                "kurasi_otomatis_20260401_080000.zip",
                "kurasi_cadangan.zip",
                "kurasi_otomatis_catatan.txt",
                "foto.jpg");
        assertEquals(Arrays.asList("kurasi_otomatis_20260101_080000.zip"), AutoBackup.oldNames(names, 3));
        assertEquals(new ArrayList<String>(), AutoBackup.oldNames(names, 4));
    }

    @Test
    public void namaBerkasDikenaliSendiri() {
        String name = AutoBackup.fileName(System.currentTimeMillis());
        assertEquals(Arrays.asList(name), AutoBackup.oldNames(Arrays.asList(name), 0));
    }
}
