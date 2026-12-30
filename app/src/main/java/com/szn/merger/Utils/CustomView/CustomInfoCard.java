package com.szn.merger.Utils.CustomView;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.szn.merger.R;
import com.szn.merger.Utils.Helpers.Utils;

public class CustomInfoCard extends MaterialCardView {

    private final TextView value;
    private static final int COLLAPSED_LINES = 3;
    private View arrow;

    public CustomInfoCard(Context context, AttributeSet attrs) {
        super(context, attrs);
        inflate(context, R.layout.customview_info_card, this);

        TextView label = findViewById(R.id.infoLabel);
        View copy = findViewById(R.id.infoCopy);
        MaterialCardView inner = findViewById(R.id.infoInner);
        value = findViewById(R.id.infoValue);

        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.InfoCard);
        label.setText(a.getString(R.styleable.InfoCard_cardLabel));
        String text = a.getString(R.styleable.InfoCard_cardValue);
        boolean nested = a.getBoolean(R.styleable.InfoCard_nested, false);
        boolean expandable = a.getBoolean(R.styleable.InfoCard_expandable, false);
        if (expandable) {
            arrow = findViewById(R.id.infoArrow);
            arrow.setVisibility(VISIBLE);
            collapse();
            inner.setContentPadding(0, 0, Utils.dpToPx(this, 26), 0);
            setOnClickListener(v -> {
                boolean expand = value.getMaxLines() == COLLAPSED_LINES;
                value.setMaxLines(expand ? Integer.MAX_VALUE : COLLAPSED_LINES);
                arrow.setRotation(expand ? 0f : 180f);
            });
        }
        a.recycle();
        if (text != null) value.setText(text);

        setCardElevation(0);
        setStrokeWidth(0);
        setRadius(Utils.dpToPx(this, nested ? 20 : 16));
        setCardBackgroundColor(MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorSurfaceVariant));
        inner.setRadius(Utils.dpToPx(this, 12));
        if (nested) {
            label.setTypeface(Typeface.DEFAULT_BOLD);
            copy.setVisibility(VISIBLE);
            inner.setRadius(Utils.dpToPx(this, 12));
            copy.setOnClickListener(v -> copyValue());
            inner.setCardBackgroundColor(MaterialColors.getColor(this,
                    com.google.android.material.R.attr.colorSurface));
            int p12 = Utils.dpToPx(this, 12);
            inner.setContentPadding(p12, p12, p12, p12);
            value.setTypeface(Typeface.MONOSPACE);
            value.setTextSize(12);
        } else {
            inner.setCardBackgroundColor(Color.TRANSPARENT);
            value.setTypeface(Typeface.DEFAULT_BOLD);
            value.setTextSize(14);
            inner.setRadius(0);
            setOnClickListener(v -> copyValue());
        }
        value.setTextIsSelectable(true);

        GestureDetector tap = new GestureDetector(context,
                new GestureDetector.SimpleOnGestureListener() {
                    @Override
                    public boolean onSingleTapUp(MotionEvent e) {
                        if (!value.hasSelection()) performClick();
                        return false;
                    }
                });

        value.setOnTouchListener((v, e) -> {
            tap.onTouchEvent(e);
            return false;
        });
    }

    public String getValue() {
        return value.getText().toString();
    }

    public void collapse() {
        if (arrow == null) return;
        value.setMaxLines(COLLAPSED_LINES);
        arrow.setRotation(180f);
    }

    private void copyValue() {
        ClipboardManager clipboard = getContext().getSystemService(ClipboardManager.class);
        clipboard.setPrimaryClip(ClipData.newPlainText("info", getValue().replace("\n", ":")));
        if (Build.VERSION.SDK_INT < 33) {
            Toast.makeText(getContext(), getContext().getString(R.string.copied), Toast.LENGTH_SHORT).show();
        }
    }
    public void setValue(CharSequence text) {
        value.setText(text);
    }
}