package id.kurasi.app.ui;

import android.content.Context;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

import id.kurasi.app.data.Models.Item;
import id.kurasi.app.ui.view.CardRenderer;
import id.kurasi.app.ui.view.CardView;
import id.kurasi.app.util.ImageStore;
import id.kurasi.app.util.Prefs;

/** Grid kartu mini di Binder. */
public class CardAdapter extends RecyclerView.Adapter<CardAdapter.VH> {
    public interface OnClick {
        void onClick(Item item);
    }

    private final List<Item> items = new ArrayList<>();
    private final OnClick click, longClick;
    /** Id kartu terpilih, atau null kalau tidak sedang memilih banyak. */
    private static final Object PICK_CHANGED = new Object();
    private java.util.Set<Long> picked;

    public CardAdapter(OnClick click, OnClick longClick) {
        this.click = click;
        this.longClick = longClick;
    }

    public void setPicked(java.util.Set<Long> ids) {
        picked = ids;
        // payload membuat kartu yang sama dipakai ulang, jadi tanda pilih berganti tanpa animasi pudar
        notifyItemRangeChanged(0, getItemCount(), PICK_CHANGED);
    }

    /** Daftar diganti seluruhnya setiap saringan atau urutan berubah, jadi menghitung selisihnya tidak sepadan. */
    @android.annotation.SuppressLint("NotifyDataSetChanged")
    public void submit(List<Item> list) {
        items.clear();
        items.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        Context c = parent.getContext();
        CardView v = new CardView(c);
        v.setCompact(true);
        v.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        Item it = items.get(position);
        CardRenderer.Data d = CardRenderer.Data.withoutPhoto(it, null);
        if (Prefs.hideValue(h.view.getContext())) d.hideMoney();
        h.wanted = d;
        // kartu di grid hanya selebar setengah layar, jadi fotonya cukup dimuat sebesar itu
        int side = h.view.getResources().getDisplayMetrics().widthPixels / 2;
        d.photo = ImageStore.cached(it.photo, side);
        d.photoLoading = d.photo == null && !it.photo.isEmpty();
        h.view.setData(d);
        if (d.photoLoading) {
            ImageStore.loadAsync(it.photo, side, () -> h.wanted == d, bitmap -> {
                if (h.wanted != d) return; // baris ini sudah dipakai kartu lain
                d.photo = bitmap;
                d.photoLoading = false;
                h.view.invalidate();
            });
        }
        h.view.setFavorite(it.favorite);
        h.view.setPicked(picked == null ? null : picked.contains(it.id));
        h.view.setOnClickListener(v -> click.onClick(it));
        h.view.setOnLongClickListener(v -> {
            longClick.onClick(it);
            return true;
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final CardView view;
        /** Data kartu yang sedang ditampilkan, dibaca juga oleh thread pemuat foto. */
        volatile CardRenderer.Data wanted;

        VH(CardView v) {
            super(v);
            view = v;
        }
    }
}
