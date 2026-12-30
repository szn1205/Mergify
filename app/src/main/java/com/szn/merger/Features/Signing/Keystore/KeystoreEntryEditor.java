package com.szn.merger.Features.Signing.Keystore;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.NestedScrollView;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;
import com.szn.merger.R;
import com.szn.merger.Utils.CustomView.CustomDropdownItem;
import com.szn.merger.Utils.Helpers.Utils;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;

public final class KeystoreEntryEditor {

    private static final String DEFAULT_KEY_ALGORITHM = "RSA";
    private static final String DEFAULT_KEY_SIZE = "2048";
    private static final String DEFAULT_EC_CURVE = "secp256r1";
    private static final String DEFAULT_RSA_SIGNATURE = "SHA256withRSA";
    private static final String DEFAULT_EC_SIGNATURE = "SHA256withECDSA";
    private static final String DEFAULT_VALIDITY = "20 Years";
    public static final int MAX_ENTRIES = 10;

    public static final class State {
        public final String originalAlias;
        public String alias = "";
        public String keyPassword = "";
        String loadedPassword;

        String algorithm = DEFAULT_KEY_ALGORITHM;
        String keySize = DEFAULT_KEY_SIZE;
        String ecCurve = DEFAULT_EC_CURVE;
        String rsaSignature = DEFAULT_RSA_SIGNATURE;
        String ecSignature = DEFAULT_EC_SIGNATURE;
        String cn = "", o = "", ou = "", l = "", st = "", c = "";
        String validity = DEFAULT_VALIDITY;
        boolean customValidity = false;
        String customSummary = null;
        final Calendar customStart = Calendar.getInstance();
        final Calendar customExpiry = Calendar.getInstance();

        public State(String originalAlias) {
            this.originalAlias = originalAlias;
        }

        public boolean isNew() {
            return originalAlias == null;
        }

        public Date[] validityRange() {
            if (customValidity) {
                if (!customExpiry.after(customStart)) return null;
                return new Date[]{customStart.getTime(), customExpiry.getTime()};
            }
            return parseValidity(validity);
        }

        public KeystoreGenerator.Entry toSpec() {
            boolean rsa = "RSA".equals(algorithm);
            KeystoreGenerator.Entry e = new KeystoreGenerator.Entry(alias)
                    .setKeyPassword(keyPassword)
                    .setKeyAlgorithm(algorithm)
                    .setKeySize(parseIntOr(keySize, 2048))
                    .setEcCurve(ecCurve)
                    .setSignatureAlgorithm(rsa ? rsaSignature : ecSignature)
                    .setSubject(cn, o, ou, l, st, c);

            Date[] v = validityRange();
            if (v != null) e.setValidity(v[0], v[1]);
            return e;
        }
    }

    private final AppCompatActivity activity;
    private final View root;
    private final NestedScrollView scroll;

    private final List<State> entries = new ArrayList<>();
    private final List<State> history = new ArrayList<>();
    private int currentIndex = 0;
    private boolean binding = false;
    private boolean separateKeyPassword = true;
    private Runnable onEntryRemoved;

    private boolean advancedExpanded = false;
    private ValueAnimator running;

    private final CustomDropdownItem aliasDropdown, keySizeDropdown, signatureDropdown, validityDropdown;
    private final TextView errKeyAlias, errKeyPassword, keySizeTitle, rsaText, ecText;
    private final View keyPasswordCard, advancedHeader, advancedContent;
    private final ImageView advancedArrow;
    private final MaterialCardView rsaCard, ecCard;
    private final TextInputEditText keyPasswordInput, cnInput, oInput, ouInput, lInput, stInput, cInput;
    private final MaterialButton btnAdd, btnDelete;

