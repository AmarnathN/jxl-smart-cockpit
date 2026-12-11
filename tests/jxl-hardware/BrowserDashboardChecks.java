package dev.jxl.companion;

import dev.jxl.protocol.LocalHttp;
import java.io.*;
import java.nio.charset.StandardCharsets;

public final class BrowserDashboardChecks {
    private static final String HOST = "192.168.1.10:8444";
    private static long now = 100;
    private static String saved;
    private static final TrustProtocol auth = new TrustProtocol("",false,key -> { saved=key; return true; });
    private static final BrowserDashboard web = new BrowserDashboard(HOST,file ->
            new ByteArrayInputStream(file.getBytes(StandardCharsets.US_ASCII)));

    private static String call(String line, String host, String headers) throws Exception {
        byte[] wire = (line+" HTTP/1.1\r\nHost: "+host+"\r\n"+headers+"\r\n").getBytes(StandardCharsets.US_ASCII);
        LocalHttp req = LocalHttp.read(new ByteArrayInputStream(wire),System.nanoTime()+1000000000);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        web.serve(req,out,r -> {
            TrustProtocol.Reply gate=auth.authorize(r,now);
            return gate!=null ? gate : new TrustProtocol.Reply("200 OK","{\"protocol\":2}");
        });
        return out.toString("UTF-8");
    }

    private static String scan(String payloadEndpoint, String code, long expiry, String origin) throws Exception {
        String endpoint = "https://192.168.1.10:8443/v2/enroll", pin = new String(new char[64]).replace('\0', 'a');
        com.google.zxing.common.BitMatrix qr = EnrollmentQr.encode(payloadEndpoint, pin, code, expiry);
        int side = LocalHttp.QR_SIDE;
        byte[] pixels = new byte[LocalHttp.QR_BYTES];
        java.util.Arrays.fill(pixels, (byte)255);
        for (int y=0; y<qr.getHeight(); y++) for (int x=0; x<qr.getWidth(); x++)
            if (qr.get(x,y)) pixels[(y+12)*side+x+12]=0;
        String headers = "POST /web/scan HTTP/1.1\r\nHost: "+HOST+"\r\nOrigin: "+origin+
                "\r\nX-Cockpit-Web: 1\r\nContent-Type: application/octet-stream\r\nContent-Length: "+pixels.length+"\r\n\r\n";
        LocalHttp req = LocalHttp.read(new ByteArrayInputStream(headers.getBytes(StandardCharsets.US_ASCII)),System.nanoTime()+1000000000,true);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        now += 2000;
        web.scan(req, new ByteArrayInputStream(pixels), out, auth, endpoint, pin, () -> now);
        return out.toString("UTF-8");
    }

    public static void main(String[] args) throws Exception {
        String header="X-Cockpit-Web: 1\r\n";
        assert call("GET /",HOST,"").endsWith("index.html");
        for (String file : new String[]{"vehicle.css", "vehicle.js", "destinations.css"}) {
            assert call("GET /" + file, HOST, "").endsWith(file);
        }
        assert call("GET /private.js", HOST, "").startsWith("HTTP/1.1 403");
        assert call("GET /../secret",HOST,"").startsWith("HTTP/1.1 403");
        assert call("GET /","example.com","").startsWith("HTTP/1.1 403");
        assert call("POST /web/session",HOST,"").startsWith("HTTP/1.1 403");
        assert call("POST /web/session",HOST,header+"Origin: https://other.invalid\r\n").startsWith("HTTP/1.1 403");
        assert call("POST /web/session",HOST,header).contains("no_pairing");
        String code = auth.regenerate(now), endpoint = "https://192.168.1.10:8443/v2/enroll";
        long future = System.currentTimeMillis()+300000;
        String origin = "https://"+HOST;
        assert scan(endpoint,code,future,"https://other.invalid").contains("scan_denied");
        assert scan(endpoint,code,System.currentTimeMillis()-1,origin).contains("inactive_code");
        assert scan("https://192.168.1.11:8443/v2/enroll",code,future,origin).contains("wrong_qr");
        assert scan(endpoint,code,future,origin).endsWith("{\"token\":\""+code+"\"}");
        assert auth.canEnroll();
        String enroll=header+"X-Enrollment-Code: "+auth.manualCode(now)+"\r\n";
        assert call("POST /web/enroll",HOST,header).startsWith("HTTP/1.1 403");
        String res=call("POST /web/enroll",HOST,enroll);
        assert scan(endpoint,code,future,origin).contains("already_paired");
        assert res.startsWith("HTTP/1.1 200") && res.contains("jxl_web_device="+saved+";");
        assert res.contains("Secure; HttpOnly; SameSite=Strict") && !res.split("\r\n\r\n")[1].contains(saved);
        assert call("POST /web/enroll",HOST,enroll).contains("enrollment_denied");
        String cookie="Cookie: jxl_web_device="+saved+"\r\n";
        String session=call("POST /web/session",HOST,header+cookie).split("\"session\":\"")[1].split("\"")[0];
        String bearer=header+"Authorization: Bearer "+session+"\r\n";
        assert call("GET /v2/state",HOST,header+cookie).contains("session_required");
        assert call("GET /v2/state",HOST,bearer).contains("\"protocol\":2");
        assert call("POST /v2/parked/STEP_UP/30",HOST,bearer).startsWith("HTTP/1.1 403");
        for (String dsp : new String[]{"EQ_PRESET", "BALANCE", "FADER"})
            assert call("POST /v2/command/"+dsp,HOST,bearer).startsWith("HTTP/1.1 403");
        assert call("POST /v2/command/STEP_UP",HOST,bearer).startsWith("HTTP/1.1 403");
        assert call("POST /v2/command/VOLUME",HOST,bearer+"X-Cockpit-Sequence: 1\r\n").startsWith("HTTP/1.1 200");
        assert call("POST /v2/command/VOLUME",HOST,bearer+"X-Cockpit-Sequence: 1\r\n").contains("replayed");
        now+=601000;
        assert call("GET /v2/state",HOST,bearer).contains("session_required");
        assert call("POST /web/session",HOST,header+cookie).contains("\"session\"");
        System.out.println("Browser gateway origin, cookies, enrollment, renewal, command bounds and replay checks passed");
    }
}
