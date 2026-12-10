package dev.jxl.companion;

import java.net.Socket;
import java.security.Principal;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import javax.net.ssl.X509KeyManager;

/** Presents exactly the leaf certificate whose fingerprint is displayed at enrollment. */
final class ServerIdentityKeyManager implements X509KeyManager {
    private final String alias;
    private final PrivateKey key;
    private final X509Certificate certificate;

    ServerIdentityKeyManager(String alias, PrivateKey key, X509Certificate certificate) {
        this.alias = alias;
        this.key = java.util.Objects.requireNonNull(key);
        this.certificate = java.util.Objects.requireNonNull(certificate);
    }

    public String chooseServerAlias(String type, Principal[] issuers, Socket socket) {
        return key.getAlgorithm().equalsIgnoreCase(type) ? alias : null;
    }

    public String[] getServerAliases(String type, Principal[] issuers) {
        return chooseServerAlias(type, issuers, null) == null ? null : new String[]{alias};
    }

    public X509Certificate[] getCertificateChain(String requested) {
        return alias.equals(requested) ? new X509Certificate[]{certificate} : null;
    }

    public PrivateKey getPrivateKey(String requested) {
        return alias.equals(requested) ? key : null;
    }

    public String[] getClientAliases(String type, Principal[] issuers) { return null; }
    public String chooseClientAlias(String[] types, Principal[] issuers, Socket socket) { return null; }
}
