package com.szn.merger.Utils.Helpers;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.pm.ComponentInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.PermissionInfo;
import android.os.Build;
import android.text.TextUtils;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;
import com.szn.merger.R;
import com.szn.merger.Utils.CustomView.SearchBarView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ApkManifestDetailsDialog {

    public static void show(AppCompatActivity activity, int cardId) {
        String title, hint, help;
        String[] items;
        int iconRes;
        PackageInfo info = ApkInfo.INFO;
        ComponentInfo[] components = null;

        if (cardId == R.id.cardPermissions) {
            title = activity.getString(R.string.permission);
            items = ApkInfo.getPermission();
            iconRes = R.drawable.ic_security;
            hint = "Search permissions";
            help = "Dangerous permissions need the user's approval. Tap to copy, long-press to select.";
        } else if (cardId == R.id.cardReceivers) {
            title = activity.getString(R.string.receivers);
            items = ApkInfo.getReceivers();
            components = info == null ? null : info.receivers;
            iconRes = R.drawable.ic_flag;
            hint = "Search receivers";
            help = "Exported receivers can get broadcasts from other apps. Tap to copy, long-press to select.";
        } else if (cardId == R.id.cardProviders) {
            title = activity.getString(R.string.providers);
            items = ApkInfo.getProviders();
            components = info == null ? null : info.providers;
            iconRes = R.drawable.ic_file;
            hint = "Search providers";
            help = "Exported providers can be accessed by other apps. Tap to copy, long-press to select.";
        } else if (cardId == R.id.cardActivities) {
            title = activity.getString(R.string.activities);
            items = ApkInfo.getActivities();
            components = info == null ? null : info.activities;
            iconRes = R.drawable.ic_android;
            hint = "Search activities";
            help = "Exported activities can be opened by other apps. Tap to copy, long-press to select.";
        } else if (cardId == R.id.cardServices) {
            title = activity.getString(R.string.services);
            items = ApkInfo.getServices();
            components = info == null ? null : info.services;
            iconRes = R.drawable.ic_install;
            hint = "Search services";
            help = "Exported services can be started by other apps. Tap to copy, long-press to select.";
        } else {
            title = "Metadata";
            items = ApkInfo.getMetadata();
            iconRes = R.drawable.ic_file;
            hint = "Search metadata";
            help = "Application metadata from the manifest. Tap to copy, long-press to select.";
        }

        View view = activity.getLayoutInflater().inflate(R.layout.dialog_apk_full_details, null);
        ((ImageView) view.findViewById(R.id.placeholderIcon)).setImageResource(iconRes);
        ((TextView) view.findViewById(R.id.placeholder)).setText(title);
        ((TextView) view.findViewById(R.id.placeholderCount))
                .setText(activity.getString(R.string.details_count, items.length, title));
        ((TextView) view.findViewById(R.id.infoText)).setText(help);

        boolean isPermission = cardId == R.id.cardPermissions;
        ComponentInfo[] comps = components;
        List<String> shown = new ArrayList<>(Arrays.asList(items));

        Map<String, String> labels = new HashMap<>();
        for (String item : items) {
            labels.put(item, isPermission ? protection(activity, item) : exported(comps, item));
        }

        String[] filters = isPermission
                ? new String[]{"All", "Dangerous", "Normal", "Signature", "Other"}
                : comps != null ? new String[]{"All", "Exported", "Private"} : null;
        int[] filter = {0};

        RecyclerView.Adapter<RecyclerView.ViewHolder> adapter = new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int type) {
                View row = activity.getLayoutInflater()
                        .inflate(R.layout.item_apk_full_details_row, parent, false);
                return new RecyclerView.ViewHolder(row) {
                };
            }

            @Override
            public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
                String item = shown.get(position);
                TextView text = holder.itemView.findViewById(R.id.text);
                View badgeCard = holder.itemView.findViewById(R.id.badgeCard);
                TextView badge = holder.itemView.findViewById(R.id.badge);

                text.setText(item);
                String label = labels.get(item);
                badgeCard.setVisibility(label == null ? View.GONE : View.VISIBLE);
                badge.setText(label);
                boolean warn = "Dangerous".equals(label) || "Exported".equals(label);
                badge.setTextColor(MaterialColors.getColor(badge, warn
                        ? com.google.android.material.R.attr.colorError
                        : com.google.android.material.R.attr.colorOnSurfaceVariant));

                text.setTextIsSelectable(true);
                GestureDetector tap = new GestureDetector(activity,
                        new GestureDetector.SimpleOnGestureListener() {
                            @Override
                            public boolean onSingleTapUp(MotionEvent e) {
                                if (!text.hasSelection()) copy(activity, item);
                                return false;
                            }
                        });
                text.setOnTouchListener((v, e) -> {
                    tap.onTouchEvent(e);
                    return false;
                });
                holder.itemView.setOnClickListener(v -> copy(activity, item));
            }

            @Override
            public void onViewAttachedToWindow(RecyclerView.ViewHolder holder) {
                TextView text = holder.itemView.findViewById(R.id.text);
                text.setEnabled(false);
                text.setEnabled(true);
            }

            @Override
            public int getItemCount() {
                return shown.size();
            }
        };

        RecyclerView recycler = view.findViewById(R.id.contentRecycler);
        recycler.setLayoutManager(new LinearLayoutManager(activity));
        recycler.setAdapter(adapter);

        SearchBarView searchBar = view.findViewById(R.id.searchBar);
        searchBar.setHint(hint);
        Runnable apply = () -> {
            String q = searchBar.getEditText().getText().toString().toLowerCase().trim();
            shown.clear();
            for (String item : items) {
                String label = labels.get(item);
                boolean typeMatch = filter[0] == 0
                        || filters[filter[0]].equals(label == null ? "Other" : label);
                if (typeMatch && item.toLowerCase().contains(q)) shown.add(item);
            }
            adapter.notifyDataSetChanged();
            ((TextView) view.findViewById(R.id.placeholderCount))
                    .setText(activity.getString(R.string.details_count, shown.size(), title));
        };

        searchBar.setSortOptions(filters, 0, index -> {
            filter[0] = index;
            apply.run();
        });
        Utils.animateTextChange(searchBar.getEditText(), recycler, 300, query -> apply.run());

        AlertDialog dialog = new AlertDialog.Builder(activity).setView(view).create();
        dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        view.findViewById(R.id.btnClose).setOnClickListener(v -> dialog.dismiss());
        view.findViewById(R.id.copyAll).setOnClickListener(v ->
                copy(activity, TextUtils.join("\n", items)));
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            int margin = (int) (16 * activity.getResources().getDisplayMetrics().density);
            int width = activity.getResources().getDisplayMetrics().widthPixels - (margin * 2);
            window.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private static String exported(ComponentInfo[] components, String item) {
        if (components == null) return null;
        for (ComponentInfo c : components) {
            if (c.name.equals(item) || (item.startsWith(".") && c.name.endsWith(item))) {
                return c.exported ? "Exported" : "Private";
            }
        }
        return null;
    }

    private static String protection(Context c, String permission) {
        try {
            int level = c.getPackageManager().getPermissionInfo(permission, 0).protectionLevel
                    & PermissionInfo.PROTECTION_MASK_BASE;
            if (level == PermissionInfo.PROTECTION_NORMAL) return "Normal";
            if (level == PermissionInfo.PROTECTION_DANGEROUS) return "Dangerous";
            if (level == PermissionInfo.PROTECTION_SIGNATURE) return "Signature";
            return null;
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    private static void copy(Context c, String text) {
        ClipboardManager cm = c.getSystemService(ClipboardManager.class);
        cm.setPrimaryClip(ClipData.newPlainText("details", text));
        if (Build.VERSION.SDK_INT < 33) Utils.toast(c, "Copied");
    }
}