package dev.jxl.companion;

import java.io.FileInputStream;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.cert.X509Certificate;

public final class TlsKeyChecks {
    public static void main(String[] args) throws Exception {
        char[] password = "test-only".toCharArray();
        KeyStore store = KeyStore.getInstance("PKCS12");
        try (FileInputStream input = new FileInputStream(args[0])) {
            store.load(input, password);
        }
        String alias = "listener";
        X509Certificate cert = (X509Certificate) store.getCertificate(alias);
        ServerIdentityKeyManager keys = new ServerIdentityKeyManager(alias,
                (PrivateKey) store.getKey(alias, password), cert);
        assert alias.equals(keys.chooseServerAlias("EC", null, null));
        assert keys.chooseServerAlias("RSA", null, null) == null;
        assert keys.getPrivateKey("other") == null;
        assert keys.getCertificateChain("other") == null;
        byte[] transcript = "test transcript".getBytes("UTF-8");
        Signature sign = Signature.getInstance("NONEwithECDSA");
        sign.initSign(keys.getPrivateKey(alias));
        sign.update(MessageDigest.getInstance("SHA-256").digest(transcript));
        Signature verify = Signature.getInstance("SHA256withECDSA");
        verify.initVerify(keys.getCertificateChain(alias)[0]);
        verify.update(transcript);
        assert verify.verify(sign.sign());
        System.out.println("TLS server key selection and transcript signing checks passed");
    }
}
