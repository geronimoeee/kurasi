package id.kurasi.app.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import id.kurasi.app.data.Models.Item;

public class DuelTest {
    private static final long DAY = 24L * 3600 * 1000;
    private static final long NOW = 1_800_000_000_000L;

    private static Item item(long id, int score, long value, String condition, long daysOwned) {
        Item it = new Item();
        it.id = id;
        it.score = score;
        it.value = value;
        it.price = value / 2;
        it.condition = condition;
        it.acquiredAt = NOW - daysOwned * DAY;
        return it;
    }

    @Test
    public void angkaLebihBesarMenang() {
        Item a = item(1, 80, 2_000_000, "BEKAS", 400), b = item(2, 60, 3_000_000, "BARU", 10);
        assertEquals(0, Duel.winner(Duel.Stat.SCORE, a, b, NOW));
        assertEquals(1, Duel.winner(Duel.Stat.VALUE, a, b, NOW));
        assertEquals(0, Duel.winner(Duel.Stat.AGE, a, b, NOW));
        assertEquals(1, Duel.winner(Duel.Stat.CONDITION, a, b, NOW));
        assertEquals(-1, Duel.winner(Duel.Stat.SCORE, a, item(3, 80, 1, "BARU", 1), NOW));
    }

    @Test
    public void atributUangDisembunyikan() {
        assertEquals(5, Duel.stats(false).size());
        assertFalse(Duel.stats(true).contains(Duel.Stat.VALUE));
        assertFalse(Duel.stats(true).contains(Duel.Stat.PRICE));
        assertEquals("Rp ••••", Duel.show(Duel.Stat.VALUE, item(1, 1, 5000, "BARU", 1), NOW, true));
    }

    @Test
    public void lamaDimiliki() {
        assertEquals("12 hari", Duel.age(12));
        assertEquals("5 bln", Duel.age(160));
        assertEquals("2 th 3 bln", Duel.age(830));
        assertEquals("1 th", Duel.age(366));
    }

    @Test
    public void permainanLimaRonde() {
        List<Item> cards = new ArrayList<>();
        for (int i = 0; i < 12; i++) cards.add(item(i, i * 7, i * 1000, "BARU", i));
        Duel.Game g = new Duel.Game(cards, 42);
        assertEquals(5, g.rounds);
        int played = 0;
        do {
            assertTrue(g.card(0) != g.card(1));
            g.play(Duel.Stat.SCORE, NOW);
            played++;
        } while (g.next());
        assertEquals(5, played);
        assertTrue(g.over());
        assertEquals(5, g.score[0] + g.score[1]);
    }

    @Test
    public void kartuSedikitRondeMenyesuaikan() {
        List<Item> cards = new ArrayList<>();
        for (int i = 0; i < 5; i++) cards.add(item(i, i, i, "BARU", i));
        assertEquals(2, new Duel.Game(cards, 1).rounds);
    }
}
