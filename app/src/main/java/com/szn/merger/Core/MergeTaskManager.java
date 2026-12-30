package com.szn.merger.Core;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.reandroid.apkeditor.merge.MergerOptions;
import com.szn.merger.Core.REAndroid.Merger;
import com.szn.merger.Features.DeviceInstall.DeviceInstallManager;
import com.szn.merger.R;
import com.szn.merger.Utils.CustomView.StableScrollView;
import com.szn.merger.Features.Processing.ProcessingManager;
import com.szn.merger.Utils.Helpers.Utils;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

public class MergeTaskManager {

    private final Activity activity;
    private final TextView loadingPercent;
    private ValueAnimator bottomAnimator;
    private final TextView loadingTime;
    private final StableScrollView scrollCard;
    private ValueAnimator progressAnimator;
    private final ViewGroup logContainer;
    private final LinearProgressIndicator loadingBar;
    private final OnMergeCompletedListener listener;
    private static final Handler timerHandler = new Handler(Looper.getMainLooper());

    private boolean userTouchingScroll;
    private boolean bottomLocked = true;
    private int touchSlop;
    private int currentProgress;
    private long startTime;
    private static Runnable timerRunnable;
    public static File finalOutput;
    private static volatile boolean isRunning = false;
    private static volatile int currentRun = 0;
    private static volatile Merger currentMerger;
    private static volatile Thread currentThread;
    private Runnable onLogsStart;
    private boolean logsStartFired;

    public void setOnLogsStartListener(Runnable r) {
        onLogsStart = r;
    }
    private static java.util.function.Consumer<Boolean> stateListener;

    public static void setStateListener(java.util.function.Consumer<Boolean> l) {
        stateListener = l;
    }

    private static void notifyState() {
        final boolean running = isRunning;
        timerHandler.post(() -> {
            if (stateListener != null) stateListener.accept(running);
        });
    }

    public static boolean isRunning() {
        return isRunning;
    }

    public void resetUi() {
        if (progressAnimator != null) progressAnimator.cancel();
        if (bottomAnimator != null) bottomAnimator.cancel();
        currentProgress = 0;
        loadingBar.setProgressCompat(0, false);
        loadingPercent.setText("0%");
        loadingTime.setText("00:00");
    }

    public MergeTaskManager(Activity activity, ViewGroup logContainer, StableScrollView scrollCard, LinearProgressIndicator loadingBar, OnMergeCompletedListener listener, TextView loadingPercent, TextView loadingTime) {
        this.activity = activity;
        this.logContainer = logContainer;
        this.scrollCard = scrollCard;
        this.loadingBar = loadingBar;
        this.listener = listener;
        this.loadingPercent = loadingPercent;
        this.loadingTime = loadingTime;
        touchSlop = ViewConfiguration.get(activity).getScaledTouchSlop();
        setupScrollLock();
    }

