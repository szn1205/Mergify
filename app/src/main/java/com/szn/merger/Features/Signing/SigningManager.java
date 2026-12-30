package com.szn.merger.Features.Signing;

import android.content.Context;

import com.android.apksig.ApkSigner;
import com.szn.merger.Features.Signing.Keystore.ApkSigningHelper;
import com.szn.merger.Features.Signing.Keystore.KeystoreManager;
import com.szn.merger.R;
import com.szn.merger.Utils.Helpers.PrefsManager;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.Collections;

public class SigningManager {

    private static File ksFile;
    private static String DEFAULT_ALIAS = "androiddebugkey";
    private static final String KEYSTORE_TYPE = "PKCS12";
    private static final char[] PASSWORD = "android".toCharArray();

    public static final String KEY_AUTO_SIGN = "auto_sign";
    public static final String KEYSTORE_FILE = "debug.keystore";
    public static final String KEY_V1 = "v1";
    public static final String KEY_V2 = "v2";
    public static final String KEY_V3 = "v3";
    public static final String KEY_V4 = "v4";
    public static final String KEY_V3_1 = "v3.1";

    public static boolean isSignEnabled(Context context) {
        return PrefsManager.getInstance(context).getBoolean(KEY_AUTO_SIGN, false);
    }

    public static void setSignEnabled(Context context, boolean enabled) {
        PrefsManager.getInstance(context).saveBoolean(KEY_AUTO_SIGN, enabled);
    }

    public static boolean isV1Enabled(Context context) {
        return PrefsManager.getInstance(context).getBoolean(KEY_V1, true);
    }

    public static void setV1Enabled(Context context, boolean enabled) {
        PrefsManager.getInstance(context).saveBoolean(KEY_V1, enabled);
    }

    public static boolean isV2Enabled(Context context) {
        return PrefsManager.getInstance(context).getBoolean(KEY_V2, true);
    }

    public static void setV2Enabled(Context context, boolean enabled) {
        PrefsManager.getInstance(context).saveBoolean(KEY_V2, enabled);
    }

    public static boolean isV3Enabled(Context context) {
        return PrefsManager.getInstance(context).getBoolean(KEY_V3, true);
    }

    public static void setV3Enabled(Context context, boolean enabled) {
        PrefsManager.getInstance(context).saveBoolean(KEY_V3, enabled);
    }

    public static boolean isV4Enabled(Context context) {
        return PrefsManager.getInstance(context).getBoolean(KEY_V4, false);
    }

    public static void setV4Enabled(Context context, boolean enabled) {
        PrefsManager.getInstance(context).saveBoolean(KEY_V4, enabled);
    }

    public static boolean isV3_1Enabled(Context context) {
        return PrefsManager.getInstance(context).getBoolean(KEY_V3_1, false);
    }

    public static void setV3_1Enabled(Context context, boolean enabled) {
        PrefsManager.getInstance(context).saveBoolean(KEY_V3_1, enabled);
    }

    public static void getKeystoreFile(Context context) {
        ksFile = new File(context.getFilesDir(), KEYSTORE_FILE);

        try {
            if (!ksFile.exists()) {
                try (
                        InputStream inputStream = context.getAssets().open(KEYSTORE_FILE);
                        FileOutputStream fileOutputStream = new FileOutputStream(ksFile)
                ) {
                    byte[] buffer = new byte[8192];
                    int len;

                    while ((len = inputStream.read(buffer)) != -1) {
                        fileOutputStream.write(buffer, 0, len);
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static File signApk(Context context, File mergedApk) throws IOException {
        if (!isSignEnabled(context)) return mergedApk;

        try {
            ApkSigner.SignerConfig config = resolveSignerConfig(context);
            ApkSigningHelper.signInPlace(context, mergedApk, config);
            return mergedApk;
        } catch (Exception e) {
            throw new IOException(context.getString(R.string.signing_failed_with_message, e.getMessage()), e);
        }
    }

    private static ApkSigner.SignerConfig resolveSignerConfig(Context context) throws Exception {
        KeystoreManager manager = new KeystoreManager(context);
        KeystoreManager.Item item = manager.getSelected();

        if (item == null || KeystoreManager.isBuiltIn(item)) return getDebugSignerConfig(context);

        return manager.getSignerConfig(item);
    }

    private static ApkSigner.SignerConfig getDebugSignerConfig(Context context) throws Exception {
        if (ksFile == null || !ksFile.exists()) getKeystoreFile(context);

        KeyStore ks = KeyStore.getInstance(KEYSTORE_TYPE);

        try (FileInputStream fis = new FileInputStream(ksFile)) {
            ks.load(fis, PASSWORD);
        }

        String alias = DEFAULT_ALIAS;
        if (ks.aliases().hasMoreElements()) alias = ks.aliases().nextElement();

        PrivateKey privateKey = (PrivateKey) ks.getKey(alias, PASSWORD);
        X509Certificate cert = (X509Certificate) ks.getCertificate(alias);

        if (privateKey == null || cert == null)
            throw new IllegalStateException(context.getString(R.string.private_key_not_found_debug));

        return new ApkSigner.SignerConfig.Builder(alias, privateKey, Collections.singletonList(cert)).build();
    }
}