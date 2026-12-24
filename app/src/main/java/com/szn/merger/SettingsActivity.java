package com.szn.merger;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.szn.merger.Features.DeviceInstall.DeviceInstallActivity;
import com.szn.merger.Utils.Helpers.ThemeManager;

public class SettingsActivity extends AppCompatActivity {


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.register(this);
        ThemeManager.applyTheme(this);
        ThemeManager.applyLanguage(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        setupListeners();
    }

    private void setupListeners() {
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.rowDevice).setOnClickListener(v -> startActivity(new Intent(this, DeviceInstallActivity.class)));
    }
}