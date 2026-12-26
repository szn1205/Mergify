package com.szn.merger.Features.Appearance;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.szn.merger.R;

public class AppearanceActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppearanceManager.apply(this);
        setContentView(R.layout.activity_appearance);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
        new AppearanceSection(this, findViewById(R.id.sectionAppearance));
    }
}