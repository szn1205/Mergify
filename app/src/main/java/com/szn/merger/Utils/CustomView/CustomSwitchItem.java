package com.szn.merger.Utils.CustomView;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.widget.ImageViewCompat;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.szn.merger.R;

public class CustomSwitchItem extends LinearLayout {

    private final MaterialSwitch switchButton;
    private final LinearLayout root;

    public CustomSwitchItem(Context context, AttributeSet attrs) {
        super(context, attrs);

        LayoutInflater.from(context).inflate(R.layout.customview_switch, this, true);

        TextView titleView = findViewById(R.id.txt_title);
        ImageView iconView = findViewById(R.id.img_icon);
        MaterialCardView iconCard = findViewById(R.id.iconCard);

        switchButton = findViewById(R.id.switch_action);
        root = findViewById(R.id.root);
        root.setOnClickListener(v -> switchButton.performClick());

        TypedArray array = context.obtainStyledAttributes(attrs, R.styleable.CustomSwitchItem);
        titleView.setText(array.getString(R.styleable.CustomSwitchItem_itemTitle));
        int iconRes = array.getResourceId(R.styleable.CustomSwitchItem_itemIcon, 0);
        boolean showIconBg = array.getBoolean(R.styleable.CustomDropdownItem_showIconBackground, false);
        array.recycle();

        if (iconRes != 0) {
            iconView.setImageResource(iconRes);
        }

        if (!showIconBg) {
            iconCard.setCardBackgroundColor(Color.TRANSPARENT);
            int tint = MaterialColors.getColor(iconView, com.google.android.material.R.attr.colorOnSurfaceVariant);
            ImageViewCompat.setImageTintList(iconView, ColorStateList.valueOf(tint));
        }

        setOnClickListener(v -> {
            if (!switchButton.isPressed()) {
                switchButton.toggle();
            }
        });
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        switchButton.setEnabled(enabled);
        root.setEnabled(enabled);
        setClickable(enabled);
        setFocusable(enabled);
        setAlpha(enabled ? 1f : 0.5f);
    }

    public void setChecked(boolean checked) {
        switchButton.setChecked(checked);
    }

    public void setOnCheckedChangeListener(CompoundButton.OnCheckedChangeListener listener) {
        switchButton.setOnCheckedChangeListener(listener);
    }
}