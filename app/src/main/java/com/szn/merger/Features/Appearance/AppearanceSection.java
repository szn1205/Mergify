package com.szn.merger.Features.Appearance;

import android.content.res.ColorStateList;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.szn.merger.R;
import com.szn.merger.Utils.Adapter.LanguageAdapter;
import com.szn.merger.Utils.CustomView.CustomDropdownItem;
import com.szn.merger.Utils.CustomView.CustomSwitchItem;
import com.szn.merger.Utils.CustomView.SearchBarView;

public class AppearanceSection {

    private final AppCompatActivity activity;
    private final View root;
    private CustomDropdownItem theme;
    private CustomSwitchItem materialYou;
    private View cardAccent, rowAccent;
    private MaterialCardView accentRing, accentDot;

    public AppearanceSection(AppCompatActivity activity, View root) {
        this.activity = activity;
        this.root = root;
        initViews();
        loadState();
        setupListeners();
        updateState();
    }

    private void initViews() {
        theme = root.findViewById(R.id.dropdownTheme);
        materialYou = root.findViewById(R.id.switchMaterialYou);
        cardAccent = root.findViewById(R.id.cardAccent);
        rowAccent = root.findViewById(R.id.rowAccent);
        accentRing = root.findViewById(R.id.accentRing);
        accentDot = root.findViewById(R.id.accentDot);
    }

    private void loadState() {
        setupLanguage();
        setupTheme();

        materialYou.setChecked(AppearanceManager.isMaterialYouEnabled(activity));

        int color = AppearanceManager.getAccentColor(activity);
        accentRing.setStrokeColor(ColorStateList.valueOf(color));
        accentDot.setCardBackgroundColor(color);
    }

    private void setupListeners() {
        root.findViewById(R.id.btnInfoTheme).setOnClickListener(v -> showThemeInfo());
        rowAccent.setOnClickListener(v -> showAccentPicker());
        materialYou.setOnCheckedChangeListener((button, isChecked) -> {
            AppearanceManager.setMaterialYouEnabled(activity, isChecked);
            updateState();
        });
    }

    private void updateState() {
        boolean supported = AppearanceManager.isDynamicSupported();
        materialYou.setEnabled(supported);

        boolean accent = supported && !AppearanceManager.isMaterialYouEnabled(activity);
        cardAccent.setAlpha(accent ? 1f : 0.5f);
        rowAccent.setEnabled(accent);
    }

    private void setupLanguage() {
        String[] names = activity.getResources().getStringArray(R.array.languages);
        String[] codes = activity.getResources().getStringArray(R.array.language_codes);

        String current = AppearanceManager.getLanguage();
        int selected = 0;
        for (int i = 0; i < codes.length; i++) {
            if (codes[i].equals(current)) selected = i;
        }

        ((TextView) root.findViewById(R.id.txtLanguage)).setText(names[selected]);
        root.findViewById(R.id.rowLanguage).setOnClickListener(v -> showLanguageSheet(names, codes));
    }

    private void showLanguageSheet(String[] names, String[] codes) {
        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        dialog.setContentView(R.layout.bottomsheet_language);

        LanguageAdapter adapter = new LanguageAdapter(names, codes,
                AppearanceManager.getLanguage(), code -> {
            dialog.dismiss();
            AppearanceManager.setLanguage(code);
        });

        RecyclerView list = dialog.findViewById(R.id.langRecyclerView);
        list.setLayoutManager(new LinearLayoutManager(activity));
        list.setAdapter(adapter);

        SearchBarView searchBar = dialog.findViewById(R.id.searchBar);
        searchBar.getEditText().addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                adapter.filter(s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        dialog.show();
    }

    private void setupTheme() {
        String[] modes = {"System default", "Light", "Dark", "Pure black"};

        theme.setOptions(modes);
        theme.setDefaultOption(modes[AppearanceManager.getThemeMode(activity)]);
        theme.setOnDismissListener(() -> {
            int i = theme.getSelectedIndex();
            if (i >= 0 && i < modes.length) AppearanceManager.setThemeMode(activity, i);
        });
    }

    private void showAccentPicker() {
        new MaterialAlertDialogBuilder(activity)
                .setTitle("Accent color")
                .setSingleChoiceItems(AppearanceManager.ACCENT_NAMES,
                        AppearanceManager.getAccentIndex(activity),
                        (dialog, which) -> {
                            dialog.dismiss();
                            AppearanceManager.setAccentIndex(activity, which);
                        })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showThemeInfo() {
        new MaterialAlertDialogBuilder(activity)
                .setTitle("Theme")
                .setMessage("Material You follows your wallpaper colors. Turn it off to choose an accent color. Both need Android 12 or newer.")
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }
}