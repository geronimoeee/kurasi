package id.kurasi.app.data;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class TrashRuleTest {
    private static final long DAY = 24L * 3600 * 1000;

    @Test
    public void sisaHari() {
        long now = 100 * DAY;
        assertEquals(30, TrashRule.daysLeft(now, now));
        assertEquals(1, TrashRule.daysLeft(now - 30 * DAY + 1, now));
        assertEquals(0, TrashRule.daysLeft(now - 30 * DAY, now));
        assertEquals(30, TrashRule.daysLeft(now + 5 * DAY, now));
    }
}
