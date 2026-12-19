package com.szn.merger.Features.Processing;

import android.content.Intent;
import android.content.UriPermission;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.documentfile.provider.DocumentFile;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.szn.merger.R;
import com.szn.merger.Utils.Adapter.FormatNameReorderAdapter;
import com.szn.merger.Utils.Adapter.RadioAdapter;
import com.szn.merger.Utils.CustomView.CustomSwitchItem;
import com.szn.merger.Utils.Helpers.ThemeManager;

import java.io.File;
import java.util.Arrays;

public class ProcessingActivity extends AppCompatActivity {

    MaterialToolbar toolbar;
    MaterialCardView outputDir, prefixSuffix, compressionLevel;
    CustomSwitchItem extractNativeLibs;
    TextView currentPath, currentFormatName, currentCompressionLevel;
    FormatNameReorderAdapter formatNameReorderAdapter;
    private Uri folderUri;
    private TextInputEditText pathInput;

    private final ActivityResultLauncher<Intent> folderPicker = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
        if (result.getResultCode() == RESULT_OK && result.getData() != null) {
            Uri uri = result.getData().getData();
            if (uri != null) {
                int takeFlags = result.getData().getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                getContentResolver().takePersistableUriPermission(uri, takeFlags);
                folderUri = uri;
                pathInput.setText(uri.toString());
            }
        }
    });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.applyTheme(this);
        ThemeManager.applyLanguage(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.processing_layout);
        initViews();
        loadState();
        setupListener();
    }

    private void initViews() {
        toolbar = findViewById(R.id.toolbar);
        extractNativeLibs = findViewById(R.id.extract_native_libs);
        outputDir = findViewById(R.id.card_output_directory);
        prefixSuffix = findViewById(R.id.card_file_name_prefix_suffix);
        compressionLevel = findViewById(R.id.card_compression_level);
        currentPath = findViewById(R.id.current_output_directory);
        currentFormatName = findViewById(R.id.current_file_name_prefix_suffix);
        currentCompressionLevel = findViewById(R.id.current_compression_level);
    }

    private void setupListener() {
        toolbar.setNavigationOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
        extractNativeLibs.setOnCheckedChangeListener((buttonView, isChecked) -> ProcessingManager.setExtractNativeLibs(this, isChecked));
        outputDir.setOnClickListener(v -> showPathDirDialog());
        prefixSuffix.setOnClickListener(v -> showFormatNameBottomSheet());
        compressionLevel.setOnClickListener(v -> showCompressionLevelDialog());
    }

    private void loadState() {
        if (ProcessingManager.isSaveToOriginalPathEnabled(this)) {
            currentPath.setText(R.string.save_to_original_path_preview);
        } else if (ProcessingManager.isUsingUriDir(this)) {
            currentPath.setText(ProcessingManager.getDirUri(this));
        } else {
            currentPath.setText(ProcessingManager.getDirPath(this));
        }

        currentFormatName.setText(getString(R.string.preview_format) + ": " + ProcessingManager.getFormatName(this));
        currentCompressionLevel.setText(String.valueOf(ProcessingManager.getCompressionLevel(this)));
    }

    private void showCompressionLevelDialog() {
        View view = getLayoutInflater().inflate(R.layout.compression_level_dialog, null);
        RecyclerView recyclerView = view.findViewById(R.id.recyclerView);
        MaterialButton cancel = view.findViewById(R.id.buttonCancel);
        MaterialButton confirm = view.findViewById(R.id.buttonConfirm);

        AlertDialog dialog = new AlertDialog.Builder(this).setView(view).create();

        recyclerView.setLayoutManager(new LinearLayoutManager(this));

        RadioAdapter adapter = new RadioAdapter(Arrays.asList(getResources().getStringArray(R.array.compression_levels)), (position, value) -> {
        });
        recyclerView.setAdapter(adapter);
        adapter.setSelectedValue(String.valueOf(ProcessingManager.getCompressionLevel(this)));

        dialog.show();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        cancel.setOnClickListener(v -> dialog.dismiss());

        confirm.setOnClickListener(v -> {
            String selectedValue = adapter.getSelectedValue();
            int compressionLevel = Integer.parseInt(selectedValue.replaceAll("\\D+", ""));
            ProcessingManager.saveCompressionLevel(this, compressionLevel);
            currentCompressionLevel.setText(String.valueOf(compressionLevel));
            dialog.dismiss();
        });
    }

    private void animateClearButton(ImageButton button, boolean show) {
        if (show) {
            button.setVisibility(View.VISIBLE);
            button.setAlpha(0f);
            button.setScaleX(0.8f);
            button.setScaleY(0.8f);
            button.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(150).start();
        } else {
            button.animate().alpha(0f).scaleX(0.8f).scaleY(0.8f).setDuration(150).withEndAction(() -> button.setVisibility(View.GONE)).start();
        }
    }

    private void showPathDirDialog() {
        View view = getLayoutInflater().inflate(R.layout.output_path_dialog, null);

        TextInputEditText input = view.findViewById(R.id.input);
        TextInputLayout inputLayout = view.findViewById(R.id.inputLayout);
        MaterialCardView inputCard = view.findViewById(R.id.inputCard);
        MaterialButton btnConfirm = view.findViewById(R.id.buttonConfirm);
        MaterialButton btnCancel = view.findViewById(R.id.buttonCancel);
        TextView helperText = view.findViewById(R.id.pathHelper);
        pathInput = input;

        int normalColor = MaterialColors.getColor(inputCard, com.google.android.material.R.attr.colorSurfaceContainer);
        int errorColor = MaterialColors.getColor(inputCard, com.google.android.material.R.attr.colorErrorContainer);

        if (ProcessingManager.isSaveToOriginalPathEnabled(this)) {
            input.setText("");
        } else if (ProcessingManager.isUsingUriDir(this)) {
            input.setText(ProcessingManager.getDirUri(this));
        } else {
            input.setText(ProcessingManager.getDirPath(this));
        }

        showPathError(helperText, inputCard, validatePath(input.getText().toString().trim()), normalColor, errorColor);

        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                updateEndIcon(inputLayout, input);

                if (folderUri != null && !s.toString().equals(folderUri.toString())) {
                    folderUri = null;
                }

                showPathError(helperText, inputCard, validatePath(s.toString().trim()), normalColor, errorColor);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        updateEndIcon(inputLayout, input);

        AlertDialog dialog = new AlertDialog.Builder(this).setView(view).create();

        dialog.show();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dialog.getWindow().setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.92f), WindowManager.LayoutParams.WRAP_CONTENT);
        }

        btnCancel.setOnClickListener(v -> dialog.dismiss());

        btnConfirm.setOnClickListener(v -> {
            String path = input.getText().toString().trim();

            if (path.isEmpty()) {
                ProcessingManager.setSaveToOriginalPath(this, true);
                currentPath.setText(R.string.save_to_original_path_preview);
                dialog.dismiss();
                return;
            }

            String error = validatePath(path);
            if (error != null) {
                showPathError(helperText, inputCard, error, normalColor, errorColor);
                return;
            }

            ProcessingManager.setSaveToOriginalPath(this, false);

            if (path.startsWith("content://")) {
                ProcessingManager.saveDirUri(this, path);
                ProcessingManager.setUsingUriDir(this, true);
            } else {
                ProcessingManager.saveDirPath(this, path);
                ProcessingManager.setUsingUriDir(this, false);
            }

            currentPath.setText(path);
            dialog.dismiss();
        });
    }

    private void showPathError(TextView helperText, MaterialCardView card, String error, int normalColor, int errorColor) {
        boolean invalid = error != null;
        helperText.setText(invalid ? error : "Leave empty to use the original path automatically.");
        helperText.setTextColor(MaterialColors.getColor(helperText, invalid ? com.google.android.material.R.attr.colorError : com.google.android.material.R.attr.colorOnSurfaceVariant));
        card.setCardBackgroundColor(invalid ? errorColor : normalColor);
    }

    private String validatePath(String path) {
        if (path.isEmpty()) return null;

        if (path.startsWith("content://")) {
            Uri uri = Uri.parse(path);

            boolean hasPermission = false;
            for (UriPermission p : getContentResolver().getPersistedUriPermissions()) {
                if (p.getUri().equals(uri) && p.isWritePermission()) {
                    hasPermission = true;
                    break;
                }
            }
            if (!hasPermission) return "Access revoked, pick again";

            DocumentFile doc = DocumentFile.fromTreeUri(this, uri);
            if (doc == null || !doc.exists()) return "Folder not found";
            if (!doc.isDirectory()) return "Not a folder";
            if (!doc.canWrite()) return "No write access";
            return null;
        }

        if (!path.startsWith("/")) return "Path must start with /";

        File dir = new File(path);
        if (!dir.exists()) return "Folder not found";
        if (!dir.isDirectory()) return "Not a folder";
        if (!dir.canWrite()) return "No write access";
        return null;
    }

    private void updateEndIcon(TextInputLayout inputLayout, TextInputEditText input) {
        if (input.length() > 0) {
            inputLayout.setEndIconDrawable(com.google.android.material.R.drawable.mtrl_ic_cancel);
            inputLayout.setEndIconOnClickListener(v -> input.setText(""));
        } else {
            inputLayout.setEndIconDrawable(R.drawable.ic_folder);
            inputLayout.setEndIconOnClickListener(v -> {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                folderPicker.launch(intent);
            });
        }
    }

    private void showFormatNameBottomSheet() {
        View view = getLayoutInflater().inflate(R.layout.format_name_dialog, null);

        TextInputEditText prefix = view.findViewById(R.id.inputPrefix);
        TextInputEditText suffix = view.findViewById(R.id.inputSuffix);

        CustomSwitchItem keepOriginalName = view.findViewById(R.id.keepFileOriginalName);
        CustomSwitchItem packageName = view.findViewById(R.id.packageName);
        CustomSwitchItem versionName = view.findViewById(R.id.versionName);
        CustomSwitchItem versionCode = view.findViewById(R.id.versionCode);
        CustomSwitchItem ABI = view.findViewById(R.id.ABI);
        CustomSwitchItem DPI = view.findViewById(R.id.DPI);
        CustomSwitchItem LANGUAGE = view.findViewById(R.id.LANGUAGE);
        CustomSwitchItem signingStatus = view.findViewById(R.id.signingStatus);
        CustomSwitchItem signingSchemes = view.findViewById(R.id.signingSchemes);
        CustomSwitchItem timestamp = view.findViewById(R.id.timestamp);
        CustomSwitchItem sdkVersions = view.findViewById(R.id.sdkVersions);

        TextView previewText = view.findViewById(R.id.preview);
        ImageButton reset = view.findViewById(R.id.resetOrder);
        ImageButton close = view.findViewById(R.id.buttonClose);

        RecyclerView recyclerView = view.findViewById(R.id.reorderList);
        formatNameReorderAdapter = new FormatNameReorderAdapter(this);

        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        recyclerView.setAdapter(formatNameReorderAdapter);
        formatNameReorderAdapter.attachDragSupport(recyclerView);

        Runnable saveAndRefresh = () -> {
            String format = refreshFormatPreview();
            ProcessingManager.saveFormatName(this, format);
            currentFormatName.setText(getString(R.string.preview_format) + ": " + format);
            previewText.setText(format);
        };

        formatNameReorderAdapter.setOnOrderChangedListener(() -> saveAndRefresh.run());

        keepOriginalName.setChecked(ProcessingManager.isKeepOriginalNameEnabled(this));
        packageName.setChecked(ProcessingManager.isAppendPackageNameEnabled(this));
        versionName.setChecked(ProcessingManager.isAppendVersionNameEnabled(this));
        versionCode.setChecked(ProcessingManager.isAppendVersionCodeEnabled(this));
        ABI.setChecked(ProcessingManager.isAppendABIEnabled(this));
        DPI.setChecked(ProcessingManager.isAppendDPIEnabled(this));
        LANGUAGE.setChecked(ProcessingManager.isAppendLanguageEnabled(this));
        signingStatus.setChecked(ProcessingManager.isAppendSigningStatusEnabled(this));
        signingSchemes.setChecked(ProcessingManager.isAppendSigningSchemesEnabled(this));
        timestamp.setChecked(ProcessingManager.isAppendTimestampEnabled(this));
        sdkVersions.setChecked(ProcessingManager.isAppendSDKVersionsEnabled(this));

        prefix.setText(ProcessingManager.getPrefix(this));
        suffix.setText(ProcessingManager.getSuffix(this));
        previewText.setText(refreshFormatPreview());

        keepOriginalName.setOnCheckedChangeListener((buttonView, isChecked) -> {
            ProcessingManager.setKeepOriginalName(this, isChecked);
            updateState(keepOriginalName);
            formatNameReorderAdapter.checkEnabledItems();
            saveAndRefresh.run();
        });

        packageName.setOnCheckedChangeListener((buttonView, isChecked) -> {
            ProcessingManager.setAppendPackageName(this, isChecked);
            updateState(keepOriginalName);
            formatNameReorderAdapter.checkEnabledItems();
            saveAndRefresh.run();
        });

        versionName.setOnCheckedChangeListener((buttonView, isChecked) -> {
            ProcessingManager.setAppendVersionName(this, isChecked);
            updateState(keepOriginalName);
            formatNameReorderAdapter.checkEnabledItems();
            saveAndRefresh.run();
        });

        versionCode.setOnCheckedChangeListener((buttonView, isChecked) -> {
            ProcessingManager.setAppendVersioncode(this, isChecked);
            updateState(keepOriginalName);
            formatNameReorderAdapter.checkEnabledItems();
            saveAndRefresh.run();
        });

        ABI.setOnCheckedChangeListener((buttonView, isChecked) -> {
            ProcessingManager.setAppendABI(this, isChecked);
            updateState(keepOriginalName);
            formatNameReorderAdapter.checkEnabledItems();
            saveAndRefresh.run();
        });

        DPI.setOnCheckedChangeListener((buttonView, isChecked) -> {
            ProcessingManager.setAppendDPI(this, isChecked);
            updateState(keepOriginalName);
            formatNameReorderAdapter.checkEnabledItems();
            saveAndRefresh.run();
        });

        LANGUAGE.setOnCheckedChangeListener((buttonView, isChecked) -> {
            ProcessingManager.setAppendLanguage(this, isChecked);
            updateState(keepOriginalName);
            formatNameReorderAdapter.checkEnabledItems();
            saveAndRefresh.run();
        });

        signingStatus.setOnCheckedChangeListener((buttonView, isChecked) -> {
            ProcessingManager.setAppendSigningStatus(this, isChecked);
            updateState(keepOriginalName);
            formatNameReorderAdapter.checkEnabledItems();
            saveAndRefresh.run();
        });

        signingSchemes.setOnCheckedChangeListener((buttonView, isChecked) -> {
            ProcessingManager.setAppendSigningSchemes(this, isChecked);
            updateState(keepOriginalName);
            formatNameReorderAdapter.checkEnabledItems();
            saveAndRefresh.run();
        });

        timestamp.setOnCheckedChangeListener((buttonView, isChecked) -> {
            ProcessingManager.setAppendTimestamp(this, isChecked);
            updateState(keepOriginalName);
            formatNameReorderAdapter.checkEnabledItems();
            saveAndRefresh.run();
        });

        sdkVersions.setOnCheckedChangeListener((buttonView, isChecked) -> {
            ProcessingManager.setAppendSDKVersions(this, isChecked);
            updateState(keepOriginalName);
            formatNameReorderAdapter.checkEnabledItems();
            saveAndRefresh.run();
        });

        prefix.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                ProcessingManager.setPrefix(ProcessingActivity.this, s.toString());
                saveAndRefresh.run();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        suffix.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                ProcessingManager.setSuffix(ProcessingActivity.this, s.toString());
                saveAndRefresh.run();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        reset.setOnClickListener(v -> {
            formatNameReorderAdapter.resetOrder();
            saveAndRefresh.run();
        });

        BottomSheetDialog dialog = new BottomSheetDialog(this);
        dialog.setContentView(view);
        dialog.show();

        close.setOnClickListener(v -> dialog.dismiss());

        View bottomSheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);

        if (bottomSheet != null) {
            BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheet);
            behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
            behavior.setSkipCollapsed(true);
        }
    }

    void updateState(CustomSwitchItem keepOriginalName) {
        boolean isAnyFeatureEnabled = ProcessingManager.isAppendPackageNameEnabled(this)
                || ProcessingManager.isAppendVersionNameEnabled(this)
                || ProcessingManager.isAppendVersionCodeEnabled(this)
                || ProcessingManager.isAppendABIEnabled(this)
                || ProcessingManager.isAppendDPIEnabled(this)
                || ProcessingManager.isAppendLanguageEnabled(this)
                || ProcessingManager.isAppendSigningStatusEnabled(this)
                || ProcessingManager.isAppendSigningSchemesEnabled(this)
                || ProcessingManager.isAppendTimestampEnabled(this)
                || ProcessingManager.isAppendSDKVersionsEnabled(this);

        keepOriginalName.setEnabled(isAnyFeatureEnabled);

        if (!isAnyFeatureEnabled) {
            ProcessingManager.setKeepOriginalName(this, true);
            keepOriginalName.setChecked(true);
        }
    }

    String refreshFormatPreview() {
        String[] defaultPreview = {"MyApp", ".apk"};
        StringBuilder preview = new StringBuilder();

        preview.append(!ProcessingManager.getPrefix(this).isEmpty() ? ProcessingManager.getPrefix(this) + "_" : "");
        preview.append(ProcessingManager.isKeepOriginalNameEnabled(this) ? defaultPreview[0] : "");

        for (FormatNameReorderAdapter.Item item : formatNameReorderAdapter.getItems()) {
            switch (item.title) {
                case "Package Name":
                    preview.append(getString(R.string.preview_package_name));
                    break;
                case "Version Name":
                    preview.append(getString(R.string.preview_version_name));
                    break;
                case "Version Code":
                    preview.append(getString(R.string.preview_version_code));
                    break;
                case "ABI":
                    preview.append(getString(R.string.preview_abi));
                    break;
                case "DPI":
                    preview.append(getString(R.string.preview_dpi));
                    break;
                case "Language":
                    preview.append(getString(R.string.preview_language));
                    break;
                case "Signing Status":
                    preview.append(getString(R.string.preview_signing_status));
                    break;
                case "Signing Schemes":
                    preview.append(getString(R.string.preview_signing_schemes));
                    break;
                case "Timestamp":
                    preview.append(getString(R.string.preview_timestamp));
                    break;
                case "SDK Versions":
                    preview.append(getString(R.string.preview_sdk_versions));
                    break;
            }
        }

        preview.append(!ProcessingManager.getSuffix(this).isEmpty() ? "_" + ProcessingManager.getSuffix(this) : "");
        preview.append(defaultPreview[1]);

        return preview.toString();
    }
}