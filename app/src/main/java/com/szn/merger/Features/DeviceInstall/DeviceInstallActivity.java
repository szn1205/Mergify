package com.szn.merger.Features.DeviceInstall;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.szn.merger.R;
import com.szn.merger.Utils.Helpers.ThemeManager;

public class DeviceInstallActivity extends AppCompatActivity {

    private DeviceInstallSection section;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.register(this);
        ThemeManager.applyTheme(this);
        ThemeManager.applyLanguage(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_auto);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
        section = new DeviceInstallSection(this, findViewById(R.id.sectionAuto));
    }

    @Override
    protected void onResume() {
        super.onResume();
        section.onResume();
    }
}
