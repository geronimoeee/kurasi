package id.kurasi.app.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import id.kurasi.app.R;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Prefs;
import id.kurasi.app.widget.KurasiWidget;

/** Pembuat komponen kecil bergaya Kurasi lewat kode. */
public final class Ui {
    private Ui() {}

    /**
     * Kolom kata sandi bergaya Neo_Input. Isinya disamarkan dan hurufnya tetap mengikuti tema (jenis input sandi
     * bawaan Android mengganti huruf ke monospace).
     */
    public static android.widget.EditText password(Context c, String hint) {
        android.widget.EditText e = new android.widget.EditText(c, null, 0, R.style.Neo_Input);
        android.graphics.Typeface font = e.getTypeface();
        e.setSingleLine(true);
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        e.setTransformationMethod(android.text.method.PasswordTransformationMethod.getInstance());
        e.setTypeface(font);
        e.setHint(hint);
        return e;
    }

    /** Chip berbentuk pil. selected = lime. */
    public static TextView chip(Context c, String text, boolean selected, View.OnClickListener click) {
        TextView t = new TextView(c, null, 0, R.style.Neo_Chip);
        t.setText(text.toUpperCase(java.util.Locale.ROOT));
        t.setSelected(selected);
        t.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(Neo.dp(c, 8));
        t.setLayoutParams(lp);
        return t;
    }

    /** Label kecil huruf kapital abu-abu di atas input. */
    public static TextView label(Context c, String text) {
        TextView t = new TextView(c, null, 0, R.style.Neo_Label);
        t.setText(text.toUpperCase(java.util.Locale.ROOT));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Neo.dp(c, 14);
        lp.bottomMargin = Neo.dp(c, 4);
        t.setLayoutParams(lp);
        return t;
    }

