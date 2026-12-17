package com.szn.merger.Features.Signing.Keystore;

import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.DERNull;
import org.bouncycastle.asn1.pkcs.EncryptedPrivateKeyInfo;
import org.bouncycastle.asn1.pkcs.PrivateKeyInfo;
import org.bouncycastle.asn1.x509.AlgorithmIdentifier;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.security.KeyFactory;
import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.KeyStoreSpi;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.UnrecoverableKeyException;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Minimal pure-Java implementation of the classic "JKS" keystore format (Sun JavaKeyStore),
 * because Android ships no JKS provider.
 * <p>
 * Supports: private key entries (+ certificate chain) and trusted certificate entries,
 * reading and writing, byte compatible with keytool's JKS (format version 2, reads v1 too).
 * <p>
 * Usage: KeyStore ks = JksKeyStoreSpi.create();
 * No provider registration needed, so no R8/ProGuard rule needed either.
 */
public final class JksKeyStoreSpi extends KeyStoreSpi {

    private static final int MAGIC = 0xFEEDFEED;
    private static final int TAG_KEY = 1;
    private static final int TAG_CERT = 2;
    private static final int DIGEST_LEN = 20;
    private static final String KEY_PROTECTOR_OID = "1.3.6.1.4.1.42.2.17.1.1";
    private static final byte[] WHITENER = "Mighty Aphrodite".getBytes(StandardCharsets.UTF_8);

    /**
     * Returns a ready-to-load KeyStore of type "JKS" backed by this class.
     */
    public static KeyStore create() {
        return new KeyStore(new JksKeyStoreSpi(), null, "JKS") {
        };
    }

    private static final class KeyEntry {
        Date date;
        byte[] protectedKey; // DER EncryptedPrivateKeyInfo
        Certificate[] chain;
    }

    private static final class CertEntry {
        Date date;
        Certificate cert;
    }

    // JKS aliases are case-insensitive, stored lowercase
    private final Map<String, Object> entries = new LinkedHashMap<>();

    private static String norm(String alias) {
        return alias.toLowerCase(Locale.ENGLISH);
    }

    // ================================================================== read access

    @Override
    public Key engineGetKey(String alias, char[] password)
            throws NoSuchAlgorithmException, UnrecoverableKeyException {
        Object e = entries.get(norm(alias));
        if (!(e instanceof KeyEntry)) return null;
        if (password == null) throw new UnrecoverableKeyException("Password must not be null");
        return recover(((KeyEntry) e).protectedKey, password);
    }

    @Override
    public Certificate[] engineGetCertificateChain(String alias) {
        Object e = entries.get(norm(alias));
        if (e instanceof KeyEntry) return ((KeyEntry) e).chain.clone();
        return null;
    }

    @Override
    public Certificate engineGetCertificate(String alias) {
        Object e = entries.get(norm(alias));
        if (e instanceof KeyEntry) return ((KeyEntry) e).chain[0];
        if (e instanceof CertEntry) return ((CertEntry) e).cert;
        return null;
    }

    @Override
    public Date engineGetCreationDate(String alias) {
        Object e = entries.get(norm(alias));
        if (e instanceof KeyEntry) return new Date(((KeyEntry) e).date.getTime());
        if (e instanceof CertEntry) return new Date(((CertEntry) e).date.getTime());
        return null;
    }

    @Override
    public Enumeration<String> engineAliases() {
        return Collections.enumeration(new java.util.ArrayList<>(entries.keySet()));
    }

    @Override
    public boolean engineContainsAlias(String alias) {
        return entries.containsKey(norm(alias));
    }

    @Override
    public int engineSize() {
        return entries.size();
    }

    @Override
    public boolean engineIsKeyEntry(String alias) {
        return entries.get(norm(alias)) instanceof KeyEntry;
    }

    @Override
    public boolean engineIsCertificateEntry(String alias) {
        return entries.get(norm(alias)) instanceof CertEntry;
    }

    @Override
    public String engineGetCertificateAlias(Certificate cert) {
        for (Map.Entry<String, Object> me : entries.entrySet()) {
            Object e = me.getValue();
            Certificate c = e instanceof KeyEntry ? ((KeyEntry) e).chain[0] : ((CertEntry) e).cert;
            if (c.equals(cert)) return me.getKey();
        }
        return null;
    }

