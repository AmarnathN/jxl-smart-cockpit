package dev.jxl.companion;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.SecureRandom;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

final class PairingStore {
    private static final String ALIAS = "jxl.controller.secret.v1";
    private static final String PREFS = "cockpit_trust_v2";

    static synchronized String loadOrCreate(Context context) throws Exception {
        return secret(context, null);
    }

    static boolean enrolled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("enrolled", false);
    }

    static synchronized boolean enroll(Context context, String candidate) throws Exception {
        if (enrolled(context) || candidate == null || !candidate.matches("[A-Za-z0-9_-]{32}")) return false;
        secret(context, candidate);
        return true;
    }

    private static String secret(Context context, String candidate) throws Exception {
        KeyStore keys = KeyStore.getInstance("AndroidKeyStore");
        keys.load(null);
        android.content.SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String stored = prefs.getString("token", null);
        SecretKey key = (SecretKey) keys.getKey(ALIAS, null);
        if (key == null) {
            if (stored != null) throw new IllegalStateException("Pairing key unavailable; revoke and start again");
            KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            key = generator.generateKey();
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        if (stored != null && candidate == null) {
            String[] fields = stored.split("\\.", -1);
            if (fields.length != 2) throw new IllegalStateException("Invalid stored pairing");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, Base64.decode(fields[0], Base64.NO_WRAP)));
            String token = new String(cipher.doFinal(Base64.decode(fields[1], Base64.NO_WRAP)), StandardCharsets.US_ASCII);
            if (!token.matches("[A-Za-z0-9_-]{32}")) throw new IllegalStateException("Invalid stored token");
            return token;
        }
        byte[] random = new byte[24];
        new SecureRandom().nextBytes(random);
        String token = candidate != null ? candidate : Base64.encodeToString(random, Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP);
        cipher.init(Cipher.ENCRYPT_MODE, key);
        String encrypted = Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP) + "."
                + Base64.encodeToString(cipher.doFinal(token.getBytes(StandardCharsets.US_ASCII)), Base64.NO_WRAP);
        if (!prefs.edit().putString("token", encrypted).putBoolean("enrolled", candidate != null).commit()) throw new IllegalStateException("Could not save pairing");
        return token;
    }

    static boolean revoke(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().commit();
    }

    private PairingStore() {}
}
