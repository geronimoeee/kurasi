package id.kurasi.app.util;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.util.Collections;

/** Tes ukuran foto dan pembersihan foto yatim. */
public class ImageStoreTest {
    private static final long DAY = 24L * 3600 * 1000;

    @Rule
    public final TemporaryFolder dir = new TemporaryFolder();

    private File photo(String name, long modified) throws IOException {
        File f = dir.newFile(name);
        assertTrue(f.setLastModified(modified));
        return f;
    }

    @Test
    public void fitShrinksLongestSideAndKeepsRatio() {
        assertArrayEquals(new int[]{540, 405}, ImageStore.fit(1280, 960, 540));
        assertArrayEquals(new int[]{405, 540}, ImageStore.fit(960, 1280, 540));
    }

    @Test
    public void cropBoxTurnsFractionsIntoPixels() {
        assertArrayEquals(new int[]{100, 50, 200, 100}, ImageStore.cropBox(400, 200, 0.25f, 0.25f, 0.75f, 0.75f));
        // sudut terbalik tetap menghasilkan kotak yang sama
        assertArrayEquals(new int[]{100, 50, 200, 100}, ImageStore.cropBox(400, 200, 0.75f, 0.75f, 0.25f, 0.25f));
    }

    @Test
    public void cropBoxStaysInsideTheImage() {
        assertArrayEquals(new int[]{0, 0, 400, 200}, ImageStore.cropBox(400, 200, -0.2f, -1f, 1.5f, 2f));
        // kotak selebar nol tetap paling kecil 1 piksel, termasuk di tepi kanan bawah
        assertArrayEquals(new int[]{399, 199, 1, 1}, ImageStore.cropBox(400, 200, 1f, 1f, 1f, 1f));
    }

    @Test
    public void fitNeverEnlarges() {
        assertArrayEquals(new int[]{200, 100}, ImageStore.fit(200, 100, 540));
        assertArrayEquals(new int[]{540, 1}, ImageStore.fit(5000, 2, 540));
    }

    @Test
    public void removesOnlyOldUnusedFiles() throws IOException {
        long now = System.currentTimeMillis();
        File used = photo("used.jpg", now - 3 * DAY);
        File orphan = photo("orphan.jpg", now - 3 * DAY);
        File fresh = photo("fresh.jpg", now - 1000);

        // yang dibandingkan nama berkasnya, jadi path lama dari HP lain tetap cocok
        ImageStore.deleteUnused(dir.getRoot(), Collections.singletonList("/data/lama/photos/used.jpg"), DAY, now);

        assertTrue(used.exists());
        assertFalse(orphan.exists());
        assertTrue(fresh.exists());
    }

    @Test
    public void withoutAgeLimitEveryUnusedFileGoes() throws IOException {
        long now = System.currentTimeMillis();
        File fresh = photo("fresh.jpg", now + DAY);

        ImageStore.deleteUnused(dir.getRoot(), Collections.<String>emptyList(), 0, now);

        assertFalse(fresh.exists());
    }
}