    /** Tombol bertepi bawah. style: 0 lime, 1 putih, 2 pink. */
    @android.annotation.SuppressLint("ClickableViewAccessibility") // listener sentuh hanya memberi getar dan mengembalikan false
    public static TextView button(Context c, String text, int style, View.OnClickListener click) {
        int res = style == 1 ? R.style.Neo_Button_White : style == 2 ? R.style.Neo_Button_Pink : R.style.Neo_Button;
        TextView t = new TextView(c, null, 0, res);
        t.setText(text.toUpperCase(java.util.Locale.ROOT));
        t.setGravity(Gravity.CENTER);
        t.setOnClickListener(click);
        // getar halus saat disentuh. Mengembalikan false supaya klik tetap berjalan normal
        t.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            }
            return false;
        });
        return t;
    }

    /**
     * Tombol sempit (berbagi baris dengan tombol lain): teksnya tetap satu baris dan mengecil sampai muat, dengan
     * jarak dari tepi, supaya tidak terpotong atau menempel ke garis di layar kecil dan ukuran huruf besar.
     */
    public static TextView oneLine(TextView t) {
        Context c = t.getContext();
        t.setMaxLines(1);
        t.setPadding(Neo.dp(c, 10), t.getPaddingTop(), Neo.dp(c, 10), t.getPaddingBottom());
        androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                t, 9, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        return t;
    }

    /** Panel judul gelap yang sama di semua layar: tombol kembali, judul, dan motif kartu. [subtitle] boleh null. */
    public static LinearLayout header(Context c, String title, String subtitle, Runnable back) {
        LinearLayout box = new LinearLayout(c);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackgroundResource(R.drawable.bg_stage);
        box.setPadding(Neo.dp(c, 12), Neo.dp(c, 12), Neo.dp(c, 8), Neo.dp(c, 12));

        ImageView arrow = new ImageView(c);
        arrow.setImageResource(R.drawable.ic_back);
        arrow.setImageTintList(android.content.res.ColorStateList.valueOf(Neo.STAGE_TEXT));
        arrow.setBackgroundResource(R.drawable.bg_stage_button);
        arrow.setPadding(Neo.dp(c, 12), Neo.dp(c, 12), Neo.dp(c, 12), Neo.dp(c, 12));
        arrow.setContentDescription("Kembali");
        arrow.setOnClickListener(v -> back.run());
        box.addView(arrow, new LinearLayout.LayoutParams(Neo.dp(c, 46), Neo.dp(c, 46)));

        LinearLayout titles = new LinearLayout(c);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(c, null, 0, R.style.Neo_Display);
        t.setText(title.toUpperCase(java.util.Locale.ROOT));
        t.setTextColor(Neo.STAGE_TEXT);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMaxLines(1);
        // judul panjang mengecil, tidak terpotong
        androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                t, 18, 34, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        titles.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Neo.dp(c, 40)));
        if (subtitle != null) {
            TextView s = new TextView(c, null, 0, R.style.Neo_Label);
            s.setText(subtitle);
            s.setTextColor(Neo.STAGE_MUTED);
            s.setSingleLine(true);
            s.setEllipsize(android.text.TextUtils.TruncateAt.END);
            titles.addView(s);
        }
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        tl.setMarginStart(Neo.dp(c, 12));
        box.addView(titles, tl);

        ImageView mark = new ImageView(c);
        mark.setImageResource(R.drawable.ic_launcher_foreground);
        mark.setScaleType(ImageView.ScaleType.CENTER_CROP);
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        box.addView(mark, new LinearLayout.LayoutParams(Neo.dp(c, 62), Neo.dp(c, 50)));
        return box;
    }

    /** Ganti motif kartu di ujung header dengan tombol mata. [after] membangun ulang layarnya. */
    public static void headerEye(LinearLayout header, Runnable after) {
        Context c = header.getContext();
        header.removeViewAt(header.getChildCount() - 1);
        ImageView eye = new ImageView(c);
        eye.setImageTintList(android.content.res.ColorStateList.valueOf(Neo.STAGE_TEXT));
        eye.setBackgroundResource(R.drawable.bg_stage_button);
        eye.setPadding(Neo.dp(c, 12), Neo.dp(c, 12), Neo.dp(c, 12), Neo.dp(c, 12));
        bindEye(eye, after);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Neo.dp(c, 46), Neo.dp(c, 46));
        lp.setMarginStart(Neo.dp(c, 8));
        lp.setMarginEnd(Neo.dp(c, 4));
        header.addView(eye, lp);
    }

    /** Pasang ikon dan aksi tombol mata, yang menyamarkan angka rupiah di seluruh aplikasi. */
    public static void bindEye(ImageView eye, Runnable after) {
        Context c = eye.getContext();
        boolean hidden = Prefs.hideValue(c);
        eye.setImageResource(hidden ? R.drawable.ic_eye_off : R.drawable.ic_eye);
        eye.setContentDescription(hidden ? "Tampilkan angka rupiah" : "Sembunyikan angka rupiah");
        eye.setOnClickListener(v -> {
            Prefs.setHideValue(c, !hidden);
            KurasiWidget.refresh(c);
            after.run();
        });
    }

    /** Foto kecil item untuk baris daftar: utuh dengan latar buram, atau ikon gambar kalau belum ada foto. */
    public static ImageView thumb(Context c, String photo) {
        ImageView img = new ImageView(c);
        img.setBackground(Neo.flat(c, Neo.BG, 12));
        img.setPadding(Neo.dp(c, 2), Neo.dp(c, 2), Neo.dp(c, 2), Neo.dp(c, 2));
        img.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        android.graphics.Bitmap hit = id.kurasi.app.util.ImageStore.cached(photo, THUMB);
        if (hit != null) {
            showThumb(c, img, hit);
        } else if (photo == null || photo.isEmpty()) {
            noPhoto(img);
        } else {
            // dibaca di thread latar: daftar panjang berisi foto kamera akan tersendat kalau dibaca satu per satu di sini
            id.kurasi.app.util.ImageStore.loadAsync(photo, THUMB, () -> true, b -> {
                if (b != null) showThumb(c, img, b);
                else noPhoto(img);
            });
        }
        return img;
    }

    private static final int THUMB = 200;

    private static void showThumb(Context c, ImageView img, android.graphics.Bitmap b) {
        img.setImageTintList(null);
        img.setScaleType(ImageView.ScaleType.FIT_XY);
        img.setImageDrawable(id.kurasi.app.ui.view.PhotoFit.drawable(b, Neo.dp(c, 10)));
    }

    private static void noPhoto(ImageView img) {
        img.setImageResource(R.drawable.ic_image);
        img.setImageTintList(android.content.res.ColorStateList.valueOf(Neo.INK));
        img.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
    }

    /** Beri tinggi 58dp dan jarak ke tombol. */
    public static LinearLayout.LayoutParams fullWidth(Context c, int heightDp, int topMarginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Neo.dp(c, heightDp));
        lp.topMargin = Neo.dp(c, topMarginDp);
        return lp;
    }
}
