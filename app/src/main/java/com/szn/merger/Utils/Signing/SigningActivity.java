package com.szn.merger.Utils.Signing;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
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
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputEditText;
import com.szn.merger.CustomSwitchItem;
import com.szn.merger.R;
import com.szn.merger.ThemeManager;
import com.szn.merger.Utils.CustomView.CustomDropdownItem;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.StringJoiner;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SigningActivity extends AppCompatActivity {

    private CustomSwitchItem signSwitch;
    TextInputEditText keystoreNameInput, alias, password, confirmPassword, importPassword, commonNameInput, organizationInput, organizationalUnitInput, localityInput, stateInput, countryInput;
    private MaterialCardView signSchemes;
    private MaterialCheckBox V1, V2, V3, V4, V3_1;
    private TextView currentSchemes;
    private MaterialToolbar toolbar;
    private RecyclerView keystoreRecycler;
    private KeystoreAdapter adapter;
    private MaterialButton btnGenerate, btnImport;

    private String keystoreName, aliasName, pass, confirm, importPass, importAliasValue, importKeyPass;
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

    private static final String DEFAULT_KEYSTORE_TYPE = "PKCS12";
    private String currentKeystoreType = DEFAULT_KEYSTORE_TYPE;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.applyTheme(this);
        ThemeManager.applyLanguage(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.signing_layout);
        initView();
        setupListener();
        setupRecycler();
        loadState();
        updatePlaceholder();
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }

    private void initView() {
        signSwitch = findViewById(R.id.SignSwitch);
        signSchemes = findViewById(R.id.signSchemes);
        currentSchemes = findViewById(R.id.currentSchemes);
        toolbar = findViewById(R.id.toolbar);
        keystoreRecycler = findViewById(R.id.keystoreRecycler);
        btnGenerate = findViewById(R.id.btnGenerate);
        btnImport = findViewById(R.id.btnImport);
    }

    private void setupListener() {
        signSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> SigningManager.setSignEnabled(this, isChecked));
        signSchemes.setOnClickListener(v -> showSchemesBottomSheet());
        toolbar.setNavigationOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
        btnGenerate.setOnClickListener(v -> showGenerateBottomSheet());
        btnImport.setOnClickListener(v -> showImportBottomSheet());
    }

    private void setupRecycler() {
        KeystoreManager manager = new KeystoreManager(this);
        adapter = new KeystoreAdapter(this, manager.getListItems());
        keystoreRecycler.setLayoutManager(new LinearLayoutManager(this));
        keystoreRecycler.setAdapter(adapter);
    }

    private void showGenerateBottomSheet() {
        currentKeystoreType = DEFAULT_KEYSTORE_TYPE;

        BottomSheetDialog dialog = new BottomSheetDialog(this);
        View root = LayoutInflater.from(this).inflate(R.layout.keystore_generator_bottom_sheet, null);
        dialog.setContentView(root);
        dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        dialog.getBehavior().setSkipCollapsed(true);
        dialog.show();

        keystoreNameInput = root.findViewById(R.id.keystoreNameInput);
        password = root.findViewById(R.id.passwordInput);
        confirmPassword = root.findViewById(R.id.repeatPasswordInput);

        KeystoreEntryEditor editor = new KeystoreEntryEditor(this, root, root.findViewById(R.id.sheetScroll));
        KeystoreEntryEditor.State first = new KeystoreEntryEditor.State(null);
        first.alias = "key1";

        List<KeystoreEntryEditor.State> drafts = new ArrayList<>();
        drafts.add(first);
        editor.setEntries(drafts, 0);
        editor.setSeparateKeyPassword(separateKeyPassword());

        CustomDropdownItem type = root.findViewById(R.id.KeystoreTypeDropdown);
        type.setOptions(getResources().getStringArray(R.array.keystore_types));
        type.setDefaultOption(currentKeystoreType);
        type.setOnDismissListener(() -> {
            String selected = type.getSelectedOption();
            if (selected == null) return;
            currentKeystoreType = selected;
            editor.setSeparateKeyPassword(separateKeyPassword());
        });

        MaterialButton generateBtn = root.findViewById(R.id.btnGenerate);
        generateBtn.setOnClickListener(v -> {
            keystoreName = textOf(keystoreNameInput);
            pass = textOf(password);
            confirm = textOf(confirmPassword);

            if (!validateKeystoreInput() || !editor.validate()) return;
            generateBtn.setEnabled(false);
            startGenerate(dialog, generateBtn, editor);
        });
    }

    private static String textOf(TextInputEditText input) {
        return input.getText() == null ? "" : input.getText().toString().trim();
    }

    private boolean separateKeyPassword() {
        return KeystoreManager.supportsSeparateKeyPassword(currentKeystoreType.trim().split("\\s+")[0]);
    }

    private boolean validateKeystoreInput() {
        if (keystoreName.isEmpty()) {
            keystoreNameInput.setError("Required");
            keystoreNameInput.requestFocus();
            return false;
        }

        if (keystoreName.matches(".*[\\\\/:*?\"<>|].*")) {
            keystoreNameInput.setError("Contains invalid characters");
            keystoreNameInput.requestFocus();
            return false;
        }

        if (pass.length() < 6) {
            password.setError("At least 6 characters");
            password.requestFocus();
            return false;
        }

        if (!pass.equals(confirm)) {
            confirmPassword.setError("Password doesn't match");
            confirmPassword.requestFocus();
            return false;
        }

        return true;
    }

    private void startGenerate(BottomSheetDialog dialog, MaterialButton generateBtn, KeystoreEntryEditor editor) {
        final String name = keystoreName;
        final String passValue = pass;
        final String type = currentKeystoreType;
        final String signingAlias = editor.getSelectedAlias();

        final List<KeystoreGenerator.Entry> specs = new ArrayList<>();
        for (KeystoreEntryEditor.State s : editor.getEntries()) specs.add(s.toSpec());

        executor.execute(() -> {
            try {
                KeystoreManager manager = new KeystoreManager(this);
                KeystoreGenerator generator = new KeystoreGenerator(name, passValue, type);
                for (KeystoreGenerator.Entry s : specs) generator.addEntry(s);
                generator.setSigningAlias(signingAlias);

                KeystoreManager.Item item = generator.generate(manager.getFolder());
                manager.save(item);
                manager.setSelectedId(item.id);

                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    adapter.reload(manager.getListItems());
                    Toast.makeText(this, "Keystore created: " + item.fileName, Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                });
            } catch (Exception e) {
                Log.e("KEYSTORE", "Generate failed", e);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    generateBtn.setEnabled(true);
                    String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                    Toast.makeText(this, "Failed: " + msg, Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private final ActivityResultLauncher<Intent> keystorePicker = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() != RESULT_OK || result.getData() == null) return;

                selectedKeystoreUri = result.getData().getData();
                selectedKeystoreName = getFileName(selectedKeystoreUri);
                selectedKeystoreType = guessTypeFromName(selectedKeystoreName);

                if (importSelectTextView != null)
                    importSelectTextView.setText(selectedKeystoreName);
                if (importFileNameView != null) importFileNameView.setVisibility(View.VISIBLE);
                inspectNow();
            }
    );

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

    private boolean validateImport() {
        if (selectedKeystoreUri == null) {
            Toast.makeText(this, "Select keystore first", Toast.LENGTH_SHORT).show();
            return false;
        }

        if (importPass == null || importPass.isEmpty()) {
            importPassword.setError("Password required");
            importPassword.requestFocus();
            return false;
        }

        return true;
    }

    private void startImport(BottomSheetDialog dialog, MaterialButton importBtn) {
        final Uri uri = selectedKeystoreUri;
        final String fileName = selectedKeystoreName;
        final String storePass = importPass;
        final String typeHint = selectedKeystoreType;
        final Map<String, String> keyPasswords = collectKeyPasswords();

        importBtn.setEnabled(false);

        executor.execute(() -> {
            try {
                KeystoreManager manager = new KeystoreManager(this);
                KeystoreManager.Item item = new KeystoreImporter(this).importKeystore(uri, fileName, storePass, keyPasswords, typeHint);
                manager.save(item);
                manager.setSelectedId(item.id);

                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    adapter.reload(manager.getListItems());
                    Toast.makeText(this, "Imported (" + item.type + ")", Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                });
            } catch (Exception e) {
                Log.e("KEYSTORE", "Import failed", e);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    updateImportButton();
                    String msg = e.getMessage() != null ? e.getMessage() : "Import failed";
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private String getFileName(Uri uri) {
        String result = null;

        if ("content".equals(uri.getScheme())) {
            try (android.database.Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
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

        BottomSheetDialog bottomSheetDialog = new BottomSheetDialog(this);
        View bottomSheetView = LayoutInflater.from(this).inflate(R.layout.keystore_import_bottom_sheet, null);
        bottomSheetDialog.setContentView(bottomSheetView);
        bottomSheetDialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        bottomSheetDialog.getBehavior().setSkipCollapsed(true);
        bottomSheetDialog.show();

        importPassword = bottomSheetDialog.findViewById(R.id.importPasswordInput);
        importSelectTextView = bottomSheetDialog.findViewById(R.id.importSelectText);
        importFileNameView = bottomSheetDialog.findViewById(R.id.importFileName);
        importEntryBox = bottomSheetDialog.findViewById(R.id.importEntryBox);
        importEntryList = bottomSheetDialog.findViewById(R.id.importEntryList);
        importEntryCount = bottomSheetDialog.findViewById(R.id.importEntryCount);
        errImportPassword = bottomSheetDialog.findViewById(R.id.errImportPassword);

        MaterialCardView importCard = bottomSheetDialog.findViewById(R.id.importKeystore);
        MaterialButton importBtn = bottomSheetDialog.findViewById(R.id.btnImport);
        importBtnRef = importBtn;
        importBtn.setEnabled(false);

        bottomSheetDialog.setOnDismissListener(d -> {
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

        importPassword.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                resetEntries();
                importPassword.removeCallbacks(inspectRunnable);
                importPassword.postDelayed(inspectRunnable, 600);
            }
        });

        importBtn.setOnClickListener(v -> {
            importPass = importPassword.getText() == null ? "" : importPassword.getText().toString();
            if (!validateImport()) return;
            startImport(bottomSheetDialog, importBtn);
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
                KeystoreImporter.Inspected ins = new KeystoreImporter(this).inspect(uri, storePass, hint);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || token != inspectToken || importEntryList == null)
                        return;
                    showEntries(ins, storePass);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || token != inspectToken || errImportPassword == null)
                        return;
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

        LayoutInflater inf = LayoutInflater.from(this);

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

            field.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int a, int b, int c) {
                }

                @Override
                public void onTextChanged(CharSequence s, int a, int b, int c) {
                }

                @Override
                public void afterTextChanged(Editable s) {
                    String typed = s.toString();
                    boolean now = ins.unlocks(e.alias, typed.isEmpty() ? storePass : typed);

                    ready.put(e.alias, now);
                    bindStatus(card, now);
                    err.setText("Wrong key password");
                    err.setVisibility(!now && !typed.isEmpty() ? View.VISIBLE : View.GONE);
                    updateImportButton();
                }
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
        int color = MaterialColors.getColor(card, isReady ? com.google.android.material.R.attr.colorPrimary : com.google.android.material.R.attr.colorError);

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
        BottomSheetDialog bottomSheetDialog = new BottomSheetDialog(this);
        View bottomSheetView = LayoutInflater.from(this).inflate(R.layout.sign_schemes_sheet, null);
        bottomSheetDialog.setContentView(bottomSheetView);
        bottomSheetDialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        bottomSheetDialog.getBehavior().setSkipCollapsed(true);
        bottomSheetDialog.show();

        V1 = bottomSheetView.findViewById(R.id.checkV1);
        V2 = bottomSheetView.findViewById(R.id.checkV2);
        V3 = bottomSheetView.findViewById(R.id.checkV3);
        V4 = bottomSheetView.findViewById(R.id.checkV4);
        V3_1 = bottomSheetView.findViewById(R.id.checkV3_1);

        MaterialButton doneButton = bottomSheetView.findViewById(R.id.doneButton);
        restoreState();

        MaterialCardView V1Card = bottomSheetView.findViewById(R.id.V1Card), V2Card = bottomSheetView.findViewById(R.id.V2Card), V3Card = bottomSheetView.findViewById(R.id.V3Card), V4Card = bottomSheetView.findViewById(R.id.V4Card), V3_1Card = bottomSheetView.findViewById(R.id.V3_1Card);

        V1Card.setOnClickListener(v -> V1.performClick());
        V2Card.setOnClickListener(v -> V2.performClick());
        V3Card.setOnClickListener(v -> V3.performClick());
        V4Card.setOnClickListener(v -> V4.performClick());
        V3_1Card.setOnClickListener(v -> V3_1.performClick());

        V1.setOnCheckedChangeListener((buttonView, isChecked) -> SigningManager.setV1Enabled(this, isChecked));
        V2.setOnCheckedChangeListener((buttonView, isChecked) -> SigningManager.setV2Enabled(this, isChecked));
        V3.setOnCheckedChangeListener((buttonView, isChecked) -> SigningManager.setV3Enabled(this, isChecked));
        V4.setOnCheckedChangeListener((buttonView, isChecked) -> SigningManager.setV4Enabled(this, isChecked));
        V3_1.setOnCheckedChangeListener((buttonView, isChecked) -> SigningManager.setV3_1Enabled(this, isChecked));

        doneButton.setOnClickListener(v -> {
            updatePlaceholder();
            bottomSheetDialog.dismiss();
        });
    }

    private void restoreState() {
        V1.setChecked(SigningManager.isV1Enabled(this));
        V2.setChecked(SigningManager.isV2Enabled(this));
        V3.setChecked(SigningManager.isV3Enabled(this));
        V4.setChecked(SigningManager.isV4Enabled(this));
        V3_1.setChecked(SigningManager.isV3_1Enabled(this));
    }

    private void updatePlaceholder() {
        StringJoiner schemes = new StringJoiner(", ");

        if (SigningManager.isV1Enabled(this)) schemes.add("V1");
        if (SigningManager.isV2Enabled(this)) schemes.add("V2");
        if (SigningManager.isV3Enabled(this)) schemes.add("V3");
        if (SigningManager.isV3_1Enabled(this)) schemes.add("V3.1");
        if (SigningManager.isV4Enabled(this)) schemes.add("V4");

        currentSchemes.setText(schemes.length() > 0 ? schemes.toString() : "None");
    }

    private void loadState() {
        signSwitch.setChecked(SigningManager.isSignEnabled(this));
    }
}