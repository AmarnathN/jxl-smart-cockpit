package dev.jxl.companion;

import android.content.Context;
import android.util.Base64;
import java.io.*;
import java.security.cert.*;

final class BrowserProvisioning {
    static X509Certificate parse(byte[] bytes) throws CertificateException {
        return (X509Certificate) CertificateFactory.getInstance("X.509")
                .generateCertificate(new ByteArrayInputStream(bytes));
    }
    static void install(Context app, TlsIdentity identity, String ip, InputStream input) throws Exception {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] chunk = new byte[1024];
        int n;
        while ((n = input.read(chunk)) != -1) {
            if (buf.size() + n > 16384) throw new IOException("Certificate too large");
            buf.write(chunk,0,n);
        }
        X509Certificate leaf = parse(buf.toByteArray());
        identity.browserContext(leaf, ip);
        if (!app.getSharedPreferences("browser_tls",0).edit()
                .putString("leaf",Base64.encodeToString(leaf.getEncoded(),Base64.NO_WRAP)).commit())
            throw new IOException("Certificate storage unavailable");
    }
}
