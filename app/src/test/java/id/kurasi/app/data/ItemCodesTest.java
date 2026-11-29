package id.kurasi.app.data;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Tes bentuk kode item. */
public class ItemCodesTest {
    @Test
    public void formatUsesAtLeastThreeDigits() {
        assertEquals("SNK-007", ItemCodes.format("SNK", 7));
        assertEquals("SNK-014", ItemCodes.format("SNK", 14));
        assertEquals("SNK-1000", ItemCodes.format("SNK", 1000));
    }

    @Test
    public void splitsPrefixAndNumber() {
        assertEquals("SNK", ItemCodes.prefixOf("SNK-014"));
        assertEquals(14, ItemCodes.numberOf("SNK-014"));
        assertEquals(1000, ItemCodes.numberOf("SNK-1000"));
    }

    @Test
    public void oddCodesDoNotCrash() {
        assertEquals("SNK", ItemCodes.prefixOf("SNK"));
        assertEquals(0, ItemCodes.numberOf("SNK"));
        assertEquals(0, ItemCodes.numberOf("SNK-NEW"));
        assertEquals(0, ItemCodes.numberOf(""));
    }
}
