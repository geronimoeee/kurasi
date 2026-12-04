package id.kurasi.app.ui;

import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import id.kurasi.app.R;
import id.kurasi.app.data.Models;
import id.kurasi.app.data.Models.Collection;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;
import id.kurasi.app.ui.view.CardRenderer;
import id.kurasi.app.ui.view.CardView;
import id.kurasi.app.ui.view.FlowLayout;
import id.kurasi.app.util.Duel;
import id.kurasi.app.util.Neo;
import id.kurasi.app.util.Prefs;
import id.kurasi.app.util.Rarity;

/**
 * Adu kartu. Dibuka dari halaman kartu: kartu itu dibandingkan atribut demi atribut dengan kartu lain.
 * Dibuka dari menu: permainan berdua di satu HP, lima ronde, giliran memilih atribut bergantian.
 */
public class DuelActivity extends BaseActivity {
    static final String EXTRA_FIRST = "first";

    private Repo repo;
    private LinearLayout content;
    private boolean hidden;

    // mode banding
    private Item left, right;

    // mode main
    private Duel.Game game;
    private final String[] names = new String[2];
    private long deckCollection;
    private CardView[] seats;
    private LinearLayout panel, board;
    private Duel.Stat chosen;
    private int roundWinner;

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
        hidden = Prefs.hideValue(this);
        names[0] = Prefs.duelName(this, 0);
        names[1] = Prefs.duelName(this, 1);
        // kembali di tengah permainan berhenti ke layar persiapan, sama seperti panah di header
        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (game != null && !game.over()) showSetup();
                else finish();
            }
        });

        long first = getIntent().getLongExtra(EXTRA_FIRST, 0);
        if (first > 0) {
            left = repo.item(first);
            if (left == null) {
                finish();
                return;
            }
            showCompare();
            pickOpponent();
        } else {
            showSetup();
        }
    }

    // ================================================================ banding

    private void showCompare() {
        content.removeAllViews();
        content.addView(Ui.header(this, "Adu kartu", right == null ? "Pilih kartu lawan"
                : left.code + " lawan " + right.code, this::finish));

        LinearLayout stage = stage();
        stage.addView(face(left), seatParams());
        stage.addView(vs(), new LinearLayout.LayoutParams(dp(30), ViewGroup.LayoutParams.WRAP_CONTENT));
        if (right != null) {
            stage.addView(face(right), seatParams());
        } else {
            TextView empty = new TextView(this, null, 0, R.style.Neo_Label);
            empty.setText("BELUM ADA LAWAN");
            empty.setTextColor(Neo.STAGE_MUTED);
            empty.setGravity(Gravity.CENTER);
            stage.addView(empty, seatParams());
        }
        content.addView(stage, top(16));

        if (right != null) {
            long now = System.currentTimeMillis();
            int[] wins = new int[2];
            for (Duel.Stat s : Duel.stats(hidden)) {
                int w = Duel.winner(s, left, right, now);
                if (w >= 0) wins[w]++;
                content.addView(statRow(s, left, right, w, now), top(10));
            }
            TextView verdict = new TextView(this, null, 0, R.style.Neo_Display);
            verdict.setTextSize(28);
            verdict.setGravity(Gravity.CENTER);
            verdict.setText(wins[0] == wins[1] ? "SERI " + wins[0] + " - " + wins[1]
                    : (wins[0] > wins[1] ? left.name : right.name).toUpperCase(java.util.Locale.ROOT)
                    + " UNGGUL " + Math.max(wins[0], wins[1]) + " - " + Math.min(wins[0], wins[1]));
            content.addView(verdict, top(18));
        }
        content.addView(Ui.button(this, right == null ? "Pilih lawan" : "Ganti lawan", 0, v -> pickOpponent()),
                Ui.fullWidth(this, 56, 16));
        content.addView(Ui.button(this, "Main berdua", 1, v -> showSetup()), Ui.fullWidth(this, 54, 10));
    }

    /** Lembar pencarian kartu lawan: semua barang yang dimiliki, kecuali kartu ini sendiri. */
    private void pickOpponent() {
        NeoSheet s = new NeoSheet(this, "Pilih lawan");
        EditText search = new EditText(this, null, 0, R.style.Neo_Input);
        search.setHint("Cari nama atau kode");
        search.setInputType(InputType.TYPE_CLASS_TEXT);
        s.body().addView(search, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        s.body().addView(list);
        Runnable fill = () -> {
            list.removeAllViews();
            int shown = 0;
            for (Item it : repo.items(0, Models.S_OWNED, search.getText().toString(), Repo.SORT_SCORE)) {
                if (it.id == left.id) continue;
                list.addView(pickRow(it, () -> {
                    s.dismiss();
                    right = repo.item(it.id);
                    showCompare();
                }), top(8));
                if (++shown == 40) break;
            }
            if (shown == 0) {
                TextView none = new TextView(this, null, 0, R.style.Neo_Body);
                none.setText("Tidak ada kartu lain yang cocok.");
                list.addView(none, top(10));
            }
        };
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence t, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence t, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable e) {
                fill.run();
            }
        });
        fill.run();
        s.show();
    }

    private View pickRow(Item it, Runnable pick) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(Neo.flat(this, Neo.PAPER, 14));
        row.setPadding(dp(8), dp(8), dp(12), dp(8));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> pick.run());
        ImageView thumb = Ui.thumb(this, it.photo);
        row.addView(thumb, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(this, null, 0, R.style.Neo_Body);
        name.setText(it.name);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView meta = new TextView(this, null, 0, R.style.Neo_Label);
        meta.setText(it.code + " · " + Rarity.of(it.score).label + " · SKOR " + it.score);
        texts.addView(name);
        texts.addView(meta);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        tl.setMarginStart(dp(12));
        row.addView(texts, tl);
        return row;
    }

    /** Satu baris perbandingan: nilai kiri, nama atribut, nilai kanan. Yang menang berwarna hijau. */
    private View statRow(Duel.Stat s, Item a, Item b, int winner, long now) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBaselineAligned(false);
        row.addView(valueCell(Duel.show(s, a, now, hidden), winner == 0, winner < 0),
                new LinearLayout.LayoutParams(0, dp(48), 1));
        TextView label = new TextView(this, null, 0, R.style.Neo_Label);
        label.setText(s.label.toUpperCase(java.util.Locale.ROOT));
        label.setGravity(Gravity.CENTER);
        label.setMaxLines(2);
        // jarak ke sel nilai di kiri dan kanan; label panjang pindah ke baris kedua
        label.setPadding(dp(6), 0, dp(6), 0);
        row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f));
        row.addView(valueCell(Duel.show(s, b, now, hidden), winner == 1, winner < 0),
                new LinearLayout.LayoutParams(0, dp(48), 1));
        return row;
    }

    private TextView valueCell(String text, boolean won, boolean tie) {
        TextView v = new TextView(this, null, 0, R.style.Neo_Mono);
        v.setText(text);
        v.setGravity(Gravity.CENTER);
        v.setSingleLine(true);
        v.setBackground(Neo.flat(this, won ? Neo.MINT : tie ? Neo.SKY : Neo.PAPER, 14));
        if (won || tie) v.setTextColor(Neo.ON_FILL);
        androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                v, 9, 15, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        return v;
    }

    // ================================================================ main berdua

    private void showSetup() {
        game = null;
        content.removeAllViews();
        content.addView(Ui.header(this, "Adu kartu", "Main berdua di satu HP", this::finish));

        TextView how = new TextView(this, null, 0, R.style.Neo_Body);
        how.setText("Kartu dibagikan dari koleksimu. Tiap ronde, satu pemain melihat kartunya lalu memilih atribut. "
                + "Kartu lawan dibuka, angka yang lebih besar menang. Paling banyak " + Duel.Game.MAX_ROUNDS
                + " ronde (dua kartu per ronde), giliran memilih bergantian.");
        how.setTextSize(14);
        content.addView(how, top(14));

        EditText[] inputs = new EditText[2];
        for (int p = 0; p < 2; p++) {
            content.addView(Ui.label(this, "Pemain " + (p + 1)));
            EditText e = new EditText(this, null, 0, R.style.Neo_Input);
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
            e.setText(names[p]);
            e.setSelectAllOnFocus(true);
            content.addView(e, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
            inputs[p] = e;
        }

        content.addView(Ui.label(this, "Kartu dari"));
        FlowLayout decks = new FlowLayout(this);
        List<Collection> cols = repo.collections();
        List<TextView> chips = new ArrayList<>();
        List<Long> ids = new ArrayList<>();
        ids.add(0L);
        for (Collection c : cols) ids.add(c.id);
        for (int i = 0; i < ids.size(); i++) {
            final long id = ids.get(i);
            TextView chip = Ui.chip(this, i == 0 ? "Semua koleksi" : cols.get(i - 1).name, id == deckCollection, null);
            chip.setOnClickListener(v -> {
                deckCollection = id;
                for (TextView t : chips) t.setSelected(t == v);
            });
            chips.add(chip);
            decks.addView(chip);
        }
        content.addView(decks);

        content.addView(Ui.button(this, "Mulai", 0, v -> {
            for (int p = 0; p < 2; p++) {
                String n = inputs[p].getText().toString().trim();
                names[p] = n.isEmpty() ? "Pemain " + (p + 1) : n;
                Prefs.setDuelName(this, p, names[p]);
            }
            List<Item> deck = repo.items(deckCollection, Models.S_OWNED, null);
            if (deck.size() < 2) {
                toast("Butuh paling sedikit 2 kartu yang dimiliki");
                return;
            }
            game = new Duel.Game(deck, System.nanoTime());
            startRound();
        }), Ui.fullWidth(this, 58, 20));
    }

    private void startRound() {
        chosen = null;
        content.removeAllViews();
        content.addView(Ui.header(this, "Adu kartu", "Ronde " + (game.round + 1) + " dari " + game.rounds,
                this::showSetup));
        board = new LinearLayout(this);
        content.addView(board, top(14));
        drawBoard();

        LinearLayout stage = stage();
        seats = new CardView[2];
        for (int p = 0; p < 2; p++) {
            CardView cv = face(repo.item(game.card(p).id));
            // kartu lawan pemilih masih tertutup sampai atribut dipilih, tanpa petunjuk warna tier
            if (p != game.chooser) {
                cv.setMystery("KARTU " + names[p].toUpperCase(java.util.Locale.ROOT), "PILIH ATRIBUT DULU",
                        "Kartu " + names[p] + " masih tertutup sampai atribut dipilih");
            }
            seats[p] = cv;
            stage.addView(cv, seatParams());
            if (p == 0) stage.addView(vs(), new LinearLayout.LayoutParams(dp(30), ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        content.addView(stage, top(12));

        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        content.addView(panel, top(4));
        drawChoices();
    }

    /** Papan skor: nama dan skor kedua pemain; yang sedang memilih disorot. */
    private void drawBoard() {
        board.removeAllViews();
        board.setBaselineAligned(false);
        for (int p = 0; p < 2; p++) {
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER);
            boolean turn = game != null && !game.over() && p == game.chooser;
            box.setBackground(Neo.flat(this, turn ? Neo.ACCENT : Neo.PAPER, 16));
            box.setPadding(dp(10), dp(8), dp(10), dp(10));
            TextView name = new TextView(this, null, 0, R.style.Neo_Label);
            name.setText(names[p].toUpperCase(java.util.Locale.ROOT) + (turn ? " · GILIRAN" : ""));
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            if (turn) name.setTextColor(Neo.MUTED_ON_FILL);
            TextView score = new TextView(this, null, 0, R.style.Neo_Display);
            score.setText(String.valueOf(game.score[p]));
            score.setTextSize(34);
            if (turn) score.setTextColor(Neo.ON_FILL);
            box.addView(name);
            box.addView(score);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            if (p == 1) lp.setMarginStart(dp(10));
            board.addView(box, lp);
        }
    }

    private void drawChoices() {
        panel.removeAllViews();
        TextView ask = new TextView(this, null, 0, R.style.Neo_Body);
        ask.setText("Giliran " + names[game.chooser] + ". Lihat kartumu, lalu pilih atribut yang menurutmu paling kuat.");
        ask.setTextSize(14);
        panel.addView(ask, top(12));
        List<Duel.Stat> stats = Duel.stats(hidden);
        for (int i = 0; i < stats.size(); i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setBaselineAligned(false);
            for (int k = i; k < Math.min(i + 2, stats.size()); k++) {
                Duel.Stat s = stats.get(k);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(54), 1);
                if (k > i) lp.setMarginStart(dp(10));
                row.addView(Ui.oneLine(Ui.button(this, s.label, 1, v -> choose(s))), lp);
            }
            if (row.getChildCount() == 1) {
                // pengisi selebar tombol kedua, termasuk jaraknya, supaya tombol terakhir sama lebar
                LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(0, 1, 1);
                fl.setMarginStart(dp(10));
                row.addView(new View(this), fl);
            }
            panel.addView(row, top(10));
        }
    }

    private void choose(Duel.Stat s) {
        if (chosen != null) return;
        chosen = s;
        long now = System.currentTimeMillis();
        roundWinner = game.play(s, now);
        int other = 1 - game.chooser;
        seats[other].unseal(() -> {
            drawBoard();
            drawResult(now);
        });
        panel.removeAllViews();
    }

    private void drawResult(long now) {
        panel.removeAllViews();
        Item a = game.card(0), b = game.card(1);
        panel.addView(statRow(chosen, a, b, roundWinner, now), top(14));
        TextView verdict = new TextView(this, null, 0, R.style.Neo_Display);
        verdict.setTextSize(26);
        verdict.setGravity(Gravity.CENTER);
        verdict.setText(roundWinner < 0 ? "SERI, TIDAK ADA POIN"
                : (names[roundWinner] + " menang ronde ini").toUpperCase(java.util.Locale.ROOT));
        panel.addView(verdict, top(12));
        boolean last = game.round + 1 >= game.rounds;
        panel.addView(Ui.button(this, last ? "Lihat hasil" : "Ronde berikutnya", 0, v -> {
            if (game.next()) startRound();
            else showEnd();
        }), Ui.fullWidth(this, 56, 14));
    }

    private void showEnd() {
        content.removeAllViews();
        content.addView(Ui.header(this, "Adu kartu", "Permainan selesai", this::finish));
        int champ = game.champion();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundResource(R.drawable.bg_stage);
        box.setPadding(dp(16), dp(28), dp(16), dp(28));
        TextView big = new TextView(this, null, 0, R.style.Neo_Display);
        big.setTextSize(40);
        big.setGravity(Gravity.CENTER);
        big.setTextColor(Neo.ACCENT);
        big.setText(champ < 0 ? "SERI!" : (names[champ] + " menang!").toUpperCase(java.util.Locale.ROOT));
        TextView score = new TextView(this, null, 0, R.style.Neo_Display);
        score.setTextSize(64);
        score.setGravity(Gravity.CENTER);
        score.setTextColor(Neo.STAGE_TEXT);
        score.setText(game.score[0] + " - " + game.score[1]);
        TextView who = new TextView(this, null, 0, R.style.Neo_Label);
        who.setTextColor(Neo.STAGE_MUTED);
        who.setGravity(Gravity.CENTER);
        who.setText((names[0] + " lawan " + names[1]).toUpperCase(java.util.Locale.ROOT));
        box.addView(big);
        box.addView(score);
        box.addView(who);
        content.addView(box, top(16));
        content.addView(Ui.button(this, "Main lagi", 0, v -> {
            game = new Duel.Game(repo.items(deckCollection, Models.S_OWNED, null), System.nanoTime());
            if (game.rounds == 0) showSetup();
            else startRound();
        }), Ui.fullWidth(this, 58, 18));
        content.addView(Ui.button(this, "Ganti pemain atau kartu", 1, v -> showSetup()), Ui.fullWidth(this, 54, 10));
    }

    // ================================================================ bersama

    private LinearLayout stage() {
        LinearLayout stage = new LinearLayout(this);
        stage.setGravity(Gravity.CENTER_VERTICAL);
        stage.setBaselineAligned(false);
        stage.setBackgroundResource(R.drawable.bg_stage);
        stage.setPadding(dp(12), dp(16), dp(12), dp(16));
        return stage;
    }

    private CardView face(Item it) {
        CardView cv = new CardView(this);
        cv.setCompact(false);
        CardRenderer.Data d = CardRenderer.Data.from(this, it, repo.collection(it.collectionId));
        if (hidden) d.hideMoney();
        cv.setData(d);
        return cv;
    }

    private TextView vs() {
        TextView vs = new TextView(this, null, 0, R.style.Neo_Display);
        vs.setText("VS");
        vs.setTextSize(18);
        vs.setTextColor(Neo.ACCENT);
        vs.setGravity(Gravity.CENTER);
        return vs;
    }

    private LinearLayout.LayoutParams seatParams() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
    }

    private LinearLayout.LayoutParams top(int dp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(dp);
        return lp;
    }
}
