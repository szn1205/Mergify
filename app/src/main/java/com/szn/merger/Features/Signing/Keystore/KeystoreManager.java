package com.szn.merger.Features.Signing.Keystore;

import android.content.Context;

import com.android.apksig.ApkSigner;
import com.szn.merger.R;
import com.szn.merger.Utils.Helpers.PrefsManager;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.security.Key;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.UnrecoverableKeyException;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.security.interfaces.ECPublicKey;
import java.security.interfaces.RSAPublicKey;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

public final class KeystoreManager {
    private final Context context;

    public KeystoreManager(Context context) {
        this.context = context.getApplicationContext();
    }

    public static class Item {
        public String id;
        public String name;
        public String fileName;
        public String alias;
        public String password;
        public String type;
        public String keyPassword;
        public final Map<String, String> keyPasswords = new LinkedHashMap<>();

        public String keyPassFor(String a) {
            if (a != null) {
                for (Map.Entry<String, String> en : keyPasswords.entrySet()) {
                    if (en.getKey().equalsIgnoreCase(a) && en.getValue() != null && !en.getValue().isEmpty())
                        return en.getValue();
                }
                if (a.equalsIgnoreCase(alias) && keyPassword != null && !keyPassword.isEmpty())
                    return keyPassword;
            }
            return password;
        }

        public String keyPass() {
            return keyPassFor(alias);
        }

        public String locked;
        public String aliases;

        public boolean isLocked(String a) {
            if (locked == null || a == null) return false;
            for (String l : locked.split("\n")) if (l.equalsIgnoreCase(a)) return true;
            return false;
        }

        public void unmarkLocked(String a) {
            if (locked == null) return;
            List<String> keep = new ArrayList<>();
            for (String l : locked.split("\n"))
                if (!l.isEmpty() && !l.equalsIgnoreCase(a)) keep.add(l);
            locked = keep.isEmpty() ? null : joinAliases(keep);
        }

        public List<String> aliasList() {
            List<String> result = new ArrayList<>();
            if (aliases != null) {
                for (String a : aliases.split("\n")) if (!a.isEmpty()) result.add(a);
            }
            if (result.isEmpty() && alias != null && !alias.isEmpty()) result.add(alias);
            return result;
        }

        public static String joinAliases(List<String> list) {
            StringBuilder sb = new StringBuilder();
            for (String a : list) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(a);
            }
            return sb.toString();
        }