    // ================================================================== write access

    @Override
    public void engineSetKeyEntry(String alias, Key key, char[] password, Certificate[] chain)
            throws KeyStoreException {
        if (!(key instanceof PrivateKey)) {
            throw new KeyStoreException("JKS can only store private keys");
        }
        if (password == null) throw new KeyStoreException("Password must not be null");
        if (chain == null || chain.length == 0) {
            throw new KeyStoreException("Certificate chain is required for a private key");
        }
        byte[] encoded = key.getEncoded();
        if (encoded == null) throw new KeyStoreException("Key does not support encoding");

        try {
            KeyEntry e = new KeyEntry();
            e.date = new Date();
            e.protectedKey = protect(encoded, password);
            e.chain = chain.clone();
            entries.put(norm(alias), e);
        } catch (Exception ex) {
            throw new KeyStoreException("Failed to protect key: " + ex.getMessage(), ex);
        }
    }

    @Override
    public void engineSetKeyEntry(String alias, byte[] key, Certificate[] chain)
            throws KeyStoreException {
        if (chain == null || chain.length == 0) {
            throw new KeyStoreException("Certificate chain is required for a private key");
        }
        try {
            EncryptedPrivateKeyInfo.getInstance(key); // just validate it parses
        } catch (Exception ex) {
            throw new KeyStoreException("Protected key is not a valid EncryptedPrivateKeyInfo", ex);
        }
        KeyEntry e = new KeyEntry();
        e.date = new Date();
        e.protectedKey = key.clone();
        e.chain = chain.clone();
        entries.put(norm(alias), e);
    }

    @Override
    public void engineSetCertificateEntry(String alias, Certificate cert) throws KeyStoreException {
        String a = norm(alias);
        if (entries.get(a) instanceof KeyEntry) {
            throw new KeyStoreException("\"" + alias + "\" is not a trusted certificate entry");
        }
        CertEntry e = new CertEntry();
        e.date = new Date();
        e.cert = cert;
        entries.put(a, e);
    }

    @Override
    public void engineDeleteEntry(String alias) {
        entries.remove(norm(alias));
    }

    // ================================================================== store

    @Override
    public void engineStore(OutputStream stream, char[] password)
            throws IOException, NoSuchAlgorithmException, CertificateException {
        if (password == null) throw new IllegalArgumentException("Password must not be null");

        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(buf);

        out.writeInt(MAGIC);
        out.writeInt(2); // version
        out.writeInt(entries.size());

        for (Map.Entry<String, Object> me : entries.entrySet()) {
            Object e = me.getValue();
            if (e instanceof KeyEntry) {
                KeyEntry ke = (KeyEntry) e;
                out.writeInt(TAG_KEY);
                out.writeUTF(me.getKey());
                out.writeLong(ke.date.getTime());
                out.writeInt(ke.protectedKey.length);
                out.write(ke.protectedKey);
                out.writeInt(ke.chain.length);
                for (Certificate c : ke.chain) writeCert(out, c);
            } else {
                CertEntry ce = (CertEntry) e;
                out.writeInt(TAG_CERT);
                out.writeUTF(me.getKey());
                out.writeLong(ce.date.getTime());
                writeCert(out, ce.cert);
            }
        }
        out.flush();
        byte[] body = buf.toByteArray();

        byte[] pw = passwordBytes(password);
        MessageDigest md = sha1();
        md.update(pw);
        md.update(WHITENER);
        md.update(body);
        Arrays.fill(pw, (byte) 0);

        stream.write(body);
        stream.write(md.digest());
        stream.flush();
    }

    private static void writeCert(DataOutputStream out, Certificate c)
            throws IOException, CertificateException {
        byte[] enc = c.getEncoded();
        out.writeUTF(c.getType());
        out.writeInt(enc.length);
        out.write(enc);
    }

    // ================================================================== load

