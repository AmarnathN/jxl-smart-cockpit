package dev.jxl.companion;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

final class EnrollmentQr {
    static String prefix(String endpoint, String fingerprint) {
        return "{\"protocol\":2,\"version\":1,\"endpoint\":\"" + endpoint
                + "\",\"fingerprint\":\"" + fingerprint + "\",\"token\":\"";
    }

    // Inputs come from the bound private IPv4 socket, TLS identity and bootstrap generator.
    static BitMatrix encode(String endpoint, String fingerprint, String code, long expires) throws WriterException {
        String payload = prefix(endpoint, fingerprint) + code + "\",\"expiresAt\":" + expires + "}";
        return new QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 360, 360);
    }
}
