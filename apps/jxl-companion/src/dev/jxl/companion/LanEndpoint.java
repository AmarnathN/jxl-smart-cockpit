package dev.jxl.companion;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import dev.jxl.protocol.LocalHttp;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.Collections;

/** Discovery is a routing hint. Only the provisioned interface may host the API. */
final class LanEndpoint {
    static String address(String nic, String preferred) throws SocketException {
        if (nic == null) return preferred; // 0.4 provisioning retained its exact IP.
        NetworkInterface network = NetworkInterface.getByName(nic);
        if (network == null || !network.isUp() || network.isLoopback()) return null;
        String candidate = null;
        int count = 0;
        for (InetAddress address : Collections.list(network.getInetAddresses())) {
            if (!LocalHttp.privateAddress(address)) continue;
            candidate = address.getHostAddress();
            if (preferred.equals(candidate)) return preferred;
            count++;
        }
        return count == 1 ? candidate : null;
    }

    static AutoCloseable advertise(Context context, String fingerprint, String ip) {
        NsdManager nsd = context.getSystemService(NsdManager.class);
        NsdServiceInfo info = new NsdServiceInfo();
        info.setServiceName("JXL-" + fingerprint.substring(0, 16));
        info.setServiceType("_jxl-cockpit._tcp.");
        info.setPort(SecureApi.PORT);
        info.setAttribute("ipv4", ip);
        NsdManager.RegistrationListener listener = new NsdManager.RegistrationListener() {
            public void onServiceRegistered(NsdServiceInfo service) {}
            public void onRegistrationFailed(NsdServiceInfo service, int error) {}
            public void onServiceUnregistered(NsdServiceInfo service) {}
            public void onUnregistrationFailed(NsdServiceInfo service, int error) {}
        };
        try {
            nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener);
            return () -> nsd.unregisterService(listener);
        } catch (RuntimeException unavailable) {
            return () -> {}; // Known-IP access still works.
        }
    }
}
