package com.szn.merger.Utils.CustomView;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.widget.ImageViewCompat;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.szn.merger.R;

public class ChevronRowView extends MaterialCardView {
    public ChevronRowView(Context context, AttributeSet attrs) {
        super(context, attrs);
        LayoutInflater.from(context).inflate(R.layout.customview_chevron_card, this, true);

        MaterialCardView iconCard = findViewById(R.id.iconCard);
        ImageView icon = findViewById(R.id.icon);
        TextView title = findViewById(R.id.title);
        TextView subtitle = findViewById(R.id.subtitle);

        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.ChevronRowView);
        icon.setImageDrawable(a.getDrawable(R.styleable.ChevronRowView_rowIcon));
        title.setText(a.getString(R.styleable.ChevronRowView_rowTitle));
        subtitle.setText(a.getString(R.styleable.ChevronRowView_rowSubtitle));
        boolean showIconBg = a.getBoolean(R.styleable.ChevronRowView_rowShowIconBackground, true);
        a.recycle();

        if (!showIconBg) {
            iconCard.setCardBackgroundColor(Color.TRANSPARENT);
            int tint = MaterialColors.getColor(icon, com.google.android.material.R.attr.colorOnSurfaceVariant);
            ImageViewCompat.setImageTintList(icon, ColorStateList.valueOf(tint));
        }
    }

    public void setSubtitle(CharSequence text) {
        TextView subtitle = findViewById(R.id.subtitle);
        subtitle.setText(text);
    }
}