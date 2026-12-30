package com.szn.merger.Utils.Helpers;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Build;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.shape.MaterialShapeDrawable;
import com.szn.merger.BuildConfig;
import com.szn.merger.R;
import com.szn.merger.Utils.CustomView.DotsSpinnerView;

import org.json.JSONObject;
import org.json.JSONArray;

import java.net.HttpURLConnection;
import java.net.URL;
import java.text.DateFormat;
import java.util.Date;
import java.util.Scanner;

public class AppSupportManager {

    private static final String PROFILE = "https://github.com/szn1205";
    private static final String REPO = PROFILE + "/Mergify";
    private static final String LATEST_API = "https://api.github.com/repos/szn1205/Mergify/releases/latest";
    private static final String RELEASES_API = "https://api.github.com/repos/szn1205/Mergify/releases?per_page=10";
    private final AppCompatActivity activity;

    public AppSupportManager(AppCompatActivity activity) {
        this.activity = activity;
    }

    public void setupSettings() {
        TextView version = activity.findViewById(R.id.txtVersion);
        version.setText(activity.getString(R.string.version_format, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE));
        showLastChecked();
        activity.findViewById(R.id.btnCheckUpdate).setOnClickListener(v -> checkUpdate());
        activity.findViewById(R.id.btnInfo).setOnClickListener(v -> reportBug());
        activity.findViewById(R.id.btnChangelog).setOnClickListener(v -> showChangelog(v));
    }

