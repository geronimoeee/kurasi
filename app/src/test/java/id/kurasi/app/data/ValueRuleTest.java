package id.kurasi.app.data;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Tes kapan nilai sekarang ikut berubah bersama harga beli. */
public class ValueRuleTest {
    @Test
    public void untouchedValueFollowsPrice() {
        assertTrue(ValueRule.followsPrice(100_000, 100_000, 1));
        assertTrue(ValueRule.followsPrice(0, 0, 0)); // harga belum diisi
    }

    @Test
    public void recordedValueIsKept() {
        assertFalse(ValueRule.followsPrice(100_000, 150_000, 2));
        // pernah dicatat, walau angka terakhirnya kebetulan sama dengan harga
        assertFalse(ValueRule.followsPrice(100_000, 100_000, 3));
        // harga kosong lalu nilainya dicatat sendiri
        assertFalse(ValueRule.followsPrice(0, 150_000, 1));
    }
}