    public KeystoreEntryEditor(AppCompatActivity activity, View root, NestedScrollView scroll) {
        this.activity = activity;
        this.root = root;
        this.scroll = scroll;

        aliasDropdown = root.findViewById(R.id.aliasDropdown);
        keySizeDropdown = root.findViewById(R.id.keySizeDropdown);
        signatureDropdown = root.findViewById(R.id.signatureAlgorithmDropdown);
        validityDropdown = root.findViewById(R.id.validityDropdown);

        errKeyAlias = root.findViewById(R.id.errKeyAlias);
        errKeyPassword = root.findViewById(R.id.errKeyPassword);
        keySizeTitle = root.findViewById(R.id.keySizeTitle);
        rsaText = root.findViewById(R.id.rsaText);
        ecText = root.findViewById(R.id.ecText);

        keyPasswordCard = root.findViewById(R.id.cardKeyPassword);
        advancedHeader = root.findViewById(R.id.advancedOptions);
        advancedContent = root.findViewById(R.id.advancedContent);
        advancedArrow = root.findViewById(R.id.advancedArrow);
        rsaCard = root.findViewById(R.id.rsaCard);
        ecCard = root.findViewById(R.id.ecCard);

        keyPasswordInput = root.findViewById(R.id.etKeyPassword);
        cnInput = root.findViewById(R.id.commonNameInput);
        oInput = root.findViewById(R.id.organizationInput);
        ouInput = root.findViewById(R.id.organizationalUnitInput);
        lInput = root.findViewById(R.id.localityInput);
        stInput = root.findViewById(R.id.stateInput);
        cInput = root.findViewById(R.id.countryInput);

        btnAdd = root.findViewById(R.id.btnEntryAdd);
        btnDelete = root.findViewById(R.id.btnEntryDelete);

        setupAdvancedToggle();
        setupAliasDropdown();
        setupButtons();

        rsaCard.setOnClickListener(v -> selectAlgorithm("RSA"));
        ecCard.setOnClickListener(v -> selectAlgorithm("EC"));

        keyPasswordInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (binding || entries.isEmpty()) return;
                cur().keyPassword = textOf(keyPasswordInput);
                refreshSigningUi();
            }
        });
    }

    private boolean canSign(State s) {
        if (!separateKeyPassword) return true;
        if (!s.isNew() && s.keyPassword.equals(s.loadedPassword)) return true;
        return s.keyPassword.length() >= 6;
    }

    private State signingState() {
        for (int i = history.size() - 1; i >= 0; i--) {
            if (canSign(history.get(i))) return history.get(i);
        }
        return null;
    }

    public String getSelectedAlias() {
        State s = signingState();
        return s == null ? null : s.alias;
    }

    private void refreshSigningUi() {
        if (entries.isEmpty()) return;

        MaterialCardView box = root.findViewById(R.id.boxEntry);
        TextView helper = root.findViewById(R.id.aliasHelper);
        boolean signing = signingState() == cur();

        box.setStrokeWidth(signing ? Utils.dpToPx(activity, 2) : 0);

        if (signing) helper.setText("This alias will be used for signing");
        else helper.setText(R.string.alias_helper);

        helper.setTextColor(MaterialColors.getColor(helper, signing
                ? androidx.appcompat.R.attr.colorPrimary
                : com.google.android.material.R.attr.colorOnSurfaceVariant));
    }

    public void setEntries(List<State> list, int selected) {
        entries.clear();
        entries.addAll(list);
        currentIndex = Math.max(0, Math.min(selected, entries.size() - 1));
        history.clear();
        for (State s : entries) s.loadedPassword = s.keyPassword;
        bind();
    }

    public List<State> getEntries() {
        return entries;
    }

    public void setSeparateKeyPassword(boolean separate) {
        separateKeyPassword = separate;
        keyPasswordCard.setVisibility(separate ? View.VISIBLE : View.GONE);
        refreshSigningUi();
    }

    public void setOnEntryRemoved(Runnable r) {
        onEntryRemoved = r;
    }

    public void commit() {
        if (entries.isEmpty()) return;
        commitFields();
        commitAlias();
    }

    public boolean validate() {
        if (entries.isEmpty()) return false;
        commit();

        Set<String> seen = new HashSet<>();
        for (int i = 0; i < entries.size(); i++) {
            State e = entries.get(i);

            String aliasError = null;
            if (e.alias.isEmpty()) aliasError = activity.getString(R.string.required);
            else if (!seen.add(e.alias.toLowerCase(Locale.ROOT))) aliasError = activity.getString(R.string.alias_already_used);

            if (aliasError != null) {
                goTo(i);
                errKeyAlias.setText(aliasError);
                errKeyAlias.setVisibility(View.VISIBLE);
                return false;
            }

            if (separateKeyPassword && !e.keyPassword.isEmpty() && e.keyPassword.length() < 6) {
                goTo(i);
                errKeyPassword.setText(activity.getString(R.string.at_least_6_characters));
                errKeyPassword.setVisibility(View.VISIBLE);
                keyPasswordInput.requestFocus();
                return false;
            }

            if (e.isNew()) {
                if (!e.c.isEmpty() && e.c.length() != 2) {
                    goTo(i);
                    cInput.setError(activity.getString(R.string.use_2_letters_country));
                    cInput.requestFocus();
                    toast(activity.getString(R.string.country_must_be_2_letters, e.alias));
                    return false;
                }

                if (e.validityRange() == null) {
                    goTo(i);
                    toast(activity.getString(R.string.invalid_validity_period, e.alias));
                    return false;
                }
            }
        }

        return true;
    }

    private State cur() {
        return entries.get(currentIndex);
    }

    private void commitFields() {
        State e = cur();
        e.keyPassword = textOf(keyPasswordInput);

        if (e.isNew()) {
            e.cn = textOf(cnInput);
            e.o = textOf(oInput);
            e.ou = textOf(ouInput);
            e.l = textOf(lInput);
            e.st = textOf(stInput);
            e.c = textOf(cInput);
        }
    }

    private void commitAlias() {
        String a = aliasDropdown.getSelectedOption();
        cur().alias = a == null ? "" : a.trim();
    }

    private void bind() {
        if (entries.isEmpty()) return;
        binding = true;

        try {
            State e = cur();
            history.remove(e);
            history.add(e);

            refreshAliasDropdown();
            errKeyAlias.setVisibility(View.GONE);
            errKeyPassword.setVisibility(View.GONE);
            cInput.setError(null);

            keyPasswordInput.setText(e.keyPassword);
            keyPasswordCard.setVisibility(separateKeyPassword ? View.VISIBLE : View.GONE);

            applyAdvancedVisibility(e);

            if (e.isNew()) {
                cnInput.setText(e.cn);
                oInput.setText(e.o);
                ouInput.setText(e.ou);
                lInput.setText(e.l);
                stInput.setText(e.st);
                cInput.setText(e.c);

                applyAlgorithmUi();
                bindKeySize();
                bindSignature();
                bindValidity();
            }

            boolean canDelete = entries.size() > 1;
            btnDelete.setEnabled(canDelete);
            btnDelete.setAlpha(canDelete ? 1f : 0.4f);

            boolean canAdd = entries.size() < MAX_ENTRIES;
            btnAdd.setEnabled(canAdd);
            btnAdd.setAlpha(canAdd ? 1f : 0.4f);
        } finally {
            binding = false;
            refreshSigningUi();
        }
    }

    private void goTo(int index) {
        if (index == currentIndex) return;
        currentIndex = index;
        bind();
    }

    private int indexOfAlias(String a) {
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).alias.equalsIgnoreCase(a)) return i;
        }
        return -1;
    }

    private String nextAlias() {
        for (int i = 1; ; i++) {
            String a = "key" + i;
            if (indexOfAlias(a) < 0) return a;
        }
    }

    private void refreshAliasDropdown() {
        boolean was = binding;
        binding = true;

        String[] options = new String[entries.size()];
        for (int i = 0; i < options.length; i++) options[i] = entries.get(i).alias;

        aliasDropdown.setOptions(options);
        aliasDropdown.setDefaultOption(cur().alias);
        binding = was;
    }

    private void setupAliasDropdown() {
        aliasDropdown.setOnDismissListener(() -> {
            if (binding || entries.isEmpty()) return;

            String sel = aliasDropdown.getSelectedOption();
            sel = sel == null ? "" : sel.trim();
            if (sel.isEmpty()) return;

            int idx = indexOfAlias(sel);

            if (idx >= 0 && idx != currentIndex) {
                commitFields();
                currentIndex = idx;
                bind();
            } else {
                cur().alias = sel;
                refreshAliasDropdown();
            }
        });
    }

    private void setupButtons() {
        btnAdd.setOnClickListener(v -> {
            if (entries.isEmpty()) return;

            if (entries.size() >= MAX_ENTRIES) {
                toast(activity.getString(R.string.max_entries_reached, MAX_ENTRIES));
                return;
            }

            commit();

            State s = new State(null);
            s.alias = nextAlias();
            entries.add(s);
            currentIndex = entries.size() - 1;
            bind();
        });

        btnDelete.setOnClickListener(v -> {
            if (entries.size() <= 1) return;

            history.remove(entries.remove(currentIndex));
            currentIndex = Math.max(0, currentIndex - 1);
            bind();

            if (onEntryRemoved != null) onEntryRemoved.run();
            toast(activity.getString(R.string.entry_removed_press_save));
        });
    }

    private void applyAdvancedVisibility(State e) {
        if (running != null) running.cancel();

        ViewGroup.LayoutParams lp = advancedContent.getLayoutParams();
        lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        advancedContent.setLayoutParams(lp);

        if (e.isNew()) {
            advancedHeader.setVisibility(View.VISIBLE);
            advancedContent.setVisibility(advancedExpanded ? View.VISIBLE : View.GONE);
            advancedArrow.setRotation(advancedExpanded ? 180f : 0f);
        } else {
            advancedHeader.setVisibility(View.GONE);
            advancedContent.setVisibility(View.GONE);
        }
    }

    private void setupAdvancedToggle() {
        advancedHeader.setOnClickListener(v -> {
            if (running != null) running.cancel();

            advancedExpanded = !advancedExpanded;
            final boolean show = advancedExpanded;

            final int from;
            final int to;

            if (show) {
                View parent = (View) advancedContent.getParent();
                int width = parent.getWidth() - parent.getPaddingLeft() - parent.getPaddingRight();

                advancedContent.measure(
                        View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));

                to = advancedContent.getMeasuredHeight();
                from = advancedContent.getVisibility() == View.VISIBLE ? advancedContent.getHeight() : 0;

                ViewGroup.LayoutParams lp = advancedContent.getLayoutParams();
                lp.height = from;
                advancedContent.setLayoutParams(lp);
                advancedContent.setVisibility(View.VISIBLE);
            } else {
                from = advancedContent.getHeight();
                to = 0;
            }

            final int startScroll = scroll.getScrollY();
            final int targetScroll = topInScroll(advancedHeader, scroll.getChildAt(0))
                    - Utils.dpToPx(activity, 8);

            ValueAnimator animator = ValueAnimator.ofInt(from, to);
            animator.setDuration(250);
            animator.setInterpolator(new FastOutSlowInInterpolator());

            animator.addUpdateListener(a -> {
                ViewGroup.LayoutParams lp = advancedContent.getLayoutParams();
                lp.height = (int) a.getAnimatedValue();
                advancedContent.setLayoutParams(lp);

                if (show && targetScroll > startScroll) {
                    int y = startScroll + (int) ((targetScroll - startScroll) * a.getAnimatedFraction());
                    scroll.scrollTo(0, y);
                }
            });

            animator.addListener(new AnimatorListenerAdapter() {
                private boolean canceled;

                @Override
                public void onAnimationCancel(Animator animation) {
                    canceled = true;
                }

                @Override
                public void onAnimationEnd(Animator animation) {
                    running = null;
                    if (canceled) return;

                    ViewGroup.LayoutParams lp = advancedContent.getLayoutParams();
                    lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    advancedContent.setLayoutParams(lp);
                    if (!show) advancedContent.setVisibility(View.GONE);
                }
            });

            running = animator;
            animator.start();
            advancedArrow.animate().rotation(show ? 180f : 0f).setDuration(250).start();
        });
    }

    private static int topInScroll(View v, View scrollContent) {
        int top = 0;
        View c = v;

        while (c != null && c != scrollContent) {
            top += c.getTop();
            c = c.getParent() instanceof View ? (View) c.getParent() : null;
        }

        return top;
    }

    private void selectAlgorithm(String algorithm) {
        if (entries.isEmpty() || algorithm.equals(cur().algorithm)) return;

        cur().algorithm = algorithm;
        applyAlgorithmUi();
        bindKeySize();
        bindSignature();
    }

    private void applyAlgorithmUi() {
        boolean rsa = "RSA".equals(cur().algorithm);
        styleChip(rsaCard, rsaText, rsa);
        styleChip(ecCard, ecText, !rsa);
    }

    private void styleChip(MaterialCardView card, TextView text, boolean selected) {
        card.setStrokeWidth(selected ? Utils.dpToPx(activity, 1) : 0);
        card.setCardBackgroundColor(MaterialColors.getColor(card, selected
                ? com.google.android.material.R.attr.colorPrimaryContainer
                : com.google.android.material.R.attr.colorSurfaceContainer));
        text.setTextColor(MaterialColors.getColor(text, selected
                ? com.google.android.material.R.attr.colorOnPrimaryContainer
                : com.google.android.material.R.attr.colorOnSurface));
    }

    private void bindKeySize() {
        State e = cur();
        boolean rsa = "RSA".equals(e.algorithm);

        keySizeDropdown.setOptions(activity.getResources().getStringArray(rsa
                ? R.array.rsa_key_sizes : R.array.ec_key_sizes));
        keySizeDropdown.setDefaultOption(rsa ? e.keySize : e.ecCurve);
        keySizeTitle.setText(rsa ? R.string.key_size : R.string.ec_curve_title);

        keySizeDropdown.setOnDismissListener(() -> {
            if (binding || entries.isEmpty()) return;

            String selected = keySizeDropdown.getSelectedOption();
            if (selected == null) return;

            State s = cur();
            if ("RSA".equals(s.algorithm)) s.keySize = selected;
            else s.ecCurve = selected;
        });
    }

    private void bindSignature() {
        State e = cur();
        boolean rsa = "RSA".equals(e.algorithm);

        signatureDropdown.setOptions(activity.getResources().getStringArray(rsa
                ? R.array.rsa_signature_algorithms : R.array.ec_signature_algorithms));
        signatureDropdown.setDefaultOption(rsa ? e.rsaSignature : e.ecSignature);

        signatureDropdown.setOnDismissListener(() -> {
            if (binding || entries.isEmpty()) return;

            String selected = signatureDropdown.getSelectedOption();
            if (selected == null) return;

            State s = cur();
            if ("RSA".equals(s.algorithm)) s.rsaSignature = selected;
            else s.ecSignature = selected;
        });
    }

    private void bindValidity() {
        State e = cur();

        validityDropdown.setOptions(activity.getResources().getStringArray(R.array.validity_options));
        validityDropdown.setDefaultOption(e.customValidity && e.customSummary != null ? e.customSummary : e.validity);
        validityDropdown.setCustomAction(activity.getString(R.string.custom), this::showCustomValidityDialog);

        validityDropdown.setOnDismissListener(() -> {
            if (binding || entries.isEmpty()) return;

            String selected = validityDropdown.getSelectedOption();
            if (selected == null) return;

            State s = cur();
            if (s.customValidity && selected.equals(s.customSummary)) return;

            if (parseValidity(selected) != null) {
                s.validity = selected;
                s.customValidity = false;
            }
        });
    }

    static Date[] parseValidity(String value) {
        try {
            String[] parts = value.trim().split("\\s+");
            int amount = Integer.parseInt(parts[0]);
            String unit = parts[1].toLowerCase(Locale.ROOT);

            Calendar calendar = Calendar.getInstance();
            Date start = calendar.getTime();

            if (unit.startsWith("month") || unit.startsWith("bulan"))
                calendar.add(Calendar.MONTH, amount);
            else if (unit.startsWith("year") || unit.startsWith("tahun"))
                calendar.add(Calendar.YEAR, amount);
            else return null;

            return new Date[]{start, calendar.getTime()};
        } catch (Exception e) {
            return null;
        }
    }

    private void showCustomValidityDialog() {
        final State e = cur();

        if (!e.customValidity) {
            e.customStart.setTimeInMillis(System.currentTimeMillis());
            e.customExpiry.setTimeInMillis(System.currentTimeMillis());
            e.customExpiry.add(Calendar.YEAR, 1);
        }

        final Calendar start = (Calendar) e.customStart.clone();
        final Calendar expiry = (Calendar) e.customExpiry.clone();

        View dialogView = activity.getLayoutInflater().inflate(R.layout.dialog_validity, null);
        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setView(dialogView)
                .create();

        MaterialCardView startDateCard = dialogView.findViewById(R.id.startDateCard);
        MaterialCardView startTimeCard = dialogView.findViewById(R.id.startTimeCard);
        MaterialCardView expiryDateCard = dialogView.findViewById(R.id.expiryDateCard);
        MaterialCardView expiryTimeCard = dialogView.findViewById(R.id.expiryTimeCard);

        TextView startDatePreview = dialogView.findViewById(R.id.startDateSubtitle);
        TextView startTimePreview = dialogView.findViewById(R.id.startTimerSubtitle);
        TextView expiryDatePreview = dialogView.findViewById(R.id.expiryDateSubtitle);
        TextView expiryTimePreview = dialogView.findViewById(R.id.expiryTimeSubtitle);

        updateDatePreview(startDatePreview, start);
        updateTimePreview(startTimePreview, start);
        updateDatePreview(expiryDatePreview, expiry);
        updateTimePreview(expiryTimePreview, expiry);

        startDateCard.setOnClickListener(v -> pickDate(activity.getString(R.string.select_start_date), start, startDatePreview, "START_DATE"));
        startTimeCard.setOnClickListener(v -> pickTime(activity.getString(R.string.select_start_time), start, startTimePreview, "START_TIME"));
        expiryDateCard.setOnClickListener(v -> pickDate(activity.getString(R.string.select_expiry_date), expiry, expiryDatePreview, "EXPIRY_DATE"));
        expiryTimeCard.setOnClickListener(v -> pickTime(activity.getString(R.string.select_expiry_time), expiry, expiryTimePreview, "EXPIRY_TIME"));

        dialogView.findViewById(R.id.btnCancel).setOnClickListener(v -> dialog.dismiss());

        dialogView.findViewById(R.id.btnOk).setOnClickListener(v -> {
            if (!expiry.after(start)) {
                toast(activity.getString(R.string.expiry_must_be_after_start));
                return;
            }

            e.customStart.setTimeInMillis(start.getTimeInMillis());
            e.customExpiry.setTimeInMillis(expiry.getTimeInMillis());
            e.customValidity = true;

            e.customSummary = activity.getString(R.string.until_date, new SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                    .format(e.customExpiry.getTime()));

            validityDropdown.setDefaultOption(e.customSummary);
            dialog.dismiss();
        });

        dialog.show();
    }

    private void pickDate(String title, Calendar target, TextView preview, String tag) {
        MaterialDatePicker<Long> picker = MaterialDatePicker.Builder.datePicker()
                .setTitleText(title)
                .setSelection(toUtcMillis(target))
                .build();

        picker.addOnPositiveButtonClickListener(selection -> {
            Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
            utc.setTimeInMillis(selection);

            target.set(Calendar.YEAR, utc.get(Calendar.YEAR));
            target.set(Calendar.MONTH, utc.get(Calendar.MONTH));
            target.set(Calendar.DAY_OF_MONTH, utc.get(Calendar.DAY_OF_MONTH));

            updateDatePreview(preview, target);
        });

        picker.show(activity.getSupportFragmentManager(), tag);
    }

    private static long toUtcMillis(Calendar local) {
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.clear();
        utc.set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH));
        return utc.getTimeInMillis();
    }

    private void pickTime(String title, Calendar target, TextView preview, String tag) {
        MaterialTimePicker picker = new MaterialTimePicker.Builder()
                .setTimeFormat(TimeFormat.CLOCK_24H)
                .setInputMode(MaterialTimePicker.INPUT_MODE_KEYBOARD)
                .setHour(target.get(Calendar.HOUR_OF_DAY))
                .setMinute(target.get(Calendar.MINUTE))
                .setTitleText(title)
                .build();

        picker.addOnPositiveButtonClickListener(v -> {
            target.set(Calendar.HOUR_OF_DAY, picker.getHour());
            target.set(Calendar.MINUTE, picker.getMinute());
            target.set(Calendar.SECOND, 0);
            target.set(Calendar.MILLISECOND, 0);

            updateTimePreview(preview, target);
        });

        picker.show(activity.getSupportFragmentManager(), tag);
    }

    private static void updateDatePreview(TextView preview, Calendar calendar) {
        preview.setText(new SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(calendar.getTime()));
    }

    private static void updateTimePreview(TextView preview, Calendar calendar) {
        preview.setText(String.format(Locale.getDefault(), "%02d:%02d:%02d",
                calendar.get(Calendar.HOUR_OF_DAY),
                calendar.get(Calendar.MINUTE),
                calendar.get(Calendar.SECOND)));
    }

    private static String textOf(TextInputEditText input) {
        return input.getText() == null ? "" : input.getText().toString().trim();
    }

    static int parseIntOr(String value, int fallback) {
        try {
            return Integer.parseInt(value.trim().split("\\s+")[0]);
        } catch (Exception e) {
            return fallback;
        }
    }

    private void toast(String msg) {
        Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show();
    }
}