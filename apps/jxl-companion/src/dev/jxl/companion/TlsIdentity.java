package dev.jxl.companion;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.util.Calendar;
import java.util.Locale;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.security.spec.ECGenParameterSpec;
import javax.net.ssl.KeyManager;
import javax.net.ssl.SSLContext;
import javax.security.auth.x500.X500Principal;

final class TlsIdentity {
    final SSLContext context;
    final String fingerprint;

    final X509Certificate certificate;
    private final PrivateKey key;

    private TlsIdentity(SSLContext context, String fingerprint, X509Certificate certificate, PrivateKey key) {
        this.key = key;
        this.certificate = certificate;
        this.context = context;
        this.fingerprint = fingerprint;
    }

    SSLContext browserContext(X509Certificate leaf, String ip) throws Exception {
        leaf.checkValidity();
        if (!java.util.Arrays.equals(certificate.getPublicKey().getEncoded(), leaf.getPublicKey().getEncoded())
                || leaf.getBasicConstraints() >= 0 || leaf.getExtendedKeyUsage() == null
                || !leaf.getExtendedKeyUsage().contains("1.3.6.1.5.5.7.3.1"))
            throw new IllegalArgumentException("Expected web server certificate for this Companion");
        boolean matches = false;
        if (leaf.getSubjectAlternativeNames() != null)
            for (java.util.List<?> name : leaf.getSubjectAlternativeNames())
                if (Integer.valueOf(7).equals(name.get(0)) && ip.equals(name.get(1))) matches = true;
        if (!matches) throw new IllegalArgumentException("Certificate does not match the selected IP");
        SSLContext tls = SSLContext.getInstance("TLS");
        tls.init(new KeyManager[]{new ServerIdentityKeyManager("web", key, leaf)}, null, null);
        return tls;
    }

    static synchronized TlsIdentity load(Context app) throws Exception {
        SharedPreferences prefs = app.getSharedPreferences("cockpit_tls_identity", Context.MODE_PRIVATE);
        String alias = prefs.getString("alias", null);
        boolean enrolled = PairingStore.enrolled(app);
        if (alias == null) alias = enrolled ? "jxl-cockpit-tls-v1" : "jxl-cockpit-tls-ec-v2";
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (!store.containsAlias(alias)) {
            if (enrolled) throw new IllegalStateException("Trusted TLS identity unavailable");
            Calendar expires = Calendar.getInstance();
            expires.add(Calendar.YEAR, 10);
            KeyPairGenerator generator = KeyPairGenerator.getInstance("EC", "AndroidKeyStore");
            generator.initialize(new KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
                    .setAlgorithmParameterSpec(new ECGenParameterSpec("secp256r1"))
                    // Conscrypt can pass the already-hashed TLS transcript to NONEwithECDSA.
                    .setDigests(KeyProperties.DIGEST_NONE, KeyProperties.DIGEST_SHA256)
                    .setCertificateSubject(new X500Principal("CN=JXL Cockpit"))
                    .setCertificateNotAfter(expires.getTime())
                    .build());
            generator.generateKeyPair();
        }
        X509Certificate cert = (X509Certificate) store.getCertificate(alias);
        PrivateKey key = (PrivateKey) store.getKey(alias, null);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(new KeyManager[]{new ServerIdentityKeyManager(alias, key, cert)}, null, null);
        if (!enrolled && !alias.equals(prefs.getString("alias", null))
                && !prefs.edit().putString("alias", alias).commit()) {
            throw new IllegalStateException("Could not persist TLS identity selection");
        }
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(cert.getEncoded());
        StringBuilder hex = new StringBuilder();
        for (byte b : digest) hex.append(String.format(Locale.US, "%02x", b & 255));
        return new TlsIdentity(context, hex.toString(), cert, key);
    }
}
