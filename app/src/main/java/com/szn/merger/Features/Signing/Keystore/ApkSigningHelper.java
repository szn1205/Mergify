package com.szn.merger.Features.Signing.Keystore;

import android.content.Context;

import com.android.apksig.ApkSigner;
import com.szn.merger.Features.Signing.SigningManager;
import com.szn.merger.R;

import java.io.File;
import java.io.IOException;
import java.util.Collections;

public final class ApkSigningHelper {

    private ApkSigningHelper() {
    }

    public static void sign(Context context, File inputApk, File outputApk, ApkSigner.SignerConfig config) throws Exception {
        doSign(context, inputApk, outputApk, new File(outputApk.getPath() + ".idsig"), config);
    }

    public static void signInPlace(Context context, File apk, ApkSigner.SignerConfig config) throws Exception {
        File temp = new File(apk.getParentFile(), apk.getName() + ".signing.tmp");
        if (temp.exists() && !temp.delete())
            throw new IOException(context.getString(R.string.cannot_delete_old_temp_file, temp));

        try {
            doSign(context, apk, temp, new File(apk.getPath() + ".idsig"), config);
        } catch (Exception e) {
            temp.delete();
            throw e;
        }

        if (!apk.delete()) {
            temp.delete();
            throw new IOException(context.getString(R.string.cannot_replace_apk, apk));
        }

        if (!temp.renameTo(apk))
            throw new IOException(context.getString(R.string.cannot_move_signed_apk, temp));
    }

    private static void doSign(Context context, File input, File output, File v4File, ApkSigner.SignerConfig config) throws Exception {
        if (input.equals(output))
            throw new IllegalArgumentException(context.getString(R.string.input_output_must_be_different));

        boolean v1 = SigningManager.isV1Enabled(context);
        boolean v2 = SigningManager.isV2Enabled(context);
        boolean v3 = SigningManager.isV3Enabled(context);
        boolean v4 = SigningManager.isV4Enabled(context);

        if (!v1 && !v2 && !v3 && !v4)
            throw new IllegalStateException(context.getString(R.string.no_signing_scheme_enabled));
        if (v4 && !v2 && !v3)
            throw new IllegalStateException(context.getString(R.string.v4_needs_v2_or_v3));

        ApkSigner.Builder builder = new ApkSigner.Builder(Collections.singletonList(config))
                .setInputApk(input)
                .setOutputApk(output)
                .setV1SigningEnabled(v1)
                .setV2SigningEnabled(v2)
                .setV3SigningEnabled(v3)
                .setV4SigningEnabled(v4);

        if (v4) builder.setV4SignatureOutputFile(v4File);

        builder.build().sign();
    }
}