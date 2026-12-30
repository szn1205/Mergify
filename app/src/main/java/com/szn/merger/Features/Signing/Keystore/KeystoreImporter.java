package com.szn.merger.Features.Signing.Keystore;

import android.content.Context;
import android.net.Uri;
import android.text.TextUtils;
import android.util.Log;

import com.szn.merger.R;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class KeystoreImporter {

    private static final String TAG = "KEYSTORE";
    private static final int MAGIC_JKS = 0xFEEDFEED;
    private static final int MAGIC_JCEKS = 0xCECECECE;
    private static final String[] PROBE_TYPES = {"PKCS12", "BKS", "BKS-V1", "UBER", "BCFKS"};

    private final Context context;

    public KeystoreImporter(Context context) {
        this.context = context.getApplicationContext();
    }

    private static final class Opened {
        final KeyStore keyStore;
        final String type;

        Opened(KeyStore keyStore, String type) {
            this.keyStore = keyStore;
            this.type = type;
        }
    }

    private void copy(Uri uri, File output) throws IOException {
        try (InputStream in = context.getContentResolver().openInputStream(uri); FileOutputStream out = new FileOutputStream(output)) {
            if (in == null) throw new IOException(context.getString(R.string.cannot_read_selected_file));

            byte[] buffer = new byte[8192];
            int length;
            while ((length = in.read(buffer)) != -1) out.write(buffer, 0, length);
        }
    }

    private static Opened open(File file, char[] password, String typeHint) {
        int magic = readMagic(file);
        List<String> candidates = new ArrayList<>();

        if (magic == MAGIC_JKS) candidates.add("JKS");
        else if (magic == MAGIC_JCEKS)
            throw new IllegalArgumentException("JCEKS keystores are not supported");
        else {
            if (typeHint != null && !"JKS".equals(typeHint)) candidates.add(typeHint);
            for (String t : PROBE_TYPES) if (!candidates.contains(t)) candidates.add(t);
        }

        for (String type : candidates) {
            try {
                KeyStore keyStore = KeystoreGenerator.loadKeyStore(type, file, password);
                return new Opened(keyStore, type);
            } catch (Exception e) {
                Log.d(TAG, "Not " + type + ": " + e.getMessage());
            }
        }

        if (magic == MAGIC_JKS)
            throw new IllegalArgumentException("Wrong keystore password, or the JKS file is corrupted");
        throw new IllegalArgumentException("Cannot open keystore: wrong password or unsupported format");
    }

    private static List<String> listKeyAliases(KeyStore keyStore) throws Exception {
        List<String> result = new ArrayList<>();
        Enumeration<String> aliases = keyStore.aliases();

        while (aliases.hasMoreElements()) {
            String a = aliases.nextElement();
            if (keyStore.isKeyEntry(a)) result.add(a);
        }

        result.sort(String.CASE_INSENSITIVE_ORDER);
        return result;
    }

    public static final class EntryInfo {
        public final String alias;
        public final String info;

        EntryInfo(String alias, String info) {
            this.alias = alias;
            this.info = info;
        }
    }

    public static final class Inspected {
        private final KeyStore keyStore;
        public final String type;
        public final List<EntryInfo> entries;

        Inspected(KeyStore keyStore, String type, List<EntryInfo> entries) {
            this.keyStore = keyStore;
            this.type = type;
            this.entries = entries;
        }

        public boolean separateKeyPass() {
            return KeystoreManager.supportsSeparateKeyPassword(type);
        }

        public boolean unlocks(String alias, String keyPass) {
            return canUnlock(keyStore, alias, keyPass);
        }
    }

    public Inspected inspect(Uri uri, String storePassword, String typeHint) throws Exception {
        if (storePassword == null || storePassword.isEmpty())
            throw new IllegalArgumentException(context.getString(R.string.keystore_password_required));

        File tmp = new File(context.getCacheDir(), "inspect-" + System.nanoTime());
        try {
            copy(uri, tmp);
            Opened opened = open(tmp, storePassword.toCharArray(), typeHint);

            List<EntryInfo> list = new ArrayList<>();
            for (String a : listKeyAliases(opened.keyStore))
                list.add(new EntryInfo(a, describe(opened.keyStore.getCertificate(a))));
            if (list.isEmpty())
                throw new IllegalArgumentException(context.getString(R.string.no_private_key_entry_found));

            return new Inspected(opened.keyStore, opened.type, list);
        } finally {
            tmp.delete();
        }
    }

    public KeystoreManager.Item importKeystore(Uri uri, String displayName, String storePassword, Map<String, String> keyPasswords, String typeHint) throws Exception {
        if (storePassword == null || storePassword.isEmpty())
            throw new IllegalArgumentException(context.getString(R.string.keystore_password_required));

        KeystoreManager manager = new KeystoreManager(context);
        String safeName = sanitize(displayName);
        File output = uniqueFile(manager.getFolder(), safeName);

        try {
            copy(uri, output);

            Opened opened = open(output, storePassword.toCharArray(), typeHint);
            List<String> aliases = listKeyAliases(opened.keyStore);
            if (aliases.isEmpty())
                throw new IllegalArgumentException(context.getString(R.string.no_private_key_entry_found));

            KeystoreManager.Item item = new KeystoreManager.Item();
            boolean separate = KeystoreManager.supportsSeparateKeyPassword(opened.type);
            List<String> locked = new ArrayList<>();
            String signing = null;

            for (String a : aliases) {
                String typed = keyPasswords == null ? null : keyPasswords.get(a);
                String pass = (!separate || typed == null || typed.isEmpty()) ? storePassword : typed;

                if (canUnlock(opened.keyStore, a, pass)) {
                    if (!pass.equals(storePassword)) item.keyPasswords.put(a, pass);
                    if (signing == null) signing = a;
                } else locked.add(a);
            }

            if (signing == null)
                throw new IllegalArgumentException(context.getString(R.string.unlock_at_least_one_key));

            item.id = UUID.randomUUID().toString();
            item.name = stripExtension(safeName);
            item.fileName = output.getName();
            item.alias = signing;
            item.password = storePassword;
            item.type = opened.type;
            item.aliases = KeystoreManager.Item.joinAliases(aliases);
            item.locked = locked.isEmpty() ? null : KeystoreManager.Item.joinAliases(locked);

            Log.d(TAG, "Imported as " + opened.type + ", locked=" + locked.size());
            return item;
        } catch (Exception e) {
            output.delete();
            throw e;
        }
    }

    private static boolean canUnlock(KeyStore ks, String alias, String keyPass) {
        try {
            return ks.getKey(alias, keyPass.toCharArray()) instanceof PrivateKey && ks.getCertificateChain(alias) != null;
        } catch (Exception e) {
            return false;
        }
    }

    private static String describe(Certificate c) {
        if (!(c instanceof X509Certificate)) return "";
        X509Certificate x = (X509Certificate) c;

        List<String> parts = new ArrayList<>();
        parts.add(x.getSigAlgName());

        PublicKey pk = x.getPublicKey();
        if (pk instanceof RSAPublicKey)
            parts.add(String.valueOf(((RSAPublicKey) pk).getModulus().bitLength()));

        long days = (x.getNotAfter().getTime() - System.currentTimeMillis()) / 86_400_000L;
        parts.add(Math.max(0, days / 365) + " years");

        return TextUtils.join(" · ", parts);
    }

    private static int readMagic(File file) {
        try (DataInputStream in = new DataInputStream(new FileInputStream(file))) {
            return in.readInt();
        } catch (IOException e) {
            return 0;
        }
    }

    private static String sanitize(String name) {
        String n = name == null ? "" : name.trim();
        n = n.replaceAll("[\\\\/:*?\"<>|]", "_");
        if (n.isEmpty()) n = "keystore";
        if (n.toLowerCase(Locale.ROOT).endsWith(".properties")) n += ".keystore";
        return n;
    }

    private static String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private static File uniqueFile(File folder, String name) {
        File f = new File(folder, name);
        if (!f.exists()) return f;

        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";

        for (int i = 1; ; i++) {
            f = new File(folder, base + " (" + i + ")" + ext);
            if (!f.exists()) return f;
        }
    }
}