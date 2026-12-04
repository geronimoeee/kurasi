package id.kurasi.app.util;

/** Pesan terima kasih untuk pemberi hadiah, siap dikirim lewat aplikasi chat. */
public final class GiftText {
    private GiftText() {}

    public static String thanks(String from, String itemName, String occasion) {
        String who = from == null || from.trim().isEmpty() ? "" : " " + from.trim();
        String what = itemName == null || itemName.trim().isEmpty() ? "hadiahnya" : itemName.trim() + "-nya";
        String when = occasion == null || occasion.trim().isEmpty() ? ""
                : " untuk " + Character.toLowerCase(occasion.trim().charAt(0)) + occasion.trim().substring(1);
        return "Makasih banyak" + who + " buat " + what + when + ". Aku suka banget, sekarang sudah masuk koleksiku"
                + " dan aku simpan baik-baik.";
    }
}
