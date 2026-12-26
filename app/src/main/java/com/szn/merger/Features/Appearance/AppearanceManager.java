    package com.szn.merger.Features.Appearance;

    import android.app.Activity;
    import android.content.Context;

    import androidx.appcompat.app.AppCompatDelegate;
    import androidx.core.content.ContextCompat;
    import androidx.core.os.LocaleListCompat;

    import com.google.android.material.color.DynamicColors;
    import com.google.android.material.color.DynamicColorsOptions;
    import com.szn.merger.R;
    import com.szn.merger.Utils.Helpers.PrefsManager;

    import java.util.ArrayList;
    import java.util.Collections;
    import java.util.List;
    import java.util.Set;
    import java.util.WeakHashMap;

    public class AppearanceManager {

        public static final int THEME_SYSTEM = 0;
        public static final int THEME_LIGHT = 1;
        public static final int THEME_DARK = 2;
        public static final int THEME_BLACK = 3;

        public static final int ACCENT_DEFAULT = 0;

        public static final String[] ACCENT_NAMES = {
                "Default", "Blue", "Teal", "Green", "Yellow", "Orange", "Red", "Pink",
                "Purple", "Indigo", "Cyan", "Brown"
        };
        private static final int[] ACCENT_COLORS = {
                ACCENT_DEFAULT, 0xFF3B6EF5, 0xFF00897B, 0xFF43A047,
                0xFFF9A825, 0xFFEF6C00, 0xFFE53935, 0xFFD81B60,
                0xFF8E24AA, 0xFF3949AB, 0xFF00ACC1, 0xFF6D4C41
        };

        private static final String KEY_THEME = "appearance_theme_mode";
        private static final String KEY_MATERIAL_YOU = "appearance_material_you";
        private static final String KEY_ACCENT = "appearance_accent_index";
        private static final String KEY_SYSTEM_COLOR = "appearance_system_color";

        public static boolean isSystemColorEnabled(Context c) {
            return isDynamicSupported() && prefs(c).getBoolean(KEY_SYSTEM_COLOR, false);
        }

        public static void setSystemColorEnabled(Context c, boolean enabled) {
            if (enabled == isSystemColorEnabled(c)) return;
            prefs(c).saveBoolean(KEY_SYSTEM_COLOR, enabled);
            recreateAll();
        }

        private static final Set<Activity> activities =
                Collections.newSetFromMap(new WeakHashMap<>());

        private static PrefsManager prefs(Context context) {
            return PrefsManager.getInstance(context);
        }

        public static void apply(Activity activity) {
            activities.add(activity);
            applyNightMode(activity);

            boolean system = isSystemColorEnabled(activity);
            boolean material = isMaterialYouEnabled(activity);
            boolean black = getThemeMode(activity) == THEME_BLACK;

            activity.setTheme(material
                    ? (black ? R.style.AppTheme_Dynamic_PureBlack : R.style.AppTheme_Dynamic)
                    : (black ? R.style.AppTheme_PureBlack : R.style.AppTheme));

            int index = getAccentIndex(activity);
            if (!isDynamicSupported() || (!system && !material && index == ACCENT_DEFAULT)) return;

            DynamicColorsOptions.Builder options = new DynamicColorsOptions.Builder()
                    .setOnAppliedCallback(a -> {
                        if (!material)
                            a.getTheme().applyStyle(R.style.ThemeOverlay_App_Neutral, true);
                        if (black) a.getTheme().applyStyle(R.style.ThemeOverlay_App_Black, true);
                    });
            if (!system) options.setContentBasedSource(colorAt(activity, index));
            DynamicColors.applyToActivityIfAvailable(activity, options.build());
        }

        private static void applyNightMode(Context context) {
            int mode;
            switch (getThemeMode(context)) {
                case THEME_LIGHT:
                    mode = AppCompatDelegate.MODE_NIGHT_NO;
                    break;
                case THEME_DARK:
                case THEME_BLACK:
                    mode = AppCompatDelegate.MODE_NIGHT_YES;
                    break;
                default:
                    mode = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
            }
            AppCompatDelegate.setDefaultNightMode(mode);
        }

        private static void recreateAll() {
            List<Activity> copy = new ArrayList<>(activities);
            for (Activity activity : copy) {
                if (!activity.isFinishing() && !activity.isDestroyed()) activity.recreate();
            }
        }

        public static boolean isDynamicSupported() {
            return DynamicColors.isDynamicColorAvailable();
        }

        public static int getThemeMode(Context c) {
            String value = prefs(c).getString(KEY_THEME, String.valueOf(THEME_SYSTEM));
            return Integer.parseInt(value);
        }

        public static void setThemeMode(Context c, int mode) {
            if (mode == getThemeMode(c)) return;
            prefs(c).saveString(KEY_THEME, String.valueOf(mode));
            applyNightMode(c);
            recreateAll();
        }

        public static boolean isMaterialYouEnabled(Context c) {
            return isDynamicSupported() && prefs(c).getBoolean(KEY_MATERIAL_YOU, false);
        }

        public static void setMaterialYouEnabled(Context c, boolean enabled) {
            if (enabled == isMaterialYouEnabled(c)) return;
            prefs(c).saveBoolean(KEY_MATERIAL_YOU, enabled);
            recreateAll();
        }

        public static int getAccentIndex(Context c) {
            int index = Integer.parseInt(prefs(c).getString(KEY_ACCENT, "0"));
            return index >= 0 && index < ACCENT_COLORS.length ? index : ACCENT_DEFAULT;
        }

        public static int getAccentColor(Context c) {
            return colorAt(c, getAccentIndex(c));
        }

        public static int colorAt(Context c, int index) {
            return index == ACCENT_DEFAULT
                    ? ContextCompat.getColor(c, R.color.md_theme_primary)
                    : ACCENT_COLORS[index];
        }

        public static void setAccentIndex(Context c, int index) {
            if (index == getAccentIndex(c)) return;
            prefs(c).saveString(KEY_ACCENT, String.valueOf(index));
            recreateAll();
        }

        public static String getLanguage() {
            LocaleListCompat locales = AppCompatDelegate.getApplicationLocales();
            if (locales.isEmpty()) return "system";
            return locales.get(0).toLanguageTag().split("-")[0];
        }

        public static void setLanguage(String code) {
            if (code.equals(getLanguage())) return;
            AppCompatDelegate.setApplicationLocales("system".equals(code)
                    ? LocaleListCompat.getEmptyLocaleList()
                    : LocaleListCompat.forLanguageTags(code));
        }
    }