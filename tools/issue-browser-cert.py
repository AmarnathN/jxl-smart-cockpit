#!/usr/bin/env python3
"""Issue a local web certificate for an exported Companion public key. Requires OpenSSL 3."""
import argparse
import hashlib
import ipaddress
import os
import subprocess
import tempfile
from pathlib import Path

p = argparse.ArgumentParser(description=__doc__)
p.add_argument("identity", type=Path, help="DER certificate exported by Companion")
p.add_argument("ip", type=ipaddress.IPv4Address)
p.add_argument("output", type=Path, help="New output directory outside the repository")
p.add_argument("--openssl", default="openssl")
args = p.parse_args()
if not any(args.ip in ipaddress.ip_network(net) for net in ("10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16")):
    p.error("Expected a private hotspot IPv4 address")
if Path(__file__).resolve().parents[1] in (args.output.resolve(), *args.output.resolve().parents):
    p.error("Choose an output directory outside this repository")
os.umask(0o077)
def run(*cmd, data=None):
    return subprocess.run([args.openssl, *map(str, cmd)], input=data, check=True, stdout=subprocess.PIPE).stdout
if not run("version").startswith(b"OpenSSL 3."):
    p.error("Use OpenSSL 3, e.g. --openssl /opt/homebrew/opt/openssl@3/bin/openssl")
identity = args.identity.read_bytes()
with tempfile.TemporaryDirectory() as tmp:
    work = Path(tmp)
    key, ca, pub, extensions = (work / name for name in ("ca.key","ca.pem","server.pub","server.ext"))
    pub.write_bytes(run("x509","-inform","DER","-pubkey","-noout",data=identity))
    run("req","-new","-x509","-newkey","ec","-pkeyopt","ec_paramgen_curve:P-256","-nodes","-sha256",
        "-subj","/CN=Smart Cockpit local browser trust","-days","730","-keyout",key,"-out",ca,
        "-addext","basicConstraints=critical,CA:TRUE,pathlen:0","-addext","keyUsage=critical,keyCertSign,cRLSign")
    extensions.write_text(f"basicConstraints=critical,CA:FALSE\nkeyUsage=critical,digitalSignature\nextendedKeyUsage=serverAuth\nsubjectAltName=IP:{args.ip}\n")
    leaf = run("x509","-new","-force_pubkey",pub,"-subj","/CN=JXL browser","-CA",ca,"-CAkey",key,
               "-days","365","-sha256","-extfile",extensions)
    run("verify","-purpose","sslserver","-verify_ip",args.ip,"-CAfile",ca,data=leaf)
    root = run("x509","-in",ca,"-outform","DER")
    args.output.mkdir(parents=True,exist_ok=False)
    (args.output/"ipad-trust.cer").write_bytes(root)
    (args.output/"jxl-web.cer").write_bytes(run("x509","-outform","DER",data=leaf))
    print("Exported JXL identity SHA-256:", hashlib.sha256(identity).hexdigest())
    print("iPad trust certificate SHA-256:", hashlib.sha256(root).hexdigest())
    print(f"Local URL: https://{args.ip}:8444/")
