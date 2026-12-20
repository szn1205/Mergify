package com.szn.merger;

import android.animation.ValueAnimator;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.transition.ChangeBounds;
import android.transition.TransitionManager;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.PathInterpolator;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputLayout;
import com.szn.merger.Core.MergeTaskManager;
import com.szn.merger.Core.REAndroid.ApkInfo;
import com.szn.merger.Core.SAFHelper;
import com.szn.merger.Utils.Adapter.APKDetailsAdapter;
import com.szn.merger.Utils.Adapter.InstalledAppsManager;
import com.szn.merger.Utils.CustomView.SearchBarView;
import com.szn.merger.Utils.CustomView.StableScrollView;
import com.szn.merger.Utils.Helpers.ThemeManager;
import com.szn.merger.Utils.Helpers.Utils;

import java.io.File;
import java.io.IOException;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public class MainActivity extends AppCompatActivity implements SAFHelper.OnFilePickedListener, MergeTaskManager.OnMergeCompletedListener {

    private ImageButton btnPaste, btnPicker, btnDelete;
    private LinearLayout logContainer;
    private TextView inputInfoTitle, inputInfoMeta, emptyText, loadingPercent, loadingTime;
    private ImageView inputInfoIcon, emptyIcon;
    private View inputInfoRow;
    private View inputInfoSpinner;
    private boolean programmaticText = false;
    private boolean mergeRunning = false;
    private ValueAnimator scrollAnimator;
    private static final int INPUT_EMPTY = 0, INPUT_INVALID = 1, INPUT_VALID = 2, INPUT_EXTRACTING = 3;
    private int inputState = INPUT_EMPTY;
    private int pathCheckToken = 0;
    private android.graphics.drawable.Drawable pendingAppIcon;
    private String pendingAppVersion = "";
    private MaterialCardView btnMerge, btnExtract, bottomBar, inputCard, logCard, btnSettings, logBottom, shareBottom, detailsBottom, browseBottom;
    private EditText editFilePath;
    private TextInputLayout textInputLayout;
    private File selectedInputFile;
    private SAFHelper safHelper;
    private NestedScrollView scrollView;
    private StableScrollView scrollCard;
    private MergeTaskManager mergeTaskManager;
    private LinearProgressIndicator loadingBar;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private Object[][] appDetails;
    private Object[][] outputDetails;
    private Object[][] securityDetails;
    private Object[][] flagsDetails;
    private Object[][] installedDetails;
    private Object[][] manifestDetails;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.register(this);
        ThemeManager.applyTheme(this);
        ThemeManager.applyLanguage(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        initViews();
        setupListeners();

        Utils.animateTextChange(editFilePath, null, 500, text -> {
            if (getCurrentFocus() == editFilePath
                    && selectedInputFile != null
                    && !text.equals(selectedInputFile.getName().toLowerCase().trim())) {
                selectedInputFile = null;
            }
        });

        safHelper = new SAFHelper(this, this);
        mergeTaskManager = new MergeTaskManager(this, logContainer, scrollCard, loadingBar, this, loadingPercent, loadingTime);
        mergeTaskManager.setOnLogsStartListener(this::scrollToLogs);
        MergeTaskManager.setStateListener(running -> {
            mergeRunning = running;
            refreshMergeLook();
            btnDelete.setImageResource(running ? R.drawable.ic_stop : R.drawable.ic_delete);
            btnDelete.setContentDescription(running ? "Stop" : "Clear logs");
        });
    }

    private void initViews() {
        detailsBottom = findViewById(R.id.detailsBtn);
        browseBottom = findViewById(R.id.browseBtn);
        shareBottom = findViewById(R.id.shareBtn);
        logBottom = findViewById(R.id.logBtn);
        inputCard = findViewById(R.id.inputCard);
        scrollCard = findViewById(R.id.scrollCard);
        scrollView = findViewById(R.id.mainScroll);
        textInputLayout = findViewById(R.id.textInputLayout);
        loadingTime = findViewById(R.id.loadingTime);
        loadingBar = findViewById(R.id.loadingBar);
        loadingPercent = findViewById(R.id.loadingPercent);
        emptyIcon = findViewById(R.id.emptyIcon);
        emptyText = findViewById(R.id.emptyText);
        logCard = findViewById(R.id.logCard);
        bottomBar = findViewById(R.id.bottomBar);
        btnDelete = findViewById(R.id.btnClearLog);
        logContainer = findViewById(R.id.logContainer);
        inputInfoRow = findViewById(R.id.inputInfoRow);
        inputInfoIcon = findViewById(R.id.inputInfoIcon);
        inputInfoSpinner = findViewById(R.id.inputInfoSpinner);
        inputInfoTitle = findViewById(R.id.inputInfoTitle);
        inputInfoMeta = findViewById(R.id.inputInfoMeta);
        btnSettings = findViewById(R.id.settingsButton);
        btnExtract = findViewById(R.id.btnExtract);
        btnMerge = findViewById(R.id.btnConvert);
        editFilePath = findViewById(R.id.editFilePath);
        btnPicker = findViewById(R.id.btnFilePicker);
    }

    private void setupListeners() {
        detailsBottom.setOnClickListener(v -> showMergeDetails());
        browseBottom.setOnClickListener(v -> browseApk());
        shareBottom.setOnClickListener(v -> shareApk());
        logBottom.setOnClickListener(v -> copyAllLogs());
        btnSettings.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        btnPicker.setOnClickListener(v -> safHelper.launchPicker());
        editFilePath.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                textInputLayout.setHint("");
            } else if (editFilePath.getText().length() == 0) {
                textInputLayout.setHint(R.string.paste_path);
            }
        });
        editFilePath.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (programmaticText) return;
                setPathInfo();
            }

            @Override
            public void afterTextChanged(Editable s) {

            }
        });
        btnDelete.setOnClickListener(v -> {
            if (mergeRunning) {
                MergeTaskManager.stopMerge();
                mergeTaskManager.resetUi();
                return;
            }

            logContainer.removeAllViews();
            mergeTaskManager.resetUi();
            emptyIcon.setVisibility(View.VISIBLE);
            emptyText.setVisibility(View.VISIBLE);
        });

        btnMerge.setOnClickListener(v -> {
            if (mergeRunning) return;

            if (inputState == INPUT_EXTRACTING) {
                Utils.toast(this, "Extracting, please wait...");
                return;
            }
            if (inputState == INPUT_EMPTY) {
                Utils.toast(this, "Path field is empty!");
                return;
            }
            if (inputState == INPUT_INVALID) {
                Utils.toast(this, "Path invalid");
                return;
            }

            emptyIcon.setVisibility(View.GONE);
            emptyText.setVisibility(View.GONE);
            mergeTaskManager.startMergeFlow(selectedInputFile, editFilePath);
        });;

        btnExtract.setOnClickListener(v -> showInstalledAppsDialog());
    }

    private void setInputState(int state) {
        inputState = state;
        refreshMergeLook();
    }

    private void refreshMergeLook() {
        float target = (inputState == INPUT_VALID && !mergeRunning) ? 1f : 0.4f;
        btnMerge.animate().alpha(target).setDuration(200).start();
    }
    private void scrollToLogs() {
        scrollView.post(() -> {
            int startY = scrollView.getScrollY();
            int targetY = logCard.getTop() - (scrollView.getHeight() - logCard.getHeight()) / 2;
            if (scrollAnimator != null) scrollAnimator.cancel();
            scrollAnimator = ValueAnimator.ofInt(startY, targetY);
            scrollAnimator.setDuration(500);
            scrollAnimator.addUpdateListener(a -> scrollView.scrollTo(0, (int) a.getAnimatedValue()));
            scrollAnimator.start();
        });
    }

    private void showInstalledAppsDialog() {
        View view = getLayoutInflater().inflate(
                R.layout.installed_app_list_dialog,
                null
        );

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(view)
                .create();

        MaterialButton cancel = view.findViewById(R.id.btnCancelDialog);
        MaterialButton confirm = view.findViewById(R.id.btnExtractConfirm);
        RecyclerView skeletonListView = view.findViewById(R.id.appsSkeletonListView);
        RecyclerView appListView = view.findViewById(R.id.appsListView);
        SearchBarView searchBar = view.findViewById(R.id.searchBar);

        InstalledAppsManager manager =
                new InstalledAppsManager(
                        this,
                        new InstalledAppsManager.OnAppExtractionListener() {

                            @Override
                            public void onAppExtractionStart(String message) {
                                runOnUiThread(() -> {
                                    selectedInputFile = null;
                                    setInputState(INPUT_EXTRACTING);
                                    showInfo(true, null, false, false, message, "0/0");
                                });
                            }

                            @Override
                            public void onAppExtractionProgress(int done, int total) {
                                runOnUiThread(() -> MainActivity.this.onAppExtractionProgress(done, total));
                            }

                            @Override
                            public void onAppExtractionSuccess(File file, String fileName, int splitCount) {
                                runOnUiThread(() ->
                                        MainActivity.this.onAppExtractionSuccess(file, fileName, splitCount)
                                );
                            }

                            @Override
                            public void onAppExtractionFailed(String errorMsg) {
                                runOnUiThread(() ->
                                        MainActivity.this.onAppExtractionFailed(errorMsg)
                                );
                            }
                        }
                );

        List<ApplicationInfo> apps = InstalledAppsManager.getInstalledApps(this);

        searchBar.setHint("Search " + apps.size() + (apps.size() == 1 ? " app" : " apps"));

        skeletonListView.setLayoutManager(new LinearLayoutManager(this));
        appListView.setLayoutManager(new LinearLayoutManager(this));

        dialog.show();

        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(
                    (int) (getResources().getDisplayMetrics().widthPixels * 0.92f),
                    WindowManager.LayoutParams.WRAP_CONTENT
            );
            window.setBackgroundDrawableResource(android.R.color.transparent);
        }

        manager.showInstalledApps(
                skeletonListView,
                appListView,
                apps,
                app -> Utils.animateButtonState(confirm, app != null),
                adapter -> {

                    Utils.animateTextChange(
                            searchBar.getEditText(),
                            appListView,
                            300,
                            adapter::filter
                    );

                    searchBar.setSortOptions(
                            new String[]{"Name (A–Z)", "Name (Z–A)", "Size (largest)",
                                    "Size (smallest)", "Most splits", "Recently updated"},
                            0,
                            index -> {
                                adapter.sort(index);
                                appListView.scrollToPosition(0);
                            });

                    confirm.setOnClickListener(v -> {
                        ApplicationInfo selectedApp = adapter.getSelectedApp();

                        if (selectedApp == null) {
                            return;
                        }

                        pendingAppIcon = manager.getAppIcon(selectedApp);
                        pendingAppVersion = manager.getVersionName(selectedApp);
                        manager.extract(selectedApp);
                        dialog.dismiss();
                    });
                }
        );

        cancel.setOnClickListener(v -> dialog.dismiss());
    }
    private void loadDetailsData() {
        ApkInfo.init(this);

        appDetails = new Object[][]{
                {getString(R.string.app_name), ApkInfo.getAppName(this), false},
                {getString(R.string.package_name), ApkInfo.getPackageName(), false},
                {getString(R.string.version_name), ApkInfo.getVersionName(), false},
                {getString(R.string.version_code), ApkInfo.getVersionCode(), false},
                {getString(R.string.min_sdk), ApkInfo.getMinSDK(), false},
                {getString(R.string.target_sdk), ApkInfo.getTargetSDK(), false}
        };

        outputDetails = new Object[][]{
                {getString(R.string.file_name), ApkInfo.getFileName(), false},
                {getString(R.string.file_path), ApkInfo.getPathFile(), false},
                {getString(R.string.file_size), ApkInfo.getFileSize(), false},
                {getString(R.string.abi), ApkInfo.getABI(), false},
                {getString(R.string.dpi), ApkInfo.getDPI(), false},
                {getString(R.string.language), ApkInfo.getLANGUAGE(), false},
                {getString(R.string.compression_level), ApkInfo.getCompressionLevel(), false},
                {getString(R.string.splits_count), ApkInfo.getSplitsCount(), false},
                {getString(R.string.dex_count), ApkInfo.getDexCount(), false},
                {getString(R.string.resources_merged), ApkInfo.getResourcesCount(), false}
        };

        manifestDetails = new Object[][]{
                {getString(R.string.permission), ApkInfo.getPermissionCount(), true},
                {getString(R.string.receivers), ApkInfo.getReceiversCount(), true},
                {getString(R.string.providers), ApkInfo.getProvidersCount(), true},
                {getString(R.string.activities), ApkInfo.getActivitiesCount(), true},
                {getString(R.string.services), ApkInfo.getServicesCount(), true}
        };

        securityDetails = new Object[][]{
                {getString(R.string.signed), ApkInfo.getSigned(), false},
                {getString(R.string.signing_schemes), ApkInfo.getSchemes(), false},
                {getString(R.string.signed_source_stamp), ApkInfo.getSourceStampVerified(), false},
                {getString(R.string.signer), ApkInfo.getSigner(), false},
                {getString(R.string.sha256), ApkInfo.getCertificateSHA256(), false},
                {getString(R.string.sha1), ApkInfo.getCertificateSHA1(), false},
                {getString(R.string.md5), ApkInfo.getCertificateMD5(), false},
                {getString(R.string.subject), ApkInfo.getCertificateSubject(), false},
                {getString(R.string.issuer), ApkInfo.getCertificateIssuer(), false},
                {getString(R.string.valid_from), ApkInfo.getCertificateValidFrom(), false},
                {getString(R.string.valid_until), ApkInfo.getCertificateValidUntil(), false}
        };

        flagsDetails = new Object[][]{
                {getString(R.string.system_app), ApkInfo.getSystemApp(), false},
                {getString(R.string.updated_system_app), ApkInfo.getUpdatedSystemApp(), false},
                {getString(R.string.debuggable), ApkInfo.getDebuggable(), false},
                {getString(R.string.allow_backups), ApkInfo.getAllowBackups(), false},
                {getString(R.string.extract_native_libs), ApkInfo.getExtractNativeLibs(), false},
                {getString(R.string.supports_rtl), ApkInfo.getSupportsRTL(), false},
                {getString(R.string.has_code), ApkInfo.getHasCode(), false},
                {getString(R.string.large_heap), ApkInfo.getLargeHeap(), false}
        };

        installedDetails = new Object[][]{
                {getString(R.string.main_activity), ApkInfo.getMainActivity(this), false},
                {getString(R.string.data_path), ApkInfo.getDataPath(), false},
                {getString(R.string.dir_path), ApkInfo.getDirPath(), false},
                {getString(R.string.apk_path), ApkInfo.getApkPath(), false},
                {getString(R.string.uid), ApkInfo.getUID(), false},
                {getString(R.string.installed_time), ApkInfo.getInstallTime(), false},
                {getString(R.string.last_updated), ApkInfo.getLastUpdated(), false},
                {getString(R.string.package_installer), ApkInfo.getPackageInstallerName(this), false}
        };
    }

    private void showFullDetailsApkTextDialog(String text, String[] items) {
        View view = getLayoutInflater().inflate(R.layout.apk_full_details_dialog, null);
        TextView placeholder = view.findViewById(R.id.placeholder);
        TextView placeholderCount = view.findViewById(R.id.placeholderCount);
        placeholder.setText(text);
        placeholderCount.setText(getString(R.string.details_count, items.length, text));
        MaterialCardView copy = view.findViewById(R.id.copyAll);

        copy.setOnClickListener(v -> {
            ClipboardManager clipboardManager = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            String allText = TextUtils.join("\n", items);
            ClipData clip = ClipData.newPlainText(text, allText);
            clipboardManager.setPrimaryClip(clip);
        });

        RecyclerView recycler = view.findViewById(R.id.contentRecycler);
        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(new APKDetailsAdapter.FullDetailsAdapter(items));

        AlertDialog dialog = new AlertDialog.Builder(this).setView(view).create();
        dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        dialog.show();
    }

    private void showMergeDetails() {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        View view = getLayoutInflater().inflate(R.layout.apk_details_bottom_sheet, null);

        ImageButton close = view.findViewById(R.id.close);
        RecyclerView cardRecycler = view.findViewById(R.id.cardRecycler);

        APKDetailsAdapter adapter = new APKDetailsAdapter(title -> {
            if (title.equals(getString(R.string.permission))) {
                showFullDetailsApkTextDialog(
                        getString(R.string.permission),
                        ApkInfo.getPermission()
                );

            } else if (title.equals(getString(R.string.receivers))) {
                showFullDetailsApkTextDialog(
                        getString(R.string.receivers),
                        ApkInfo.getReceivers()
                );

            } else if (title.equals(getString(R.string.providers))) {
                showFullDetailsApkTextDialog(
                        getString(R.string.providers),
                        ApkInfo.getProviders()
                );

            } else if (title.equals(getString(R.string.activities))) {
                showFullDetailsApkTextDialog(
                        getString(R.string.activities),
                        ApkInfo.getActivities()
                );

            } else if (title.equals(getString(R.string.services))) {
                showFullDetailsApkTextDialog(
                        getString(R.string.services),
                        ApkInfo.getServices()
                );
            }
        });

        adapter.addCard(getString(R.string.app), R.drawable.ic_android, appDetails);
        adapter.addCard(getString(R.string.output), R.drawable.ic_file, outputDetails);
        adapter.addCard(getString(R.string.manifest), R.drawable.ic_install, manifestDetails);
        adapter.addCard(getString(R.string.security), R.drawable.ic_security, securityDetails);
        adapter.addCard(getString(R.string.flags), R.drawable.ic_flag, flagsDetails);
        adapter.addCard(getString(R.string.installed_info), R.drawable.ic_install, installedDetails);

        cardRecycler.setLayoutManager(new LinearLayoutManager(this));
        cardRecycler.setAdapter(adapter);

        close.setOnClickListener(v -> dialog.dismiss());

        dialog.setContentView(view);
        dialog.show();
    }

    private void setPathText(String text) {
        programmaticText = true;
        editFilePath.setText(text);
        programmaticText = false;
    }

    private void hideInfo() {
        animateInputLayout();
        inputInfoRow.setVisibility(View.GONE);
    }

    /**
     * icon == null dan spinner == false -> icon disembunyikan
     */
    private void showInfo(boolean spinner, android.graphics.drawable.Drawable icon,
                          boolean tintIcon, boolean error, String title, String meta) {
        if (inputInfoRow.getVisibility() != View.VISIBLE) {
            animateInputLayout();
            inputInfoRow.setAlpha(0f);
            inputInfoRow.setVisibility(View.VISIBLE);
            inputInfoRow.animate().alpha(1f).setDuration(200).start();
        } else {
            inputInfoRow.setVisibility(View.VISIBLE);
        }

        int colorError = com.google.android.material.color.MaterialColors.getColor(
                inputInfoRow, com.google.android.material.R.attr.colorError);
        int colorPrimary = com.google.android.material.color.MaterialColors.getColor(
                inputInfoRow, com.google.android.material.R.attr.colorPrimary);
        int colorText = com.google.android.material.color.MaterialColors.getColor(
                inputInfoRow, com.google.android.material.R.attr.colorOnSurface);

        inputInfoSpinner.setVisibility(spinner ? View.VISIBLE : View.GONE);
        inputInfoIcon.setVisibility(spinner ? View.GONE : View.VISIBLE);
        inputInfoIcon.setImageDrawable(icon);
        inputInfoIcon.setImageTintList(tintIcon
                ? android.content.res.ColorStateList.valueOf(error ? colorError : colorPrimary)
                : null);

        inputInfoTitle.setText(title);
        inputInfoTitle.setTextColor(error ? colorError : colorText);

        if (meta == null || meta.isEmpty()) {
            inputInfoMeta.setVisibility(View.GONE);
        } else {
            inputInfoMeta.setVisibility(View.VISIBLE);
            inputInfoMeta.setText(meta);
        }
    }

    private String metaOf(int splits, long bytes) {
        return splits + " splits · " + InstalledAppsManager.formatSize(bytes);
    }

    private void shareApk() {
        if (MergeTaskManager.finalOutput == null || !MergeTaskManager.finalOutput.exists()) return;

        Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", MergeTaskManager.finalOutput);

        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("application/vnd.android.package-archive");
        intent.putExtra(Intent.EXTRA_STREAM, uri);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

        startActivity(Intent.createChooser(intent, getString(R.string.share_apk)));
    }

    private void browseApk() {
        File apk = MergeTaskManager.finalOutput;

        if (apk == null || !apk.exists()) {
            return;
        }

        Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", apk);

        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(uri, "application/*");

        String[] allowedMimeTypes = {
                "application/zip",
                "application/x-rar-compressed",
                "application/x-7z-compressed",
                    "text/plain"
        };

        intent.putExtra(Intent.EXTRA_MIME_TYPES, allowedMimeTypes);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

        try {
            startActivity(Intent.createChooser(intent, getString(R.string.browse_with)));
        } catch (ActivityNotFoundException e) {
            // No compatible app
        }
    }

    private void setPathInfo() {
        final String path = editFilePath.getText().toString().trim();
        final int token = ++pathCheckToken;

        if (path.isEmpty()) {
            setInputState(INPUT_EMPTY);
            hideInfo();
            return;
        }

        new Thread(() -> {
            File f = new File(path);
            boolean ok = f.isFile();
            int splits = ok ? getSplitCount(path) : 0;
            long size = ok ? f.length() : 0;

            runOnUiThread(() -> {
                if (token != pathCheckToken || isFinishing()) return;
                if (ok) {
                    setInputState(INPUT_VALID);
                    showInfo(false, androidx.core.content.ContextCompat.getDrawable(this, R.drawable.ic_check),
                            true, false, "Path valid", metaOf(splits, size));
                } else {
                    setInputState(INPUT_INVALID);
                    showInfo(false, androidx.core.content.ContextCompat.getDrawable(this, R.drawable.ic_cancel),
                            true, true, "Path invalid", null);
                }
            });
        }).start();
    }

    private String getAllLogs() {
        StringBuilder logs = new StringBuilder();
        for (int i = 0; i < logContainer.getChildCount(); i++) {
            View child = logContainer.getChildAt(i);
            if (child instanceof TextView) logs.append(((TextView) child).getText()).append("\n");
        }
        return logs.toString();
    }

    private void copyAllLogs() {
        String logs = getAllLogs();
        ClipboardManager clipboardManager = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        clipboardManager.setPrimaryClip(ClipData.newPlainText("logs", logs));
    }

    public static int getSplitCount(String path) {
        File file = new File(path);

        int count = 0;
        if (!file.isFile()) return count;

        try (ZipFile zipFile = new ZipFile(file)) {
            Enumeration<? extends ZipEntry> entries = zipFile.entries();

            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();

                if (!entry.isDirectory()
                        && entry.getName().endsWith(".apk")
                        && !entry.getName().equals("base.apk")) {
                    count++;
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        }

        return count;
    }
    @Override
    protected void onResume() {
        super.onResume();
        editFilePath.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                textInputLayout.setHint("");
            } else if (editFilePath.getText().length() == 0) {
                textInputLayout.setHint(R.string.paste_path);
            }
        });
    }

    @Override
    public void onMergeCompleted() {
        Utils.applyLayoutTransition(bottomBar);
        bottomBar.setVisibility(View.VISIBLE);
        loadDetailsData();
    }

    @Override
    public void onFilePicked(File file, String fileName, int splitsCount) {
        pathCheckToken++;
        selectedInputFile = file;
        setPathText(fileName);
        setInputState(INPUT_VALID);

        showInfo(false, androidx.core.content.ContextCompat.getDrawable(this, R.drawable.ic_check),
                true, false, fileName, metaOf(splitsCount, file.length()));

        Utils.toast(this, getString(R.string.selected_file, fileName));
    }
    public void onAppExtractionProgress(int done, int total) {
        inputInfoMeta.setVisibility(View.VISIBLE);
        inputInfoMeta.setText(done + "/" + total);
    }

    public void onAppExtractionSuccess(File file, String fileName, int splitCount) {
        pathCheckToken++;
        selectedInputFile = file;
        setPathText(fileName);
        setInputState(INPUT_VALID);

        String appName = fileName.endsWith(".apks")
                ? fileName.substring(0, fileName.length() - 5) : fileName;
        showInfo(false, pendingAppIcon, false, false, appName, metaOf(splitCount, file.length()));
    }

    public void onAppExtractionFailed(String errorMsg) {
        pathCheckToken++;
        selectedInputFile = null;
        setPathText("");
        setInputState(INPUT_EMPTY);
        hideInfo();

        Utils.toast(this, getString(R.string.failed_to_extract, errorMsg));
    }

    private void animateInputLayout() {
        ViewGroup parent = (ViewGroup) inputCard.getParent();

        ChangeBounds bounds = new ChangeBounds();
        bounds.addTarget(R.id.inputCard);
        bounds.addTarget(R.id.orDivider);
        bounds.addTarget(R.id.btnExtract);
        bounds.addTarget(R.id.btnConvert);
        bounds.addTarget(R.id.logHeader);
        bounds.addTarget(R.id.logCard);
        bounds.addTarget(R.id.loadingCard);
        bounds.excludeChildren(R.id.logCard, true);
        bounds.setDuration(200);
        bounds.setInterpolator(new PathInterpolator(0.4f, 0f, 0.2f, 1f));

        TransitionManager.beginDelayedTransition(parent, bounds);
    }

    @Override
    protected void onDestroy() {
        MergeTaskManager.setStateListener(null);
        super.onDestroy();
    }
    @Override
    public void onError(String errorMsg) {
        Utils.toast(this, getString(R.string.failed_to_process_file, errorMsg));
    }
}