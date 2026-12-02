package id.kurasi.app.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import id.kurasi.app.data.Models.Loan;

public class LoanReceiptTest {
    private static final long DAY = 24L * 3600 * 1000;

    private static Loan loan(String name, String code) {
        Loan l = new Loan();
        l.borrower = "Sinta";
        l.itemName = name;
        l.itemCode = code;
        l.loanedAt = 100 * DAY;
        l.dueAt = 107 * DAY;
        return l;
    }

    @Test
    public void satuBarangMemuatSemuaKeterangan() {
        String t = LoanReceipt.text("Kaka", Collections.singletonList(loan("Nike Air Max", "SNK-014")));
        assertTrue(t.startsWith(LoanReceipt.HEADER + "\n"));
        assertTrue(t.contains("Peminjam: Sinta"));
        assertTrue(t.contains("Pemilik: Kaka"));
        assertTrue(t.contains("Barang: Nike Air Max (SNK-014)"));
        assertTrue(t.contains("Dipinjam: " + Fmt.date(100 * DAY)));
        assertTrue(t.contains("Kembali: " + Fmt.date(107 * DAY)));
    }

    @Test
    public void pemilikKosongTidakDitulis() {
        String t = LoanReceipt.text("  ", Collections.singletonList(loan("Buku", "BUK-001")));
        assertFalse(t.contains("Pemilik"));
    }

    @Test
    public void kodeTerbacaBalikDariBukti() {
        List<Loan> loans = Arrays.asList(loan("Kamera (Bekas)", "KAM-002"), loan("Vinyl\nLangka", "VIN-010"));
        String t = LoanReceipt.text("Kaka", loans);
        assertFalse("pindah baris di nama tidak boleh memecah baris", t.contains("Vinyl\nLangka"));
        assertEquals(Arrays.asList("KAM-002", "VIN-010"), LoanReceipt.codes(t));
        // teks yang disalin dari aplikasi lain bisa berakhiran baris CRLF
        assertEquals(Arrays.asList("KAM-002", "VIN-010"), LoanReceipt.codes(t.replace("\n", "\r\n")));
    }

    @Test
    public void bukanBuktiMenghasilkanNull() {
        assertNull(LoanReceipt.codes("kurasi:SNK-014"));
        assertNull(LoanReceipt.codes(null));
        assertTrue(LoanReceipt.codes(LoanReceipt.HEADER + "\nPeminjam: Ani (adik)").isEmpty());
    }

    @Test
    public void barangBanyakDibatasi() {
        List<Loan> loans = new ArrayList<>();
        for (int i = 1; i <= LoanReceipt.MAX_ITEMS + 3; i++) loans.add(loan("Barang " + i, "ITM-" + i));
        String t = LoanReceipt.text("", loans);
        assertEquals(LoanReceipt.MAX_ITEMS, LoanReceipt.codes(t).size());
        assertTrue(t.contains("Dan 3 barang lain."));
    }
}
