#!/usr/bin/env python3
"""Diagnose the USB-attached developer phone's Companion TLS listener without enrollment."""
import hashlib
import ipaddress
import os
from pathlib import Path
import re
import shutil
import ssl
import subprocess
import sys

PORT = 8443
PRIVATE = [ipaddress.ip_network(block) for block in
           ("10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16")]


def run(args, *, data=None):
    result = subprocess.run(args, input=data or "", text=True, capture_output=True,
                            errors="replace", timeout=9)
    return result


def listeners(output):
    hosts = set()
    for line in output.splitlines():
        for host in re.findall(r"(?<![\d.])(\d+(?:\.\d+){3})\]?:8443\b", line):
            address = ipaddress.ip_address(host)
            if any(address in network for network in PRIVATE):
                hosts.add(host)
    return sorted(hosts)


def probe(host, extra):
    # Only inspect the public certificate. Send no HTTP requests or credentials.
    result = run(["openssl", "s_client", "-connect", f"{host}:{PORT}", "-tls1_2",
                  "-showcerts", *extra])
    match = re.search(r"-----BEGIN CERTIFICATE-----.*?-----END CERTIFICATE-----",
                      result.stdout, re.S)
    text = result.stdout + result.stderr
    if match:
        digest = hashlib.sha256(ssl.PEM_cert_to_DER_cert(match[0])).hexdigest()
        print("Presented certificate SHA-256:", digest)
    negotiated = re.search(r"Cipher is (?!\(NONE\)|0000)([A-Z0-9_-]+)", text)
    if result.returncode == 0 and negotiated and match:
        print("TLS 1.2 negotiated:", negotiated[1])
        return True
    errors = [line.strip() for line in text.splitlines()
              if re.search(r"alert |error:|refused|no peer certificate", line, re.I)]
    print("TLS negotiation incomplete.", " ".join(errors[:2])[:350])
    return False


def main():
    sdk = Path(os.getenv("ANDROID_HOME", "~/Library/Android/sdk")).expanduser()
    adb = str(sdk / "platform-tools/adb")
    if not Path(adb).is_file():
        adb = shutil.which("adb") or "adb"
    device = [adb, "-d"]
    if run(device + ["get-state"]).stdout.strip() != "device":
        raise SystemExit("USB phone unavailable to ADB. Check adb devices -l in your Mac terminal.")
    pid = run(device + ["shell", "pidof", "dev.jxl.companion.developer"]).stdout.strip()
    if not pid.isdecimal():
        raise SystemExit("Companion Developer process not found. Open the already-installed app.")
    sockets = run(device + ["shell", "ss", "-ltn"])
    hosts = listeners(sockets.stdout)
    if len(hosts) != 1 and sys.stdin.isatty():
        raw = input("Listener hidden by Android. Paste Companion's private IP: ").strip()
        hosts = listeners(raw + ":8443") if re.fullmatch(r"[0-9.]+", raw) else []
    if len(hosts) != 1:
        print("Could not uniquely identify a private listener on port 8443.")
    else:
        try:
            if not probe(hosts[0], []):
                print("Comparing the TLS 1.2 RSA PKCS#1 signature negotiation:")
                probe(hosts[0], ["-sigalgs", "rsa_pkcs1_sha256"])
        except subprocess.TimeoutExpired:
            print("The Mac could not complete a TLS probe within 9 seconds.")
    logs = run(device + ["logcat", "-d", "--pid", pid, "-t", "1200"])
    markers = {
        "Key authorization error": r"Incompatible (?:padding|digest)|KM_ERROR_INCOMPATIBLE_(?:DIGEST|PADDING)",
        "Private-key signing error": r"InvalidKeyException|SignatureException|private key operation failed",
        "TLS signature negotiation error": r"no suitable signature algorithm|no common signature algorithms",
        "Peer rejected certificate": r"alert (?:bad certificate|certificate unknown|unknown ca)",
    }
    hits = [label for label, pattern in markers.items() if re.search(pattern, logs.stdout, re.I)]
    print("Recent Companion logs:", ", ".join(hits) if hits else
          ("no matching TLS diagnostics" if logs.returncode == 0 else "unavailable"))
    print("Compare any presented SHA-256 to Companion's displayed fingerprint.")


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, subprocess.TimeoutExpired) as error:
        sys.exit(f"Diagnostic unavailable: {error}")
