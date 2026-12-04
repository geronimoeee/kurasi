package id.kurasi.app.ui;

import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

import id.kurasi.app.R;
import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;
import id.kurasi.app.ui.view.CardRenderer;
import id.kurasi.app.ui.view.CardView;
import id.kurasi.app.ui.view.FlowLayout;
import id.kurasi.app.util.Fmt;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Prefs;
import id.kurasi.app.util.PriceGuess;

/** Permainan tebak harga: kartu tampil tanpa angka, tebak nilainya sekarang. */
public class GuessActivity extends BaseActivity {
    private LinearLayout content;
    private Repo repo;
    private long deckCollection;
    private List<Item> deck;
    private int round, total;
    /** Layar hasil sedang tampil; kembali dari sana menutup permainan. */
    private boolean finished;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Neo.BG);
        sv.setClipToPadding(false);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(12), dp(24), dp(32));
        sv.addView(content);
        setContentView(sv);
        repo = Repo.get(this);
        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (deck != null && !finished) showStart();
                else finish();
            }
        });
        showStart();
    }

    private void showStart() {
        deck = null;
        finished = false;
        content.removeAllViews();
        content.addView(Ui.header(this, "Tebak harga", "Seberapa kenal kamu koleksimu?", this::finish));
        TextView how = text("Kartu tampil tanpa angka rupiah. Tebak nilainya sekarang: makin dekat, makin banyak "
                + "poinnya, paling banyak 100 per kartu. " + PriceGuess.ROUNDS + " kartu per permainan. "
                + "Seru dimainkan bareng teman yang menebak barang-barangmu.", R.style.Neo_Body, 14);
        content.addView(how, top(14));
        if (Prefs.hideValue(this)) {
            content.addView(text("Angka rupiah akan terlihat di permainan ini setelah kamu menebak.",
                    R.style.Neo_Label, 11), top(8));
        }
        content.addView(Ui.label(this, "Kartu dari"));
        FlowLayout chips = new FlowLayout(this);
        chips.addView(Ui.chip(this, "Semua koleksi", deckCollection == 0, v -> {
            deckCollection = 0;
            showStart();
        }));
        for (Models.Collection c : repo.collections()) {
            chips.addView(Ui.chip(this, c.name, deckCollection == c.id, v -> {
                deckCollection = c.id;
                showStart();
            }));
        }
        content.addView(chips);
        int best = Prefs.guessBest(this);
        if (best > 0) {
            content.addView(text(("Rekor " + best + " dari " + PriceGuess.ROUNDS * 100 + " poin").toUpperCase(Locale.ROOT),
                    R.style.Neo_Label, 11), top(12));
        }
        content.addView(Ui.button(this, "Mulai", 0, v -> {
            List<Item> cards = PriceGuess.deck(repo.items(deckCollection, Models.S_OWNED, null), System.nanoTime());
            if (cards.size() < PriceGuess.MIN_CARDS) {
                toast("Butuh paling sedikit " + PriceGuess.MIN_CARDS + " barang dimiliki yang punya nilai");
                return;
            }
            deck = cards;
            round = 0;
            total = 0;
            showRound();
        }), Ui.fullWidth(this, 58, 18));
    }

    private void showRound() {
        Item it = deck.get(round);
        content.removeAllViews();
        content.addView(Ui.header(this, "Tebak harga", "Kartu " + (round + 1) + " dari " + deck.size()
                + " · " + total + " poin", this::showStart));
        content.addView(card(it, true), top(16));
        StringBuilder hint = new StringBuilder(it.collectionName);
        hint.append(" · ").append(Fmt.cap(it.condition));
        if (it.acquiredAt > 0) hint.append(" · dimiliki sejak ").append(Fmt.monthYear(it.acquiredAt));
        TextView h = text(hint.toString().toUpperCase(Locale.ROOT), R.style.Neo_Label, 11);
        h.setGravity(Gravity.CENTER);
        content.addView(h, top(12));

        content.addView(Ui.label(this, "Tebakanmu, nilai sekarang"));
        EditText guess = new EditText(this, null, 0, R.style.Neo_Input);
        guess.setHint("Rp 0");
        guess.setInputType(InputType.TYPE_CLASS_NUMBER);
        guess.setImeOptions(EditorInfo.IME_ACTION_DONE);
        guess.addTextChangedListener(new MoneyWatcher(guess, null));
        content.addView(guess, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        Runnable submit = () -> {
            long g = Fmt.parseMoney(guess.getText());
            if (g <= 0) {
                guess.setError("Isi tebakanmu dulu");
                return;
            }
            hideKeyboard(guess);
            showAnswer(it, g);
        };
        guess.setOnEditorActionListener((v, action, e) -> {
            if (action == EditorInfo.IME_ACTION_DONE) {
                submit.run();
                return true;
            }
            return false;
        });
        content.addView(Ui.button(this, "Tebak", 0, v -> submit.run()), Ui.fullWidth(this, 58, 14));
    }

    private void showAnswer(Item it, long guess) {
        int points = PriceGuess.points(guess, it.value);
        total += points;
        round++;
        content.removeAllViews();
        content.addView(Ui.header(this, "Tebak harga", "Kartu " + round + " dari " + deck.size()
                + " · " + total + " poin", this::showStart));
        content.addView(card(it, false), top(16));

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setBackground(Neo.flat(this, points >= 65 ? Neo.MINT : points >= 30 ? Neo.ACCENT : Neo.PINK, 18));
        box.setPadding(dp(16), dp(14), dp(16), dp(16));
        TextView verdict = text(PriceGuess.verdict(points).toUpperCase(Locale.ROOT), R.style.Neo_Display, 30);
        verdict.setTextColor(Neo.ON_FILL);
        verdict.setGravity(Gravity.CENTER);
        box.addView(verdict);
        TextView pts = text("+" + points + " POIN", R.style.Neo_Mono, 16);
        pts.setTextColor(Neo.ON_FILL);
        pts.setGravity(Gravity.CENTER);
        box.addView(pts);
        TextView detail = text("Nilainya " + Fmt.rp(it.value) + "\nTebakanmu " + Fmt.rp(guess), R.style.Neo_Body, 15);
        detail.setTextColor(Neo.ON_FILL);
        detail.setGravity(Gravity.CENTER);
        box.addView(detail);
        content.addView(box, top(16));

        boolean last = round >= deck.size();
        content.addView(Ui.button(this, last ? "Lihat hasil" : "Kartu berikutnya", 0, v -> {
            if (last) showEnd();
            else showRound();
        }), Ui.fullWidth(this, 58, 16));
    }

    private void showEnd() {
        finished = true;
        int max = deck.size() * 100;
        int best = Prefs.guessBest(this);
        // rekor hanya dihitung dari permainan penuh, supaya koleksi kecil tidak mudah memecahkannya
        boolean full = deck.size() == PriceGuess.ROUNDS;
        boolean record = full && total > best;
        if (record) Prefs.setGuessBest(this, total);
        content.removeAllViews();
        content.addView(Ui.header(this, "Tebak harga", "Selesai", this::finish));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setBackgroundResource(R.drawable.bg_stage);
        box.setPadding(dp(16), dp(22), dp(16), dp(22));
        TextView big = text(total + " / " + max, R.style.Neo_Display, 52);
        big.setTextColor(Neo.ACCENT);
        big.setGravity(Gravity.CENTER);
        box.addView(big);
        int pct = Math.round(total * 100f / Math.max(1, max));
        String title = pct >= 85 ? "KOLEKTOR SEJATI" : pct >= 60 ? "PAHAM HARGA" : pct >= 35 ? "LUMAYAN" : "PERLU SERING CEK NILAI";
        TextView t = text(title, R.style.Neo_Display, 22);
        t.setTextColor(Neo.STAGE_TEXT);
        t.setGravity(Gravity.CENTER);
        box.addView(t);
        TextView sub = text(record ? "REKOR BARU!" : best > 0 && full ? "REKOR " + best + " POIN" : "POIN", R.style.Neo_Label, 12);
        sub.setTextColor(Neo.STAGE_MUTED);
        sub.setGravity(Gravity.CENTER);
        box.addView(sub);
        content.addView(box, top(16));
        content.addView(Ui.button(this, "Main lagi", 0, v -> {
            List<Item> cards = PriceGuess.deck(repo.items(deckCollection, Models.S_OWNED, null), System.nanoTime());
            if (cards.size() < PriceGuess.MIN_CARDS) {
                showStart();
                return;
            }
            deck = cards;
            round = 0;
            total = 0;
            finished = false;
            showRound();
        }), Ui.fullWidth(this, 58, 18));
        content.addView(Ui.button(this, "Selesai", 1, v -> finish()), Ui.fullWidth(this, 54, 10));
    }

    private LinearLayout card(Item it, boolean hide) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setGravity(Gravity.CENTER_HORIZONTAL);
        wrap.setBackgroundResource(R.drawable.bg_stage);
        wrap.setPadding(dp(16), dp(16), dp(16), dp(16));
        CardView cv = new CardView(this);
        cv.setCompact(false);
        Item full = repo.item(it.id);
        CardRenderer.Data d = CardRenderer.Data.from(this, full == null ? it : full, repo.collection(it.collectionId));
        if (hide) d.hideMoney();
        cv.setData(d);
        wrap.addView(cv, new LinearLayout.LayoutParams(dp(220), ViewGroup.LayoutParams.WRAP_CONTENT));
        return wrap;
    }

    private void hideKeyboard(EditText e) {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(e.getWindowToken(), 0);
    }

    private TextView text(String s, int style, int size) {
        TextView t = new TextView(this, null, 0, style);
        t.setText(s);
        t.setTextSize(size);
        return t;
    }

    private LinearLayout.LayoutParams top(int dp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(dp);
        return lp;
    }
}
