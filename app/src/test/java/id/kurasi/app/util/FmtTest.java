package id.kurasi.app.util;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class FmtTest {
    @Test
    public void ringkasanRupiah() {
        assertEquals("0", Fmt.jt(0));
        assertEquals("500", Fmt.jt(500));
        assertEquals("120 rb", Fmt.jt(120_000));
        assertEquals("2,85 jt", Fmt.jt(2_850_000));
        assertEquals("3 jt", Fmt.jt(3_000_000));
    }
}
