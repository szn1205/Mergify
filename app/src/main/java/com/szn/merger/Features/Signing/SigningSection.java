package com.szn.merger.Features.Signing;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.util.Consumer;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputEditText;
import com.szn.merger.Features.Signing.Keystore.KeystoreEntryEditor;
import com.szn.merger.Features.Signing.Keystore.KeystoreGenerator;
import com.szn.merger.Features.Signing.Keystore.KeystoreImporter;
import com.szn.merger.Features.Signing.Keystore.KeystoreManager;
import com.szn.merger.R;
import com.szn.merger.Utils.Adapter.KeystoreAdapter;
import com.szn.merger.Utils.CustomView.ChevronRowView;
import com.szn.merger.Utils.CustomView.CustomDropdownItem;
import com.szn.merger.Utils.CustomView.CustomSwitchItem;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.StringJoiner;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SigningSection {

    private static final String DEFAULT_KEYSTORE_TYPE = "PKCS12";

    private final AppCompatActivity activity;
    private final View root;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final ActivityResultLauncher<Intent> keystorePicker;

    private CustomSwitchItem signSwitch;
    private ChevronRowView signSchemes;
    private KeystoreAdapter adapter;

    private String currentKeystoreType = DEFAULT_KEYSTORE_TYPE;

    private TextInputEditText importPassword;
    private Uri selectedKeystoreUri;
    private String selectedKeystoreType, selectedKeystoreName;
    private TextView importSelectTextView, importEntryCount, errImportPassword, importFileNameView;
    private View importEntryBox;
    private ViewGroup importEntryList;
    private MaterialButton importBtnRef;
    private KeystoreImporter.Inspected inspected;
    private int inspectToken = 0;
    private final Map<String, Boolean> ready = new LinkedHashMap<>();
    private final Map<String, TextInputEditText> keyFields = new LinkedHashMap<>();
    private final Runnable inspectRunnable = this::inspectNow;

    public SigningSection(AppCompatActivity activity, View root) {
        this.activity = activity;
        this.root = root;
        keystorePicker = activity.registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> onKeystorePicked(result.getResultCode(), result.getData()));
        activity.getLifecycle().addObserver(new DefaultLifecycleObserver() {
            @Override
            public void onDestroy(@NonNull LifecycleOwner owner) {
                executor.shutdownNow();
            }
        });
        initViews();
        setupListeners();
        setupRecycler();
        loadState();
    }

    private void initViews() {
        signSwitch = root.findViewById(R.id.SignSwitch);
        signSchemes = root.findViewById(R.id.signSchemes);
    }

    private void setupListeners() {
        signSwitch.setOnCheckedChangeListener((button, isChecked) -> SigningManager.setSignEnabled(activity, isChecked));
        signSchemes.setOnClickListener(v -> showSchemesBottomSheet());
        root.findViewById(R.id.btnGenerate).setOnClickListener(v -> showGenerateBottomSheet());
        root.findViewById(R.id.btnImport).setOnClickListener(v -> showImportBottomSheet());

        root.findViewById(R.id.btnInfoSigning).setOnClickListener(v -> showInfo(R.string.title_signing,
                "Signing puts your signature on the merged APK. Android won't install an unsigned APK.\n\n"
                        + "• V1: needed for Android 6.0 and below\n"
                        + "• V2: Android 7.0+\n"
                        + "• V3 / V3.1: Android 9+ / 13+, supports key rotation\n"
                        + "• V4: Android 11+, incremental install"));

        root.findViewById(R.id.btnInfoKeystore).setOnClickListener(v -> showInfo(R.string.title_keystore,
                "A keystore holds your signing keys, protected by a password.\n\n"
                        + "• Generate: create a new one\n"
                        + "• Import: use one you already have\n\n"
                        + "Back it up. If you lose the file or password, you can't sign updates with the same key."));
    }

    private void showInfo(int title, String message) {
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(activity)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private void setupRecycler() {
        RecyclerView list = root.findViewById(R.id.keystoreRecycler);
        adapter = new KeystoreAdapter(activity, new KeystoreManager(activity).getListItems());
        list.setLayoutManager(new LinearLayoutManager(activity));
        list.setAdapter(adapter);
    }

    private void loadState() {
        signSwitch.setChecked(SigningManager.isSignEnabled(activity));
        updateSchemesLabel();
    }

    private boolean isGone() {
        return activity.isFinishing() || activity.isDestroyed();
    }

    private void showGenerateBottomSheet() {
        currentKeystoreType = DEFAULT_KEYSTORE_TYPE;

        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        View sheet = LayoutInflater.from(activity).inflate(R.layout.bottomsheet_keystore_generator, null);
        dialog.setContentView(sheet);
        dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        dialog.getBehavior().setSkipCollapsed(true);
        dialog.show();

        TextInputEditText nameInput = sheet.findViewById(R.id.keystoreNameInput);
        TextInputEditText passInput = sheet.findViewById(R.id.passwordInput);
        TextInputEditText confirmInput = sheet.findViewById(R.id.repeatPasswordInput);

        KeystoreEntryEditor editor = new KeystoreEntryEditor(activity, sheet, sheet.findViewById(R.id.sheetScroll));
        KeystoreEntryEditor.State first = new KeystoreEntryEditor.State(null);
        first.alias = "key1";

        List<KeystoreEntryEditor.State> drafts = new ArrayList<>();
        drafts.add(first);
        editor.setEntries(drafts, 0);
        editor.setSeparateKeyPassword(separateKeyPassword());

        CustomDropdownItem type = sheet.findViewById(R.id.KeystoreTypeDropdown);
        type.setOptions(activity.getResources().getStringArray(R.array.keystore_types));
        type.setDefaultOption(currentKeystoreType);
        type.setOnDismissListener(() -> {
            String selected = type.getSelectedOption();
            if (selected == null) return;
            currentKeystoreType = selected;
            editor.setSeparateKeyPassword(separateKeyPassword());
        });

        MaterialButton generateBtn = sheet.findViewById(R.id.btnGenerate);
        generateBtn.setOnClickListener(v -> {
            if (!validateKeystoreInput(nameInput, passInput, confirmInput) || !editor.validate())
                return;
            generateBtn.setEnabled(false);
            startGenerate(dialog, generateBtn, editor, textOf(nameInput), textOf(passInput));
        });
    }

    private static String textOf(TextInputEditText input) {
        return input.getText() == null ? "" : input.getText().toString().trim();
    }

    private boolean separateKeyPassword() {
        return KeystoreManager.supportsSeparateKeyPassword(currentKeystoreType.trim().split("\\s+")[0]);
    }

    private static boolean fail(TextInputEditText field, String message) {
        field.setError(message);
        field.requestFocus();
        return false;
    }

    private boolean validateKeystoreInput(TextInputEditText nameInput, TextInputEditText passInput, TextInputEditText confirmInput) {
        String name = textOf(nameInput);
        String pass = textOf(passInput);

        if (name.isEmpty()) return fail(nameInput, "Required");
        if (name.matches(".*[\\\\/:*?\"<>|].*"))
            return fail(nameInput, "Contains invalid characters");
        if (pass.length() < 6) return fail(passInput, "At least 6 characters");
        if (!pass.equals(textOf(confirmInput))) return fail(confirmInput, "Password doesn't match");
        return true;
    }

    private void startGenerate(BottomSheetDialog dialog, MaterialButton generateBtn, KeystoreEntryEditor editor, String name, String pass) {
        final String type = currentKeystoreType;
        final String signingAlias = editor.getSelectedAlias();

        final List<KeystoreGenerator.Entry> specs = new ArrayList<>();
        for (KeystoreEntryEditor.State s : editor.getEntries()) specs.add(s.toSpec());

        executor.execute(() -> {
            try {
                KeystoreManager manager = new KeystoreManager(activity);
                KeystoreGenerator generator = new KeystoreGenerator(name, pass, type);
                for (KeystoreGenerator.Entry s : specs) generator.addEntry(s);
                generator.setSigningAlias(signingAlias);

                KeystoreManager.Item item = generator.generate(manager.getFolder());
                manager.save(item);
                manager.setSelectedId(item.id);

                activity.runOnUiThread(() -> {
                    if (isGone()) return;
                    adapter.reload(manager.getListItems());
                    Toast.makeText(activity, "Keystore created: " + item.fileName, Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                });
            } catch (Exception e) {
                Log.e("KEYSTORE", "Generate failed", e);
                activity.runOnUiThread(() -> {
                    if (isGone()) return;
                    generateBtn.setEnabled(true);
                    String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                    Toast.makeText(activity, "Failed: " + msg, Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void onKeystorePicked(int resultCode, Intent data) {
        if (resultCode != Activity.RESULT_OK || data == null) return;

        selectedKeystoreUri = data.getData();
        selectedKeystoreName = getFileName(selectedKeystoreUri);
        selectedKeystoreType = guessTypeFromName(selectedKeystoreName);

        if (importSelectTextView != null) importSelectTextView.setText(selectedKeystoreName);
        if (importFileNameView != null) importFileNameView.setVisibility(View.VISIBLE);
        inspectNow();
    }

    private static String guessTypeFromName(String name) {
        if (name == null) return null;

        String l = name.toLowerCase(Locale.ROOT);
        if (l.endsWith(".jks")) return "JKS";
        if (l.endsWith(".bks")) return "BKS";
        if (l.endsWith(".uber") || l.endsWith(".ubr")) return "UBER";
        if (l.endsWith(".bcfks")) return "BCFKS";
        if (l.endsWith(".p12") || l.endsWith(".pfx")) return "PKCS12";
        return null;
    }

    private void openSAF() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("*/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        keystorePicker.launch(intent);
    }

    private boolean validateImport(String storePass) {
        if (selectedKeystoreUri == null) {
            Toast.makeText(activity, "Select keystore first", Toast.LENGTH_SHORT).show();
            return false;
        }

        if (storePass.isEmpty()) return fail(importPassword, "Password required");
        return true;
    }

    private void startImport(BottomSheetDialog dialog, MaterialButton importBtn, String storePass) {
        final Uri uri = selectedKeystoreUri;
        final String fileName = selectedKeystoreName;
        final String typeHint = selectedKeystoreType;
        final Map<String, String> keyPasswords = collectKeyPasswords();

        importBtn.setEnabled(false);

        executor.execute(() -> {
            try {
                KeystoreManager manager = new KeystoreManager(activity);
                KeystoreManager.Item item = new KeystoreImporter(activity).importKeystore(uri, fileName, storePass, keyPasswords, typeHint);
                manager.save(item);
                manager.setSelectedId(item.id);

                activity.runOnUiThread(() -> {
                    if (isGone()) return;
                    adapter.reload(manager.getListItems());
                    Toast.makeText(activity, "Imported (" + item.type + ")", Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                });
            } catch (Exception e) {
                Log.e("KEYSTORE", "Import failed", e);
                activity.runOnUiThread(() -> {
                    if (isGone()) return;
                    updateImportButton();
                    String msg = e.getMessage() != null ? e.getMessage() : "Import failed";
                    Toast.makeText(activity, msg, Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private String getFileName(Uri uri) {
        String result = null;

        if ("content".equals(uri.getScheme())) {
            try (Cursor cursor = activity.getContentResolver().query(uri, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (index >= 0) result = cursor.getString(index);
                }
            }
        }

        if (result == null) {
            result = uri.getPath();
            if (result != null) {
                int cut = result.lastIndexOf('/');
                if (cut != -1) result = result.substring(cut + 1);
            }
        }

        return result;
    }

    private void showImportBottomSheet() {
        selectedKeystoreUri = null;
        selectedKeystoreName = null;
        selectedKeystoreType = null;
        inspected = null;
        ready.clear();
        keyFields.clear();

        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        View sheet = LayoutInflater.from(activity).inflate(R.layout.bottomsheet_keystore_import, null);
        dialog.setContentView(sheet);
        dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        dialog.getBehavior().setSkipCollapsed(true);
        dialog.show();

        importPassword = dialog.findViewById(R.id.importPasswordInput);
        importSelectTextView = dialog.findViewById(R.id.importSelectText);
        importFileNameView = dialog.findViewById(R.id.importFileName);
        importEntryBox = dialog.findViewById(R.id.importEntryBox);
        importEntryList = dialog.findViewById(R.id.importEntryList);
        importEntryCount = dialog.findViewById(R.id.importEntryCount);
        errImportPassword = dialog.findViewById(R.id.errImportPassword);

        MaterialCardView importCard = dialog.findViewById(R.id.importKeystore);
        MaterialButton importBtn = dialog.findViewById(R.id.btnImport);
        importBtnRef = importBtn;
        importBtn.setEnabled(false);

        dialog.setOnDismissListener(d -> {
            inspectToken++;
            importFileNameView = null;
            importSelectTextView = null;
            importEntryBox = null;
            importEntryList = null;
            importEntryCount = null;
            errImportPassword = null;
            importBtnRef = null;
            inspected = null;
        });

        importCard.setOnClickListener(v -> openSAF());

        onTextChanged(importPassword, typed -> {
            resetEntries();
            importPassword.removeCallbacks(inspectRunnable);
            importPassword.postDelayed(inspectRunnable, 600);
        });

        importBtn.setOnClickListener(v -> {
            String storePass = importPassword.getText() == null ? "" : importPassword.getText().toString();
            if (!validateImport(storePass)) return;
            startImport(dialog, importBtn, storePass);
        });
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

    private void inspectNow() {
        resetEntries();
        if (errImportPassword != null) errImportPassword.setVisibility(View.GONE);
        if (selectedKeystoreUri == null || importPassword == null) return;

        final String storePass = importPassword.getText() == null ? "" : importPassword.getText().toString();
        if (storePass.isEmpty()) return;

        final int token = ++inspectToken;
        final Uri uri = selectedKeystoreUri;
        final String hint = selectedKeystoreType;

        executor.execute(() -> {
            try {
                KeystoreImporter.Inspected ins = new KeystoreImporter(activity).inspect(uri, storePass, hint);
                activity.runOnUiThread(() -> {
                    if (isGone() || token != inspectToken || importEntryList == null) return;
                    showEntries(ins, storePass);
                });
            } catch (Exception e) {
                activity.runOnUiThread(() -> {
                    if (isGone() || token != inspectToken || errImportPassword == null) return;
                    errImportPassword.setText(e.getMessage());
                    errImportPassword.setVisibility(View.VISIBLE);
                });
            }
        });
    }

    private void showEntries(KeystoreImporter.Inspected ins, String storePass) {
        inspected = ins;
        ready.clear();
        keyFields.clear();
        importEntryList.removeAllViews();

        LayoutInflater inf = LayoutInflater.from(activity);

        for (KeystoreImporter.EntryInfo e : ins.entries) {
            View card = inf.inflate(R.layout.item_import_entry, importEntryList, false);
            ((TextView) card.findViewById(R.id.entryAlias)).setText(e.alias);
            ((TextView) card.findViewById(R.id.entryInfo)).setText(e.info);

            TextInputEditText field = card.findViewById(R.id.entryKeyPass);
            TextView err = card.findViewById(R.id.entryError);

            card.findViewById(R.id.entryKeyPassBox).setVisibility(ins.separateKeyPass() ? View.VISIBLE : View.GONE);

            boolean ok = ins.unlocks(e.alias, storePass);
            ready.put(e.alias, ok);
            keyFields.put(e.alias, field);
            bindStatus(card, ok);

            onTextChanged(field, typed -> {
                boolean now = ins.unlocks(e.alias, typed.isEmpty() ? storePass : typed);

                ready.put(e.alias, now);
                bindStatus(card, now);
                err.setText("Wrong key password");
                err.setVisibility(!now && !typed.isEmpty() ? View.VISIBLE : View.GONE);
                updateImportButton();
            });

            importEntryList.addView(card);
        }

        importEntryCount.setText(ins.entries.size() + " entries");
        importEntryBox.setVisibility(View.VISIBLE);
        updateImportButton();
    }

    private void bindStatus(View card, boolean isReady) {
        ImageView icon = card.findViewById(R.id.entryStatusIcon);
        TextView text = card.findViewById(R.id.entryStatusText);
        int color = MaterialColors.getColor(card, isReady ? com.google.android.material.R.attr.colorPrimaryFixed : com.google.android.material.R.attr.colorErrorContainer);

        text.setText(isReady ? "Ready" : "Locked");
        text.setTextColor(color);
        icon.setVisibility(isReady ? View.GONE : View.VISIBLE);
    }

    private void updateImportButton() {
        if (importBtnRef != null)
            importBtnRef.setEnabled(inspected != null && ready.containsValue(true));
    }

    private void resetEntries() {
        inspected = null;
        ready.clear();
        keyFields.clear();
        if (importEntryList != null) importEntryList.removeAllViews();
        if (importEntryBox != null) importEntryBox.setVisibility(View.GONE);
        updateImportButton();
    }

    private Map<String, String> collectKeyPasswords() {
        Map<String, String> out = new LinkedHashMap<>();

        for (Map.Entry<String, TextInputEditText> en : keyFields.entrySet()) {
            CharSequence t = en.getValue().getText();
            out.put(en.getKey(), t == null ? "" : t.toString());
        }

        return out;
    }

    private void showSchemesBottomSheet() {
        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        View sheet = LayoutInflater.from(activity).inflate(R.layout.bottomsheet_sign_schemes, null);
        dialog.setContentView(sheet);
        dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        dialog.getBehavior().setSkipCollapsed(true);

        bindScheme(sheet, R.id.checkV1, R.id.V1Card, SigningManager.isV1Enabled(activity), on -> SigningManager.setV1Enabled(activity, on));
        bindScheme(sheet, R.id.checkV2, R.id.V2Card, SigningManager.isV2Enabled(activity), on -> SigningManager.setV2Enabled(activity, on));
        bindScheme(sheet, R.id.checkV3, R.id.V3Card, SigningManager.isV3Enabled(activity), on -> SigningManager.setV3Enabled(activity, on));
        bindScheme(sheet, R.id.checkV4, R.id.V4Card, SigningManager.isV4Enabled(activity), on -> SigningManager.setV4Enabled(activity, on));
        bindScheme(sheet, R.id.checkV3_1, R.id.V3_1Card, SigningManager.isV3_1Enabled(activity), on -> SigningManager.setV3_1Enabled(activity, on));

        dialog.setOnDismissListener(d -> updateSchemesLabel());
        dialog.show();
    }

    private static void bindScheme(View sheet, int checkId, int cardId, boolean checked, Consumer<Boolean> save) {
        MaterialCheckBox box = sheet.findViewById(checkId);
        box.setChecked(checked);
        box.setOnCheckedChangeListener((button, isChecked) -> save.accept(isChecked));
        sheet.findViewById(cardId).setOnClickListener(v -> box.performClick());
    }

    private void updateSchemesLabel() {
        StringJoiner schemes = new StringJoiner(", ");

        if (SigningManager.isV1Enabled(activity)) schemes.add("V1");
        if (SigningManager.isV2Enabled(activity)) schemes.add("V2");
        if (SigningManager.isV3Enabled(activity)) schemes.add("V3");
        if (SigningManager.isV3_1Enabled(activity)) schemes.add("V3.1");
        if (SigningManager.isV4Enabled(activity)) schemes.add("V4");

        signSchemes.setSubtitle(schemes.length() > 0 ? schemes.toString() : "None");
    }
}
