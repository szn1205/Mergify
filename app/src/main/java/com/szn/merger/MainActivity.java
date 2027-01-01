package com.szn.merger;

import android.animation.ValueAnimator;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.text.Editable;
import android.text.TextWatcher;
import android.transition.ChangeBounds;
import android.transition.TransitionManager;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.PathInterpolator;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputLayout;
import com.szn.merger.Core.MergeTaskManager;
import com.szn.merger.Core.SAFHelper;
import com.szn.merger.Features.Processing.ProcessingManager;
import com.szn.merger.Utils.Adapter.InstalledAppsManager;
import com.szn.merger.Utils.CustomView.CustomInfoCard;
import com.szn.merger.Utils.CustomView.SearchBarView;
import com.szn.merger.Utils.CustomView.StableScrollView;
import com.szn.merger.Utils.Helpers.ApkInfo;
import com.szn.merger.Utils.Helpers.ApkManifestDetailsDialog;
import com.szn.merger.Features.Appearance.AppearanceManager;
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
    private Drawable pendingAppIcon;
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
        super.onCreate(savedInstanceState);
        AppearanceManager.apply(this);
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
            if (running) bottomBar.setVisibility(View.GONE);
            refreshMergeLook();
            btnDelete.setImageResource(running ? R.drawable.ic_stop : R.drawable.ic_delete);
            btnDelete.setContentDescription(running ? getString(R.string.stop) : getString(R.string.clear_logs));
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
                Utils.toast(this, getString(R.string.extracting_please_wait));
                return;
            }
            if (inputState == INPUT_EMPTY) {
                Utils.toast(this, getString(R.string.path_field_is_empty));
                return;
            }
            if (inputState == INPUT_INVALID) {
                Utils.toast(this, getString(R.string.path_invalid));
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
                R.layout.dialog_installed_app_list,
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

        searchBar.setHint(getString(R.string.search_apps_count, apps.size(), apps.size() == 1 ? getString(R.string.app) : getString(R.string.apps_plural)));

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
                            new String[]{getString(R.string.sort_name_asc), getString(R.string.sort_name_desc), getString(R.string.sort_size_desc),
                                    getString(R.string.sort_size_asc), getString(R.string.sort_splits_desc), getString(R.string.sort_updated_desc)},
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

    private void showMergeDetails() {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        View view = getLayoutInflater().inflate(R.layout.bottomsheet_apk_details, null);
        StringBuilder all = new StringBuilder();

        bind(view, all, R.id.cardAppName, ApkInfo.getAppName(this));
        bind(view, all, R.id.cardPackageName, ApkInfo.getPackageName());
        bind(view, all, R.id.cardVersionName, ApkInfo.getVersionName());
        bind(view, all, R.id.cardVersionCode, ApkInfo.getVersionCode());
        bind(view, all, R.id.cardMinSDK, ApkInfo.getMinSDK());
        bind(view, all, R.id.cardTargetSDK, ApkInfo.getTargetSDK());

        bind(view, all, R.id.cardFileName, ApkInfo.getFileName());
        bind(view, all, R.id.cardFilePath, ApkInfo.getPathFile());
        bind(view, all, R.id.cardFileSize, ApkInfo.getFileSize());
        bind(view, all, R.id.cardABI, ApkInfo.getABI());
        bind(view, all, R.id.cardDPI, ApkInfo.getDPI());
        bind(view, all, R.id.cardLanguage, ApkInfo.getLANGUAGE());
        bind(view, all, R.id.cardCompressionLevel, ApkInfo.getCompressionLevel());
        bind(view, all, R.id.cardSplitsCount, ApkInfo.getSplitsCount());
        bind(view, all, R.id.cardDexCount, ApkInfo.getDexCount());
        bind(view, all, R.id.cardResourcesMerged, ApkInfo.getResourcesCount());

        bind(view, all, R.id.cardPermissions, ApkInfo.getPermissionCount());
        bind(view, all, R.id.cardReceivers, ApkInfo.getReceiversCount());
        bind(view, all, R.id.cardProviders, ApkInfo.getProvidersCount());
        bind(view, all, R.id.cardActivities, ApkInfo.getActivitiesCount());
        bind(view, all, R.id.cardServices, ApkInfo.getServicesCount());
        bind(view, all, R.id.cardMetadata, ApkInfo.getMetadataCount());

        bind(view, all, R.id.cardSigned, ApkInfo.getSigned());
        bind(view, all, R.id.cardSigningSchemes, ApkInfo.getSchemes());
        bind(view, all, R.id.cardSignedSourceStamp, ApkInfo.getSourceStampVerified());
        bind(view, all, R.id.cardSigner, ApkInfo.getSigner());
        bind(view, all, R.id.cardSHA256, ApkInfo.getCertificateSHA256());
        bind(view, all, R.id.cardSHA1, ApkInfo.getCertificateSHA1());
        bind(view, all, R.id.cardMD5, ApkInfo.getCertificateMD5());
        bind(view, all, R.id.cardSubject, ApkInfo.getCertificateSubject());
        bind(view, all, R.id.cardIssuer, ApkInfo.getCertificateIssuer());
        bind(view, all, R.id.cardValidFrom, ApkInfo.getCertificateValidFrom());
        bind(view, all, R.id.cardValidUntil, ApkInfo.getCertificateValidUntil());

        bind(view, all, R.id.cardSystemApp, ApkInfo.getSystemApp());
        bind(view, all, R.id.cardUpdatedSystemApp, ApkInfo.getUpdatedSystemApp());
        bind(view, all, R.id.cardDebuggable, ApkInfo.getDebuggable());
        bind(view, all, R.id.cardAllowBackups, ApkInfo.getAllowBackups());
        bind(view, all, R.id.cardExtractNativeLibs, ApkInfo.getExtractNativeLibs());
        bind(view, all, R.id.cardSupportsRTL, ApkInfo.getSupportsRTL());
        bind(view, all, R.id.cardHasCode, ApkInfo.getHasCode());
        bind(view, all, R.id.cardLargeHeap, ApkInfo.getLargeHeap());

        bind(view, all, R.id.cardMainActivity, ApkInfo.getMainActivity(this));
        bind(view, all, R.id.cardDataPath, ApkInfo.getDataPath());
        bind(view, all, R.id.cardDirPath, ApkInfo.getDirPath());
        bind(view, all, R.id.cardApkPath, ApkInfo.getApkPath());
        bind(view, all, R.id.cardUID, ApkInfo.getUID());
        bind(view, all, R.id.cardPackageInstaller, ApkInfo.getPackageInstallerName(this));
        bind(view, all, R.id.cardInstalledTime, ApkInfo.getInstallTime());
        bind(view, all, R.id.cardLastUpdated, ApkInfo.getLastUpdated());

        int[] cards = {R.id.cardPermissions, R.id.cardReceivers, R.id.cardProviders,
                R.id.cardActivities, R.id.cardServices, R.id.cardMetadata};
        for (int id : cards) {
            view.findViewById(id).setOnClickListener(v -> ApkManifestDetailsDialog.show(this, id));
        }

        NestedScrollView scroll = view.findViewById(R.id.detailsScroll);
        ChipGroup chipGroup = view.findViewById(R.id.chips);
        HorizontalScrollView chipScroll = (HorizontalScrollView) chipGroup.getParent();

        int[][] chips = {
                {R.id.chipApp, R.id.sectionApp},
                {R.id.chipOutput, R.id.sectionOutput},
                {R.id.chipManifest, R.id.sectionManifest},
                {R.id.chipSecurity, R.id.sectionSecurity},
                {R.id.chipFlags, R.id.sectionFlags},
                {R.id.chipInstalledInfo, R.id.sectionInstalledInfo}
        };

        int bgOn = MaterialColors.getColor(view, com.google.android.material.R.attr.colorPrimaryContainer);
        int bgOff = MaterialColors.getColor(view, com.google.android.material.R.attr.colorSurfaceContainerHigh);
        int txtOn = MaterialColors.getColor(view, com.google.android.material.R.attr.colorOnPrimaryContainer);
        int txtOff = MaterialColors.getColor(view, com.google.android.material.R.attr.colorOnSurfaceVariant);

        int[][] states = {{android.R.attr.state_checked}, {}};
        ColorStateList chipBg = new ColorStateList(states, new int[]{bgOn, bgOff});
        ColorStateList chipText = new ColorStateList(states, new int[]{txtOn, txtOff});

        chipGroup.setSingleSelection(true);
        chipGroup.setSelectionRequired(true);

        for (int[] pair : chips) {
            Chip chip = view.findViewById(pair[0]);
            chip.setCheckable(true);
            chip.setCheckedIconVisible(false);
            chip.setChipStrokeWidth(0f);
            chip.setChipBackgroundColor(chipBg);
            chip.setTextColor(chipText);
        }
        chipGroup.check(R.id.chipApp);

        boolean[] locked = {false};
        Runnable unlock = () -> locked[0] = false;

        for (int[] pair : chips) {
            View section = view.findViewById(pair[1]);
            view.findViewById(pair[0]).setOnClickListener(v -> {
                locked[0] = true;
                scroll.removeCallbacks(unlock);
                scroll.postDelayed(unlock, 600);
                scroll.smoothScrollTo(0, section.getTop());
            });
        }

        scroll.setOnScrollChangeListener((NestedScrollView.OnScrollChangeListener)
                (v, x, y, oldX, oldY) -> {
                    if (locked[0]) return;

                    int active = 0;
                    if (!v.canScrollVertically(1)) {
                        active = chips.length - 1;
                    } else {
                        for (int i = 0; i < chips.length; i++) {
                            if (view.findViewById(chips[i][1]).getTop() <= y + 48) active = i;
                        }
                    }

                    int chipId = chips[active][0];
                    if (chipGroup.getCheckedChipId() != chipId) {
                        chipGroup.check(chipId);
                        Chip c = view.findViewById(chipId);
                        chipScroll.smoothScrollTo(Math.max(0, c.getLeft() - 48), 0);
                    }
                });

        view.findViewById(R.id.close).setOnClickListener(v -> dialog.dismiss());
        view.findViewById(R.id.copyAll).setOnClickListener(v -> {
            ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText("details", all.toString()));
        });

        dialog.setContentView(view);
        dialog.getBehavior().setSkipCollapsed(true);
        dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        dialog.show();
    }

    private void bind(View root, StringBuilder all, int id, Object value) {
        CustomInfoCard card = root.findViewById(id);
        card.setValue(String.valueOf(value));
        TextView label = card.findViewById(R.id.infoLabel);
        all.append(label.getText()).append(": ").append(value).append('\n');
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

    private void showInfo(boolean spinner, Drawable icon,
                          boolean tintIcon, boolean error, String title, String meta) {
        if (inputInfoRow.getVisibility() != View.VISIBLE) {
            animateInputLayout();
            inputInfoRow.setAlpha(0f);
            inputInfoRow.setVisibility(View.VISIBLE);
            inputInfoRow.animate().alpha(1f).setDuration(200).start();
        } else {
            inputInfoRow.setVisibility(View.VISIBLE);
        }

        int colorError = MaterialColors.getColor(
                inputInfoRow, androidx.appcompat.R.attr.colorError);
        int colorPrimary = MaterialColors.getColor(
                inputInfoRow, androidx.appcompat.R.attr.colorPrimary);
        int colorText = MaterialColors.getColor(
                inputInfoRow, com.google.android.material.R.attr.colorOnSurface);

        inputInfoSpinner.setVisibility(spinner ? View.VISIBLE : View.GONE);
        inputInfoIcon.setVisibility(spinner ? View.GONE : View.VISIBLE);
        inputInfoIcon.setImageDrawable(icon);
        inputInfoIcon.setImageTintList(tintIcon
                ? ColorStateList.valueOf(error ? colorError : colorPrimary)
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
        return getString(R.string.splits_meta_format, splits, InstalledAppsManager.formatSize(bytes));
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
            Utils.toast(this, getString(R.string.output_file_not_found));
            return;
        }

        Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", apk);
        Intent chooser = Intent.createChooser(viewIntent(uri, "*/*"), getString(R.string.browse_with));

        boolean picker = ProcessingManager.isUsingUriDir(this);
        Uri folder = null;
        if (picker) {
            Uri tree = Uri.parse(ProcessingManager.getDirUri(this));
            folder = DocumentsContract.buildDocumentUriUsingTree(
                    tree, DocumentsContract.getTreeDocumentId(tree));
        } else {
            String root = Environment.getExternalStorageDirectory().getAbsolutePath();
            String dir = apk.getParentFile().getAbsolutePath();
            if (dir.startsWith(root)) {
                String relative = dir.substring(root.length());
                if (relative.startsWith("/")) relative = relative.substring(1);
                folder = DocumentsContract.buildDocumentUri(
                        "com.android.externalstorage.documents", "primary:" + relative);
            }
        }

        if (folder != null) {
            Intent files = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(folder, DocumentsContract.Document.MIME_TYPE_DIR);
            if (picker) files.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, new Intent[]{files});
        }

        try {
            startActivity(chooser);
        } catch (ActivityNotFoundException | SecurityException e) {
            Utils.toast(this, getString(R.string.failed_with_message, e.getClass().getSimpleName()));
        }
    }

    private Intent viewIntent(Uri uri, String mime) {
        return new Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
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
                    showInfo(false, ContextCompat.getDrawable(this, R.drawable.ic_rounded_check),
                            true, false, getString(R.string.path_valid_toast), metaOf(splits, size));
                } else {
                    setInputState(INPUT_INVALID);
                    showInfo(false, ContextCompat.getDrawable(this, R.drawable.ic_cancel),
                            true, true, getString(R.string.path_invalid), null);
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
        String logs = getAllLogs().trim();
        if (logs.isEmpty()) {
            Utils.toast(this, getString(R.string.no_logs_to_copy));
            return;
        }
        ClipboardManager clipboardManager = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        clipboardManager.setPrimaryClip(ClipData.newPlainText("logs", logs));
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Utils.toast(this, getString(R.string.logs_copied));
        }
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
        ApkInfo.init(this);
    }

    @Override
    public void onFilePicked(File file, String fileName, int splitsCount) {
        pathCheckToken++;
        selectedInputFile = file;
        setPathText(fileName);
        setInputState(INPUT_VALID);

        showInfo(false, ContextCompat.getDrawable(this, R.drawable.ic_rounded_check),
                true, false, fileName, metaOf(splitsCount, file.length()));

        Utils.toast(this, getString(R.string.selected_file, fileName));
    }
    public void onAppExtractionProgress(int done, int total) {
        inputInfoMeta.setVisibility(View.VISIBLE);
        inputInfoMeta.setText(getString(R.string.selected_count, done, total));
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