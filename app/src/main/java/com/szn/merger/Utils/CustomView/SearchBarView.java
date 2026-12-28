package com.szn.merger.Utils.CustomView;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.OvalShape;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.szn.merger.R;
import com.szn.merger.Utils.Helpers.Utils;

public class SearchBarView extends MaterialCardView {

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
    private Drawable circleRipple() {
        ShapeDrawable mask = new ShapeDrawable(new OvalShape());
        mask.getPaint().setColor(Color.WHITE);

        int color = MaterialColors.getColor(this, android.R.attr.colorControlHighlight);
        return new RippleDrawable(ColorStateList.valueOf(color), null, mask);
    }

    public SearchBarView(Context context, AttributeSet attrs) {
        super(context, attrs);
        LayoutInflater.from(context).inflate(R.layout.customview_search_bar, this, true);

        searchIcon = findViewById(R.id.searchIcon);
        input = findViewById(R.id.searchInput);
        btnClear = findViewById(R.id.btnClear);
        btnSort = findViewById(R.id.btnSort);

        btnClear.setBackground(circleRipple());
        btnSort.setBackground(circleRipple());
        btnClear.setOnClickListener(v -> input.setText(""));
        btnSort.setOnClickListener(v -> showSortPopup());

        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.SearchBarView);
        setSearchIconVisible(a.getBoolean(R.styleable.SearchBarView_showSearchIcon, false));
        setHint(a.getString(R.styleable.SearchBarView_searchHint));
        a.recycle();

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
        input.setPaddingRelative(Utils.dpToPx(this, show ? 4 : 16), input.getPaddingTop(), input.getPaddingEnd(), input.getPaddingBottom());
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
        int p8 = Utils.dpToPx(this, 8);
        container.setPadding(0, p8, 0, p8);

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
                Math.max(Utils.dpToPx(this, 160), maxTextWidth + Utils.dpToPx(this, 68)),
                getResources().getDisplayMetrics().widthPixels - Utils.dpToPx(this, 32));

        MaterialCardView card = new MaterialCardView(getContext());
        card.setRadius(Utils.dpToPx(this, 16));
        card.setCardElevation(Utils.dpToPx(this, 10));
        card.setStrokeWidth(0);
        card.setCardBackgroundColor(MaterialColors.getColor(card,
                com.google.android.material.R.attr.colorSurfaceContainerHigh));
        card.addView(container);

        popupWindow = new PopupWindow(card, popupWidth, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        popupWindow.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popupWindow.setOutsideTouchable(true);
        popupWindow.setElevation(Utils.dpToPx(this, 10));
        popupWindow.showAsDropDown(this, 0, Utils.dpToPx(this, 4), Gravity.END);
    }
}