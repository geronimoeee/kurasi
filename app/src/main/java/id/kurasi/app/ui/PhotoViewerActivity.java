package id.kurasi.app.ui;

import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import java.util.List;

import id.kurasi.app.R;
import id.kurasi.app.data.ItemPhotos;
import id.kurasi.app.data.Models.Item;
import id.kurasi.app.data.Repo;
import id.kurasi.app.util.ImageStore;
import id.kurasi.app.util.Neo;

/** Foto item selayar penuh, digeser untuk pindah foto. */
public class PhotoViewerActivity extends BaseActivity {
    static final String EXTRA_ITEM = "item", EXTRA_INDEX = "index";

    private ViewPager2 pager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Item item = Repo.get(this).item(getIntent().getLongExtra(EXTRA_ITEM, 0));
        if (item == null || ItemPhotos.all(item).isEmpty()) {
            finish();
            return;
        }
        List<String> photos = ItemPhotos.all(item);
        getWindow().setBackgroundDrawable(new ColorDrawable(Neo.STAGE));
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        bars.setAppearanceLightStatusBars(false);
        bars.setAppearanceLightNavigationBars(false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Neo.STAGE);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(16), dp(10), dp(20), dp(10));
        ImageView close = new ImageView(this);
        close.setImageResource(R.drawable.ic_close);
        close.setImageTintList(android.content.res.ColorStateList.valueOf(Neo.STAGE_TEXT));
        close.setBackgroundResource(R.drawable.bg_stage_button);
        close.setPadding(dp(12), dp(12), dp(12), dp(12));
        close.setContentDescription("Tutup");
        close.setOnClickListener(v -> finish());
        top.addView(close, new LinearLayout.LayoutParams(dp(46), dp(46)));
        TextView name = new TextView(this, null, 0, R.style.Neo_Display);
        name.setText(item.name.toUpperCase(java.util.Locale.ROOT));
        name.setTextSize(22);
        name.setTextColor(Neo.STAGE_TEXT);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        nl.setMarginStart(dp(12));
        nl.setMarginEnd(dp(8));
        top.addView(name, nl);
        TextView counter = new TextView(this, null, 0, R.style.Neo_Mono);
        counter.setTextColor(Neo.STAGE_MUTED);
        top.addView(counter);
        root.addView(top);

        pager = new ViewPager2(this);
        pager.setAdapter(new Pages(photos));
        pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                counter.setText((position + 1) + " / " + photos.size());
            }
        });
        root.addView(pager, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);

        int start = savedInstanceState != null ? savedInstanceState.getInt(EXTRA_INDEX)
                : getIntent().getIntExtra(EXTRA_INDEX, 0);
        pager.setCurrentItem(Math.max(0, Math.min(photos.size() - 1, start)), false);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (pager != null) out.putInt(EXTRA_INDEX, pager.getCurrentItem());
    }

    private static final class Pages extends RecyclerView.Adapter<Page> {
        private final List<String> photos;

        Pages(List<String> photos) {
            this.photos = photos;
        }

        @NonNull
        @Override
        public Page onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            ImageView view = new ImageView(parent.getContext());
            // utuh di layar, perbandingannya tetap
            view.setScaleType(ImageView.ScaleType.FIT_CENTER);
            view.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            return new Page(view);
        }

        @Override
        public void onBindViewHolder(@NonNull Page page, int position) {
            ImageView view = (ImageView) page.itemView;
            String path = photos.get(position);
            view.setContentDescription("Foto " + (position + 1) + " dari " + photos.size());
            view.setTag(path);
            view.setImageBitmap(null);
            ImageStore.loadAsync(path, 1280, () -> path.equals(view.getTag()), bitmap -> {
                if (path.equals(view.getTag())) view.setImageBitmap(bitmap);
            });
        }

        @Override
        public int getItemCount() {
            return photos.size();
        }
    }

    private static final class Page extends RecyclerView.ViewHolder {
        Page(ImageView view) {
            super(view);
        }
    }
}
