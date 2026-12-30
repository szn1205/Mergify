package com.szn.merger.Features.Signing.Keystore;

import android.content.Context;
import android.util.Log;

import com.szn.merger.R;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x500.X500NameBuilder;
import org.bouncycastle.asn1.x500.style.BCStyle;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.SecureRandom;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.security.spec.ECGenParameterSpec;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class KeystoreGenerator {

    public static final class Entry {
        public final String alias;
        public String keyPassword = "";

        private String keyAlgorithm = "RSA";
        private int keySize = 2048;
        private String ecCurve = "secp256r1";
        private String signatureAlgorithm = null;

        private String commonName = "Android";
        private String organization = "Google Inc";
        private String organizationUnit = "Android";
        private String locality = "Mountain View";
        private String state = "California";
        private String country = "US";

        private Date notBefore;
        private Date notAfter;

        public Entry(String alias) {
            this.alias = alias == null ? "" : alias.trim();
        }

        public Entry setKeyPassword(String p) {
            this.keyPassword = p == null ? "" : p;
            return this;
        }

        public Entry setKeyAlgorithm(String algorithm) {
            String a = firstToken(algorithm);
            if (a != null) this.keyAlgorithm = a.toUpperCase(Locale.ROOT);
            return this;
        }

        public Entry setKeySize(int bits) {
            if (bits > 0) this.keySize = bits;
            return this;
        }

        public Entry setEcCurve(String curve) {
            String c = firstToken(curve);
            if (c == null) return this;
            switch (c) {
                case "256":
                    c = "secp256r1";
                    break;
                case "384":
                    c = "secp384r1";
                    break;
                case "521":
                    c = "secp521r1";
                    break;
            }
            this.ecCurve = c;
            return this;
        }

        public Entry setSignatureAlgorithm(String algorithm) {
            String s = firstToken(algorithm);
            if (s != null) this.signatureAlgorithm = s;
            return this;
        }

        public Entry setSubject(String cn, String o, String ou, String l, String st, String c) {
            this.commonName = valueOrDefault(cn, "Android");
            this.organization = valueOrDefault(o, "Google Inc");
            this.organizationUnit = valueOrDefault(ou, "Android");
            this.locality = valueOrDefault(l, "Mountain View");
            this.state = valueOrDefault(st, "California");
            this.country = valueOrDefault(c, "US").toUpperCase(Locale.ROOT);
            return this;
        }

        public Entry setValidity(Date from, Date to) {
            if (from == null || to == null) return this;
            if (!to.after(from)) throw new IllegalArgumentException("Expiry must be after start");
            this.notBefore = from;
            this.notAfter = to;
            return this;
        }

        private Date[] validity() {
            if (notBefore != null && notAfter != null) return new Date[]{notBefore, notAfter};
            Calendar calendar = Calendar.getInstance();
            Date start = calendar.getTime();
            calendar.add(Calendar.YEAR, 20);
            return new Date[]{start, calendar.getTime()};
        }

        private String resolveSignatureAlgorithm() {
            boolean ec = "EC".equals(keyAlgorithm);
            String sig = signatureAlgorithm;
            if (sig == null) return ec ? "SHA256withECDSA" : "SHA256withRSA";

            String upper = sig.toUpperCase(Locale.ROOT);
            if (ec && !upper.contains("ECDSA")) return "SHA256withECDSA";
            if (!ec && !upper.contains("RSA")) return "SHA256withRSA";
            return sig;
        }

        private KeyPair generateKeyPair(SecureRandom random) throws Exception {
            KeyPairGenerator generator = KeyPairGenerator.getInstance(keyAlgorithm);
            if ("EC".equals(keyAlgorithm))
                generator.initialize(new ECGenParameterSpec(ecCurve), random);
            else generator.initialize(keySize, random);
            return generator.generateKeyPair();
        }

        private X500Name buildSubject() {
            return new X500NameBuilder(BCStyle.INSTANCE)
                    .addRDN(BCStyle.CN, commonName)
                    .addRDN(BCStyle.OU, organizationUnit)
                    .addRDN(BCStyle.O, organization)
                    .addRDN(BCStyle.L, locality)
                    .addRDN(BCStyle.ST, state)
                    .addRDN(BCStyle.C, country)
                    .build();
        }

        public void generateInto(KeyStore ks, char[] keyPass) throws Exception {
            SecureRandom random = new SecureRandom();
            KeyPair keyPair = generateKeyPair(random);
            X509Certificate certificate = buildCertificate(keyPair, random);
            ks.setKeyEntry(alias, keyPair.getPrivate(), keyPass, new Certificate[]{certificate});
        }

        private X509Certificate buildCertificate(KeyPair keyPair, SecureRandom random) throws Exception {
            X500Name subject = buildSubject();
            Date[] v = validity();
            BigInteger serial = new BigInteger(64, random).abs().add(BigInteger.ONE);

            JcaX509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(subject, serial, v[0], v[1], subject, keyPair.getPublic());
            ContentSigner signer = new JcaContentSignerBuilder(resolveSignatureAlgorithm()).build(keyPair.getPrivate());
            X509CertificateHolder holder = builder.build(signer);
            return new JcaX509CertificateConverter().getCertificate(holder);
        }
    }

    public final String keystoreName;
    public final String password;
    private String keystoreType = "PKCS12";
    private final List<Entry> entries = new ArrayList<>();
    private String signingAlias;

    public KeystoreGenerator setSigningAlias(String alias) {
        this.signingAlias = alias == null ? null : alias.trim();
        return this;
    }

    public KeystoreGenerator(String keystoreName, String password, String keystoreType) {
        this.keystoreName = keystoreName;
        this.password = password;
        String t = firstToken(keystoreType);
        if (t != null) this.keystoreType = t.toUpperCase(Locale.ROOT);
    }

    public KeystoreGenerator addEntry(Entry entry) {
        entries.add(entry);
        return this;
    }

    private static String firstToken(String value) {
        if (value == null) return null;
        String v = value.trim();
        if (v.isEmpty()) return null;
        return v.split("\\s+")[0];
    }

    private static String valueOrDefault(String value, String defaultValue) {
        return value == null || value.trim().isEmpty() ? defaultValue : value.trim();
    }

    public static List<String> parseAliases(String raw) {
        Map<String, String> unique = new LinkedHashMap<>();
        if (raw != null) {
            for (String part : raw.split(",")) {
                String a = part.trim();
                if (a.isEmpty()) continue;
                String key = a.toLowerCase(Locale.ROOT);
                if (!unique.containsKey(key)) unique.put(key, a);
            }
        }
        return new ArrayList<>(unique.values());
    }

    private static String extensionFor(String type) {
        switch (type) {
            case "PKCS12":
                return ".p12";
            case "JKS":
                return ".jks";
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
                return ".keystore";
        }
    }

    private static final BouncyCastleProvider BC_PROVIDER = new BouncyCastleProvider();

    public static KeyStore getKeyStoreInstance(String type) throws Exception {
        if ("JKS".equalsIgnoreCase(type)) return JksKeyStoreSpi.create();

        try {
            return KeyStore.getInstance(type);
        } catch (KeyStoreException ignored) {
        }

        try {
            return KeyStore.getInstance(type, BC_PROVIDER);
        } catch (KeyStoreException e) {
            throw new IllegalStateException(type + " keystore is not supported on Android. Use JKS, PKCS12, BKS, BKS-V1, UBER or BCFKS.");
        }
    }

    public static KeyStore loadKeyStore(String type, File file, char[] password) throws Exception {
        Exception first;

        try {
            KeyStore keyStore = getKeyStoreInstance(type);
            try (FileInputStream fis = new FileInputStream(file)) {
                keyStore.load(fis, password);
            }
            return keyStore;
        } catch (Exception e) {
            first = e;
        }

        if (!"JKS".equalsIgnoreCase(type)) {
            try {
                KeyStore keyStore = KeyStore.getInstance(type, BC_PROVIDER);
                try (FileInputStream fis = new FileInputStream(file)) {
                    keyStore.load(fis, password);
                }
                return keyStore;
            } catch (Exception ignored) {
            }
        }

        throw first;
    }

    public KeystoreManager.Item generate(Context context, File directory) throws Exception {
        if (entries.isEmpty()) throw new IllegalArgumentException(context.getString(R.string.at_least_one_entry_required));

        Set<String> seen = new HashSet<>();
        List<String> aliasList = new ArrayList<>();
        for (Entry e : entries) {
            if (e.alias.isEmpty()) throw new IllegalArgumentException(context.getString(R.string.alias_required));
            if (!seen.add(e.alias.toLowerCase(Locale.ROOT)))
                throw new IllegalArgumentException(context.getString(R.string.duplicate_alias, e.alias));
            aliasList.add(e.alias);
        }

        if (!directory.exists() && !directory.mkdirs())
            throw new IllegalStateException(context.getString(R.string.cannot_create_directory));

        String id = UUID.randomUUID().toString();
        String extension = extensionFor(keystoreType);
        String baseName = keystoreName.trim();
        if (baseName.toLowerCase(Locale.ROOT).endsWith(extension))
            baseName = baseName.substring(0, baseName.length() - extension.length());

        String fileName = baseName + extension;
        File output = new File(directory, fileName);
        if (output.exists()) throw new IllegalStateException(context.getString(R.string.file_already_exists, fileName));

        Log.d("KEYSTORE", "Output: " + output.getAbsolutePath());
        Log.d("KEYSTORE", "type=" + keystoreType + " aliases=" + aliasList);

        boolean separateKeyPassword = KeystoreManager.supportsSeparateKeyPassword(keystoreType);
        SecureRandom random = new SecureRandom();

        KeyStore keyStore = getKeyStoreInstance(keystoreType);
        keyStore.load(null, null);

        Map<String, String> keyPasswords = new LinkedHashMap<>();

        for (Entry e : entries) {
            KeyPair keyPair = e.generateKeyPair(random);
            X509Certificate certificate = e.buildCertificate(keyPair, random);
            String keyPass = separateKeyPassword && !e.keyPassword.isEmpty() ? e.keyPassword : password;

            keyStore.setKeyEntry(e.alias, keyPair.getPrivate(), keyPass.toCharArray(), new Certificate[]{certificate});
            if (!keyPass.equals(password)) keyPasswords.put(e.alias, keyPass);
        }

        try (FileOutputStream fos = new FileOutputStream(output)) {
            keyStore.store(fos, password.toCharArray());
            fos.flush();
        } catch (Exception e) {
            output.delete();
            throw e;
        }

        Log.d("KEYSTORE", "Created: " + output.exists());

        KeystoreManager.Item item = new KeystoreManager.Item();
        item.id = id;
        item.name = keystoreName;
        item.fileName = fileName;

        String signing = aliasList.get(0);
        for (String a : aliasList) if (a.equalsIgnoreCase(signingAlias)) signing = a;

        item.alias = signing;
        item.aliases = KeystoreManager.Item.joinAliases(aliasList);
        item.password = password;
        item.type = keystoreType;
        item.keyPasswords.putAll(keyPasswords);
        item.keyPassword = keyPasswords.get(signing);
        return item;
    }
}