package com.szn.merger.Core;

import android.net.Uri;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.documentfile.provider.DocumentFile;

import com.szn.merger.R;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public class SAFHelper {
    private static File lastPicked;
    public interface OnFilePickedListener {
        void onFilePicked(File file, String fileName, int splitsCount);
        void onError(String errorMsg);
    }

    private final AppCompatActivity activity;
    private final OnFilePickedListener listener;
    private final ActivityResultLauncher<String[]> filePickerLauncher;

    public SAFHelper(AppCompatActivity activity, OnFilePickedListener listener) {
        this.activity = activity;
        this.listener = listener;

        this.filePickerLauncher = activity.registerForActivityResult(
                new ActivityResultContracts.OpenDocument(), uri -> {
                    if (uri != null) {
                        handleUri(uri);
                    }
                }
        );
    }

    public void launchPicker() {
        filePickerLauncher.launch(new String[]{"*/*"});
    }

    public void handleUri(Uri uri) {
        new Thread(() -> {
            File tempFile = null;
            try {
                DocumentFile df = DocumentFile.fromSingleUri(activity, uri);
                String name = (df != null && df.getName() != null) ? df.getName() : "temp_file.apks";
                name = name.replaceAll("[\\\\/:*?\"<>|]", "_");

                if (lastPicked != null && lastPicked.exists()) lastPicked.delete();

                tempFile = new File(activity.getCacheDir(), name);
                try (InputStream is = activity.getContentResolver().openInputStream(uri);
                     FileOutputStream fos = new FileOutputStream(tempFile)) {
                    if (is == null) throw new IOException(activity.getString(R.string.cant_open_file));
                    byte[] buf = new byte[65536];
                    int r;
                    while ((r = is.read(buf)) != -1) fos.write(buf, 0, r);
                }
                lastPicked = tempFile;

                int count = getSplitCount(tempFile);
                final File f = tempFile;
                final String n = name;
                activity.runOnUiThread(() -> {
                    if (!activity.isFinishing() && listener != null)
                        listener.onFilePicked(f, n, count);
                });
            } catch (Throwable e) {
                if (tempFile != null) tempFile.delete();
                final String m = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                activity.runOnUiThread(() -> {
                    if (!activity.isFinishing() && listener != null) listener.onError(m);
                });
            }
        }).start();
    }

    private int getSplitCount(File apksFile) {
        int count = 0;

        try (ZipFile zipFile = new ZipFile(apksFile)) {
            java.util.Enumeration<? extends ZipEntry> entries = zipFile.entries();

            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();

                if (!entry.isDirectory()
                        && entry.getName().toLowerCase().endsWith(".apk")
                        && !entry.getName().equalsIgnoreCase("base.apk")) {
                    count++;
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        return count;
    }
}