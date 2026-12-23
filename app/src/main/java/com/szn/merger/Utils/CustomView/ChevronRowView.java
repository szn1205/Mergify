package com.szn.merger.Utils.CustomView;

import android.content.Context;
import android.content.res.TypedArray;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.widget.ImageView;
import android.widget.TextView;

import com.google.android.material.card.MaterialCardView;
import com.szn.merger.R;

public class ChevronRowView extends MaterialCardView {
    public ChevronRowView(Context context, AttributeSet attrs) {
        super(context, attrs);
        LayoutInflater.from(context).inflate(R.layout.customview_chevron_card, this, true);
        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.ChevronRowView);
        ImageView icon = findViewById(R.id.icon);
        TextView title = findViewById(R.id.title);
        TextView subtitle = findViewById(R.id.subtitle);

        icon.setImageDrawable(a.getDrawable(R.styleable.ChevronRowView_rowIcon));
        title.setText(a.getString(R.styleable.ChevronRowView_rowTitle));
        subtitle.setText(a.getString(R.styleable.ChevronRowView_rowSubtitle));
        a.recycle();
    }
}