        public transient PrivateKey privateKey;
        public transient List<X509Certificate> certificates;
    }

    public File getFolder() {
        File folder = new File(context.getFilesDir(), "keystores");
        if (!folder.exists()) folder.mkdirs();
        return folder;
    }

    private File getMetaFile(String id) {
        return new File(getFolder(), id + ".properties");
    }

    private File getFile(Item item) {
        return new File(getFolder(), item.fileName);
    }

    public File getKeystoreFile(Item item) {
        return getFile(item);
    }

    private static final String KEY_SELECTED_ID = "selected_keystore_id";

    public String getSelectedId() {
        return PrefsManager.getInstance(context).getString(KEY_SELECTED_ID, null);
    }

    public void setSelectedId(String id) {
        PrefsManager prefs = PrefsManager.getInstance(context);
        if (id == null) prefs.remove(KEY_SELECTED_ID);
        else prefs.saveString(KEY_SELECTED_ID, id);
    }

    public void setAlias(Item item, String alias) throws IOException {
        if (item.isLocked(alias)) throw new IOException(context.getString(R.string.this_key_is_locked));
        item.alias = alias;
        item.privateKey = null;
        item.certificates = null;
        save(item);
    }

    public void unlockEntry(Item item, String alias, String keyPassword) throws Exception {
        KeyStore ks = KeystoreGenerator.loadKeyStore(item.type, getFile(item), item.password.toCharArray());
        String pass = (keyPassword == null || keyPassword.isEmpty() || !supportsSeparateKeyPassword(item.type)) ? item.password : keyPassword;

        boolean ok;
        try {
            ok = ks.getKey(alias, pass.toCharArray()) instanceof PrivateKey && ks.getCertificateChain(alias) != null;
        } catch (Exception e) {
            ok = false;
        }
        if (!ok) throw new IOException(context.getString(R.string.wrong_key_password));

        if (!pass.equals(item.password)) item.keyPasswords.put(alias, pass);
        if (item.isLocked(item.alias)) item.alias = alias;
        item.unmarkLocked(alias);
        item.privateKey = null;
        item.certificates = null;
        save(item);
    }

    public static final String DEBUG_ID = "builtin_debug_key";

    public static boolean isBuiltIn(Item item) {
        return item != null && DEBUG_ID.equals(item.id);
    }

    private Item debugItem() {
        Item item = new Item();
        item.id = DEBUG_ID;
        item.name = "Debug key";
        item.fileName = "debug.keystore";
        item.alias = "androiddebugkey";
        item.type = "PKCS12";
        item.password = "android";
        return item;
    }

    public List<Item> getListItems() {
        List<Item> list = new ArrayList<>();
        list.add(debugItem());
        list.addAll(getAll());
        return list;
    }

    public Item getSelected() {
        List<Item> all = getListItems();
        String id = getSelectedId();
        if (id != null) {
            for (Item item : all) if (id.equals(item.id)) return item;
        }
        return all.get(0);
    }

    public void save(Item item) throws IOException {
        Properties props = new Properties();
        props.setProperty("id", item.id);
        props.setProperty("name", item.name);
        props.setProperty("fileName", item.fileName);
        props.setProperty("alias", item.alias);
        props.setProperty("password", item.password);
        props.setProperty("type", item.type);

        if (item.aliases != null) props.setProperty("aliases", item.aliases);
        if (item.keyPassword != null) props.setProperty("keyPassword", item.keyPassword);

        for (Map.Entry<String, String> en : item.keyPasswords.entrySet()) {
            if (en.getValue() != null) props.setProperty("kp:" + en.getKey(), en.getValue());
        }

        if (item.locked != null && !item.locked.isEmpty()) props.setProperty("locked", item.locked);

        try (FileOutputStream fos = new FileOutputStream(getMetaFile(item.id))) {
            props.store(fos, null);
        }
    }

    private Item read(File meta) throws IOException {
        Properties props = new Properties();

        try (FileInputStream fis = new FileInputStream(meta)) {
            props.load(fis);
        }

        Item item = new Item();
        item.id = props.getProperty("id");
        item.name = props.getProperty("name");
        item.fileName = props.getProperty("fileName");
        item.alias = props.getProperty("alias");
        item.password = props.getProperty("password");
        item.type = props.getProperty("type");
        item.keyPassword = props.getProperty("keyPassword");

        for (String k : props.stringPropertyNames()) {
            if (k.startsWith("kp:")) item.keyPasswords.put(k.substring(3), props.getProperty(k));
        }

        item.aliases = props.getProperty("aliases");
        item.locked = props.getProperty("locked");
        return item;
    }

    public List<Item> getAll() {
        List<Item> list = new ArrayList<>();
        File[] files = getFolder().listFiles();

        if (files == null) return list;

        for (File file : files) {
            if (!file.getName().endsWith(".properties")) continue;
            try {
                list.add(read(file));
            } catch (IOException e) {
                e.printStackTrace();
            }
        }

        Collections.sort(list, (a, b) -> String.valueOf(a.name).compareToIgnoreCase(String.valueOf(b.name)));
        return list;
    }

    public void delete(Item item) {
        if (isBuiltIn(item)) return;

        File keystore = getFile(item);
        if (keystore.exists()) keystore.delete();

        File meta = getMetaFile(item.id);
        if (meta.exists()) meta.delete();

        if (item.id != null && item.id.equals(getSelectedId())) setSelectedId(null);
    }

    public void rename(Item item, String newName) throws IOException {
        item.name = newName;
        save(item);
    }

    public void load(Item item) throws Exception {
        if (item.isLocked(item.alias)) throw new IOException(context.getString(R.string.this_key_is_locked));

        File file = getFile(item);
        KeyStore keyStore = KeystoreGenerator.loadKeyStore(item.type, file, item.password.toCharArray());

        if (item.alias == null || item.alias.isEmpty()) {
            item.alias = keyStore.aliases().nextElement();
            save(item);
        }

        item.privateKey = (PrivateKey) keyStore.getKey(item.alias, item.keyPass().toCharArray());

        Certificate[] chain = keyStore.getCertificateChain(item.alias);
        item.certificates = new ArrayList<>();

        if (chain != null) {
            for (Certificate c : chain) item.certificates.add((X509Certificate) c);
        }
    }

    public ApkSigner.SignerConfig getSignerConfig(Item item) throws Exception {
        if (item.privateKey == null) load(item);
        return new ApkSigner.SignerConfig.Builder(item.alias, item.privateKey, item.certificates).build();
    }

    public static class EntryEdit {
        public boolean locked;
        public final String originalAlias;
        public KeystoreGenerator.Entry spec;
        public String alias;
        public String keyPassword;

        public EntryEdit(String originalAlias, String alias, String keyPassword) {
            this.originalAlias = originalAlias;
            this.alias = alias;
            this.keyPassword = keyPassword == null ? "" : keyPassword;
        }
    }

    public static class EditRequest {
        public String signingAlias;
        public String name;
        public String baseFileName;
        public String storePassword;
        public String targetType;
        public final List<EntryEdit> entries = new ArrayList<>();
    }

    public static boolean supportsSeparateKeyPassword(String type) {
        return !("PKCS12".equalsIgnoreCase(type) || "UBER".equalsIgnoreCase(type));
    }

    public static String extensionFor(String type) {
        if (type == null) return "";
        switch (type.toUpperCase(Locale.ROOT)) {
            case "JKS":
                return ".jks";
            case "PKCS12":
                return ".p12";
            case "JCEKS":
                return ".jceks";
            case "BKS":
            case "BKS-V1":
                return ".bks";
            case "UBER":
                return ".uber";
            case "BCFKS":
                return ".bcfks";
            default:
                return "";
        }
    }

    private static String currentExtension(String fileName) {
        if (fileName == null) return "";
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(dot) : "";
    }

    public static String baseName(String fileName) {
        if (fileName == null) return "";
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(0, dot) : fileName;
    }

    public String extensionOf(Item item, String targetType) {
        if (targetType == null || targetType.equalsIgnoreCase(item.type))
            return currentExtension(item.fileName);
        return extensionFor(targetType);
    }

    public boolean isFileNameTaken(Item item, String fileName) {
        File target = new File(getFolder(), fileName);
        return target.exists() && !target.equals(getFile(item));
    }

    public List<EntryEdit> readEntries(Item item) throws Exception {
        KeyStore ks = KeystoreGenerator.loadKeyStore(item.type, getFile(item), item.password.toCharArray());
        List<EntryEdit> out = new ArrayList<>();

        for (String a : Collections.list(ks.aliases())) {
            if (!ks.isKeyEntry(a)) continue;
            EntryEdit ee = new EntryEdit(a, a, recoverKeyPassword(ks, a, item));
            ee.locked = item.isLocked(a);
            out.add(ee);
        }

        if (out.isEmpty()) throw new IOException(context.getString(R.string.keystore_has_no_key_entries));
        return out;
    }

    private static String recoverKeyPassword(KeyStore ks, String alias, Item item) {
        String[] candidates = {item.keyPassFor(alias), item.password};
        for (String c : candidates) {
            if (c == null) continue;
            try {
                if (ks.getKey(alias, c.toCharArray()) != null)
                    return c.equals(item.password) ? "" : c;
            } catch (Exception ignored) {
            }
        }
        return "";
    }

    private Key unlockKey(KeyStore ks, String alias, Item item) throws Exception {
        String[] candidates = {item.keyPassFor(alias), item.password};
        for (String c : candidates) {
            if (c == null) continue;
            try {
                Key key = ks.getKey(alias, c.toCharArray());
                if (key != null) return key;
            } catch (UnrecoverableKeyException ignored) {
            }
        }
        throw new IOException(context.getString(R.string.cant_unlock_key_with_saved_password, alias));
    }

    private static KeyStore newKeyStore(String type) throws Exception {
        KeyStore ks = KeystoreGenerator.getKeyStoreInstance(type);
        ks.load(null, null);
        return ks;
    }

    public void applyEdit(Item item, EditRequest req) throws Exception {
        if (isBuiltIn(item)) throw new IOException(context.getString(R.string.builtin_key_cant_be_edited));
        if (req.entries.isEmpty()) throw new IOException(context.getString(R.string.keystore_needs_at_least_one_entry));

        for (EntryEdit e : req.entries) {
            if (e.originalAlias != null && item.isLocked(e.originalAlias))
                throw new IOException(context.getString(R.string.unlock_first_or_remove, e.originalAlias));
        }

        File folder = getFolder();
        File oldFile = getFile(item);
        String srcType = item.type;
        String dstType = req.targetType == null ? srcType : req.targetType;
        String newFileName = req.baseFileName + extensionOf(item, req.targetType);
        File newFile = new File(folder, newFileName);

        if (!newFile.equals(oldFile) && newFile.exists())
            throw new IOException(context.getString(R.string.a_file_with_this_name_already_exists));

        boolean separate = supportsSeparateKeyPassword(dstType);
        char[] newStorePass = req.storePassword.toCharArray();

        KeyStore src = KeystoreGenerator.loadKeyStore(srcType, oldFile, item.password.toCharArray());
        KeyStore dst = newKeyStore(dstType);

        for (String a : Collections.list(src.aliases())) {
            if (!src.isKeyEntry(a) && src.isCertificateEntry(a))
                dst.setCertificateEntry(a, src.getCertificate(a));
        }

        X509Certificate template = null;
        for (EntryEdit e : req.entries) {
            if (e.originalAlias != null) {
                Certificate c = src.getCertificate(e.originalAlias);
                if (c instanceof X509Certificate) {
                    template = (X509Certificate) c;
                    break;
                }
            }
        }

        String signingOriginal = item.alias;
        EntryEdit signing = req.entries.get(0);

        for (EntryEdit e : req.entries) {
            if (e.originalAlias != null && e.originalAlias.equalsIgnoreCase(signingOriginal)) {
                signing = e;
                break;
            }
        }

        if (req.signingAlias != null) {
            for (EntryEdit e : req.entries) {
                if (e.alias.equalsIgnoreCase(req.signingAlias)) {
                    signing = e;
                    break;
                }
            }
        }

        for (EntryEdit e : req.entries) {
            String keyPass = effectiveKeyPassword(e, req.storePassword, separate);

            if (e.originalAlias != null) {
                Key key = unlockKey(src, e.originalAlias, item);
                Certificate[] chain = src.getCertificateChain(e.originalAlias);
                dst.setKeyEntry(e.alias, key, keyPass.toCharArray(), chain);
            } else if (e.spec != null) {
                e.spec.generateInto(dst, keyPass.toCharArray());
            } else {
                addGeneratedEntry(dst, e.alias, keyPass.toCharArray(), template);
            }
        }

        File tmp = new File(folder, "." + System.nanoTime() + ".tmp");

        try {
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                dst.store(fos, newStorePass);
            }

            KeyStore check = KeystoreGenerator.loadKeyStore(dstType, tmp, newStorePass);
            List<String> actual = new ArrayList<>();

            for (String a : Collections.list(check.aliases())) {
                if (check.isKeyEntry(a)) actual.add(a);
            }

            String signingActual = null;
            for (String a : actual) {
                if (a.equalsIgnoreCase(signing.alias)) {
                    signingActual = a;
                    break;
                }
            }

            String signingPass = effectiveKeyPassword(signing, req.storePassword, separate);
            if (signingActual == null || check.getKey(signingActual, signingPass.toCharArray()) == null)
                throw new IOException(context.getString(R.string.verification_failed_nothing_changed));

            if (!tmp.renameTo(newFile)) throw new IOException(context.getString(R.string.cant_write_keystore_file));
            if (!newFile.equals(oldFile)) oldFile.delete();

            item.name = req.name;
            item.fileName = newFileName;
            item.type = dstType;
            item.password = req.storePassword;
            item.alias = signingActual;
            item.aliases = Item.joinAliases(actual);
            item.keyPassword = signingPass.equals(req.storePassword) ? null : signingPass;
            item.keyPasswords.clear();

            for (EntryEdit e : req.entries) {
                String kp = effectiveKeyPassword(e, req.storePassword, separate);
                if (!kp.equals(req.storePassword)) item.keyPasswords.put(e.alias, kp);
            }

            item.locked = null;
            item.privateKey = null;
            item.certificates = null;
            save(item);
        } finally {
            if (tmp.exists()) tmp.delete();
        }
    }

    private static String effectiveKeyPassword(EntryEdit e, String storePassword, boolean separate) {
        if (!separate || e.keyPassword == null || e.keyPassword.isEmpty()) return storePassword;
        return e.keyPassword;
    }

    private static void addGeneratedEntry(KeyStore ks, String alias, char[] keyPass, X509Certificate template) throws Exception {
        boolean ec = false;
        KeyPairGenerator kpg;
        PublicKey tp = template == null ? null : template.getPublicKey();

        if (tp instanceof ECPublicKey) {
            ec = true;
            kpg = KeyPairGenerator.getInstance("EC");
            kpg.initialize(((ECPublicKey) tp).getParams());
        } else {
            kpg = KeyPairGenerator.getInstance("RSA");
            int bits = tp instanceof RSAPublicKey ? ((RSAPublicKey) tp).getModulus().bitLength() : 2048;
            kpg.initialize(bits);
        }

        KeyPair pair = kpg.generateKeyPair();
        String sigAlg = ec ? "SHA256withECDSA" : "SHA256withRSA";

        if (template != null) {
            String t = template.getSigAlgName();
            if (t != null && t.matches("(?i)SHA(1|224|256|384|512)WITH(RSA|ECDSA)")) sigAlg = t;
        }

        X500Name subject = template != null
                ? X500Name.getInstance(template.getSubjectX500Principal().getEncoded())
                : new X500Name("CN=" + alias.replace(",", "\\,"));

        Date from = new Date();
        Date to;

        if (template != null) {
            long span = template.getNotAfter().getTime() - template.getNotBefore().getTime();
            to = new Date(from.getTime() + Math.max(span, 86_400_000L));
        } else {
            to = new Date(from.getTime() + 20L * 365 * 86_400_000L);
        }

        BigInteger serial = new BigInteger(64, new SecureRandom()).add(BigInteger.ONE);
        JcaX509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(subject, serial, from, to, subject, pair.getPublic());
        ContentSigner signer = new JcaContentSignerBuilder(sigAlg).build(pair.getPrivate());
        X509Certificate cert = new JcaX509CertificateConverter().getCertificate(builder.build(signer));

        ks.setKeyEntry(alias, pair.getPrivate(), keyPass, new Certificate[]{cert});
    }
}