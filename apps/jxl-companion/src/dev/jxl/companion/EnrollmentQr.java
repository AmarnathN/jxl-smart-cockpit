package dev.jxl.companion;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

final class EnrollmentQr {
    // Inputs come from the bound private IPv4 socket, TLS identity and bootstrap generator.
    static BitMatrix encode(String endpoint, String fingerprint, String code, long expires) throws WriterException {
        String payload = "{\"protocol\":2,\"version\":1,\"endpoint\":\"" + endpoint
                + "\",\"fingerprint\":\"" + fingerprint + "\",\"token\":\"" + code
                + "\",\"expiresAt\":" + expires + "}";
        return new QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 360, 360);
    }
}