    @Override
    public void engineLoad(InputStream stream, char[] password)
            throws IOException, NoSuchAlgorithmException, CertificateException {
        entries.clear();
        if (stream == null) return; // fresh empty keystore

        byte[] all = readAll(stream);
        if (all.length < 12 + DIGEST_LEN) throw new IOException("Invalid keystore format");
        int dataLen = all.length - DIGEST_LEN;

        // integrity check (also tells us if the password is wrong)
        if (password != null) {
            byte[] pw = passwordBytes(password);
            MessageDigest md = sha1();
            md.update(pw);
            md.update(WHITENER);
            md.update(all, 0, dataLen);
            Arrays.fill(pw, (byte) 0);

            byte[] expected = md.digest();
            byte[] actual = Arrays.copyOfRange(all, dataLen, all.length);
            if (!MessageDigest.isEqual(expected, actual)) {
                throw new IOException("Keystore was tampered with, or password was incorrect",
                        new UnrecoverableKeyException("Password verification failed"));
            }
        }

        DataInputStream in = new DataInputStream(new ByteArrayInputStream(all, 0, dataLen));
        if (in.readInt() != MAGIC) throw new IOException("Invalid keystore format");
        int version = in.readInt();
        if (version != 1 && version != 2)
            throw new IOException("Unsupported JKS version: " + version);
        int count = in.readInt();
        if (count < 0) throw new IOException("Invalid keystore format");

        Map<String, CertificateFactory> factories = new HashMap<>();

        for (int i = 0; i < count; i++) {
            int tag = in.readInt();
            if (tag == TAG_KEY) {
                String alias = norm(in.readUTF());
                Date date = new Date(in.readLong());
                byte[] protectedKey = readBytes(in, in.readInt());
                int n = in.readInt();
                if (n < 0 || n > in.available()) throw new IOException("Invalid keystore format");
                Certificate[] chain = new Certificate[n];
                for (int j = 0; j < n; j++) chain[j] = readCert(in, version, factories);
                if (n == 0) throw new IOException("Private key entry without certificate chain");

                KeyEntry ke = new KeyEntry();
                ke.date = date;
                ke.protectedKey = protectedKey;
                ke.chain = chain;
                if (entries.put(alias, ke) != null) {
                    throw new IOException("Duplicate alias in keystore: " + alias);
                }
            } else if (tag == TAG_CERT) {
                String alias = norm(in.readUTF());
                Date date = new Date(in.readLong());
                CertEntry ce = new CertEntry();
                ce.date = date;
                ce.cert = readCert(in, version, factories);
                if (entries.put(alias, ce) != null) {
                    throw new IOException("Duplicate alias in keystore: " + alias);
                }
            } else {
                throw new IOException("Unrecognized keystore entry: " + tag);
            }
        }
    }

    private static Certificate readCert(DataInputStream in, int version,
                                        Map<String, CertificateFactory> factories)
            throws IOException, CertificateException {
        String type = version == 2 ? in.readUTF() : "X.509";
        byte[] enc = readBytes(in, in.readInt());
        CertificateFactory cf = factories.get(type);
        if (cf == null) {
            cf = CertificateFactory.getInstance(type);
            factories.put(type, cf);
        }
        return cf.generateCertificate(new ByteArrayInputStream(enc));
    }

    private static byte[] readBytes(DataInputStream in, int len) throws IOException {
        if (len < 0 || len > in.available()) throw new IOException("Invalid keystore format");
        byte[] b = new byte[len];
        in.readFully(b);
        return b;
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int n;
        while ((n = in.read(chunk)) != -1) out.write(chunk, 0, n);
        return out.toByteArray();
    }

    // ================================================================== key protection (Sun's algorithm)

    private static byte[] passwordBytes(char[] password) {
        byte[] b = new byte[password.length * 2]; // UTF-16BE
        for (int i = 0; i < password.length; i++) {
            b[2 * i] = (byte) (password[i] >> 8);
            b[2 * i + 1] = (byte) password[i];
        }
        return b;
    }

    private static MessageDigest sha1() throws NoSuchAlgorithmException {
        return MessageDigest.getInstance("SHA-1");
    }

