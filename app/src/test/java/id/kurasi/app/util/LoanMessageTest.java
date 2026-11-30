package id.kurasi.app.util;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Tes isi pesan pengingat peminjam. */
public class LoanMessageTest {
    @Test
    public void beforeDueDate() {
        assertEquals("Halo Budi, sekadar mengingatkan soal Dune (BUK-001) yang kamu pinjam sejak 22 Nov 2026. "
                        + "Jatuh temponya 29 Nov 2026. Kabari aku kalau sudah siap dikembalikan, ya. Terima kasih!",
                LoanMessage.text("Budi", "Dune", "BUK-001", "22 Nov 2026", "29 Nov 2026", false));
    }

    @Test
    public void afterDueDate() {
        assertEquals("Halo Budi, sekadar mengingatkan soal Dune (BUK-001) yang kamu pinjam sejak 22 Nov 2026. "
                        + "Jatuh temponya 29 Nov 2026 dan sudah lewat. Tolong segera dikembalikan, ya. Terima kasih!",
                LoanMessage.text("Budi", "Dune", "BUK-001", "22 Nov 2026", "29 Nov 2026", true));
    }
}
