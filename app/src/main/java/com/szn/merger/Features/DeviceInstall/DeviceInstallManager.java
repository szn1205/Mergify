package com.szn.merger.Features.DeviceInstall;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.szn.merger.R;
import com.szn.merger.Core.MergeTaskManager;
import com.szn.merger.Utils.Adapter.CheckBoxAdapter;
import com.szn.merger.Utils.CustomView.CustomSwitchItem;
import com.szn.merger.Utils.Helpers.PrefsManager;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class DeviceInstallManager {
    public static final List<String> selectedSplits = new ArrayList<>();
    public static final List<String> missingSelectedSplits = new ArrayList<>();
    public static final int ABI = 0;
    public static final int DPI = 1;
    public static final int LANGUAGE = 2;

    public static final List<String> ARCH_FILTERS = Arrays.asList("armeabi", "armeabi_v7a", "arm64_v8a", "x86", "x86_64", "mips", "mips64");
    public static final List<String> DPI_FILTERS = Arrays.asList("ldpi", "mdpi", "tvdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi", "nodpi", "anydpi");
    public static final List<String> BASE_FILTERS = Arrays.asList("base", "master", "com");

    public static final String FALLBACK_MODE_AVAILABLE = "available_splits";
    public static final String FALLBACK_MODE_DIALOG = "show_picker";
    public static final String MODE_DISABLED = "disabled";
    public static final String MODE_FROM_DEVICE = "fromDevice";
    public static final String MODE_CUSTOM = "custom";

    private static final String KEY_AUTO_DETECT = "is_auto_detect_enabled";
    private static final String KEY_AUTO_CONFIG = "is_auto_config_enabled";
    private static final String[] KEY_MODE = {"auto_device_abi", "auto_device_dpi", "auto_device_language"};
    private static final String KEY_AUTO_INSTALL = "KEY_AUTO_INSTALL";
    private static final String KEY_UNINSTALL_APP = "KEY_UNINSTALL_APP";
    private static final String KEY_DELETE_AFTER = "KEY_DELETE_AFTER";

    private static boolean waitingPermissionResult = false;

    private static PrefsManager prefs(Context context) {
        return PrefsManager.getInstance(context);
    }

    public static boolean isAutoDetectEnabled(Context c) {
        return prefs(c).getBoolean(KEY_AUTO_DETECT, false);
    }

    public static void setAutoDetectEnabled(Context c, boolean enabled) {
        prefs(c).saveBoolean(KEY_AUTO_DETECT, enabled);
    }

    public static boolean isAutoConfigEnabled(Context c) {
        return prefs(c).getBoolean(KEY_AUTO_CONFIG, false);
    }

    public static void setAutoConfigEnabled(Context c, boolean enabled) {
        prefs(c).saveBoolean(KEY_AUTO_CONFIG, enabled);
    }

    public static boolean isAutoInstallEnabled(Context c) {
        return prefs(c).getBoolean(KEY_AUTO_INSTALL, false);
    }

    public static void setAutoInstallEnabled(Context c, boolean enabled) {
        prefs(c).saveBoolean(KEY_AUTO_INSTALL, enabled);
    }

    public static boolean isUninstallApp(Context c) {
        return prefs(c).getBoolean(KEY_UNINSTALL_APP, false);
    }

    public static void setUninstallAppEnabled(Context c, boolean enabled) {
        prefs(c).saveBoolean(KEY_UNINSTALL_APP, enabled);
    }

    public static boolean isDeleteAfterEnabled(Context c) {
        return prefs(c).getBoolean(KEY_DELETE_AFTER, false);
    }

    public static void setDeleteAfterEnabled(Context c, boolean enabled) {
        prefs(c).saveBoolean(KEY_DELETE_AFTER, enabled);
    }

    public static String getMode(Context c, int caller) {
        return prefs(c).getString(KEY_MODE[caller], MODE_FROM_DEVICE);
    }

    public static void saveMode(Context c, int caller, String value) {
        prefs(c).saveString(KEY_MODE[caller], value);
    }

    public static String getFallbackMode(Context c, int caller) {
        return prefs(c).getString(KEY_MODE[caller] + "_fallback", FALLBACK_MODE_AVAILABLE);
    }

    public static void saveFallbackMode(Context c, int caller, String value) {
        prefs(c).saveString(KEY_MODE[caller] + "_fallback", value);
    }

    public static List<String> getCustomModes(Context c, int caller) {
        return normalizeAll(prefs(c).getStringList(KEY_MODE[caller] + "_custom", new ArrayList<>()));
    }

    public static void saveCustomModes(Context c, int caller, List<String> values) {
        prefs(c).saveStringList(KEY_MODE[caller] + "_custom", normalizeAll(values));
    }

    private static List<String> normalizeAll(List<String> values) {
        List<String> result = new ArrayList<>();
        for (String value : values) result.add(normalize(value));
        return result;
    }

    public static String normalize(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT).replace("-", "_");
    }

    private static boolean splitExists(String target, List<String> allEntries) {
        if (target == null || target.isEmpty()) return false;
        String wanted = normalize(target);
        for (String entry : allEntries) {
            if (normalize(entry).contains(wanted)) return true;
        }
        return false;
    }

    public static List<String> listSplits(List<String> allEntries) {
        List<String> splits = new ArrayList<>();
        for (String entry : allEntries) {
            if (entry.toLowerCase(Locale.ROOT).endsWith(".apk")) splits.add(entry);
        }
        return splits;
    }

    public static void prepare(Activity activity, List<String> allEntries) {
        selectedSplits.clear();
        missingSelectedSplits.clear();
        if (!isAutoDetectEnabled(activity)) return;

        if (!isAutoConfigEnabled(activity)) {
            showSplitsPicker(activity, allEntries);
            return;
        }

        for (int caller : new int[]{ABI, DPI, LANGUAGE}) {
            if (!MODE_CUSTOM.equals(getMode(activity, caller))) continue;

            List<String> custom = getCustomModes(activity, caller);
            if (custom.isEmpty()) continue;

            boolean available = custom.stream().anyMatch(v -> splitExists(v, allEntries));
            if (!available && FALLBACK_MODE_DIALOG.equals(getFallbackMode(activity, caller))) showMissingSplitsPicker(activity, allEntries, caller);
        }
    }

    public static boolean shouldExtract(Context context, String entryName, List<String> allEntries) {
        String name = normalize(entryName);
        if (missingSelectedSplits.contains(name)) return true;

        boolean isBase = BASE_FILTERS.stream().anyMatch(name::contains);
        if (!isBase && !selectedSplits.isEmpty() && !selectedSplits.contains(name)) return false;
        if (isBase || !isAutoDetectEnabled(context)) return true;

        if (ARCH_FILTERS.stream().anyMatch(name::contains)) return matchSplit(context, ABI, getArchCPU(), name, allEntries);
        if (DPI_FILTERS.stream().anyMatch(name::contains)) return matchSplit(context, DPI, getScreenDPIBucket(context), name, allEntries);
        if (name.contains("config")) return matchSplit(context, LANGUAGE, getDefaultLanguage(), name, allEntries);
        return true;
    }

    private static boolean matchSplit(Context context, int caller, String device, String name, List<String> allEntries) {
        String mode = getMode(context, caller);

        if (MODE_FROM_DEVICE.equals(mode)) {
            String target = normalize(device);
            return !splitExists(target, allEntries) || name.contains(target);
        }

        if (MODE_CUSTOM.equals(mode)) {
            List<String> custom = getCustomModes(context, caller);
            if (custom.isEmpty()) return true;

            boolean available = false;
            for (String target : custom) {
                if (splitExists(target, allEntries)) {
                    available = true;
                    if (name.contains(target)) return true;
                }
            }
            return !available && FALLBACK_MODE_AVAILABLE.equals(getFallbackMode(context, caller));
        }

        return true;
    }

    public static String getArchCPU() {
        String[] abis = Build.SUPPORTED_ABIS;
        return abis != null && abis.length > 0 ? normalize(abis[0]) : "unknown";
    }

    public static String getScreenDPIBucket(Context context) {
        switch (context.getResources().getDisplayMetrics().densityDpi) {
            case DisplayMetrics.DENSITY_LOW: return "ldpi";
            case DisplayMetrics.DENSITY_MEDIUM: return "mdpi";
            case DisplayMetrics.DENSITY_TV: return "tvdpi";
            case DisplayMetrics.DENSITY_HIGH: return "hdpi";
            case DisplayMetrics.DENSITY_XHIGH: return "xhdpi";
            case DisplayMetrics.DENSITY_XXHIGH: return "xxhdpi";
            case DisplayMetrics.DENSITY_XXXHIGH: return "xxxhdpi";
            default: return "nodpi";
        }
    }

    public static String getDefaultLanguage() {
        return normalize(Locale.getDefault().getLanguage());
    }

    public static void showMissingSplitsPicker(Activity activity, List<String> allEntries, int caller) {
        List<String> filtered = new ArrayList<>();

        for (String split : listSplits(allEntries)) {
            String name = normalize(split);
            boolean arch = ARCH_FILTERS.stream().anyMatch(name::contains);
            boolean dpi = DPI_FILTERS.stream().anyMatch(name::contains);
            boolean match = caller == ABI ? arch : caller == DPI ? dpi : name.contains("config") && !arch && !dpi;
            if (match) filtered.add(split);
        }
        if (filtered.isEmpty()) return;

        CountDownLatch latch = new CountDownLatch(1);
        activity.runOnUiThread(() -> showPicker(activity, filtered, caller, latch));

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
        selectedSplits.clear();
        List<String> splits = listSplits(allEntries);
        boolean selectable = splits.stream().anyMatch(split -> BASE_FILTERS.stream().noneMatch(split.toLowerCase(Locale.ROOT)::contains));
        if (!selectable) return;

        CountDownLatch latch = new CountDownLatch(1);
        activity.runOnUiThread(() -> showPicker(activity, splits, -1, latch));

        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void showPicker(Activity activity, List<String> items, int caller, CountDownLatch latch) {
        View view = activity.getLayoutInflater().inflate(R.layout.dialog_select_split, null);
        TextView count = view.findViewById(R.id.selected);
        RecyclerView recycler = view.findViewById(R.id.recyclerView);
        MaterialButton ok = view.findViewById(R.id.btnOk);
        MaterialButton selectAll = view.findViewById(R.id.selectAll);
        int total = items.size();

        if (caller != -1) {
            int title = caller == ABI ? R.string.missing_abi : caller == DPI ? R.string.missing_dpi : R.string.missing_language;
            int subtitle = caller == ABI ? R.string.no_matching_abi_was_found_select_a_split_instead : caller == DPI ? R.string.no_matching_dpi_was_found_select_a_split_instead : R.string.no_matching_language_was_found_select_a_split_instead;
            ((TextView) view.findViewById(R.id.selectSplitsTitle)).setText(title);
            ((TextView) view.findViewById(R.id.selectSplitsSubtitle)).setText(subtitle);
        }

        CheckBoxAdapter adapter = new CheckBoxAdapter(items, (position, value, selected) -> {
            selectAll.setText(selected == total ? R.string.deselect_all : R.string.select_all);
            count.setText(activity.getString(R.string.selected_count, selected, total));
        });
        if (caller == -1) {
            adapter.setCheckedItems(BASE_FILTERS);
            adapter.setDisabled(BASE_FILTERS);
        }
        count.setText(activity.getString(R.string.selected_count, adapter.getSelectedCount(), total));
        selectAll.setOnClickListener(v -> adapter.toggleSelectAll());

        recycler.setLayoutManager(new LinearLayoutManager(activity));
        recycler.setAdapter(adapter);

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setView(view)
                .setBackgroundInsetTop(0)
                .setBackgroundInsetBottom(0)
                .create();

        ok.setOnClickListener(v -> {
            List<String> checked = adapter.getCheckedItems();
            if (checked == null || checked.isEmpty()) {
                Toast.makeText(activity, R.string.select_at_least_one_file, Toast.LENGTH_SHORT).show();
                return;
            }
            List<String> target = caller == -1 ? selectedSplits : missingSelectedSplits;
            target.addAll(normalizeAll(checked));
            dialog.dismiss();
        });

        dialog.setCancelable(false);
        dialog.setOnDismissListener(d -> latch.countDown());
        dialog.show();

        Window window = dialog.getWindow();
        if (window == null) return;
        int height = total <= 8 ? WindowManager.LayoutParams.WRAP_CONTENT : (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.8f);
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, height);
    }

    public static boolean checkAndAskPermission(Activity activity) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || activity.getPackageManager().canRequestPackageInstalls()) return true;
        waitingPermissionResult = true;
        activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + activity.getPackageName())));
        return false;
    }

    public static void onResume(Activity activity, CustomSwitchItem switchItem) {
        if (!waitingPermissionResult) return;
        waitingPermissionResult = false;

        boolean granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.O || activity.getPackageManager().canRequestPackageInstalls();
        setAutoInstallEnabled(activity, granted);
        switchItem.setChecked(granted);
    }

    public static void setupCall(Activity activity, File file, String packageName) {
        if (!isAutoInstallEnabled(activity)) return;

        Runnable install = () -> {
            installApkFile(activity, file);
            if (isDeleteAfterEnabled(activity)) {
                waitFor(activity, packageName, true, () -> {
                    if (file.exists()) file.delete();
                });
            }
        };

        if (isUninstallApp(activity)) {
            uninstallApp(activity, packageName);
            waitFor(activity, packageName, false, install);
        } else install.run();
    }

    public static boolean isPackageInstalled(Context context, String packageName) {
        try {
            context.getPackageManager().getPackageInfo(packageName, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private static void waitFor(Activity activity, String packageName, boolean installed, Runnable then) {
        Handler handler = new Handler(Looper.getMainLooper());
        handler.post(new Runnable() {
            @Override
            public void run() {
                if (isPackageInstalled(activity, packageName) == installed) then.run();
                else handler.postDelayed(this, 500);
            }
        });
    }

    public static void installApkFile(Activity activity, File apkFile) {
        if (!isAutoInstallEnabled(activity)) return;

        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

            Uri uri;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                uri = FileProvider.getUriForFile(activity, activity.getPackageName() + ".fileprovider", apkFile);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } else uri = Uri.fromFile(apkFile);

            intent.setDataAndType(uri, "application/vnd.android.package-archive");
            activity.startActivity(intent);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void uninstallApp(Activity activity, String packageName) {
        try {
            activity.startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + packageName)));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
