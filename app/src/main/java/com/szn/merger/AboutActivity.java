package com.szn.merger;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.szn.merger.Features.Appearance.AppearanceManager;
import com.szn.merger.Utils.Helpers.AppSupportManager;

public class AboutActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppearanceManager.apply(this);
        setContentView(R.layout.activity_about);
        new AppSupportManager(this).setupAbout();
    }
}
