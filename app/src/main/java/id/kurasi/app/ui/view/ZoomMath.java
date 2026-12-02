package id.kurasi.app.ui.view;

/** Hitungan batas geser foto yang diperbesar. Logika murni supaya bisa diuji tanpa emulator. */
final class ZoomMath {
    private ZoomMath() {}

    /**
     * Posisi tepi kiri (atau atas) gambar yang diperbolehkan.
     *
     * @param offset  posisi yang diminta
     * @param content ukuran gambar setelah diperbesar
     * @param view    ukuran bidang tampil
     */
    static float clamp(float offset, float content, float view) {
        // lebih kecil dari bidangnya: selalu di tengah; lebih besar: tidak boleh menyisakan celah
        if (content <= view) return (view - content) / 2f;
        return Math.max(view - content, Math.min(0f, offset));
    }
}
