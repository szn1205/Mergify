package com.szn.merger.Features.DeviceInstall;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.szn.merger.Features.Appearance.AppearanceManager;
import com.szn.merger.R;

public class DeviceInstallActivity extends AppCompatActivity {

    private DeviceInstallSection section;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        AppearanceManager.apply(this);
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
