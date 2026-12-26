package com.szn.merger.Features.Appearance;

import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.GridLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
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
        materialYou = root.findViewById(R.id.switchMaterialYou);
        theme = root.findViewById(R.id.dropdownTheme);
        cardAccent = root.findViewById(R.id.cardAccent);
        rowAccent = root.findViewById(R.id.rowAccent);
        accentRing = root.findViewById(R.id.accentRing);
        accentDot = root.findViewById(R.id.accentDot);
    }

    private void loadState() {
        setupLanguage();
        setupTheme();
        int color = AppearanceManager.isSystemColorEnabled(activity)
                ? MaterialColors.getColor(root, androidx.appcompat.R.attr.colorPrimary)
                : AppearanceManager.getAccentColor(activity);
        accentRing.setStrokeColor(ColorStateList.valueOf(color));
        accentDot.setCardBackgroundColor(color);
        materialYou.setChecked(AppearanceManager.isMaterialYouEnabled(activity));
    }

    private void setupListeners() {
        root.findViewById(R.id.btnInfoTheme).setOnClickListener(v -> showThemeInfo());
        rowAccent.setOnClickListener(v -> showAccentPicker());
        materialYou.setOnCheckedChangeListener((button, isChecked) -> AppearanceManager.setMaterialYouEnabled(activity, isChecked));
    }

    private void updateState() {
        boolean supported = AppearanceManager.isDynamicSupported();
        materialYou.setEnabled(supported);
        cardAccent.setAlpha(supported ? 1f : 0.5f);
        rowAccent.setEnabled(supported);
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
        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        dialog.setContentView(R.layout.bottomsheet_accent);

        GridLayout grid = dialog.findViewById(R.id.accentGrid);
        CustomSwitchItem system = dialog.findViewById(R.id.switchSystemColor);

        boolean useSystem = AppearanceManager.isSystemColorEnabled(activity);
        system.setChecked(useSystem);
        system.setOnCheckedChangeListener((button, isChecked) -> {
            dialog.dismiss();
            AppearanceManager.setSystemColorEnabled(activity, isChecked);
        });

        grid.setAlpha(useSystem ? 0.5f : 1f);

        int current = useSystem ? -1 : AppearanceManager.getAccentIndex(activity);
        float density = activity.getResources().getDisplayMetrics().density;
        int size = (int) (52 * density);

        for (int i = 0; i < AppearanceManager.ACCENT_NAMES.length; i++) {
            final int index = i;

            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(AppearanceManager.colorAt(activity, i));
            if (i == current) {
                circle.setStroke((int) (4 * density), MaterialColors.getColor(grid,
                        com.google.android.material.R.attr.colorOnSurface));
            }

            View dot = new View(activity);
            dot.setBackground(circle);
            dot.setContentDescription(AppearanceManager.ACCENT_NAMES[i]);
            dot.setSelected(i == current);
            dot.setEnabled(!useSystem);
            dot.setOnClickListener(v -> {
                dialog.dismiss();
                AppearanceManager.setAccentIndex(activity, index);
            });

            GridLayout.LayoutParams params = new GridLayout.LayoutParams(
                    GridLayout.spec(GridLayout.UNDEFINED),
                    GridLayout.spec(GridLayout.UNDEFINED, 1f));
            params.width = size;
            params.height = size;
            params.setGravity(Gravity.CENTER);
            params.setMargins(0, size / 6, 0, size / 6);
            grid.addView(dot, params);
        }

        dialog.show();
    }

    private void showThemeInfo() {
        new MaterialAlertDialogBuilder(activity)
                .setTitle("Theme")
                .setMessage("Accent color: used for buttons, switches, and highlights.\n\n"
                        + "Use system color: takes the accent color from your wallpaper instead of a preset.\n\n"
                        + "Material You: also tints backgrounds and cards with the accent color. When off, they stay neutral.\n\n"
                        + "These need Android 12 or newer.")
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }
}