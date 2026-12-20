package com.szn.merger.Features.AutoDevice;

import static com.szn.merger.Features.AutoDevice.AutoDeviceManager.isAutoConfigEnabled;
import static com.szn.merger.Features.AutoDevice.AutoDeviceManager.isAutoDetectEnabled;
import static com.szn.merger.Features.AutoDevice.AutoDeviceManager.listSplits;
import static com.szn.merger.Features.AutoDevice.AutoDeviceManager.selectedSplits;

import android.app.Activity;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.szn.merger.Core.MergeTaskManager;
import com.szn.merger.R;
import com.szn.merger.Utils.Adapter.CheckBoxAdapter;
import com.szn.merger.Utils.CustomView.CustomDropdownItem;
import com.szn.merger.Utils.CustomView.CustomSwitchItem;
import com.szn.merger.Utils.Helpers.ThemeManager;
import com.szn.merger.Utils.Helpers.Utils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class AutoDeviceActivity extends AppCompatActivity {
    BottomSheetDialog bottomSheetDialog;
    CustomDropdownItem ABIDropdown, DPIDropdown, LANGUAGEDropdown, fallbackDropdown;
    private RecyclerView recyclerCustom;
    TextView title;
    EditText textOnSearch;
    MaterialToolbar toolbar;
    ImageButton backButton;
    public static int currentCaller;
    private CheckBoxAdapter customAdapter;
    CustomSwitchItem autoDetect, autoConfig;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.applyTheme(this);
        ThemeManager.applyLanguage(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.auto_device_layout);

        initViews();
        loadState();
        setupListener();
        updateState();
    }

    private void initViews() {
        autoDetect = findViewById(R.id.AutoDetect);
        autoConfig = findViewById(R.id.AutoConfig);
        ABIDropdown = findViewById(R.id.ABI);
        DPIDropdown = findViewById(R.id.DPI);
        LANGUAGEDropdown = findViewById(R.id.LANGUAGE);
        toolbar = findViewById(R.id.toolbar);
    }

    private void loadState() {
        autoDetect.setChecked(isAutoDetectEnabled(this));
        autoConfig.setChecked(isAutoConfigEnabled(this));
        toolbar.setNavigationOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());

        setupDropdown(ABIDropdown, AutoDeviceManager.ABI);
        setupDropdown(DPIDropdown, AutoDeviceManager.DPI);
        setupDropdown(LANGUAGEDropdown, AutoDeviceManager.LANGUAGE);
    }

    private void setupListener() {
        autoDetect.setOnCheckedChangeListener((buttonView, isChecked) -> {
            AutoDeviceManager.setAutoDetectEnabled(this, isChecked);
            updateState();
        });

        autoConfig.setOnCheckedChangeListener((buttonView, isChecked) -> {
            AutoDeviceManager.setAutoConfigEnabled(this, isChecked);
            updateState();
        });
    }

    private void setupDropdown(CustomDropdownItem dropdown, int caller) {
        dropdown.setOptions(getString(R.string.mode_disabled), getString(R.string.mode_from_device));

        dropdown.setCustomAction(getString(R.string.mode_custom), () -> {
            currentCaller = caller;
            showCustomBottomSheet();
        });

        dropdown.setOnDismissListener(() -> {
            int i = dropdown.getSelectedIndex();
            if (i == 0) AutoDeviceManager.saveMode(this, caller, AutoDeviceManager.MODE_DISABLED);
            else if (i == 1)
                AutoDeviceManager.saveMode(this, caller, AutoDeviceManager.MODE_FROM_DEVICE);
        });

        refreshDropdown(caller);
    }

    private CustomDropdownItem getDropdown(int caller) {
        switch (caller) {
            case AutoDeviceManager.ABI:
                return ABIDropdown;
            case AutoDeviceManager.DPI:
                return DPIDropdown;
            default:
                return LANGUAGEDropdown;
        }
    }

    private void refreshDropdown(int caller) {
        CustomDropdownItem dropdown = getDropdown(caller);
        String mode = AutoDeviceManager.getMode(this, caller);

        switch (mode) {
            case AutoDeviceManager.MODE_DISABLED:
                dropdown.setDefaultOption(getString(R.string.mode_disabled));
                break;

            case AutoDeviceManager.MODE_FROM_DEVICE:
                dropdown.setDefaultOption(getString(R.string.mode_from_device));
                break;

            case AutoDeviceManager.MODE_CUSTOM:
                List<String> customModes = AutoDeviceManager.getCustomModes(this, caller);
                if (customModes.isEmpty()) {
                    AutoDeviceManager.saveMode(this, caller, AutoDeviceManager.MODE_DISABLED);
                    dropdown.setDefaultOption(getString(R.string.mode_disabled));
                } else {
                    dropdown.setDefaultOption("Custom: " + customModes.size() + " selected");
                }
                break;

            default:
                dropdown.setDefaultOption(getString(R.string.custom_mode, mode));
                break;
        }
    }

    private void showCustomBottomSheet() {
        bottomSheetDialog = new BottomSheetDialog(this);
        View sheet = LayoutInflater.from(this).inflate(R.layout.auto_device_bottom_sheet, null);
        bottomSheetDialog.setContentView(sheet);

        backButton = sheet.findViewById(R.id.backButton);
        title = sheet.findViewById(R.id.text_placeholder);
        textOnSearch = sheet.findViewById(R.id.search_placeholder);
        recyclerCustom = sheet.findViewById(R.id.recyclerCustom);
        fallbackDropdown = sheet.findViewById(R.id.fallbackDropdown);

        backButton.setOnClickListener(v -> bottomSheetDialog.dismiss());

        bottomSheetDialog.setOnDismissListener(d -> {
            if (customAdapter != null)
                updateCustomUI(getStorageValues(customAdapter.getCheckedItems()));
        });

        setupFallbackDropdown();
        setupCustomList();

        bottomSheetDialog.getBehavior().setSkipCollapsed(true);
        bottomSheetDialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        bottomSheetDialog.show();
    }

    private void setupFallbackDropdown() {
        String optAvailable = getString(R.string.use_available_split);
        String optDialog = getString(R.string.show_split_selector);

        fallbackDropdown.setOptions(optAvailable, optDialog);

        boolean useAvailable = AutoDeviceManager.getFallbackMode(this, currentCaller)
                .equals(AutoDeviceManager.FALLBACK_MODE_AVAILABLE);
        fallbackDropdown.setDefaultOption(useAvailable ? optAvailable : optDialog);

        fallbackDropdown.setOnDismissListener(() -> {
            int i = fallbackDropdown.getSelectedIndex();
            if (i == 0)
                AutoDeviceManager.saveFallbackMode(this, currentCaller, AutoDeviceManager.FALLBACK_MODE_AVAILABLE);
            else if (i == 1)
                AutoDeviceManager.saveFallbackMode(this, currentCaller, AutoDeviceManager.FALLBACK_MODE_DIALOG);
        });
    }

    private void setupCustomList() {
        recyclerCustom.setLayoutManager(new LinearLayoutManager(this));

        String[] list;
        switch (currentCaller) {
            case AutoDeviceManager.ABI:
                list = getResources().getStringArray(R.array.abi_list);
                updateTextPlaceholder(title, textOnSearch, getString(R.string.label_abi));
                break;
            case AutoDeviceManager.DPI:
                list = getResources().getStringArray(R.array.dpi_list);
                updateTextPlaceholder(title, textOnSearch, getString(R.string.label_dpi));
                break;
            case AutoDeviceManager.LANGUAGE:
                list = getResources().getStringArray(R.array.language_list);
                updateTextPlaceholder(title, textOnSearch, getString(R.string.label_language));
                break;
            default:
                list = new String[0];
                break;
        }

        final CheckBoxAdapter[] adapterRef = new CheckBoxAdapter[1];
        customAdapter = new CheckBoxAdapter(Arrays.asList(list), (position, value, selectedCount) -> {
            List<String> customModes = getStorageValues(adapterRef[0].getCheckedItems());
            AutoDeviceManager.saveCustomModes(this, currentCaller, customModes);
        });
        adapterRef[0] = customAdapter;

        customAdapter.setCheckedItems(
                getDisplayValues(AutoDeviceManager.getCustomModes(this, currentCaller), list));
        recyclerCustom.setAdapter(customAdapter);

        Utils.animateTextChange(textOnSearch, recyclerCustom, 150, customAdapter::filter);
    }

    private static String getMissingTitle(Activity activity, int caller) {
        switch (caller) {
            case AutoDeviceManager.ABI:
                return activity.getString(R.string.missing_abi);

            case AutoDeviceManager.DPI:
                return activity.getString(R.string.missing_dpi);

            case AutoDeviceManager.LANGUAGE:
                return activity.getString(R.string.missing_language);

            default:
                return activity.getString(R.string.missing_split);
        }
    }

    private static String getMissingSubtitle(Activity activity, int caller) {
        switch (caller) {
            case AutoDeviceManager.ABI:
                return activity.getString(R.string.no_matching_abi_was_found_select_a_split_instead);

            case AutoDeviceManager.DPI:
                return activity.getString(R.string.no_matching_dpi_was_found_select_a_split_instead);

            case AutoDeviceManager.LANGUAGE:
                return activity.getString(R.string.no_matching_language_was_found_select_a_split_instead);

            default:
                return activity.getString(R.string.missing_split);
        }
    }

    public static void showMissingSplitsPicker(Activity activity, List<String> allEntries, int caller) {
        List<String> splits = listSplits(allEntries);
        List<String> filteredSplits = new ArrayList<>();

        for (String split : splits) {
            String name = AutoDeviceManager.normalize(split);
            boolean match = false;

            switch (caller) {
                case AutoDeviceManager.ABI:
                    match = AutoDeviceManager.ARCH_FILTERS.stream().anyMatch(name::contains);
                    break;

                case AutoDeviceManager.DPI:
                    match = AutoDeviceManager.DPI_FILTERS.stream().anyMatch(name::contains);
                    break;

                case AutoDeviceManager.LANGUAGE:
                    match = name.contains("config") && AutoDeviceManager.ARCH_FILTERS.stream().noneMatch(name::contains) && AutoDeviceManager.DPI_FILTERS.stream().noneMatch(name::contains);
                    break;
            }

            if (match) {
                filteredSplits.add(split);
            }
        }

        if (filteredSplits.isEmpty()) return;

        CountDownLatch latch = new CountDownLatch(1);

        activity.runOnUiThread(() -> {
            View view = activity.getLayoutInflater().inflate(R.layout.dialog_select_split, null);
            TextView dialogTitle = view.findViewById(R.id.selectSplitsTitle),
                    dialogSubtitle = view.findViewById(R.id.selectSplitsSubtitle),
                    selectedCount = view.findViewById(R.id.selected);
            RecyclerView recyclerView = view.findViewById(R.id.recyclerView);
            MaterialButton button = view.findViewById(R.id.btnOk),
                    selectAll = view.findViewById(R.id.selectAll);

            recyclerView.setLayoutManager(new LinearLayoutManager(activity));
            dialogTitle.setText(getMissingTitle(activity, caller));
            dialogSubtitle.setText(getMissingSubtitle(activity, caller));
            int total = filteredSplits.size();

            CheckBoxAdapter adapter = new CheckBoxAdapter(
                    filteredSplits,
                    (position, value, count) -> {
                        selectAll.setText(count == total ? R.string.deselect_all : R.string.select_all);
                        selectedCount.setText(
                                activity.getString(
                                        R.string.selected_count,
                                        count,
                                        total
                                )
                        );
                    }
            );

            selectedCount.setText(
                    activity.getString(
                            R.string.selected_count,
                            adapter.getSelectedCount(),
                            total
                    )
            );

            selectAll.setOnClickListener(v -> {
                adapter.toggleSelectAll();
                selectAll.setText(R.string.deselect_all);
            });

            recyclerView.setAdapter(adapter);

            AlertDialog dialog = new AlertDialog.Builder(activity).setView(view).create();

            button.setOnClickListener(v -> {
                List<String> items = adapter.getCheckedItems();
                if (items == null || items.isEmpty()) {
                    Toast.makeText(activity, R.string.select_at_least_one_file, Toast.LENGTH_SHORT).show();
                    return;
                }

                for (String item : items) {
                    AutoDeviceManager.missingSelectedSplits.add(AutoDeviceManager.normalize(item));
                }

                dialog.dismiss();
            });

            dialog.setCancelable(false);
            dialog.setOnDismissListener(d -> latch.countDown());
            dialog.show();

            if (dialog.getWindow() != null) {
                Window window = dialog.getWindow();

                window.setBackgroundDrawableResource(android.R.color.transparent);

                DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
                int dialogWidth = (int) (metrics.widthPixels * 0.92f);
                int dialogHeight;
                if (total <= 8) dialogHeight = WindowManager.LayoutParams.WRAP_CONTENT;
                else dialogHeight = (int) (metrics.heightPixels * 0.8f);

                window.setLayout(dialogWidth, dialogHeight);
            }
        });

        awaitLatch(activity, latch);
    }

    private static void awaitLatch(Activity activity, CountDownLatch latch) {
        try {
            while (!latch.await(300, TimeUnit.MILLISECONDS)) {
                if (activity.isFinishing() || activity.isDestroyed()) {
                    MergeTaskManager.stopMerge();
                    return;
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
    public static void showSplitsPicker(Activity activity, List<String> allEntries) {
        AutoDeviceManager.selectedSplits.clear();
        List<String> splits = listSplits(allEntries);
        boolean hasSelectable = false;
        for (String s : splits) {
            boolean isBase = false;
            for (String b : AutoDeviceManager.BASE_FILTERS) {
                if (s.toLowerCase().contains(b)) {
                    isBase = true;
                    break;
                }
            }
            if (!isBase) {
                hasSelectable = true;
                break;
            }
        }
        if (!hasSelectable) return;
        CountDownLatch latch = new CountDownLatch(1);

        activity.runOnUiThread(() -> {
            View view = activity.getLayoutInflater().inflate(R.layout.dialog_select_split, null);

            RecyclerView recyclerView = view.findViewById(R.id.recyclerView);
            MaterialButton button = view.findViewById(R.id.btnOk);
            MaterialButton selectAll = view.findViewById(R.id.selectAll);
            TextView selectedCount = view.findViewById(R.id.selected);

            recyclerView.setLayoutManager(new LinearLayoutManager(activity));

            int total = splits.size();

            CheckBoxAdapter adapter = new CheckBoxAdapter(splits, (position, value, selectedCount1) -> {
                selectAll.setText(selectedCount1 == total ? R.string.deselect_all : R.string.select_all);
                selectedCount.setText(activity.getString(R.string.selected_count, selectedCount1, total));
            });

            adapter.setCheckedItems(AutoDeviceManager.BASE_FILTERS);
            adapter.setDisabled(AutoDeviceManager.BASE_FILTERS);
            selectedCount.setText(activity.getString(R.string.selected_count, adapter.getSelectedCount(), adapter.getItemCount()));

            selectAll.setOnClickListener(view1 -> {
                adapter.toggleSelectAll();
            });

            recyclerView.setAdapter(adapter);

            AlertDialog dialog = new AlertDialog.Builder(activity).setView(view).create();

            button.setOnClickListener(v -> {
                List<String> items = adapter.getCheckedItems();
                if (items == null || items.isEmpty()) {
                    Toast.makeText(activity, R.string.select_at_least_one_file, Toast.LENGTH_SHORT).show();
                    return;
                }
                selectedSplits.clear();
                for (String item : items) {
                    selectedSplits.add(AutoDeviceManager.normalize(item));
                }
                dialog.dismiss();
            });

            dialog.setCancelable(false);
            dialog.setOnDismissListener(d -> latch.countDown());
            dialog.show();

            if (dialog.getWindow() != null) {
                dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);

                DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
                int dialogWidth = (int) (metrics.widthPixels * 0.92f);
                int dialogHeight;
                if (total <= 8) dialogHeight = WindowManager.LayoutParams.WRAP_CONTENT;
                else dialogHeight = (int) (metrics.heightPixels * 0.8f);

                dialog.getWindow().setLayout(
                        dialogWidth,
                        dialogHeight
                );
            }
        });

        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void updateCustomUI(List<String> customModes) {
        AutoDeviceManager.saveCustomModes(this, currentCaller, customModes);

        if (!customModes.isEmpty())
            AutoDeviceManager.saveMode(this, currentCaller, AutoDeviceManager.MODE_CUSTOM);
        else if (AutoDeviceManager.MODE_CUSTOM.equals(AutoDeviceManager.getMode(this, currentCaller)))
            AutoDeviceManager.saveMode(this, currentCaller, AutoDeviceManager.MODE_DISABLED);

        refreshDropdown(currentCaller);
    }

    private List<String> getStorageValues(List<String> checkedItems) {
        List<String> values = new ArrayList<>();

        for (String item : checkedItems) {
            if (currentCaller == AutoDeviceManager.LANGUAGE) {
                int start = item.lastIndexOf('(');
                int end = item.lastIndexOf(')');

                if (start != -1 && end > start) {
                    values.add(item.substring(start + 1, end));
                }
            } else {
                values.add(item);
            }
        }

        return values;
    }

    private List<String> getDisplayValues(List<String> savedValues, String[] displayList) {
        if (currentCaller != AutoDeviceManager.LANGUAGE) {
            return savedValues;
        }

        List<String> displayValues = new ArrayList<>();

        for (String savedValue : savedValues) {
            for (String displayValue : displayList) {
                int start = displayValue.lastIndexOf('(');
                int end = displayValue.lastIndexOf(')');

                if (start != -1 && end > start) {
                    String code = displayValue.substring(start + 1, end);

                    if (code.equals(savedValue)) {
                        displayValues.add(displayValue);
                        break;
                    }
                }
            }
        }

        return displayValues;
    }

    private void updateTextPlaceholder(TextView title, EditText textOnSearch, String pickerOf) {
        title.setText(getString(R.string.select_picker, pickerOf));
        textOnSearch.setHint(getString(R.string.search_picker, pickerOf));
    }

    private void updateState() {
        boolean autoDetectEnabled = isAutoDetectEnabled(this);
        boolean autoConfigEnabled = isAutoConfigEnabled(this);

        autoConfig.setEnabled(autoDetectEnabled);

        boolean ruleEnabled = autoDetectEnabled && autoConfigEnabled;

        for (CustomDropdownItem d : new CustomDropdownItem[]{ABIDropdown, DPIDropdown, LANGUAGEDropdown}) {
            d.setAlpha(ruleEnabled ? 1f : 0.5f);
            d.findViewById(R.id.root).setClickable(ruleEnabled);
        }
    }
}