package com.szn.merger.Features.Processing;

import android.app.Activity;
import android.content.Intent;
import android.content.UriPermission;
import android.net.Uri;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.util.Consumer;
import androidx.documentfile.provider.DocumentFile;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.szn.merger.R;
import com.szn.merger.Utils.Adapter.FormatNameReorderAdapter;
import com.szn.merger.Utils.CustomView.ChevronRowView;
import com.szn.merger.Utils.CustomView.CustomDropdownItem;
import com.szn.merger.Utils.CustomView.CustomSwitchItem;

import java.io.File;

public class ProcessingSection {

    private final AppCompatActivity activity;
    private final View root;
    private final ActivityResultLauncher<Intent> folderPicker;

    private ChevronRowView outputDir, formatName;
    private MaterialCardView compressionCard;
    private CustomDropdownItem compressionLevel;
    private CustomSwitchItem extractNativeLibs;
    private FormatNameReorderAdapter reorderAdapter;
    private TextInputEditText pathInput;

    public ProcessingSection(AppCompatActivity activity, View root) {
        this.activity = activity;
        this.root = root;
        folderPicker = activity.registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> onFolderPicked(result.getResultCode(), result.getData()));
        initViews();
        loadState();
        setupListeners();
    }

    private void initViews() {
        outputDir = root.findViewById(R.id.card_output_directory);
        formatName = root.findViewById(R.id.card_file_name_prefix_suffix);
        compressionCard = root.findViewById(R.id.card_compression_level);
        compressionLevel = root.findViewById(R.id.compression_level_dropdown);
        extractNativeLibs = root.findViewById(R.id.extract_native_libs);
    }

    private void loadState() {
        if (ProcessingManager.isSaveToOriginalPathEnabled(activity)) {
            outputDir.setSubtitle(activity.getString(R.string.save_to_original_path_preview));
        } else {
            outputDir.setSubtitle(savedPath());
        }

        formatName.setSubtitle(ProcessingManager.getFormatName(activity));
        extractNativeLibs.setChecked(Boolean.parseBoolean(ProcessingManager.isExtractNativeLibs(activity)));
        compressionLevel.setOptions("1", "2", "3", "4", "5", "6", "7", "8", "9");
        compressionLevel.setDefaultOption(String.valueOf(ProcessingManager.getCompressionLevel(activity)));
    }

    private void setupListeners() {
        extractNativeLibs.setOnCheckedChangeListener((button, isChecked) ->
                ProcessingManager.setExtractNativeLibs(activity, isChecked));
        outputDir.setOnClickListener(v -> showPathDialog());
        formatName.setOnClickListener(v -> showFormatNameBottomSheet());
        compressionLevel.setInternalClickEnabled(false);
        compressionCard.setOnClickListener(v -> compressionLevel.open());
        compressionLevel.setOnDismissListener(() -> ProcessingManager.saveCompressionLevel(activity,
                Integer.parseInt(compressionLevel.getSelectedOption())));

        root.findViewById(R.id.btnInfoOutput).setOnClickListener(v -> showInfo(activity.getString(R.string.output),
                activity.getString(R.string.output_info_message)));
        root.findViewById(R.id.btnInfoOptions).setOnClickListener(v -> showInfo(activity.getString(R.string.options),
                activity.getString(R.string.options_info_message)));
    }

    private void showInfo(String title, String message) {
        new MaterialAlertDialogBuilder(activity)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private String savedPath() {
        return ProcessingManager.isUsingUriDir(activity)
                ? ProcessingManager.getDirUri(activity)
                : ProcessingManager.getDirPath(activity);
    }

    private void onFolderPicked(int resultCode, Intent data) {
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) return;

        Uri uri = data.getData();
        int flags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        activity.getContentResolver().takePersistableUriPermission(uri, flags);
        if (pathInput != null) pathInput.setText(uri.toString());
    }

    private void showPathDialog() {
        View view = activity.getLayoutInflater().inflate(R.layout.dialog_output_path, null);

        TextInputEditText input = view.findViewById(R.id.input);
        TextInputLayout inputLayout = view.findViewById(R.id.inputLayout);
        MaterialCardView inputCard = view.findViewById(R.id.inputCard);
        MaterialButton btnConfirm = view.findViewById(R.id.buttonConfirm);
        MaterialButton btnCancel = view.findViewById(R.id.buttonCancel);
        TextView helper = view.findViewById(R.id.pathHelper);
        pathInput = input;

        int normalColor = MaterialColors.getColor(inputCard, com.google.android.material.R.attr.colorSurfaceContainer);
        int errorColor = MaterialColors.getColor(inputCard, com.google.android.material.R.attr.colorErrorContainer);

        input.setText(ProcessingManager.isSaveToOriginalPathEnabled(activity) ? "" : savedPath());
        showPathError(helper, inputCard, validatePath(textOf(input)), normalColor, errorColor);
        updateEndIcon(inputLayout, input);

        onTextChanged(input, text -> {
            updateEndIcon(inputLayout, input);
            showPathError(helper, inputCard, validatePath(text.trim()), normalColor, errorColor);
        });

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity).setView(view).create();
        dialog.show();

        btnCancel.setOnClickListener(v -> dialog.dismiss());
        btnConfirm.setOnClickListener(v -> {
            String path = textOf(input);

            if (path.isEmpty()) {
                ProcessingManager.setSaveToOriginalPath(activity, true);
                outputDir.setSubtitle(activity.getString(R.string.save_to_original_path_preview));
                dialog.dismiss();
                return;
            }

            String error = validatePath(path);
            if (error != null) {
                showPathError(helper, inputCard, error, normalColor, errorColor);
                return;
            }

            boolean isUri = path.startsWith("content://");
            if (isUri) ProcessingManager.saveDirUri(activity, path);
            else ProcessingManager.saveDirPath(activity, path);
            ProcessingManager.setUsingUriDir(activity, isUri);
            ProcessingManager.setSaveToOriginalPath(activity, false);

            outputDir.setSubtitle(path);
            dialog.dismiss();
        });
    }

    private void showPathError(TextView helper, MaterialCardView card, String error, int normalColor, int errorColor) {
        boolean invalid = error != null;
        helper.setText(invalid ? error : activity.getString(R.string.leave_empty_original_path));
        helper.setTextColor(MaterialColors.getColor(helper, invalid
                ? androidx.appcompat.R.attr.colorError
                : com.google.android.material.R.attr.colorOnSurfaceVariant));
        card.setCardBackgroundColor(invalid ? errorColor : normalColor);
    }

    private String validatePath(String path) {
        if (path.isEmpty()) return null;

        if (path.startsWith("content://")) {
            Uri uri = Uri.parse(path);
            boolean granted = false;
            for (UriPermission p : activity.getContentResolver().getPersistedUriPermissions()) {
                if (p.getUri().equals(uri) && p.isWritePermission()) {
                    granted = true;
                    break;
                }
            }
            if (!granted) return activity.getString(R.string.path_error_access_revoked);

            DocumentFile doc = DocumentFile.fromTreeUri(activity, uri);
            if (doc == null || !doc.exists()) return activity.getString(R.string.path_error_folder_not_found);
            if (!doc.isDirectory()) return activity.getString(R.string.path_error_not_a_folder);
            if (!doc.canWrite()) return activity.getString(R.string.path_error_no_write_access);
            return null;
        }

        if (!path.startsWith("/")) return activity.getString(R.string.path_error_must_start_with_slash);

        File dir = new File(path);
        if (!dir.exists()) return activity.getString(R.string.path_error_folder_not_found);
        if (!dir.isDirectory()) return activity.getString(R.string.path_error_not_a_folder);
        if (!dir.canWrite()) return activity.getString(R.string.path_error_no_write_access);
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
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                folderPicker.launch(intent);
            });
        }
    }

    private void showFormatNameBottomSheet() {
        View view = activity.getLayoutInflater().inflate(R.layout.bottomsheet_format_name, null);

        TextInputEditText prefix = view.findViewById(R.id.inputPrefix);
        TextInputEditText suffix = view.findViewById(R.id.inputSuffix);
        TextView preview = view.findViewById(R.id.preview);
        ImageButton reset = view.findViewById(R.id.resetOrder);
        ImageButton close = view.findViewById(R.id.buttonClose);
        RecyclerView list = view.findViewById(R.id.reorderList);

        reorderAdapter = new FormatNameReorderAdapter(activity);
        list.setLayoutManager(new LinearLayoutManager(activity));
        list.setAdapter(reorderAdapter);
        reorderAdapter.attachDragSupport(list);

        Runnable saveAndRefresh = () -> {
            String format = buildPreview();
            ProcessingManager.saveFormatName(activity, format);
            formatName.setSubtitle(format);
            preview.setText(format);
        };

        prefix.setText(ProcessingManager.getPrefix(activity));
        suffix.setText(ProcessingManager.getSuffix(activity));
        preview.setText(buildPreview());

        reorderAdapter.setOnOrderChangedListener(() -> saveAndRefresh.run());
        onTextChanged(prefix, text -> {
            ProcessingManager.setPrefix(activity, text);
            saveAndRefresh.run();
        });
        onTextChanged(suffix, text -> {
            ProcessingManager.setSuffix(activity, text);
            saveAndRefresh.run();
        });
        reset.setOnClickListener(v -> {
            reorderAdapter.resetOrder();
            saveAndRefresh.run();
        });

        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        dialog.setContentView(view);
        dialog.getBehavior().setSkipCollapsed(true);
        dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        close.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    private String buildPreview() {
        StringBuilder preview = new StringBuilder();
        String prefix = ProcessingManager.getPrefix(activity);
        String suffix = ProcessingManager.getSuffix(activity);

        if (!prefix.isEmpty()) preview.append(prefix).append("_");

        for (FormatNameReorderAdapter.Item item : reorderAdapter.getItems()) {
            if (!item.enabled) continue;

            String part;
            switch (item.key) {
                case "Original Name":
                    part = "MyApp";
                    break;
                case "Package Name":
                    part = activity.getString(R.string.preview_package_name);
                    break;
                case "Version Name":
                    part = activity.getString(R.string.preview_version_name);
                    break;
                case "Version Code":
                    part = activity.getString(R.string.preview_version_code);
                    break;
                case "ABI":
                    part = activity.getString(R.string.preview_abi);
                    break;
                case "DPI":
                    part = activity.getString(R.string.preview_dpi);
                    break;
                case "Language":
                    part = activity.getString(R.string.preview_language);
                    break;
                case "Signing Status":
                    part = activity.getString(R.string.preview_signing_status);
                    break;
                case "Signing Schemes":
                    part = activity.getString(R.string.preview_signing_schemes);
                    break;
                case "Timestamp":
                    part = activity.getString(R.string.preview_timestamp);
                    break;
                case "SDK Versions":
                    part = activity.getString(R.string.preview_sdk_versions);
                    break;
                default:
                    continue;
            }

            if (preview.length() > 0 && preview.charAt(preview.length() - 1) != '_' && !part.startsWith("_")) {
                preview.append("_");
            }
            preview.append(part);
        }

        if (!suffix.isEmpty()) preview.append("_").append(suffix);
        return preview.append(".apk").toString();
    }

    private static String textOf(TextInputEditText input) {
        return input.getText() == null ? "" : input.getText().toString().trim();
    }

    private static void onTextChanged(TextInputEditText input, Consumer<String> callback) {
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                callback.accept(s.toString());
            }
        });
    }
}