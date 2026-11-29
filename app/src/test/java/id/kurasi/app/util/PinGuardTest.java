package id.kurasi.app.util;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Tes jeda setelah PIN salah berkali-kali. */
public class PinGuardTest {
    @Test
    public void waitOnlyOnEveryFifthFailure() {
        for (int fails = 0; fails < 5; fails++) assertEquals(0, PinGuard.waitAfter(fails));
        assertEquals(30_000, PinGuard.waitAfter(5));
        assertEquals(0, PinGuard.waitAfter(6));
        assertEquals(60_000, PinGuard.waitAfter(10));
        assertEquals(120_000, PinGuard.waitAfter(15));
    }

    @Test
    public void waitIsCappedAtFifteenMinutes() {
        assertEquals(480_000, PinGuard.waitAfter(25));
        assertEquals(900_000, PinGuard.waitAfter(30));
        assertEquals(900_000, PinGuard.waitAfter(5000));
    }

    @Test
    public void remainingCountsDown() {
        assertEquals(30_000, PinGuard.remaining(30_000, 1000, 1000));
        assertEquals(10_000, PinGuard.remaining(30_000, 1000, 21_000));
        assertEquals(0, PinGuard.remaining(30_000, 1000, 99_000));
        assertEquals(0, PinGuard.remaining(0, 1000, 1000));
    }

    @Test
    public void rebootRestartsTheWait() {
        assertEquals(30_000, PinGuard.remaining(30_000, 500_000, 2000));
    }
}
