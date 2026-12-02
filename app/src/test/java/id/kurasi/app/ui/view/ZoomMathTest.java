package id.kurasi.app.ui.view;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ZoomMathTest {
    @Test
    public void gambarKecilSelaluDiTengah() {
        assertEquals(25f, ZoomMath.clamp(-300, 50, 100), 0.001f);
        assertEquals(0f, ZoomMath.clamp(40, 100, 100), 0.001f);
    }

    @Test
    public void gambarBesarTidakMenyisakanCelah() {
        assertEquals(0f, ZoomMath.clamp(40, 300, 100), 0.001f);
        assertEquals(-200f, ZoomMath.clamp(-500, 300, 100), 0.001f);
        assertEquals(-120f, ZoomMath.clamp(-120, 300, 100), 0.001f);
    }
}
