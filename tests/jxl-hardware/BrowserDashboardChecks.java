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

    public static void main(String[] args) throws Exception {
        String header="X-Cockpit-Web: 1\r\n";
        assert call("GET /",HOST,"").endsWith("index.html");
        assert call("GET /../secret",HOST,"").startsWith("HTTP/1.1 403");
        assert call("GET /","example.com","").startsWith("HTTP/1.1 403");
        assert call("POST /web/session",HOST,"").startsWith("HTTP/1.1 403");
        assert call("POST /web/session",HOST,header+"Origin: https://other.invalid\r\n").startsWith("HTTP/1.1 403");
        assert call("POST /web/session",HOST,header).contains("no_pairing");
        String enroll=header+"X-Enrollment-Code: "+auth.regenerate(now)+"\r\n";
        assert call("POST /web/enroll",HOST,header).startsWith("HTTP/1.1 403");
        String res=call("POST /web/enroll",HOST,enroll);
        assert res.startsWith("HTTP/1.1 200") && res.contains("jxl_web_device="+saved+";");
        assert res.contains("Secure; HttpOnly; SameSite=Strict") && !res.split("\r\n\r\n")[1].contains(saved);
        assert call("POST /web/enroll",HOST,enroll).contains("enrollment_denied");
        String cookie="Cookie: jxl_web_device="+saved+"\r\n";
        String session=call("POST /web/session",HOST,header+cookie).split("\"session\":\"")[1].split("\"")[0];
        String bearer=header+"Authorization: Bearer "+session+"\r\n";
        assert call("GET /v2/state",HOST,header+cookie).contains("session_required");
        assert call("GET /v2/state",HOST,bearer).contains("\"protocol\":2");
        assert call("POST /v2/parked/STEP_UP/30",HOST,bearer).startsWith("HTTP/1.1 403");
        assert call("POST /v2/command/STEP_UP",HOST,bearer).startsWith("HTTP/1.1 403");
        assert call("POST /v2/command/VOLUME",HOST,bearer+"X-Cockpit-Sequence: 1\r\n").startsWith("HTTP/1.1 200");
        assert call("POST /v2/command/VOLUME",HOST,bearer+"X-Cockpit-Sequence: 1\r\n").contains("replayed");
        now+=601000;
        assert call("GET /v2/state",HOST,bearer).contains("session_required");
        assert call("POST /web/session",HOST,header+cookie).contains("\"session\"");
        System.out.println("Browser gateway origin, cookies, enrollment, renewal, command bounds and replay checks passed");
    }
}