    private void showChangelog(View button) {
        button.setEnabled(false);

        new Thread(() -> {
            StringBuilder text = new StringBuilder();
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(RELEASES_API).openConnection();
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(10000);
                try (Scanner s = new Scanner(conn.getInputStream(), "UTF-8").useDelimiter("\\A")) {
                    JSONArray releases = new JSONArray(s.next());
                    for (int i = 0; i < releases.length(); i++) {
                        JSONObject release = releases.getJSONObject(i);
                        String body = release.isNull("body") ? "" : release.getString("body").trim();
                        body = body.replaceAll("(?m)^#{1,6}[ \\t]*", "")
                                .replaceAll("(?m)^---[ \\t]*$", "")
                                .replaceAll("(?m)^([ \\t]*)[*-][ \\t]+", "$1• ")
                                .replace("**", "")
                                .replace("`", "");
                        text.append(release.getString("tag_name")).append('\n')
                                .append(body.isEmpty() ? activity.getString(R.string.no_notes) : body).append("\n\n");
                    }
                }
                if (text.length() == 0) text.append(activity.getString(R.string.no_releases_yet));
            } catch (Exception e) {
                text.setLength(0);
                text.append(activity.getString(R.string.failed_load_changelog));
            }

            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                button.setEnabled(true);
                new MaterialAlertDialogBuilder(activity)
                        .setTitle(R.string.whats_new)
                        .setMessage(text.toString().trim())
                        .setPositiveButton(android.R.string.ok, null)
                        .show();
            });
        }).start();
    }
    private void showLastChecked() {
        long time = activity.getPreferences(Context.MODE_PRIVATE).getLong("lastChecked", 0);
        TextView text = activity.findViewById(R.id.txtLastChecked);
        text.setText(activity.getString(R.string.last_checked_format, (time == 0 ? activity.getString(R.string.never)
                : DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(new Date(time)))));
    }

    private void checkUpdate() {
        MaterialButton button = activity.findViewById(R.id.btnCheckUpdate);
        DotsSpinnerView spinner = activity.findViewById(R.id.spinnerUpdate);

        button.setEnabled(false);
        TextView checking = activity.findViewById(R.id.txtChecking);
        button.setText("");
        spinner.setDotColor(checking.getCurrentTextColor());
        spinner.setVisibility(View.VISIBLE);
        checking.setVisibility(View.VISIBLE);

        new Thread(() -> {
            String latest = null;
            String link = null;
            String notes = "";
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(LATEST_API).openConnection();
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(10000);
                try (Scanner s = new Scanner(conn.getInputStream()).useDelimiter("\\A")) {
                    JSONObject json = new JSONObject(s.next());
                    link = json.getString("html_url");
                    latest = json.getString("tag_name").replaceFirst("^v", "");
                    notes = json.isNull("body") ? "" : json.getString("body");
                }
            } catch (Exception e) {
                latest = null;
            }

            String version = latest;
            String url = link;
            String changes = notes;
            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                button.setEnabled(true);
                spinner.setVisibility(View.GONE);
                checking.setVisibility(View.GONE);

                if (version == null) {
                    button.setText(R.string.check_failed);
                    return;
                }
                activity.getPreferences(Context.MODE_PRIVATE).edit()
                        .putLong("lastChecked", System.currentTimeMillis()).apply();
                showLastChecked();

                if (isNewer(version, BuildConfig.VERSION_NAME)) {
                    button.setText(R.string.update_available);
                    showUpdateDialog(version, url, changes);
                } else {
                    button.setText(R.string.up_to_date);
                }
            });
        }).start();
    }

    private boolean isNewer(String latest, String current) {
        String[] a = latest.split("\\.");
        String[] b = current.split("\\.");
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? number(a[i]) : 0;
            int y = i < b.length ? number(b[i]) : 0;
            if (x != y) return x > y;
        }
        return false;
    }

    private int number(String part) {
        String digits = part.replaceAll("\\D.*", "");
        return digits.isEmpty() ? 0 : Integer.parseInt(digits);
    }

    private void showUpdateDialog(String version, String url, String notes) {
        String message = BuildConfig.VERSION_NAME + " → " + version;
        if (!notes.trim().isEmpty()) message += "\n\n" + activity.getString(R.string.whats_new_header) + notes.trim();

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(activity);
        builder.setTitle(R.string.update_available)
                .setMessage(message)
                .setNegativeButton(R.string.cancel_app, null)
                .setPositiveButton(R.string.download_now, (d, w) ->
                        activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))));

        ((MaterialShapeDrawable) builder.getBackground()).setCornerSize(Utils.dpToPx(activity, 28));

        AlertDialog dialog = builder.create();
        dialog.show();

        MaterialButton download = (MaterialButton) dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        download.setCornerRadius(Utils.dpToPx(activity, 16));
        download.setBackgroundTintList(ColorStateList.valueOf(MaterialColors.getColor(download, androidx.appcompat.R.attr.colorPrimary)));
        download.setTextColor(MaterialColors.getColor(download, com.google.android.material.R.attr.colorOnPrimary));
    }

    public void setupAbout() {
        MaterialToolbar toolbar = activity.findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> activity.finish());

        TextView version = activity.findViewById(R.id.txtAboutVersion);
        version.setText(activity.getString(R.string.version_format, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE));

        activity.findViewById(R.id.rowDeveloper).setOnClickListener(v -> open(PROFILE));
        activity.findViewById(R.id.rowSource).setOnClickListener(v -> open(REPO));
        activity.findViewById(R.id.rowLicense).setOnClickListener(v -> open(REPO + "/blob/master/LICENSE"));
        activity.findViewById(R.id.rowDonate).setOnClickListener(v -> open("https://sociabuzz.com/szn1205/donate"));
    }

    private void open(String url) {
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(activity, R.string.no_browser_found, Toast.LENGTH_SHORT).show();
        }
    }

    private void reportBug() {
        String body = "**What happened?**\n\n\n**Steps to reproduce**\n\n\n---\n"
                + "App: " + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")\n"
                + "Android: " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")\n"
                + "Device: " + Build.MANUFACTURER + " " + Build.MODEL;

        open(REPO + "/issues/new?title=" + Uri.encode("[Bug] ") + "&body=" + Uri.encode(body));
    }
}
