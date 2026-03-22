package com.focuslock.app;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.card.MaterialCardView;
import java.util.List;

public class AppPickerAdapter extends RecyclerView.Adapter<AppPickerAdapter.VH> {

    public interface OnSelectionChanged { void onChange(int selectedCount); }

    private final List<AppInfo> apps;
    private final int maxSelect;
    private final OnSelectionChanged listener;

    public AppPickerAdapter(List<AppInfo> apps, int maxSelect, OnSelectionChanged listener) {
        this.apps      = apps;
        this.maxSelect = maxSelect;
        this.listener  = listener;
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                               .inflate(R.layout.item_app_picker, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int pos) {
        AppInfo app = apps.get(pos);
        h.icon.setImageDrawable(app.icon);
        h.name.setText(app.appName);
        h.pkg.setText(app.packageName);
        h.card.setChecked(app.isSelected);
        h.card.setStrokeColor(app.isSelected
                ? h.itemView.getContext().getColor(R.color.accent)
                : h.itemView.getContext().getColor(R.color.surface_variant));

        h.card.setOnClickListener(v -> {
            int count = getSelectedCount();
            if (!app.isSelected && count >= maxSelect) return; // max reached
            app.isSelected = !app.isSelected;
            notifyItemChanged(pos);
            listener.onChange(getSelectedCount());
        });
    }

    @Override
    public int getItemCount() { return apps.size(); }

    public int getSelectedCount() {
        int c = 0;
        for (AppInfo a : apps) if (a.isSelected) c++;
        return c;
    }

    static class VH extends RecyclerView.ViewHolder {
        MaterialCardView card;
        ImageView icon;
        TextView  name, pkg;
        VH(View v) {
            super(v);
            card = v.findViewById(R.id.card_app);
            icon = v.findViewById(R.id.img_app_icon);
            name = v.findViewById(R.id.tv_app_name);
            pkg  = v.findViewById(R.id.tv_pkg_name);
        }
    }
}
