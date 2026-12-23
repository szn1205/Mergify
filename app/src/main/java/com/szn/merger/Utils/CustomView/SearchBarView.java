package com.szn.merger.Utils.CustomView;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.szn.merger.R;

public class SearchBarView extends FrameLayout {

    public interface OnSortChangedListener {
        void onSortChanged(int index);
    }
    private final EditText input;
    private final ImageButton btnClear;
    private final ImageButton btnSort;
    private final ImageView searchIcon;
    private PopupWindow popupWindow;
    private String[] sortOptions;
    private int sortIndex;
    private OnSortChangedListener sortListener;
    private boolean clearShown = false;

    public SearchBarView(Context context) {
        this(context, null);
    }

    public SearchBarView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    private android.graphics.drawable.Drawable circleRipple() {
        android.graphics.drawable.ShapeDrawable mask =
                new android.graphics.drawable.ShapeDrawable(
                        new android.graphics.drawable.shapes.OvalShape());
        mask.getPaint().setColor(Color.WHITE);

        int color = MaterialColors.getColor(this, android.R.attr.colorControlHighlight);
        return new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(color), null, mask);
    }

    public SearchBarView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        LayoutInflater.from(context).inflate(R.layout.customview_search_bar, this, true);

        searchIcon = findViewById(R.id.searchIcon);
        input = findViewById(R.id.searchInput);
        btnClear = findViewById(R.id.btnClear);
        btnSort = findViewById(R.id.btnSort);
        btnClear.setBackground(circleRipple());
        btnSort.setBackground(circleRipple());
        btnClear.setOnClickListener(v -> input.setText(""));
        btnSort.setOnClickListener(v -> showSortPopup());
        boolean showSearchIcon = false;
        if (attrs != null) {
            TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.SearchBarView, defStyleAttr, 0);
            showSearchIcon = a.getBoolean(R.styleable.SearchBarView_showSearchIcon, false);
            a.recycle();
        }
        setSearchIconVisible(showSearchIcon);
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                setClearVisible(s.length() > 0);
            }
        });
    }

    public EditText getEditText() {
        return input;
    }

    public void setHint(CharSequence hint) {
        input.setHint(hint);
    }
    public void setSearchIconVisible(boolean show) {
        searchIcon.setVisibility(show ? VISIBLE : GONE);
        input.setPaddingRelative(dp(show ? 4 : 16), input.getPaddingTop(), input.getPaddingEnd(), input.getPaddingBottom());
    }
    public void setSortOptions(String[] options, int selectedIndex, OnSortChangedListener listener) {
        this.sortOptions = options;
        this.sortIndex = selectedIndex;
        this.sortListener = listener;
        btnSort.setVisibility(options == null || options.length == 0 ? GONE : VISIBLE);
    }

    private void setClearVisible(boolean show) {
        if (show == clearShown) return;
        clearShown = show;
        btnClear.animate().cancel();
        if (show) {
            btnClear.setAlpha(0f);
            btnClear.setVisibility(VISIBLE);
            btnClear.animate().alpha(1f).setDuration(150).start();
        } else {
            btnClear.animate().alpha(0f).setDuration(150)
                    .withEndAction(() -> btnClear.setVisibility(GONE)).start();
        }
    }

    private void showSortPopup() {
        if (sortOptions == null || sortOptions.length == 0) return;
        if (popupWindow != null && popupWindow.isShowing()) {
            popupWindow.dismiss();
            return;
        }

        InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(input.getWindowToken(), 0);

        LinearLayout container = new LinearLayout(getContext());
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(0, dp(8), 0, dp(8));

        int maxTextWidth = 0;
        for (int i = 0; i < sortOptions.length; i++) {
            final int index = i;
            View row = LayoutInflater.from(getContext())
                    .inflate(R.layout.item_dropdown_option, container, false);
            TextView text = row.findViewById(R.id.optionText);
            ImageView check = row.findViewById(R.id.check);

            text.setText(sortOptions[i]);
            check.setVisibility(i == sortIndex ? VISIBLE : INVISIBLE);
            maxTextWidth = Math.max(maxTextWidth,
                    (int) Math.ceil(text.getPaint().measureText(sortOptions[i])));

            row.setOnClickListener(v -> {
                popupWindow.dismiss();
                if (index != sortIndex) {
                    sortIndex = index;
                    if (sortListener != null) sortListener.onSortChanged(index);
                }
            });
            container.addView(row);
        }

        int popupWidth = Math.min(
                Math.max(dp(160), maxTextWidth + dp(68)),
                getResources().getDisplayMetrics().widthPixels - dp(32));

        MaterialCardView card = new MaterialCardView(getContext());
        card.setRadius(dp(16));
        card.setCardElevation(dp(10));
        card.setStrokeWidth(0);
        card.setCardBackgroundColor(MaterialColors.getColor(card,
                com.google.android.material.R.attr.colorSurfaceContainerHigh));
        card.addView(container);

        popupWindow = new PopupWindow(card, popupWidth, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        popupWindow.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popupWindow.setOutsideTouchable(true);
        popupWindow.setElevation(dp(10));
        popupWindow.showAsDropDown(this, 0, dp(4), Gravity.END);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}