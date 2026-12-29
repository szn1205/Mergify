package com.szn.merger;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.szn.merger.Features.Appearance.AppearanceActivity;
import com.szn.merger.Features.Appearance.AppearanceManager;
import com.szn.merger.Features.DeviceInstall.DeviceInstallActivity;
import com.szn.merger.Features.Processing.ProcessingActivity;
import com.szn.merger.Features.Signing.SigningActivity;
import com.szn.merger.Utils.Helpers.AppSupportManager;

public class SettingsActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppearanceManager.apply(this);
        setContentView(R.layout.activity_settings);
        setupListeners();
        new AppSupportManager(this).setupSettings();
    }

    private void setupListeners() {
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.rowAbout).setOnClickListener(v -> startActivity(new Intent(this, AboutActivity.class)));
        findViewById(R.id.rowAppearance).setOnClickListener(v -> startActivity(new Intent(this, AppearanceActivity.class)));
        findViewById(R.id.rowDevice).setOnClickListener(v -> startActivity(new Intent(this, DeviceInstallActivity.class)));
        findViewById(R.id.rowSigning).setOnClickListener(v -> startActivity(new Intent(this, SigningActivity.class)));
        findViewById(R.id.rowProcessing).setOnClickListener(v -> startActivity(new Intent(this, ProcessingActivity.class)));
    }
}