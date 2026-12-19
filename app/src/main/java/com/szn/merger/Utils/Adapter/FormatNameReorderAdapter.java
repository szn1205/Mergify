package com.szn.merger.Utils.Adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import com.szn.merger.Features.Processing.ProcessingManager;
import com.szn.merger.R;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class FormatNameReorderAdapter extends RecyclerView.Adapter<FormatNameReorderAdapter.ViewHolder> {
    public static final List<String> DEFAULT_FORMAT_ORDER = Arrays.asList(
            "Original Name",
            "Package Name",
            "Version Name",
            "Version Code",
            "ABI",
            "DPI",
            "Language",
            "Signing Status",
            "Signing Schemes",
            "Timestamp",
            "SDK Versions"
    );
    public static class Item {

        public final String key;
        public final String title;
        public final int icon;
        public boolean enabled;

        public Item(String key, String title, int icon, boolean enabled) {
            this.key = key;
            this.title = title;
            this.icon = icon;
            this.enabled = enabled;
        }
    }

    private final List<Item> items = new ArrayList<>();
    private final Context context;
    private Runnable onOrderChanged;
    public FormatNameReorderAdapter(Context context) {
        this.context = context;
        loadItems(context);
    }

    public void setOnOrderChangedListener(Runnable listener) {
        this.onOrderChanged = listener;
    }
    // live update check
    private boolean containsKey(List<Item> list, String key) {
        for (Item item : list) {
            if (item.key.equals(key)) {
                return true;
            }
        }

        return false;
    }

    // init list
    private void loadItems(Context context) {
        List<Item> all = new ArrayList<>();

        all.add(new Item("Original Name", context.getString(R.string.keep_file_original_name), R.drawable.ic_desc, ProcessingManager.isKeepOriginalNameEnabled(context)));
        all.add(new Item("Package Name", context.getString(R.string.package_name), R.drawable.ic_android, ProcessingManager.isAppendPackageNameEnabled(context)));
        all.add(new Item("Version Name", context.getString(R.string.version_name), R.drawable.ic_label, ProcessingManager.isAppendVersionNameEnabled(context)));
        all.add(new Item("Version Code", context.getString(R.string.version_code), R.drawable.ic_number, ProcessingManager.isAppendVersionCodeEnabled(context)));
        all.add(new Item("ABI", context.getString(R.string.abi), R.drawable.ic_memory, ProcessingManager.isAppendABIEnabled(context)));
        all.add(new Item("DPI", context.getString(R.string.dpi), R.drawable.ic_display, ProcessingManager.isAppendDPIEnabled(context)));
        all.add(new Item("Language", context.getString(R.string.language), R.drawable.ic_language, ProcessingManager.isAppendLanguageEnabled(context)));
        all.add(new Item("Signing Status", context.getString(R.string.signing_status), R.drawable.ic_verified, ProcessingManager.isAppendSigningStatusEnabled(context)));
        all.add(new Item("Signing Schemes", context.getString(R.string.signing_schemes), R.drawable.ic_security, ProcessingManager.isAppendSigningSchemesEnabled(context)));
        all.add(new Item("Timestamp", context.getString(R.string.timestamp), R.drawable.ic_schedule, ProcessingManager.isAppendTimestampEnabled(context)));
        all.add(new Item("SDK Versions", context.getString(R.string.sdk_versions), R.drawable.ic_layers, ProcessingManager.isAppendSDKVersionsEnabled(context)));

        items.clear();

        for (String key : ProcessingManager.getFormatOrder(context)) {
            for (Item item : all) {
                if (item.key.equals(key)) {
                    items.add(item);
                    break;
                }
            }
        }

        for (Item item : all) {
            if (!containsKey(items, item.key)) {
                if (item.key.equals("Original Name")) {
                    items.add(0, item);
                } else {
                    items.add(item);
                }
            }
        }
    }

    private int countEnabled() {
        int count = 0;
        for (Item item : items) {
            if (item.enabled) count++;
        }
        return count;
    }

    private void toggle(int position) {
        Item item = items.get(position);

        if (item.enabled && countEnabled() <= 1) {
            Toast.makeText(context, "At least 1 option must be selected", Toast.LENGTH_SHORT).show();
            return;
        }

        item.enabled = !item.enabled;
        persistEnabled(item);
        notifyItemChanged(position);

        if (onOrderChanged != null) {
            onOrderChanged.run();
        }
    }

    private void persistEnabled(Item item) {
        boolean v = item.enabled;

        switch (item.key) {
            case "Original Name":
                ProcessingManager.setKeepOriginalName(context, v);
                break;
            case "Package Name":
                ProcessingManager.setAppendPackageName(context, v);
                break;
            case "Version Name":
                ProcessingManager.setAppendVersionName(context, v);
                break;
            case "Version Code":
                ProcessingManager.setAppendVersioncode(context, v);
                break;
            case "ABI":
                ProcessingManager.setAppendABI(context, v);
                break;
            case "DPI":
                ProcessingManager.setAppendDPI(context, v);
                break;
            case "Language":
                ProcessingManager.setAppendLanguage(context, v);
                break;
            case "Signing Status":
                ProcessingManager.setAppendSigningStatus(context, v);
                break;
            case "Signing Schemes":
                ProcessingManager.setAppendSigningSchemes(context, v);
                break;
            case "Timestamp":
                ProcessingManager.setAppendTimestamp(context, v);
                break;
            case "SDK Versions":
                ProcessingManager.setAppendSDKVersions(context, v);
                break;
        }
    }

    public void resetOrder() {
        List<Item> defaultItems = new ArrayList<>();

        for (String title : DEFAULT_FORMAT_ORDER) {
            for (Item item : items) {
                if (item.key.equals(title)) {
                    defaultItems.add(item);
                    break;
                }
            }
        }

        items.clear();
        items.addAll(defaultItems);

        saveOrder(context);
        notifyDataSetChanged();

        if (onOrderChanged != null) {
            onOrderChanged.run();
        }
    }
    private void saveOrder(Context context) {
        List<String> order = new ArrayList<>();

        for (Item item : items) {
            order.add(item.key);
        }

        ProcessingManager.setFormatOrder(context, order);
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent,
            int viewType) {

        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_format_name, parent, false);

        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(
            @NonNull ViewHolder holder,
            int position) {

        Item item = items.get(position);

        holder.title.setText(item.title);
        holder.icon.setImageResource(item.icon);

        holder.checkbox.setChecked(item.enabled);
        holder.title.setAlpha(item.enabled ? 1f : 0.5f);
        holder.icon.setAlpha(item.enabled ? 1f : 0.5f);

        holder.itemView.setOnClickListener(v -> {
            int pos = holder.getAdapterPosition();
            if (pos != RecyclerView.NO_POSITION) {
                toggle(pos);
            }
        });

        holder.dragHandle.setOnTouchListener((v, event) -> {
            if (event.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                RecyclerView recyclerView =
                        (RecyclerView) holder.itemView.getParent();

                if (recyclerView != null) {
                    ItemTouchHelper helper =
                            (ItemTouchHelper) recyclerView.getTag();

                    if (helper != null) {
                        helper.startDrag(holder);
                    }
                }
            }

            return true;
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public List<Item> getItems() {
        return items;
    }

    public void attachDragSupport(RecyclerView recyclerView) {

        ItemTouchHelper itemTouchHelper =
                new ItemTouchHelper(
                        new ItemTouchHelper.SimpleCallback(
                                ItemTouchHelper.UP |
                                        ItemTouchHelper.DOWN,
                                0) {

                            @Override
                            public boolean onMove(
                                    @NonNull RecyclerView recyclerView,
                                    @NonNull RecyclerView.ViewHolder viewHolder,
                                    @NonNull RecyclerView.ViewHolder target) {

                                int from = viewHolder.getAdapterPosition();

                                int to = target.getAdapterPosition();

                                if (from == RecyclerView.NO_POSITION ||
                                        to == RecyclerView.NO_POSITION) {
                                    return false;
                                }

                                Item item = items.remove(from);
                                items.add(to, item);

                                notifyItemMoved(from, to);

                                saveOrder(recyclerView.getContext());
                                if (onOrderChanged != null) {
                                    onOrderChanged.run();
                                }
                                return true;
                            }

                            @Override
                            public void onSwiped(
                                    @NonNull RecyclerView.ViewHolder viewHolder,
                                    int direction) {

                            }
                        });

        recyclerView.setTag(itemTouchHelper);

        itemTouchHelper.attachToRecyclerView(recyclerView);
    }

    static class ViewHolder extends RecyclerView.ViewHolder {

        ImageView icon;
        TextView title;
        ImageButton dragHandle;
        CheckBox checkbox;

        ViewHolder(@NonNull View itemView) {
            super(itemView);

            icon = itemView.findViewById(R.id.icon);
            title = itemView.findViewById(R.id.title);
            dragHandle = itemView.findViewById(R.id.dragHandle);
            checkbox = itemView.findViewById(R.id.checkbox);
        }
    }
}