package com.szn.merger.Utils.CustomView;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.interpolator.view.animation.FastOutSlowInInterpolator;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.szn.merger.R;
import com.szn.merger.Utils.Helpers.Utils;

public class CustomDropdownItem extends LinearLayout {
    private ImageView icon;
    private MaterialCardView iconCard;
    private View rootView;
    private ImageView arrow;
    private LinearLayout textContainer;
    private boolean expanded;
    private PopupWindow popupWindow;
    private String selectedOption;
    private String defaultOption;
    private View lastChecked;
    private String[] options;
    private Runnable onDismissListener;
    private String customLabel;
    private Runnable customAction;
    private EditText input;
    private int selectedIndex = -1;
    private boolean settingText;
    private OnTextEdited textListener;

    public interface OnTextEdited {
        void onEdited(int index, String text);
    }

    public void setOnTextEditedListener(OnTextEdited l) {
        textListener = l;
    }

    public int getSelectedIndex() {
        return selectedIndex;
    }

    public CustomDropdownItem(Context context) {
        super(context);
        init(context, null);
    }

    public CustomDropdownItem(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context, attrs);
    }

    public CustomDropdownItem(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context, attrs);
    }

    private void init(Context context, AttributeSet attrs) {
        LayoutInflater.from(context).inflate(R.layout.customview_dropdown, this, true);

        rootView = findViewById(R.id.root);
        icon = findViewById(R.id.img_icon);
        iconCard = findViewById(R.id.iconCard);
        arrow = findViewById(R.id.img_arrow);
        textContainer = findViewById(R.id.text_container);

        TextView title = findViewById(R.id.txt_title);
        TextView subtitle = findViewById(R.id.txt_subtitle);

        if (attrs != null) {
            TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.CustomDropdownItem);

            String titleText = a.getString(R.styleable.CustomDropdownItem_title);
            String subtitleText = a.getString(R.styleable.CustomDropdownItem_subtitle);
            int iconResId = a.getResourceId(R.styleable.CustomDropdownItem_icon, 0);

            title.setText(titleText);

            if (subtitleText == null || subtitleText.trim().isEmpty()) {
                subtitle.setVisibility(GONE);
            } else {
                subtitle.setText(subtitleText);
                subtitle.setVisibility(VISIBLE);
            }
            if (!a.getBoolean(R.styleable.CustomDropdownItem_showIconBackground, true)) {
                iconCard.setCardBackgroundColor(Color.TRANSPARENT);
                icon.setImageTintList(android.content.res.ColorStateList.valueOf(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant)));
            }
            updateIcon(iconResId);
            if (a.getBoolean(R.styleable.CustomDropdownItem_editableTitle, false))
                makeEditable(title);

            if (a.getBoolean(R.styleable.CustomDropdownItem_compact, false)) {
                int pad = Utils.dpToPx(this, 6);
                int start = Utils.dpToPx(this, iconResId != 0 ? 6 : 14);
                rootView.setMinimumHeight(Utils.dpToPx(this, 48));
                rootView.setPadding(start, pad, Utils.dpToPx(this, 16), pad);
                iconCard.getLayoutParams().width = Utils.dpToPx(this, 36);
                iconCard.getLayoutParams().height = Utils.dpToPx(this, 36);
            }
            a.recycle();
        }
        rootView.setOnClickListener(v -> open());
    }

    public void open() {
        if (options == null || options.length == 0 || expanded) return;
        showPopupWindow();
    }

    public void setInternalClickEnabled(boolean enabled) {
        rootView.setClickable(enabled);
        rootView.setFocusable(enabled);
        if (!enabled) {
            rootView.setBackground(null);
            rootView.setForeground(null);
        }
    }

    private void updateIcon(int iconResId) {
        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) textContainer.getLayoutParams();

        if (iconResId != 0) {
            icon.setImageResource(iconResId);
            iconCard.setVisibility(VISIBLE);
            params.setMarginStart(Utils.dpToPx(this, 16));
        } else {
            iconCard.setVisibility(GONE);
            params.setMarginStart(0);
        }

        textContainer.setLayoutParams(params);
    }

    private void setTitle(String text) {
        settingText = true;
        TextView sub = findViewById(R.id.txt_subtitle);
        if (sub.getVisibility() == VISIBLE) {
            sub.setText(text);
        } else {
            ((TextView) findViewById(R.id.txt_title)).setText(text);
            if (input != null) input.setText(text);
        }
        settingText = false;
    }

    private void makeEditable(TextView title) {
        input = new EditText(getContext());
        input.setText(title.getText());
        input.setTextColor(title.getTextColors());
        input.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, title.getTextSize());
        input.setTypeface(title.getTypeface());
        input.setBackground(null);
        input.setPadding(0, 0, 0, 0);
        input.setSingleLine(true);
        title.setVisibility(GONE);
        textContainer.addView(input, 0, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        input.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void afterTextChanged(android.text.Editable s) {
                if (settingText || options == null || selectedIndex < 0) return;
                selectedOption = options[selectedIndex] = s.toString();
                if (textListener != null) textListener.onEdited(selectedIndex, selectedOption);
            }
        });
    }

    public void setOptions(String... options) {
        this.options = options == null ? null : options.clone();
        lastChecked = null;

        if (options == null || options.length == 0) {
            selectedOption = null;
            defaultOption = null;
            return;
        }

        defaultOption = options[0];

        if (selectedOption == null || !containsOption(options, selectedOption))
            selectedOption = defaultOption;

        selectedIndex = java.util.Arrays.asList(options).indexOf(selectedOption);
        setTitle(selectedOption);
    }

    private boolean containsOption(String[] list, String value) {
        if (value == null) return false;
        for (String s : list) if (value.equals(s)) return true;
        return false;
    }

    public void setDefaultOption(String option) {
        defaultOption = option;
        selectedOption = option;
        selectedIndex = options == null ? -1 : java.util.Arrays.asList(options).indexOf(option);
        setTitle(option);
    }

    public String getDefaultOption() {
        return defaultOption;
    }

    public String getSelectedOption() {
        return selectedOption;
    }

    public void setOnDismissListener(Runnable listener) {
        onDismissListener = listener;
    }

    public void setCustomAction(String label, Runnable action) {
        customLabel = label;
        customAction = action;
    }

    private void showPopupWindow() {
        int maxTextWidth = 0;
        LinearLayout container = new LinearLayout(getContext());
        container.setOrientation(LinearLayout.VERTICAL);
        int p8 = Utils.dpToPx(this, 8);
        container.setPadding(0, p8, 0, p8);

        MaterialCardView card = new MaterialCardView(getContext());
        card.setLayoutParams(new ViewGroup.LayoutParams(Utils.dpToPx(this, 280), ViewGroup.LayoutParams.WRAP_CONTENT));
        card.setRadius(Utils.dpToPx(this, 16));
        card.setCardElevation(Utils.dpToPx(this, 10));
        card.setPreventCornerOverlap(true);
        card.setClipToOutline(true);
        card.setStrokeWidth(0);
        card.setCardBackgroundColor(MaterialColors.getColor(card, com.google.android.material.R.attr.colorSurfaceContainerHigh));

        ScrollView scroll = new ScrollView(getContext());
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(container);

        LinearLayout wrapper = new LinearLayout(getContext());
        wrapper.setOrientation(LinearLayout.VERTICAL);
        wrapper.addView(scroll, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        if (customLabel != null && customAction != null) {
            wrapper.setPadding(0, 0, 0, Utils.dpToPx(this, 8));

            View divider = new View(getContext());
            divider.setBackgroundColor(MaterialColors.getColor(divider, com.google.android.material.R.attr.colorOutlineVariant));

            LayoutParams dividerParams = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Utils.dpToPx(this, 1));
            dividerParams.setMargins(Utils.dpToPx(this, 20), Utils.dpToPx(this, 8), Utils.dpToPx(this, 20), Utils.dpToPx(this, 4));
            wrapper.addView(divider, dividerParams);

            View customRow = LayoutInflater.from(getContext()).inflate(R.layout.item_dropdown_custom, wrapper, false);
            TextView customText = customRow.findViewById(R.id.customText);
            customText.setText(customLabel);
            maxTextWidth = Math.max(maxTextWidth, (int) Math.ceil(customText.getPaint().measureText(customLabel)));
            customRow.setOnClickListener(v -> {
                dismissPopupWindow();
                customAction.run();
            });
            wrapper.addView(customRow);
        }

        card.addView(wrapper);

        lastChecked = null;

        for (String option : options) {
            final int index = container.getChildCount();
            View row = LayoutInflater.from(getContext()).inflate(R.layout.item_dropdown_option, container, false);
            TextView optionText = row.findViewById(R.id.optionText);
            ImageView check = row.findViewById(R.id.check);

            optionText.setText(option);
            check.setVisibility(VISIBLE);
            maxTextWidth = Math.max(maxTextWidth, (int) Math.ceil(optionText.getPaint().measureText(option)));

            if (index == selectedIndex) lastChecked = row;
            else check.setVisibility(INVISIBLE);

            row.setOnClickListener(v -> {
                if (lastChecked != v) {
                    if (lastChecked != null)
                        lastChecked.findViewById(R.id.check).setVisibility(INVISIBLE);
                    v.findViewById(R.id.check).setVisibility(VISIBLE);
                    lastChecked = v;
                    selectedIndex = index;
                    selectedOption = options[index];
                    setTitle(selectedOption);
                }
                dismissPopupWindow();
            });

            container.addView(row);
        }

        int chrome = Utils.dpToPx(this, 16) + Utils.dpToPx(this, 16) + Utils.dpToPx(this, 24) + Utils.dpToPx(this, 12);
        int minWidth = Utils.dpToPx(this, 112);
        int maxWidth = Math.min(Utils.dpToPx(this, 280), getResources().getDisplayMetrics().widthPixels - Utils.dpToPx(this, 32));
        int popupWidth = Math.max(minWidth, Math.min(maxTextWidth + chrome, maxWidth));
        int margin = Utils.dpToPx(this, 4);
        int contentHeight = Utils.dpToPx(this, 56) * options.length + Utils.dpToPx(this, 16);
        if (customLabel != null && customAction != null) contentHeight += Utils.dpToPx(this, 57);

        int[] loc = new int[2];
        getLocationOnScreen(loc);

        Rect frame = new Rect();
        getWindowVisibleDisplayFrame(frame);

        int spaceBelow = frame.bottom - (loc[1] + getHeight()) - margin;
        int spaceAbove = loc[1] - frame.top - margin;
        boolean fitsBelow = contentHeight <= spaceBelow;
        boolean fitsAbove = contentHeight <= spaceAbove;
        boolean center = !fitsBelow && !fitsAbove;
        boolean openUp = !fitsBelow && fitsAbove;
        int screenMargin = Utils.dpToPx(this, 16);
        int popupHeight = center
                ? Math.min(contentHeight, frame.height() - screenMargin * 2)
                : contentHeight;

        card.getLayoutParams().width = popupWidth;
        card.getLayoutParams().height = popupHeight;

        popupWindow = new PopupWindow(card, popupWidth, popupHeight, true);
        popupWindow.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popupWindow.setOutsideTouchable(true);
        popupWindow.setElevation(Utils.dpToPx(this, 10));

        popupWindow.setOnDismissListener(() -> {
            expanded = false;
            arrow.animate().rotation(0f).setDuration(250).setInterpolator(new FastOutSlowInInterpolator()).start();
            if (onDismissListener != null) onDismissListener.run();
        });

        expanded = true;
        arrow.animate().rotation(180f).setDuration(250).setInterpolator(new FastOutSlowInInterpolator()).start();

        if (center) {
            popupWindow.setAnimationStyle(android.R.style.Animation_Dialog);
            int x = Math.max(screenMargin, loc[0] + getWidth() - popupWidth);
            int y = frame.top + (frame.height() - popupHeight) / 2;
            popupWindow.showAtLocation(this, Gravity.TOP | Gravity.START, x, y);
        } else {
            int yOffset = openUp ? -(getHeight() + popupHeight + margin) : margin;
            popupWindow.showAsDropDown(this, 0, yOffset, Gravity.END);
        }
    }

    public void dismissPopupWindow() {
        if (popupWindow != null && popupWindow.isShowing()) popupWindow.dismiss();
    }

    public View getLastChecked() {
        return lastChecked;
    }
}