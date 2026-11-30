package id.kurasi.app.util;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Tes jadwal pengingat cadangan. */
public class BackupReminderTest {
    private static final long DAY = 24L * 3600 * 1000;
    private static final long NOW = 1_000 * DAY;

    @Test
    public void nothingToBackUpMeansNoReminder() {
        assertFalse(BackupReminder.isDue(NOW, 0, 0, 0));
    }

    @Test
    public void neverBackedUpIsCountedFromTheFirstItem() {
        assertFalse(BackupReminder.isDue(NOW, 0, 0, NOW - 13 * DAY));
        assertTrue(BackupReminder.isDue(NOW, 0, 0, NOW - 14 * DAY));
    }

    @Test
    public void recentBackupSilencesTheReminder() {
        assertFalse(BackupReminder.isDue(NOW, NOW - DAY, 0, NOW - 100 * DAY));
        assertTrue(BackupReminder.isDue(NOW, NOW - 20 * DAY, 0, NOW - 100 * DAY));
    }

    @Test
    public void remindersAreSpacedOut() {
        assertFalse(BackupReminder.isDue(NOW, 0, NOW - DAY, NOW - 100 * DAY));
        assertTrue(BackupReminder.isDue(NOW, 0, NOW - 14 * DAY, NOW - 100 * DAY));
    }

    @Test
    public void clockMovedBackDoesNotRemind() {
        assertFalse(BackupReminder.isDue(NOW, NOW + 30 * DAY, 0, NOW - 100 * DAY));
    }
}
