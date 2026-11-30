package id.kurasi.app.util;

/** Pesan pengingat untuk peminjam, dikirim lewat aplikasi pesan pilihan pengguna. */
public final class LoanMessage {
    private LoanMessage() {}

    /** Tanggal sudah dalam bentuk tulisan. [late] true kalau sudah lewat jatuh tempo. */
    public static String text(String borrower, String itemName, String code, String loanedOn, String dueOn,
                              boolean late) {
        return "Halo " + borrower + ", sekadar mengingatkan soal " + itemName + " (" + code + ") yang kamu pinjam sejak "
                + loanedOn + ". " + (late
                ? "Jatuh temponya " + dueOn + " dan sudah lewat. Tolong segera dikembalikan, ya."
                : "Jatuh temponya " + dueOn + ". Kabari aku kalau sudah siap dikembalikan, ya.")
                + " Terima kasih!";
    }
}
