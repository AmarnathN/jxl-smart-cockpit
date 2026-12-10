package dev.jxl.companion;

import dev.jxl.hardware.Operations;
import dev.jxl.protocol.LocalHttp;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

public class SessionChecks {
    static LocalHttp request(String key) throws Exception {
        String wire = "GET /v2/state HTTP/1.1\r\nAuthorization: Bearer " + key + "\r\n\r\n";
        return LocalHttp.read(new ByteArrayInputStream(wire.getBytes(StandardCharsets.US_ASCII)), System.nanoTime()+1_000_000_000L);
    }
    static LocalHttp post(String route, String bearer, String candidate) throws Exception {
        String wire = "POST " + route + " HTTP/1.1\r\nAuthorization: Bearer " + bearer
                + "\r\nX-Cockpit-Device-Key: " + candidate + "\r\n\r\n";
        return LocalHttp.read(new ByteArrayInputStream(wire.getBytes(StandardCharsets.US_ASCII)), System.nanoTime()+1_000_000_000L);
    }
    static LocalHttp sequenced(String key,String sequence) throws Exception {
        String wire = "POST /v2/parked/STEP_UP/5 HTTP/1.1\r\nAuthorization: Bearer " + key
                + "\r\nX-Cockpit-Sequence: " + sequence + "\r\n\r\n";
        return LocalHttp.read(new ByteArrayInputStream(wire.getBytes(StandardCharsets.US_ASCII)),System.nanoTime()+1_000_000_000L);
    }

    public static void main(String[] args) throws Exception {
        for(String invalid : new String[]{"MUTE/8","STEP_UP/8","MUTE/0","RESTORE/9","FM_TUNE/0875","FM_SEEK_UP/1081","FM_NEXT/874","BT_NEXT/1","OPEN_EQ","ACK_RESTORED/7/","FM_SEARCH_ALL"}) {
            try { TrialRequest.parse(invalid); throw new AssertionError(invalid); } catch(IllegalArgumentException expected) {}
        }
        assert TrialRequest.parse("FM_TUNE/875").baseline == 875;
        assert TrialRequest.parse("RESTORE_FM/1080").group == TrialRequest.Group.FM;
        assert TrialRequest.parse("RESTORE/8").group == TrialRequest.Group.AUDIO;
        assert TrialRequest.parse("BT_NEXT").group == TrialRequest.Group.BT;
        String code = "bootstrap", device = "0123456789abcdef0123456789abcdef";
        String[] stored = {null};
        TrustProtocol gate = new TrustProtocol(code, false, candidate -> { stored[0] = candidate; return true; });
        TrustProtocol pins = new TrustProtocol("", false, candidate -> true);
        String qr = pins.regenerate(100);
        String pin = pins.manualCode(100);
        assert pin.matches("[0-9]{6}");
        String wrong = pin.equals("000000") ? "999999" : "000000";
        for (int attempt=1; attempt<=5; attempt++)
            assert pins.authorize(post("/v2/enroll", wrong, device), 101).status.startsWith(attempt==5?"429":"401");
        assert pins.authorize(post("/v2/enroll", pin, device), 102).status.startsWith("429");
        assert pins.isActiveCode(qr,102);
        pins.regenerate(103);
        pin = pins.manualCode(104);
        assert pins.authorize(post("/v2/session",pin,device),104).status.startsWith("401");
        assert pins.authorize(post("/v2/enroll",pin,device),104).status.startsWith("200");
        assert pins.authorize(post("/v2/enroll",pin,device),105).status.startsWith("401");
        assert pins.manualCode(105)==null;
        String expired = gate.regenerate(0);
        assert gate.authorize(post("/v2/enroll", expired, device), TrustProtocol.ENROLLMENT_MS).status.startsWith("401");
        assert !gate.isActiveCode(expired, TrustProtocol.ENROLLMENT_MS);
        code = gate.regenerate(1);
        assert gate.isActiveCode(code,2);
        assert !gate.isActiveCode(expired,2);
        assert gate.authorize(post("/v2/enroll", expired, device), 1).status.startsWith("401");
        assert gate.authorize(post("/v2/session", code, device), 1).status.startsWith("401");
        assert gate.authorize(post("/v2/enroll", "wrong", device), 1).status.startsWith("401");
        assert gate.authorize(post("/v2/enroll", code, "bad"), 1).status.startsWith("400");
        assert gate.authorize(post("/v2/enroll", code, device), 1).status.startsWith("200");
        assert !gate.isActiveCode(code,2);
        assert !gate.isActiveCode(device,2);
        assert gate.regenerate(2) == null;
        assert stored[0].equals(device);
        assert gate.authorize(post("/v2/enroll", code, device), 2).status.startsWith("401");
        assert gate.authorize(post("/v2/session", code, device), 2).status.startsWith("401");
        assert gate.authorize(request(device), 2).status.startsWith("401");
        TrustProtocol.Reply issued = gate.authorize(post("/v2/session", device, ""), 2);
        assert issued.status.startsWith("200");
        String session = issued.json.split("\"")[3];
        assert gate.authorize(request(session), 3) == null;
        assert gate.authorize(request(session), 4).status.startsWith("429");
        assert gate.authorize(post("/v2/command/VOLUME",session,""), 999).status.startsWith("409");
        assert gate.authorize(sequenced(session,"1"), 1000) == null;
        assert gate.authorize(sequenced(session,"1"), 3000).status.startsWith("409");
        assert gate.authorize(sequenced(session,"0"), 3001).status.startsWith("409");
        assert gate.authorize(sequenced(session,"999999999999999999999"), 3002).status.startsWith("409");
        assert gate.authorize(sequenced(session,"2"), 3003) == null;
        assert gate.authorize(sequenced(session,"1"), 5000).status.startsWith("409");
        TrustProtocol restarted = new TrustProtocol(stored[0], true, candidate -> false);
        assert restarted.authorize(request(session), 5).status.startsWith("401");
        assert restarted.authorize(post("/v2/session", device, ""), 5).status.startsWith("200");
        assert new TrustProtocol("new_code", false, candidate -> false).authorize(post("/v2/session", device, ""), 6).status.startsWith("401");
        TrustedSession trust = new TrustedSession();
        String key = trust.issue(0);
        assert key.length() == 43;
        assert trust.accepts(request(key), 1);
        assert !trust.accepts(request("wrong"), 1);
        assert !trust.accepts(request(key), 600_000);
        assert trust.issue(1) == null;
        String next = trust.issue(2000);
        assert !trust.accepts(request(key), 2001) && trust.accepts(request(next), 2001);
        assert trust.admit(true, 2000) && !trust.admit(true, 2999) && trust.admit(true, 3000);
        assert trust.admit(false, 3000) && !trust.admit(false, 3001);
        for (Operations op : Operations.values()) assert TrustedSession.permits(op) == (op == Operations.VOLUME || op == Operations.BT_STATUS);
        System.out.println("Session rotation, expiry, rate limits and release allowlist passed.");
    }
}
