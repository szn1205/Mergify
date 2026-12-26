package com.szn.merger.Utils.Adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RadioButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.szn.merger.R;

import java.util.ArrayList;
import java.util.List;

public class LanguageAdapter extends RecyclerView.Adapter<LanguageAdapter.Holder> {
    public interface OnPick {
        void pick(String code);
    }

    private final String[] names, codes;
    private final String current;
    private final OnPick onPick;
    private final List<Integer> visible = new ArrayList<>();

    public LanguageAdapter(String[] names, String[] codes, String current, OnPick onPick) {
        this.names = names;
        this.codes = codes;
        this.current = current;
        this.onPick = onPick;
        filter("");
    }

    public void filter(String query) {
        String q = query.trim().toLowerCase();
        visible.clear();
        for (int i = 0; i < names.length; i++) {
            if (names[i].toLowerCase().contains(q)) visible.add(i);
        }
        notifyDataSetChanged();
    }

    static class Holder extends RecyclerView.ViewHolder {
        Holder(View v) {
            super(v);
        }
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_language, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        int i = visible.get(position);
        ((TextView) h.itemView.findViewById(R.id.langName)).setText(names[i]);
        ((TextView) h.itemView.findViewById(R.id.langCode)).setText(codes[i]);
        ((RadioButton) h.itemView.findViewById(R.id.radio)).setChecked(codes[i].equals(current));
        h.itemView.setOnClickListener(v -> onPick.pick(codes[i]));
    }

    @Override
    public int getItemCount() {
        return visible.size();
    }
}