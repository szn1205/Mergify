package com.szn.merger.Features.DeviceInstall;

import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.szn.merger.R;
import com.szn.merger.Utils.Adapter.CheckBoxAdapter;
import com.szn.merger.Utils.CustomView.CustomDropdownItem;
import com.szn.merger.Utils.CustomView.CustomSwitchItem;
import com.szn.merger.Utils.Helpers.Utils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class DeviceInstallSection {

    private final AppCompatActivity activity;
    private final View root;
    private CustomSwitchItem autoDetect, autoConfig, autoInstall, uninstallApp, deleteAfter;
    private CustomDropdownItem abi, dpi, language;

    public DeviceInstallSection(AppCompatActivity activity, View root) {
        this.activity = activity;
        this.root = root;
        initViews();
        loadState();
        setupListeners();
        updateState();
    }

    public void onResume() {
        DeviceInstallManager.onResume(activity, autoInstall);
        updateState();
    }

    private void initViews() {
        autoDetect = root.findViewById(R.id.AutoDetect);
        autoConfig = root.findViewById(R.id.AutoConfig);
        abi = root.findViewById(R.id.ABI);
        dpi = root.findViewById(R.id.DPI);
        language = root.findViewById(R.id.LANGUAGE);
        autoInstall = root.findViewById(R.id.enableAutoInstall);
        uninstallApp = root.findViewById(R.id.uninstallApp);
        deleteAfter = root.findViewById(R.id.deleteAfter);
    }

    private void loadState() {
        autoDetect.setChecked(DeviceInstallManager.isAutoDetectEnabled(activity));
        autoConfig.setChecked(DeviceInstallManager.isAutoConfigEnabled(activity));
        autoInstall.setChecked(DeviceInstallManager.isAutoInstallEnabled(activity));
        uninstallApp.setChecked(DeviceInstallManager.isUninstallApp(activity));
        deleteAfter.setChecked(DeviceInstallManager.isDeleteAfterEnabled(activity));

        setupDropdown(abi, DeviceInstallManager.ABI);
        setupDropdown(dpi, DeviceInstallManager.DPI);
        setupDropdown(language, DeviceInstallManager.LANGUAGE);
    }

    private void setupListeners() {
        root.findViewById(R.id.btnInfoDetect).setOnClickListener(v -> showInfo(R.string.title_auto_detect, R.string.desc_auto_detect));
        root.findViewById(R.id.btnInfoInstall).setOnClickListener(v -> showInfo(R.string.title_auto_install, R.string.desc_auto_install));

        autoDetect.setOnCheckedChangeListener((button, isChecked) -> {
            DeviceInstallManager.setAutoDetectEnabled(activity, isChecked);
            updateState();
        });
        autoConfig.setOnCheckedChangeListener((button, isChecked) -> {
            DeviceInstallManager.setAutoConfigEnabled(activity, isChecked);
            updateState();
        });

        autoInstall.setOnCheckedChangeListener((button, isChecked) -> {
            if (isChecked && !DeviceInstallManager.checkAndAskPermission(activity)) {
                autoInstall.setChecked(false);
                return;
            }
            DeviceInstallManager.setAutoInstallEnabled(activity, isChecked);
            updateState();
        });
        uninstallApp.setOnCheckedChangeListener((button, isChecked) -> DeviceInstallManager.setUninstallAppEnabled(activity, isChecked));
        deleteAfter.setOnCheckedChangeListener((button, isChecked) -> DeviceInstallManager.setDeleteAfterEnabled(activity, isChecked));
    }

    private void updateState() {
        boolean detect = DeviceInstallManager.isAutoDetectEnabled(activity);
        autoConfig.setEnabled(detect);

        boolean rules = detect && DeviceInstallManager.isAutoConfigEnabled(activity);
        for (CustomDropdownItem d : new CustomDropdownItem[]{abi, dpi, language}) {
            d.setAlpha(rules ? 1f : 0.5f);
            d.findViewById(R.id.root).setClickable(rules);
        }

        boolean install = DeviceInstallManager.isAutoInstallEnabled(activity);
        uninstallApp.setEnabled(install);
        deleteAfter.setEnabled(install);
    }

    private void showInfo(int title, int message) {
        new MaterialAlertDialogBuilder(activity)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private int getLabel(int caller) {
        if (caller == DeviceInstallManager.ABI) return R.string.label_abi;
        if (caller == DeviceInstallManager.DPI) return R.string.label_dpi;
        return R.string.label_language;
    }

    private CustomDropdownItem getDropdown(int caller) {
        if (caller == DeviceInstallManager.ABI) return abi;
        if (caller == DeviceInstallManager.DPI) return dpi;
        return language;
    }

    private void setupDropdown(CustomDropdownItem dropdown, int caller) {
        dropdown.setOptions(activity.getString(R.string.mode_disabled), activity.getString(R.string.mode_from_device));
        dropdown.setCustomAction(activity.getString(R.string.mode_custom), () -> showCustomSheet(caller));
        dropdown.setOnDismissListener(() -> {
            int i = dropdown.getSelectedIndex();
            if (i == 0) DeviceInstallManager.saveMode(activity, caller, DeviceInstallManager.MODE_DISABLED);
            else if (i == 1) DeviceInstallManager.saveMode(activity, caller, DeviceInstallManager.MODE_FROM_DEVICE);
        });
        refreshDropdown(caller);
    }

    private void refreshDropdown(int caller) {
        String mode = DeviceInstallManager.getMode(activity, caller);
        String text = activity.getString(R.string.mode_from_device);

        if (DeviceInstallManager.MODE_DISABLED.equals(mode)) text = activity.getString(R.string.mode_disabled);
        else if (DeviceInstallManager.MODE_CUSTOM.equals(mode)) {
            int count = DeviceInstallManager.getCustomModes(activity, caller).size();
            text = activity.getString(R.string.custom_selected_count, count);
        }
        getDropdown(caller).setDefaultOption(text);
    }

    private void showCustomSheet(int caller) {
        BottomSheetDialog sheetDialog = new BottomSheetDialog(activity);
        View sheet = activity.getLayoutInflater().inflate(R.layout.bottomsheet_auto_device, null);
        sheetDialog.setContentView(sheet);

        TextView title = sheet.findViewById(R.id.text_placeholder);
        EditText search = sheet.findViewById(R.id.search_placeholder);
        RecyclerView recycler = sheet.findViewById(R.id.recyclerCustom);
        CustomDropdownItem fallback = sheet.findViewById(R.id.fallbackDropdown);
        sheet.findViewById(R.id.backButton).setOnClickListener(v -> sheetDialog.dismiss());

        String label = activity.getString(getLabel(caller));
        title.setText(activity.getString(R.string.select_picker, label));
        search.setHint(activity.getString(R.string.search_picker, label));

        setupFallback(fallback, caller);

        String[] list = activity.getResources().getStringArray(caller == DeviceInstallManager.ABI ? R.array.abi_list : caller == DeviceInstallManager.DPI ? R.array.dpi_list : R.array.language_list);

        CheckBoxAdapter[] ref = new CheckBoxAdapter[1];
        ref[0] = new CheckBoxAdapter(Arrays.asList(list), (position, value, count) -> saveCustom(caller, ref[0].getCheckedItems()));
        ref[0].setCheckedItems(toDisplay(caller, list));

        recycler.setLayoutManager(new LinearLayoutManager(activity));
        recycler.setAdapter(ref[0]);
        Utils.animateTextChange(search, recycler, 150, ref[0]::filter);

        sheetDialog.setOnDismissListener(d -> {
            saveCustom(caller, ref[0].getCheckedItems());
            refreshDropdown(caller);
        });

        sheetDialog.getBehavior().setSkipCollapsed(true);
        sheetDialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        sheetDialog.show();
    }

    private void setupFallback(CustomDropdownItem fallback, int caller) {
        String available = activity.getString(R.string.use_available_split);
        String selector = activity.getString(R.string.show_split_selector);

        fallback.setOptions(available, selector);
        boolean useAvailable = DeviceInstallManager.FALLBACK_MODE_AVAILABLE.equals(DeviceInstallManager.getFallbackMode(activity, caller));
        fallback.setDefaultOption(useAvailable ? available : selector);

        fallback.setOnDismissListener(() -> {
            int i = fallback.getSelectedIndex();
            if (i == 0) DeviceInstallManager.saveFallbackMode(activity, caller, DeviceInstallManager.FALLBACK_MODE_AVAILABLE);
            else if (i == 1) DeviceInstallManager.saveFallbackMode(activity, caller, DeviceInstallManager.FALLBACK_MODE_DIALOG);
        });
    }

    private void saveCustom(int caller, List<String> checked) {
        List<String> values = new ArrayList<>();
        for (String item : checked) {
            if (caller != DeviceInstallManager.LANGUAGE) values.add(item);
            else {
                int start = item.lastIndexOf('(');
                int end = item.lastIndexOf(')');
                if (start != -1 && end > start) values.add(item.substring(start + 1, end));
            }
        }

        DeviceInstallManager.saveCustomModes(activity, caller, values);

        if (!values.isEmpty()) DeviceInstallManager.saveMode(activity, caller, DeviceInstallManager.MODE_CUSTOM);
        else if (DeviceInstallManager.MODE_CUSTOM.equals(DeviceInstallManager.getMode(activity, caller))) DeviceInstallManager.saveMode(activity, caller, DeviceInstallManager.MODE_DISABLED);
    }

    private List<String> toDisplay(int caller, String[] list) {
        List<String> values = new ArrayList<>();
        for (String code : DeviceInstallManager.getCustomModes(activity, caller)) {
            for (String item : list) {
                String name = DeviceInstallManager.normalize(item);
                if (caller == DeviceInstallManager.LANGUAGE ? name.endsWith("(" + code + ")") : name.equals(code)) {
                    values.add(item);
                    break;
                }
            }
        }
        return values;
    }
}