    private void setupScrollLock() {
        scrollCard.setOnTouchListener(new View.OnTouchListener() {
            private float downY;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        userTouchingScroll = true;
                        downY = event.getY();
                        break;

                    case MotionEvent.ACTION_MOVE:
                        if (Math.abs(event.getY() - downY) > touchSlop)
                            bottomLocked = false;
                        break;

                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        userTouchingScroll = false;
                        if (isAtBottom()) {
                            bottomLocked = true;
                            forceBottom();
                        } else {
                            bottomLocked = false;
                        }
                        break;
                }

                return false;
            }
        });

        scrollCard.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            if (!bottomLocked || userTouchingScroll) return;
            forceBottom();
        });

        scrollCard.post(() -> {
            bottomLocked = true;
            forceBottom();
        });
    }

    private boolean isAtBottom() {
        View child = scrollCard.getChildAt(0);
        if (child == null) return true;

        int maxScroll = Math.max(0, child.getHeight() - scrollCard.getHeight());
        return scrollCard.getScrollY() >= maxScroll - touchSlop;
    }

    private void forceBottom() {
        if (!bottomLocked || userTouchingScroll) return;

        View child = scrollCard.getChildAt(0);
        if (child == null) return;

        int maxScroll = Math.max(0, child.getHeight() - scrollCard.getHeight());
        if (scrollCard.getScrollY() == maxScroll) return;

        if (bottomAnimator != null) bottomAnimator.cancel();
        scrollCard.scrollTo(0, maxScroll);
    }

    private void startTimer() {
        startTime = System.currentTimeMillis();

        timerRunnable = new Runnable() {
            @Override
            public void run() {
                long elapsed = System.currentTimeMillis() - startTime;
                long totalSeconds = elapsed / 1000;
                long minutes = totalSeconds / 60;
                long seconds = totalSeconds % 60;

                loadingTime.setText(String.format("%02d:%02d", minutes, seconds));
                timerHandler.postDelayed(this, 1000);
            }
        };

        timerHandler.post(timerRunnable);
    }

    private static void stopTimer() {
        if (timerRunnable == null) return;

        timerHandler.removeCallbacks(timerRunnable);
        timerRunnable = null;
    }

    private void updateProgress(String msg) {
        String log = msg.trim();
        int progress;

        if (log.startsWith("Extracting to:")) progress = 5;
        else if (log.startsWith("Searching apk")) progress = 10;
        else if (log.startsWith("Found apk")) progress = 15;
        else if (log.startsWith("Found modules:")) progress = 20;
        else if (log.startsWith("Merging:")) progress = 40;
        else if (log.startsWith("Added [")) progress = 50;
        else if (log.startsWith("Sanitizing manifest")) progress = 60;
        else if (log.startsWith("Removed-attribute")) progress = 65;
        else if (log.startsWith("Removed-element")) progress = 70;
        else if (log.startsWith("Removed-table-entry")) progress = 75;
        else if (log.startsWith("Applying:")) progress = 80;
        else if (log.startsWith("Writing APK")) progress = 85;
        else if (log.startsWith("Buffering compress")) progress = 88;
        else if (log.startsWith("Writing files:")) progress = 93;
        else if (log.startsWith("Writing signature")) progress = 97;
        else if (log.startsWith("Saved to:")) progress = 100;
        else return;

        animateProgress(progress);
    }

    private void animateProgress(int target) {
        if (target <= currentProgress) return;

        if (progressAnimator != null) {
            progressAnimator.cancel();
        }

        int start = loadingBar.getProgress();
        if (target <= start) {
            currentProgress = target;
            loadingPercent.setText(target + "%");
            return;
        }

        progressAnimator = ValueAnimator.ofInt(start, target);
        progressAnimator.setDuration((target - start) * 50L);

        progressAnimator.addUpdateListener(animation -> {
            int progress = (int) animation.getAnimatedValue();

            loadingPercent.setText(progress + "%");
            loadingBar.setProgressCompat(progress, false);
        });

        progressAnimator.start();

        currentProgress = target;
    }

    public void startMergeFlow(File selectedInputFile, EditText editFilePath) {
        if (isRunning) {
            Utils.toast(activity, activity.getString(R.string.merge_in_progress));
            return;
        }
        currentProgress = 0;
        if (progressAnimator != null) progressAnimator.cancel();
        loadingBar.setProgressCompat(0, false);
        loadingPercent.setText("0%");
        Utils.hideKeyboard(activity);

        File inputFile;

        if (selectedInputFile != null && selectedInputFile.exists()) {
            inputFile = selectedInputFile;
        } else {
            if (!Utils.hasStoragePermission(activity)) {
                Utils.requestStoragePermission(activity);
                return;
            }

            String path = editFilePath.getText().toString().trim();

            if (path.isEmpty()) {
                Utils.toast(activity, activity.getString(R.string.path_field_is_empty));
                return;
            }

            inputFile = new File(path);
        }

        File tempOutput;
        if (ProcessingManager.isUsingUriDir(activity)) {
            tempOutput = new File(
                    activity.getCacheDir(),
                    ".temp_merged_" + System.nanoTime() + ".apk"
            );
        } else {
            String outputDir = resolveOutputDir(inputFile);

            tempOutput = new File(outputDir, ".temp_merged.apk");
        }

        runMerge(inputFile, tempOutput);
    }

    private String resolveOutputDir(File input) {
        String parent = input.getAbsoluteFile().getParent();
        boolean internal = parent.startsWith(activity.getApplicationInfo().dataDir)
                || parent.contains("/Android/data/" + activity.getPackageName());

        return ProcessingManager.isSaveToOriginalPathEnabled(activity) && !internal
                ? parent
                : ProcessingManager.getDirPath(activity);
    }

    public static void copyToUri(
            Context context,
            File source,
            Uri treeUri,
            String fileName
    ) throws IOException {

        Uri parentUri = DocumentsContract.buildDocumentUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri)
        );

        Uri outputUri = DocumentsContract.createDocument(
                context.getContentResolver(),
                parentUri,
                "application/vnd.android.package-archive",
                fileName
        );

        if (outputUri == null) {
            throw new IOException(context.getString(R.string.failed_create_output_file));
        }

        try (InputStream in = new FileInputStream(source);
             OutputStream out = context.getContentResolver()
                     .openOutputStream(outputUri)) {

            if (out == null) {
                throw new IOException(context.getString(R.string.failed_open_output_stream));
            }

            byte[] buffer = new byte[8192];
            int len;

            while ((len = in.read(buffer)) != -1) {
                out.write(buffer, 0, len);
            }
        }
    }

    public static void stopMerge() {
        currentRun++;
        isRunning = false;
        Merger m = currentMerger;
        if (m != null) m.cancel();
        Thread t = currentThread;
        if (t != null) t.interrupt();
        currentMerger = null;
        currentThread = null;
        stopTimer();
        notifyState();
    }

    public interface OnMergeCompletedListener {
        void onMergeCompleted();
    }

    private void addLogView(String msg) {
        TextView logView = new TextView(activity);
        logView.setText(msg.trim());
        logView.setTextSize(13);
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setPadding(20, 0, 20, 0);
        logView.setTextIsSelectable(true);
        logView.setAlpha(0f);
        logContainer.addView(logView);

        logView.animate()
                .alpha(1f)
                .setDuration(250)
                .start();

        logView.post(() -> {
            if (!bottomLocked || userTouchingScroll) return;
            forceBottom();
        });
    }

    private void runMerge(File input, File tempOutput) {
        final int myRun = ++currentRun;
        logsStartFired = false;
        isRunning = true;
        notifyState();
        startTimer();

        Thread worker = new Thread(() -> {
            try {
                MergerOptions options = new MergerOptions();
                options.inputFile = input;
                options.outputFile = tempOutput;
                options.extractNativeLibs = ProcessingManager.isExtractNativeLibs(activity);

                activity.runOnUiThread(() -> {
                    if (myRun != currentRun) return;
                    bottomLocked = true;
                    userTouchingScroll = false;
                    logContainer.removeAllViews();
                    scrollCard.resetScrollbarSize();
                    scrollCard.scrollTo(0, 0);
                });

                Merger merger = new Merger(activity, options) {
                    @Override
                    protected void onLog(String msg) {
                        if (myRun != currentRun) return;
                        activity.runOnUiThread(() -> {
                            if (myRun != currentRun) return;
                            addLogView(msg);
                            updateProgress(msg);
                            if (!logsStartFired && msg.trim().startsWith("Searching apk")) {
                                logsStartFired = true;
                                if (onLogsStart != null) onLogsStart.run();
                            }
                        });
                    }
                };

                currentMerger = merger;
                if (myRun != currentRun) merger.cancel();

                merger.setEnableLog(true);
                merger.runCommand();

                if (myRun != currentRun) throw new IOException("Merge stopped");
                stopTimer();

                String inputFileName = input.getName();
                int lastDot = inputFileName.lastIndexOf(".");
                String baseName = lastDot != -1 ? inputFileName.substring(0, lastDot) : inputFileName;

                String outputName = ProcessingManager.getFinalOutputName(activity, baseName);

                if (ProcessingManager.isUsingUriDir(activity)) {
                    Uri treeUri = Uri.parse(ProcessingManager.getDirUri(activity));
                    copyToUri(activity, tempOutput, treeUri, outputName);
                    finalOutput = tempOutput;
                } else {
                    File outputDir = new File(resolveOutputDir(input));

                    finalOutput = new File(outputDir, outputName);

                    if (finalOutput.exists() && !finalOutput.delete()) {
                        throw new IOException("Failed to delete existing output: " + finalOutput);
                    }

                    if (!tempOutput.renameTo(finalOutput)) {
                        throw new IOException("Failed to rename merged APK to: "
                                + finalOutput.getAbsolutePath());
                    }
                }

                if (myRun != currentRun) throw new IOException("Merge stopped");

                merger.logSavedFile(finalOutput);

                String packageName = Merger.packageName;

                activity.runOnUiThread(() -> {
                    if (myRun != currentRun) return;
                    scrollCard.postDelayed(() -> {
                        Utils.toast(activity, activity.getString(R.string.success_with_name, outputName));

                        DeviceInstallManager.setupCall(activity, finalOutput, packageName);

                        if (listener != null)
                            listener.onMergeCompleted();
                    }, 300);
                });
            } catch (Throwable e) {
                tempOutput.delete();
                if (myRun == currentRun) {
                    stopTimer();
                    final String m = (e instanceof OutOfMemoryError)
                            ? activity.getString(R.string.out_of_memory)
                            : (e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
                    activity.runOnUiThread(() -> {
                        if (myRun == currentRun) Utils.toast(activity, activity.getString(R.string.failed_with_message, m));
                    });
                }
            } finally {
                if (myRun == currentRun) {
                    isRunning = false;
                    currentMerger = null;
                    currentThread = null;
                    notifyState();
                }
            }
        });

        currentThread = worker;
        worker.start();
    }
}