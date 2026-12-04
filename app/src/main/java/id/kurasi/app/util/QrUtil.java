package id.kurasi.app.util;

import android.graphics.Bitmap;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.util.EnumMap;
import java.util.Map;

/** Membuat gambar QR dan membaca isi QR milik Kurasi. */
public final class QrUtil {
    private QrUtil() {}

    private static final String PREFIX = "kurasi:";
    /** QR label lokasi simpan, misalnya ditempel di rak atau kotak. */
    private static final String LOCATION = "kurasi-lokasi:";

    public static String payload(String itemCode) {
        return PREFIX + itemCode;
    }

    /** Kembalikan kode item dari isi QR, atau null jika bukan QR Kurasi. */
    public static String parse(String raw) {
        if (raw == null) return null;
        String t = raw.trim();
        return t.startsWith(PREFIX) ? t.substring(PREFIX.length()) : null;
    }

    public static String locationPayload(String location) {
        return LOCATION + location.trim();
    }

    /** Nama lokasi dari isi QR label lokasi, atau null kalau bukan. */
    public static String parseLocation(String raw) {
        if (raw == null) return null;
        String t = raw.trim();
        if (!t.startsWith(LOCATION)) return null;
        String name = t.substring(LOCATION.length()).trim();
        return name.isEmpty() ? null : name;
    }

    public static Bitmap bitmap(String content, int sizePx) {
        return render(content, sizePx, ErrorCorrectionLevel.M, false);
    }

    /**
     * QR untuk teks bebas yang dibaca dari layar, misalnya bukti pinjam. Koreksi galat rendah supaya modulnya
     * tidak terlalu rapat, dan huruf di luar ASCII ditulis sebagai UTF-8 supaya terbaca benar di kamera HP.
     */
    public static Bitmap textBitmap(String content, int sizePx) {
        boolean ascii = true;
        for (int i = 0; i < content.length() && ascii; i++) ascii = content.charAt(i) < 128;
        return render(content, sizePx, ErrorCorrectionLevel.L, !ascii);
    }

    private static Bitmap render(String content, int sizePx, ErrorCorrectionLevel level, boolean utf8) {
        try {
            Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.ERROR_CORRECTION, level);
            hints.put(EncodeHintType.MARGIN, 0);
            if (utf8) hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            BitMatrix m = new QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints);
            int w = m.getWidth(), h = m.getHeight();
            int[] px = new int[w * h];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) px[y * w + x] = m.get(x, y) ? Neo.BLACK : Neo.WHITE;
            }
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            b.setPixels(px, 0, w, 0, 0, w, h);
            return b;
        } catch (WriterException e) {
            return Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
        }
    }
}