    /**
     * Keystream = SHA1(pw + salt), SHA1(pw + previous), ... concatenated.
     */
    private static byte[] xorStream(byte[] pw, byte[] salt, int length) throws NoSuchAlgorithmException {
        MessageDigest md = sha1();
        int rounds = (length + DIGEST_LEN - 1) / DIGEST_LEN;
        byte[] xor = new byte[length];
        byte[] digest = salt;
        int off = 0;
        for (int i = 0; i < rounds; i++, off += DIGEST_LEN) {
            md.update(pw);
            md.update(digest);
            digest = md.digest();
            System.arraycopy(digest, 0, xor, off, Math.min(DIGEST_LEN, length - off));
        }
        return xor;
    }

    private static byte[] protect(byte[] plain, char[] password) throws IOException, NoSuchAlgorithmException {
        byte[] pw = passwordBytes(password);

        byte[] salt = new byte[DIGEST_LEN];
        new SecureRandom().nextBytes(salt);

        byte[] xor = xorStream(pw, salt, plain.length);
        byte[] enc = new byte[plain.length];
        for (int i = 0; i < plain.length; i++) enc[i] = (byte) (plain[i] ^ xor[i]);

        MessageDigest md = sha1();
        md.update(pw);
        md.update(plain);
        byte[] check = md.digest();

        byte[] out = new byte[DIGEST_LEN + enc.length + DIGEST_LEN];
        System.arraycopy(salt, 0, out, 0, DIGEST_LEN);
        System.arraycopy(enc, 0, out, DIGEST_LEN, enc.length);
        System.arraycopy(check, 0, out, DIGEST_LEN + enc.length, DIGEST_LEN);
        Arrays.fill(pw, (byte) 0);

        return new EncryptedPrivateKeyInfo(
                new AlgorithmIdentifier(new ASN1ObjectIdentifier(KEY_PROTECTOR_OID), DERNull.INSTANCE),
                out).getEncoded();
    }

    private static Key recover(byte[] protectedKey, char[] password)
            throws NoSuchAlgorithmException, UnrecoverableKeyException {
        try {
            EncryptedPrivateKeyInfo epki = EncryptedPrivateKeyInfo.getInstance(protectedKey);
            if (!KEY_PROTECTOR_OID.equals(epki.getEncryptionAlgorithm().getAlgorithm().getId())) {
                throw new UnrecoverableKeyException("Unsupported key protection algorithm");
            }

            byte[] data = epki.getEncryptedData();
            if (data.length < 2 * DIGEST_LEN)
                throw new UnrecoverableKeyException("Corrupt key data");

            int encLen = data.length - 2 * DIGEST_LEN;
            byte[] salt = Arrays.copyOfRange(data, 0, DIGEST_LEN);
            byte[] check = Arrays.copyOfRange(data, DIGEST_LEN + encLen, data.length);

            byte[] pw = passwordBytes(password);
            byte[] xor = xorStream(pw, salt, encLen);
            byte[] plain = new byte[encLen];
            for (int i = 0; i < encLen; i++) plain[i] = (byte) (data[DIGEST_LEN + i] ^ xor[i]);

            MessageDigest md = sha1();
            md.update(pw);
            md.update(plain);
            Arrays.fill(pw, (byte) 0);
            if (!MessageDigest.isEqual(md.digest(), check)) {
                throw new UnrecoverableKeyException("Cannot recover key (wrong password?)");
            }

            String oid = PrivateKeyInfo.getInstance(plain).getPrivateKeyAlgorithm().getAlgorithm().getId();
            String algorithm;
            switch (oid) {
                case "1.2.840.113549.1.1.1":
                    algorithm = "RSA";
                    break;
                case "1.2.840.10045.2.1":
                    algorithm = "EC";
                    break;
                case "1.2.840.10040.4.1":
                    algorithm = "DSA";
                    break;
                default:
                    throw new UnrecoverableKeyException("Unsupported key algorithm: " + oid);
            }
            return KeyFactory.getInstance(algorithm).generatePrivate(new PKCS8EncodedKeySpec(plain));
        } catch (UnrecoverableKeyException | NoSuchAlgorithmException e) {
            throw e;
        } catch (Exception e) {
            UnrecoverableKeyException u = new UnrecoverableKeyException("Cannot recover key: " + e.getMessage());
            u.initCause(e);
            throw u;
        }
    }
}