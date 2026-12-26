package com.szn.merger.Features.Appearance;

import android.content.res.ColorStateList;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.szn.merger.R;
import com.szn.merger.Utils.CustomView.CustomDropdownItem;
import com.szn.merger.Utils.CustomView.CustomSwitchItem;

public class AppearanceSection {

    private final AppCompatActivity activity;
    private final View root;
    private CustomDropdownItem language, theme;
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
        language = root.findViewById(R.id.dropdownLanguage);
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

        language.setOptions(names);
        language.setDefaultOption(names[selected]);
        language.setOnDismissListener(() -> {
            int i = language.getSelectedIndex();
            if (i >= 0 && i < codes.length) AppearanceManager.setLanguage(codes[i]);
        });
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