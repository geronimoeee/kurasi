package id.kurasi.app.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ReportPdfTest {
    @Test
    public void jumlahHalamanMengikutiJumlahBarang() {
        int first = ReportPdf.rowsOnPage(true), next = ReportPdf.rowsOnPage(false);
        assertTrue(first > 0 && next > first);
        assertEquals(1, ReportPdf.pageCount(0));
        assertEquals(1, ReportPdf.pageCount(first));
        assertEquals(2, ReportPdf.pageCount(first + 1));
        assertEquals(2, ReportPdf.pageCount(first + next));
        assertEquals(3, ReportPdf.pageCount(first + next + 1));
    }
}
