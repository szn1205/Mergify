package com.szn.merger.Utils.Adapter;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.Formatter;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.core.util.Consumer;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.radiobutton.MaterialRadioButton;
import com.szn.merger.Features.Signing.Keystore.KeystoreEntryEditor;
import com.szn.merger.Features.Signing.Keystore.KeystoreGenerator;
import com.szn.merger.Features.Signing.Keystore.KeystoreManager;
import com.szn.merger.Features.Signing.SigningManager;
import com.szn.merger.R;
import com.szn.merger.Utils.CustomView.CustomDropdownItem;
import com.szn.merger.Utils.CustomView.CustomInfoCard;
import com.szn.merger.Utils.Helpers.Utils;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.cert.Certificate;
import java.security.cert.CertificateExpiredException;
import java.security.cert.CertificateNotYetValidException;
import java.security.cert.X509Certificate;
import java.security.interfaces.ECPublicKey;
import java.security.interfaces.RSAPublicKey;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class KeystoreAdapter extends RecyclerView.Adapter<KeystoreAdapter.ViewHolder> {

    private static final int MAX_ENTRIES = 10;

    private final Context context;
    private final KeystoreManager manager;
    private final List<KeystoreManager.Item> items = new ArrayList<>();

    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "keystore-edit");
        t.setDaemon(true);
        return t;
    });
    private final Handler main = new Handler(Looper.getMainLooper());

    private int selectedPosition = 0;

    public KeystoreAdapter(Context context, List<KeystoreManager.Item> items) {
        this.context = context;
        this.manager = new KeystoreManager(context);
        this.items.addAll(items);
        restoreSelection();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_keystore, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        KeystoreManager.Item item = items.get(position);

        holder.title.setText(item.name);
        holder.fileName.setText(item.fileName);
        holder.radio.setChecked(position == selectedPosition);
        bindHighlight(holder, position == selectedPosition);

        View.OnClickListener select = v -> select(holder.getAdapterPosition());
        holder.itemView.setOnClickListener(select);
        holder.radio.setOnClickListener(select);

        holder.more.setOnClickListener(v -> {
            int pos = holder.getAdapterPosition();
            if (pos == RecyclerView.NO_POSITION) return;
            showMenu(v, items.get(pos));
        });

        holder.itemView.setOnLongClickListener(v -> {
            int pos = holder.getAdapterPosition();
            if (pos == RecyclerView.NO_POSITION) return true;

            KeystoreManager.Item item1 = items.get(pos);
            if (KeystoreManager.isBuiltIn(item1))
                Toast.makeText(context, context.getString(R.string.builtin_key_cant_be_deleted), Toast.LENGTH_SHORT).show();
            else confirmDelete(item1);

            return true;
        });
    }

    private void bindHighlight(ViewHolder holder, boolean selected) {
        MaterialCardView card = (MaterialCardView) holder.itemView;
        MaterialCardView tile = (MaterialCardView) holder.icon.getParent();

        card.setCardBackgroundColor(MaterialColors.getColor(card, selected
                ? com.google.android.material.R.attr.colorSecondaryContainer
                : com.google.android.material.R.attr.colorSurfaceContainer));
        card.setStrokeColor(MaterialColors.getColor(card, androidx.appcompat.R.attr.colorPrimary));
        card.setStrokeWidth(selected ? Utils.dpToPx(context, 2) : 0);

        tile.setCardBackgroundColor(MaterialColors.getColor(card, selected
                ? androidx.appcompat.R.attr.colorPrimary
                : com.google.android.material.R.attr.colorSecondaryContainer));
        holder.icon.setColorFilter(MaterialColors.getColor(card, selected
                ? com.google.android.material.R.attr.colorOnPrimary
                : com.google.android.material.R.attr.colorOnSecondaryContainer));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    private void select(int position) {
        if (position == RecyclerView.NO_POSITION || position >= items.size()) return;

        int old = selectedPosition;
        selectedPosition = position;
        manager.setSelectedId(items.get(position).id);

        if (old < items.size()) notifyItemChanged(old);
        notifyItemChanged(selectedPosition);
    }

    private void showMenu(View anchor, KeystoreManager.Item item) {
        View view = LayoutInflater.from(context).inflate(R.layout.dropdown_keystore_options, null);

        PopupWindow popup = new PopupWindow(view, Utils.dpToPx(context, 220), ViewGroup.LayoutParams.WRAP_CONTENT, true);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setElevation(Utils.dpToPx(context, 10));

        boolean builtIn = KeystoreManager.isBuiltIn(item);

        bindMenuItem(view.findViewById(R.id.menu_edit), !builtIn, popup, () -> showEdit(item));
        bindMenuItem(view.findViewById(R.id.menu_copy), true, popup, () -> showInfo(item));
        bindMenuItem(view.findViewById(R.id.menu_export), true, popup, () -> exportKeystore(item));
        bindMenuItem(view.findViewById(R.id.menu_delete), !builtIn, popup, () -> confirmDelete(item));

        view.measure(View.MeasureSpec.makeMeasureSpec(Utils.dpToPx(context, 220), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int popupHeight = view.getMeasuredHeight();
        int[] location = new int[2];
        anchor.getLocationOnScreen(location);
        int availableBelow = anchor.getRootView().getHeight() - location[1] - anchor.getHeight();

        if (availableBelow < popupHeight + Utils.dpToPx(context, 8))
            popup.showAsDropDown(anchor, 0, -(popupHeight + Utils.dpToPx(context, 4)), Gravity.END);
        else popup.showAsDropDown(anchor, 0, Utils.dpToPx(context, 4), Gravity.END);
    }

    private void bindMenuItem(View row, boolean enabled, PopupWindow popup, Runnable action) {
        row.setEnabled(enabled);
        row.setAlpha(enabled ? 1f : 0.4f);
        row.setOnClickListener(v -> {
            popup.dismiss();
            action.run();
        });
    }

    private void showEdit(KeystoreManager.Item item) {
        executor.execute(() -> {
            try {
                List<KeystoreManager.EntryEdit> loaded = manager.readEntries(item);
                main.post(() -> openEditSheet(item, loaded));
            } catch (Exception e) {
                main.post(() -> Toast.makeText(context, context.getString(R.string.failed_with_message, e.getMessage()), Toast.LENGTH_LONG).show());
            }
        });
    }

    private void openEditSheet(KeystoreManager.Item item, List<KeystoreManager.EntryEdit> loaded) {
        if (!(context instanceof AppCompatActivity)) {
            Toast.makeText(context, context.getString(R.string.cant_open_editor_here), Toast.LENGTH_SHORT).show();
            return;
        }

        View sheet = LayoutInflater.from(context).inflate(R.layout.bottomsheet_keystore_edit, null);

        BottomSheetDialog dialog = new BottomSheetDialog(context);
        dialog.setContentView(sheet);
        dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        dialog.getBehavior().setSkipCollapsed(true);

        EditText etName = sheet.findViewById(R.id.etKeystoreName);
        TextView errName = sheet.findViewById(R.id.errKeystoreName);
        EditText etFile = sheet.findViewById(R.id.etFileName);
        TextView valFileExt = sheet.findViewById(R.id.valFileExt);
        TextView errFile = sheet.findViewById(R.id.errFileName);
        EditText etStorePass = sheet.findViewById(R.id.etKeystorePassword);
        TextView errStorePass = sheet.findViewById(R.id.errKeystorePassword);

        TextView valFormat = sheet.findViewById(R.id.valFormat);
        TextView valConvertHint = sheet.findViewById(R.id.valConvertHint);
        final CharSequence defaultHint = valConvertHint.getText();

        MaterialButton btnCancel = sheet.findViewById(R.id.btnCancelEdit);
        MaterialButton btnSave = sheet.findViewById(R.id.btnSaveEdit);

        final KeystoreEntryEditor editor = new KeystoreEntryEditor((AppCompatActivity) context, sheet, sheet.findViewById(R.id.editScroll));

        List<KeystoreEntryEditor.State> drafts = new ArrayList<>();
        int selected = 0;

        for (int i = 0; i < loaded.size(); i++) {
            KeystoreManager.EntryEdit e = loaded.get(i);
            KeystoreEntryEditor.State s = new KeystoreEntryEditor.State(e.originalAlias);
            s.alias = e.alias;
            s.keyPassword = e.keyPassword;
            drafts.add(s);
            if (e.originalAlias.equalsIgnoreCase(String.valueOf(item.alias))) selected = i;
        }

        editor.setEntries(drafts, selected);
        editor.setOnEntryRemoved(() -> Toast.makeText(context, context.getString(R.string.entry_removed_press_save), Toast.LENGTH_SHORT).show());

        final String[] targetType = {null};

        etName.setText(item.name);
        etFile.setText(KeystoreManager.baseName(item.fileName));
        etStorePass.setText(item.password);
        valFormat.setText(item.type);

        final Runnable hideErrors = () -> {
            errName.setVisibility(View.GONE);
            errFile.setVisibility(View.GONE);
            errStorePass.setVisibility(View.GONE);
        };

        final Runnable refreshFormat = () -> {
            String effective = targetType[0] == null ? item.type : targetType[0];
            boolean separate = KeystoreManager.supportsSeparateKeyPassword(effective);

            valFileExt.setText(manager.extensionOf(item, targetType[0]));
            editor.setSeparateKeyPassword(separate);

            if (targetType[0] == null) valConvertHint.setText(defaultHint);
            else {
                String hint = context.getString(R.string.converting_type_info, item.type, targetType[0]);
                if (!separate)
                    hint += context.getString(R.string.single_password_info, targetType[0]);
                valConvertHint.setText(hint);
            }
        };

        String[] allFormat = context.getResources().getStringArray(R.array.keystore_types);
        List<String> convertOptions = new ArrayList<>();
        String keepText = context.getString(R.string.keep);
        convertOptions.add(keepText);
        for (String s : allFormat) if (!s.equalsIgnoreCase(item.type)) convertOptions.add(s);

        CustomDropdownItem ddConvert = sheet.findViewById(R.id.rowConvert);
        ddConvert.setOptions(convertOptions.toArray(new String[0]));
        ddConvert.setDefaultOption(keepText);
        ddConvert.setOnDismissListener(() -> {
            String picked = ddConvert.getSelectedOption();
            if (picked == null) return;
            targetType[0] = picked.equals(keepText) ? null : picked;
            refreshFormat.run();
        });

        onTextChanged(etName, s -> errName.setVisibility(View.GONE));
        onTextChanged(etFile, s -> errFile.setVisibility(View.GONE));
        onTextChanged(etStorePass, s -> errStorePass.setVisibility(View.GONE));

        refreshFormat.run();

        btnCancel.setOnClickListener(v -> dialog.dismiss());

        btnSave.setOnClickListener(v -> {
            hideErrors.run();

            String name = text(etName).trim();
            String base = text(etFile).trim();
            String storePass = text(etStorePass);

            if (name.isEmpty()) {
                showError(errName, etName, context.getString(R.string.name_cant_be_empty));
                return;
            }
            if (base.isEmpty()) {
                showError(errFile, etFile, context.getString(R.string.file_name_cant_be_empty));
                return;
            }
            if (base.startsWith(".") || base.matches(".*[\\\\/:*?\"<>|].*")) {
                showError(errFile, etFile, context.getString(R.string.file_name_invalid_characters));
                return;
            }
            if (manager.isFileNameTaken(item, base + manager.extensionOf(item, targetType[0]))) {
                showError(errFile, etFile, context.getString(R.string.a_file_with_this_name_already_exists));
                return;
            }
            if (storePass.length() < 6) {
                showError(errStorePass, etStorePass, context.getString(R.string.at_least_6_characters));
                return;
            }

            if (!editor.validate()) return;

            KeystoreManager.EditRequest req = new KeystoreManager.EditRequest();
            req.name = name;
            req.baseFileName = base;
            req.storePassword = storePass;
            req.targetType = targetType[0];
            req.signingAlias = editor.getSelectedAlias();

            for (KeystoreEntryEditor.State d : editor.getEntries()) {
                KeystoreManager.EntryEdit ee = new KeystoreManager.EntryEdit(d.originalAlias, d.alias.trim(), d.keyPassword);
                if (d.isNew()) ee.spec = d.toSpec();
                req.entries.add(ee);
            }

            btnSave.setEnabled(false);
            btnCancel.setEnabled(false);
            dialog.setCancelable(false);

            executor.execute(() -> {
                try {
                    manager.applyEdit(item, req);
                    main.post(() -> {
                        dialog.dismiss();
                        reload(manager.getListItems());
                        Toast.makeText(context, context.getString(R.string.keystore_updated), Toast.LENGTH_SHORT).show();
                    });
                } catch (Exception e) {
                    main.post(() -> {
                        btnSave.setEnabled(true);
                        btnCancel.setEnabled(true);
                        dialog.setCancelable(true);
                        String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                        Toast.makeText(context, context.getString(R.string.failed_with_message, msg), Toast.LENGTH_LONG).show();
                    });
                }
            });
        });

        dialog.show();
    }

    private static String text(EditText input) {
        return input.getText() == null ? "" : input.getText().toString();
    }

    private static void showError(TextView err, EditText field, String message) {
        err.setText(message);
        err.setVisibility(View.VISIBLE);
        field.requestFocus();
    }

    private static void onTextChanged(EditText input, Consumer<String> callback) {
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                callback.accept(s.toString());
            }
        });
    }

    private void showOptionPopup(View anchor, List<String> options, int selected, Consumer<Integer> onPick) {
        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        int p6 = Utils.dpToPx(context, 6);
        list.setPadding(p6, p6, p6, p6);

        ScrollView scroll = new ScrollView(context);
        scroll.addView(list);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(MaterialColors.getColor(anchor, com.google.android.material.R.attr.colorSurfaceContainerHigh));
        bg.setCornerRadius(Utils.dpToPx(context, 16));
        scroll.setBackground(bg);
        scroll.setClipToOutline(true);

        int rowHeight = Utils.dpToPx(context, 48);
        int height = Math.min(options.size() * rowHeight + Utils.dpToPx(context, 12), Utils.dpToPx(context, 264));
        PopupWindow popup = new PopupWindow(scroll, anchor.getWidth(), height, true);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setElevation(Utils.dpToPx(context, 10));

        TypedValue ripple = new TypedValue();
        context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);

        int p12 = Utils.dpToPx(context, 12);
        for (int i = 0; i < options.size(); i++) {
            final int index = i;
            boolean isSelected = i == selected;

            TextView row = new TextView(context);
            row.setText(options.get(i));
            row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setSingleLine(true);
            row.setPadding(p12, 0, p12, 0);
            row.setBackgroundResource(ripple.resourceId);
            row.setTypeface(row.getTypeface(), isSelected ? Typeface.BOLD : Typeface.NORMAL);
            row.setTextColor(MaterialColors.getColor(anchor, isSelected ? androidx.appcompat.R.attr.colorPrimary : com.google.android.material.R.attr.colorOnSurface));
            row.setOnClickListener(v -> {
                popup.dismiss();
                onPick.accept(index);
            });

            list.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, rowHeight));
        }

        popup.showAsDropDown(anchor, 0, Utils.dpToPx(context, 4));
    }

    private static final class EntryInfo {
        String alias;
        X509Certificate cert;
        boolean hasPrivateKey;
        int chainSize;
        String keyPass;
        List<String> sans;
    }

    private void showInfo(KeystoreManager.Item item) {
        try {
            boolean builtIn = KeystoreManager.isBuiltIn(item);
            File file = builtIn ? debugKeystoreFile() : manager.getKeystoreFile(item);
            String storePass = item.password;

            if (!file.exists()) {
                Toast.makeText(context, context.getString(R.string.keystore_file_not_found), Toast.LENGTH_SHORT).show();
                return;
            }

            KeyStore ks = KeystoreGenerator.loadKeyStore(item.type, file, (storePass == null ? "" : storePass).toCharArray());

            final List<EntryInfo> entries = new ArrayList<>();
            for (String a : Collections.list(ks.aliases())) {
                Certificate c = ks.getCertificate(a);
                if (!(c instanceof X509Certificate)) continue;

                EntryInfo e = new EntryInfo();
                e.alias = a;
                e.cert = (X509Certificate) c;
                e.hasPrivateKey = ks.isKeyEntry(a);
                Certificate[] chain = ks.getCertificateChain(a);
                e.chainSize = chain == null ? 1 : chain.length;
                e.keyPass = e.hasPrivateKey ? item.keyPassFor(a) : "";
                e.sans = sanList(e.cert);
                entries.add(e);
            }

            if (entries.isEmpty()) {
                Toast.makeText(context, context.getString(R.string.no_certificate_found), Toast.LENGTH_SHORT).show();
                return;
            }

            Collections.sort(entries, (x, y) -> x.alias.compareToIgnoreCase(y.alias));

            final EntryInfo[] cur = {entries.get(0)};
            for (EntryInfo e : entries) {
                if (e.alias.equalsIgnoreCase(String.valueOf(item.alias))) {
                    cur[0] = e;
                    break;
                }
            }

            SimpleDateFormat dayTimeFmt = new SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault());
            String path = file.getAbsolutePath();

            View sheet = LayoutInflater.from(context).inflate(R.layout.bottomsheet_keystore_info, null);

            Date soonest = null;
            for (EntryInfo e : entries) {
                Date d = e.cert.getNotAfter();
                if (soonest == null || d.before(soonest)) soonest = d;
            }

            put(sheet, R.id.valKeystoreName, item.name);
            put(sheet, R.id.valFileName, file.getName());
            put(sheet, R.id.valKeystoreType, ks.getType());
            put(sheet, R.id.valEntryCount, String.valueOf(entries.size()));
            put(sheet, R.id.valExpiresIn, expiresIn(soonest));

            put(sheet, R.id.valGeneralFileName, file.getName());
            put(sheet, R.id.valFileSize, Formatter.formatShortFileSize(context, file.length()));
            put(sheet, R.id.valDateAdded, dayTimeFmt.format(new Date(fileAddedMillis(file))));
            put(sheet, R.id.valLastModified, dayTimeFmt.format(new Date(file.lastModified())));
            put(sheet, R.id.valFilePath, path);
            put(sheet, R.id.valKeystorePassword, storePass);

            CustomDropdownItem entryDropdown = sheet.findViewById(R.id.entryDropdown);
            if (entries.size() < 2) {
                sheet.findViewById(R.id.labelEntry).setVisibility(View.GONE);
                sheet.findViewById(R.id.cardEntry).setVisibility(View.GONE);
            } else {
                String[] options = new String[entries.size()];
                for (int i = 0; i < options.length; i++) options[i] = entries.get(i).alias;

                entryDropdown.setOptions(options);
                entryDropdown.setDefaultOption(cur[0].alias);
                entryDropdown.setOnDismissListener(() -> {
                    String sel = entryDropdown.getSelectedOption();
                    if (sel == null || sel.equals(cur[0].alias)) return;

                    for (EntryInfo e : entries) {
                        if (e.alias.equals(sel)) {
                            cur[0] = e;
                            bindEntryInfo(sheet, e);
                            break;
                        }
                    }
                });
            }

            bindEntryInfo(sheet, cur[0]);

            BottomSheetDialog dialog = new BottomSheetDialog(context);
            dialog.setContentView(sheet);
            dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
            dialog.getBehavior().setSkipCollapsed(true);

            sheet.findViewById(R.id.btnCloseInfo).setOnClickListener(x -> dialog.dismiss());
            sheet.findViewById(R.id.btnCopyAll).setOnClickListener(x -> copyText("Keystore info", buildCopyAll(sheet, cur[0].sans)));

            dialog.show();
        } catch (Exception e) {
            Toast.makeText(context, context.getString(R.string.failed_with_message, e.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    private void bindEntryInfo(View sheet, EntryInfo e) {
        try {
            X509Certificate cert = e.cert;
            SimpleDateFormat dayFmt = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault());

            PublicKey pub = cert.getPublicKey();
            String keyAlgo = pub.getAlgorithm();
            int bits = keyBits(pub);

            put(sheet, R.id.valAlias, e.alias);
            put(sheet, R.id.valKeyAlgorithm, keyAlgo);
            put(sheet, R.id.valKeySize, bits > 0 ? bits + "-bit" : "-");
            put(sheet, R.id.valSignatureAlgorithm, cert.getSigAlgName());
            put(sheet, R.id.valKeyPassword, e.keyPass);

            bindDn(sheet, cert.getSubjectX500Principal().getName(), R.id.valSubjectCN, R.id.valSubjectO, R.id.valSubjectOU, R.id.valSubjectL, R.id.valSubjectST, R.id.valSubjectC);
            bindDn(sheet, cert.getIssuerX500Principal().getName(), R.id.valIssuerCN, R.id.valIssuerO, R.id.valIssuerOU, R.id.valIssuerL, R.id.valIssuerST, R.id.valIssuerC);

            put(sheet, R.id.valValidFrom, dayFmt.format(cert.getNotBefore()));
            put(sheet, R.id.valValidUntil, dayFmt.format(cert.getNotAfter()));
            put(sheet, R.id.valValidityStatus, validityStatus(cert));
            put(sheet, R.id.valCertVersion, "V" + cert.getVersion());
            put(sheet, R.id.valSerialNumber, cert.getSerialNumber().toString(16).toUpperCase(Locale.ROOT));

            put(sheet, R.id.valSha1, fingerprint("SHA-1", cert, 10));
            put(sheet, R.id.valSha256, fingerprint("SHA-256", cert, 16));

            put(sheet, R.id.valPrivateKey, e.hasPrivateKey ? context.getString(R.string.available) : context.getString(R.string.not_available));
            put(sheet, R.id.valPrivateKeyDetail, e.chainSize == 1 ? context.getString(R.string.cert_single) : context.getString(R.string.cert_plural, e.chainSize));
            sheet.findViewById(R.id.privateKeyIcon).setAlpha(e.hasPrivateKey ? 1f : 0.4f);
            put(sheet, R.id.valPublicKey, hexSpaced(pub.getEncoded()));
            put(sheet, R.id.valCertSignature, hexSpaced(cert.getSignature()));

            ((CustomInfoCard) sheet.findViewById(R.id.valPublicKey)).collapse();
            ((CustomInfoCard) sheet.findViewById(R.id.valCertSignature)).collapse();
            ChipGroup chips = sheet.findViewById(R.id.chipGroupSan);
            chips.removeAllViews();

            if (e.sans.isEmpty()) sheet.findViewById(R.id.rowSan).setVisibility(View.GONE);
            else {
                sheet.findViewById(R.id.rowSan).setVisibility(View.VISIBLE);
                for (String s : e.sans) chips.addView(makeSanChip(s));
            }
        } catch (Exception ex) {
            Toast.makeText(context, "Failed: " + ex.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private static void put(View root, int id, String value) {
        String shown = value == null || value.isEmpty() ? "-" : value;
        View v = root.findViewById(id);
        if (v instanceof CustomInfoCard) ((CustomInfoCard) v).setValue(shown);
        else ((TextView) v).setText(shown);
    }

    private static String viewText(View root, int id) {
        View v = root.findViewById(id);
        if (v instanceof CustomInfoCard) return ((CustomInfoCard) v).getValue();
        return ((TextView) v).getText().toString();
    }

    private static void line(View root, StringBuilder sb, String label, int id) {
        sb.append(label).append(": ").append(viewText(root, id).replace("\n", ":")).append('\n');
    }

    private static void bindDn(View root, String dn, int cn, int o, int ou, int l, int st, int c) {
        put(root, cn, dnPart(dn, "CN"));
        put(root, o, dnPart(dn, "O"));
        put(root, ou, dnPart(dn, "OU"));
        put(root, l, dnPart(dn, "L"));
        put(root, st, dnPart(dn, "ST"));
        put(root, c, dnPart(dn, "C"));
    }

    private static String dnPart(String dn, String key) {
        String prefix = key + "=";
        for (String part : dn.split("(?<!\\\\),")) {
            part = part.trim();
            if (part.regionMatches(true, 0, prefix, 0, prefix.length()))
                return part.substring(prefix.length()).replace("\\,", ",");
        }
        return "-";
    }

    private static int keyBits(PublicKey k) {
        if (k instanceof RSAPublicKey) return ((RSAPublicKey) k).getModulus().bitLength();
        if (k instanceof ECPublicKey) return ((ECPublicKey) k).getParams().getOrder().bitLength();
        return 0;
    }

    private static String expiresIn(Date notAfter) {
        long diff = notAfter.getTime() - System.currentTimeMillis();
        if (diff <= 0) return "Expired";

        long days = diff / 86_400_000L;
        if (days >= 365) return plural(days / 365, "year");
        if (days >= 30) return plural(days / 30, "month");
        if (days >= 1) return plural(days, "day");
        return "< 1 day";
    }

    private static String plural(long n, String unit) {
        return n + " " + unit + (n == 1 ? "" : "s");
    }

    private static String validityStatus(X509Certificate cert) {
        try {
            cert.checkValidity();
            return "Valid";
        } catch (CertificateExpiredException e) {
            return "Expired";
        } catch (CertificateNotYetValidException e) {
            return "Not yet valid";
        }
    }

    private static long fileAddedMillis(File f) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                long t = Files.readAttributes(f.toPath(), BasicFileAttributes.class).creationTime().toMillis();
                if (t > 0) return t;
            } catch (Exception ignored) {
            }
        }
        return f.lastModified();
    }

    private static List<String> sanList(X509Certificate cert) {
        List<String> out = new ArrayList<>();
        try {
            Collection<List<?>> sans = cert.getSubjectAlternativeNames();
            if (sans == null) return out;

            for (List<?> san : sans) {
                if (san == null || san.size() < 2 || !(san.get(1) instanceof String)) continue;

                String label;
                switch ((Integer) san.get(0)) {
                    case 1:
                        label = "Email";
                        break;
                    case 2:
                        label = "DNS";
                        break;
                    case 4:
                        label = "DirName";
                        break;
                    case 6:
                        label = "URI";
                        break;
                    case 7:
                        label = "IP";
                        break;
                    default:
                        label = "Other";
                        break;
                }

                out.add(label + ": " + san.get(1));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private Chip makeSanChip(String text) {
        Chip chip = new Chip(context);
        chip.setText(text);
        chip.setClickable(false);
        chip.setCheckable(false);
        chip.setChipStrokeWidth(0f);
        chip.setChipBackgroundColor(ColorStateList.valueOf(MaterialColors.getColor(chip, com.google.android.material.R.attr.colorSurface)));
        return chip;
    }

    private static void bindExpandable(View card, TextView text) {
        card.setOnClickListener(x -> text.setMaxLines(text.getMaxLines() == Integer.MAX_VALUE ? 3 : Integer.MAX_VALUE));
    }

    private void copyText(String label, String text) {
        ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText(label, text));
        Toast.makeText(context, context.getString(R.string.label_copied, label), Toast.LENGTH_SHORT).show();
    }

    private String buildCopyAll(View s, List<String> sans) {
        StringBuilder sb = new StringBuilder();

        sb.append("GENERAL\n");
        line(s, sb, "File Name", R.id.valGeneralFileName);
        line(s, sb, "File Size", R.id.valFileSize);
        line(s, sb, "Date Added", R.id.valDateAdded);
        line(s, sb, "Last Modified", R.id.valLastModified);
        line(s, sb, "File Path", R.id.valFilePath);
        line(s, sb, "Keystore Type", R.id.valKeystoreType);
        line(s, sb, "Entries", R.id.valEntryCount);
        line(s, sb, "Next Expiry", R.id.valExpiresIn);
        line(s, sb, "Keystore Password", R.id.valKeystorePassword);

        sb.append("\nKEY\n");
        line(s, sb, "Alias", R.id.valAlias);
        line(s, sb, "Key Algorithm", R.id.valKeyAlgorithm);
        line(s, sb, "Key Size", R.id.valKeySize);
        line(s, sb, "Signature Algorithm", R.id.valSignatureAlgorithm);
        line(s, sb, "Key Password", R.id.valKeyPassword);

        sb.append("\nISSUED TO\n");
        line(s, sb, "CN", R.id.valSubjectCN);
        line(s, sb, "O", R.id.valSubjectO);
        line(s, sb, "OU", R.id.valSubjectOU);
        line(s, sb, "L", R.id.valSubjectL);
        line(s, sb, "ST", R.id.valSubjectST);
        line(s, sb, "C", R.id.valSubjectC);

        sb.append("\nISSUED BY\n");
        line(s, sb, "CN", R.id.valIssuerCN);
        line(s, sb, "O", R.id.valIssuerO);
        line(s, sb, "OU", R.id.valIssuerOU);
        line(s, sb, "L", R.id.valIssuerL);
        line(s, sb, "ST", R.id.valIssuerST);
        line(s, sb, "C", R.id.valIssuerC);

        sb.append("\nVALIDITY\n");
        line(s, sb, "Valid From", R.id.valValidFrom);
        line(s, sb, "Valid Until", R.id.valValidUntil);
        line(s, sb, "Status", R.id.valValidityStatus);
        line(s, sb, "Certificate Version", R.id.valCertVersion);
        line(s, sb, "Serial Number", R.id.valSerialNumber);

        sb.append("\nFINGERPRINTS\n");
        line(s, sb, "SHA-1", R.id.valSha1);
        line(s, sb, "SHA-256", R.id.valSha256);

        sb.append("\nADDITIONAL\n");
        line(s, sb, "Private Key", R.id.valPrivateKey);
        line(s, sb, "Public Key", R.id.valPublicKey);
        line(s, sb, "Certificate Signature", R.id.valCertSignature);

        if (!sans.isEmpty()) {
            sb.append("SAN:\n");
            for (String san : sans) sb.append("  ").append(san).append('\n');
        }

        return sb.toString().trim();
    }

    private File debugKeystoreFile() {
        SigningManager.getKeystoreFile(context);
        return new File(context.getFilesDir(), SigningManager.KEYSTORE_FILE);
    }

    private static String fingerprint(String algo, X509Certificate cert, int bytesPerLine) throws Exception {
        byte[] d = MessageDigest.getInstance(algo).digest(cert.getEncoded());
        StringBuilder sb = new StringBuilder();

        for (int i = 0; i < d.length; i++) {
            if (i > 0) sb.append(bytesPerLine > 0 && i % bytesPerLine == 0 ? '\n' : ':');
            sb.append(String.format("%02X", d[i]));
        }

        return sb.toString();
    }

    private static String hexSpaced(byte[] b) {
        StringBuilder sb = new StringBuilder(b.length * 3);

        for (int i = 0; i < b.length; i++) {
            if (i > 0) sb.append(' ');
            sb.append(String.format("%02X", b[i]));
        }

        return sb.toString();
    }

    private void exportKeystore(KeystoreManager.Item item) {
        boolean builtIn = KeystoreManager.isBuiltIn(item);
        File src = builtIn ? debugKeystoreFile() : manager.getKeystoreFile(item);
        String outName = builtIn ? SigningManager.KEYSTORE_FILE : item.fileName;

        if (!src.exists()) {
            Toast.makeText(context, context.getString(R.string.keystore_file_not_found_exclamation), Toast.LENGTH_SHORT).show();
            return;
        }

        try {
            File dir = new File(context.getCacheDir(), "shared_keystore");
            if (!dir.exists() && !dir.mkdirs())
                throw new IOException(context.getString(R.string.cant_create_folder));

            File[] old = dir.listFiles();
            if (old != null) for (File f : old) f.delete();

            File copy = new File(dir, outName);
            try (InputStream in = new FileInputStream(src); OutputStream out = new FileOutputStream(copy)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }

            Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", copy);

            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("application/octet-stream");
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.setClipData(ClipData.newRawUri(outName, uri));
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            context.startActivity(Intent.createChooser(send, context.getString(R.string.share_keystore)));
        } catch (Exception e) {
            Toast.makeText(context, context.getString(R.string.share_failed, e.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    private void confirmDelete(KeystoreManager.Item item) {
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_delete_keystore, null);

        put(view, R.id.deleteName, item.name);
        put(view, R.id.deleteFile, item.fileName);

        AlertDialog dialog = new MaterialAlertDialogBuilder(context)
                .setView(view)
                .create();

        view.findViewById(R.id.btnCancelDelete).setOnClickListener(v -> dialog.dismiss());
        view.findViewById(R.id.btnConfirmDelete).setOnClickListener(v -> {
            dialog.dismiss();
            manager.delete(item);
            reload(manager.getListItems());
        });

        dialog.show();
    }

    private void restoreSelection() {
        selectedPosition = 0;
        String id = manager.getSelectedId();
        if (id == null) return;

        for (int i = 0; i < items.size(); i++) {
            if (id.equals(items.get(i).id)) {
                selectedPosition = i;
                return;
            }
        }
    }

    public void reload(List<KeystoreManager.Item> newItems) {
        items.clear();
        items.addAll(newItems);
        restoreSelection();
        notifyDataSetChanged();
    }

    @Nullable
    public KeystoreManager.Item getSelectedItem() {
        if (items.isEmpty()) return null;
        if (selectedPosition >= items.size()) selectedPosition = 0;
        return items.get(selectedPosition);
    }

    static class ViewHolder extends RecyclerView.ViewHolder {

        final TextView title;
        final TextView fileName;
        final MaterialRadioButton radio;
        final ImageButton more;
        final ImageView icon;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.title);
            fileName = itemView.findViewById(R.id.fileName);
            radio = itemView.findViewById(R.id.radio);
            more = itemView.findViewById(R.id.more);
            icon = itemView.findViewById(R.id.icon);
        }
    }
}