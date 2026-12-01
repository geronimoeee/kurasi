package id.kurasi.app.data;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import id.kurasi.app.data.Models.FieldDef;

public class FieldMapTest {
    private static FieldDef field(long id, String name, String type, String options) {
        FieldDef f = new FieldDef();
        f.id = id;
        f.name = name;
        f.type = type;
        f.options = options;
        return f;
    }

    private final List<FieldDef> from = Arrays.asList(
            field(1, "Merek", Models.T_TEXT, ""),
            field(2, "Tahun", Models.T_NUMBER, ""),
            field(3, "Ukuran", Models.T_CHOICE, "40,41"),
            field(4, "Warna", Models.T_TEXT, ""));

    private final List<FieldDef> to = Arrays.asList(
            field(11, "merek", Models.T_TEXT, ""),
            field(12, "Tahun", Models.T_TEXT, ""),
            field(13, "Ukuran", Models.T_CHOICE, "41,42"));

    private static Map<Long, String> values(String size) {
        Map<Long, String> v = new HashMap<>();
        v.put(1L, "Nike");
        v.put(2L, "1999");
        v.put(3L, size);
        v.put(4L, "");
        return v;
    }

    @Test
    public void ikutKalauNamaDanJenisSama() {
        Map<Long, String> out = FieldMap.move(values("41"), from, to);
        assertEquals(2, out.size());
        assertEquals("Nike", out.get(11L));
        assertEquals("41", out.get(13L));
        assertEquals(1, FieldMap.lost(values("41"), from, to));
    }

    @Test
    public void pilihanDiLuarDaftarTujuanHilang() {
        Map<Long, String> out = FieldMap.move(values("40"), from, to);
        assertEquals(1, out.size());
        assertEquals(2, FieldMap.lost(values("40"), from, to));
    }
}
