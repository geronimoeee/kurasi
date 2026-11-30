package id.kurasi.app.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

public class AuditSessionTest {
    @Test
    public void tersimpanDanTerbacaKembali() {
        AuditSession s = new AuditSession(5, 1000);
        assertTrue(s.mark("KAM-001"));
        assertFalse(s.mark("KAM-001"));
        s.mark("KAM-002");
        AuditSession back = AuditSession.decode(s.encode());
        assertEquals(5, back.collectionId);
        assertEquals(1000, back.startedAt);
        assertEquals(s.found(), back.found());
    }

    @Test
    public void hanyaMenghitungBarangYangDiharapkan() {
        AuditSession s = new AuditSession(0, 1);
        s.mark("A-001");
        s.mark("B-001");
        assertEquals(1, s.countFound(Arrays.asList("A-001", "A-002")));
        s.unmark("A-001");
        assertEquals(0, s.countFound(Arrays.asList("A-001", "A-002")));
    }

    @Test
    public void teksKosongAtauRusakDianggapTidakAda() {
        assertNull(AuditSession.decode(""));
        assertNull(AuditSession.decode(null));
        assertNull(AuditSession.decode("abc"));
        assertNull(AuditSession.decode("x\ny"));
    }
}
