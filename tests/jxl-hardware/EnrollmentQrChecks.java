package dev.jxl.companion;

import com.google.zxing.*;
import com.google.zxing.common.*;
import com.google.zxing.qrcode.QRCodeReader;

public final class EnrollmentQrChecks {
    public static void main(String[] args) throws Exception {
        String endpoint = "https://192.168.1.5:8443/v2/enroll";
        String token = "0123456789abcdef0123456789abcdef";
        BitMatrix matrix = EnrollmentQr.encode(endpoint, token + token, token, 2000000000000L);
        int[] pixels = new int[360 * 360];
        for (int i = 0; i < pixels.length; i++)
            pixels[i] = matrix.get(i % 360, i / 360) ? 0xff000000 : 0xffffffff;
        BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(360,360,pixels)));
        String payload = new QRCodeReader().decode(bitmap).getText();
        assert payload.equals("{\"protocol\":2,\"version\":1,\"endpoint\":\"" + endpoint +
                "\",\"fingerprint\":\"" + token + token + "\",\"token\":\"" + token + "\",\"expiresAt\":2000000000000}");
        System.out.println("Enrollment QR image round trip passed.");
    }
}
