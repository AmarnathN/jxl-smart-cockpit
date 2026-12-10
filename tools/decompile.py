"""Run local JADX and preserve per-APK diagnostics and decoded manifests."""
from pathlib import Path
import os
import shutil
import subprocess
import tempfile

from acquire import RESEARCH


def main():
    jadx = shutil.which("jadx")
    if jadx is None:
        raise SystemExit("JADX is unavailable on PATH.")
    subprocess.run([jadx, "--version"], check=True)
    apks = sorted((RESEARCH / "apks").glob("*.apk"))
    if not apks:
        raise SystemExit("No APKs acquired yet.")
    outputs = {}
    for name in ("decompiled", "manifests", "logs"):
        base = RESEARCH / name
        base.mkdir(parents=True, exist_ok=True)
        outputs[name] = base
    log_dir = Path(tempfile.mkdtemp(prefix="jadx-", dir=outputs["logs"]))
    with tempfile.TemporaryDirectory(prefix="jxl-jadx-") as scratch:
        env = os.environ.copy()
        for name in ("CONFIG", "CACHE", "TMP"):
            env[f"JADX_{name}_DIR"] = str(Path(scratch) / name.lower())
        return decompile(jadx, apks, outputs, log_dir, env)


def decompile(jadx, apks, outputs, log_dir, env):
    sources = outputs["decompiled"] / log_dir.name
    manifests = outputs["manifests"] / log_dir.name
    manifests.mkdir()
    failed = False
    for apk in apks:
        output = sources / apk.stem
        with (log_dir / f"{apk.stem}.log").open("wb") as log:
            result = subprocess.run([jadx, "-d", output, apk], stdout=log,
                                    stderr=subprocess.STDOUT, env=env, check=False)
            log.write(f"\nJADX exit status: {result.returncode}\n".encode())
            manifest = output / "resources" / "AndroidManifest.xml"
            if manifest.is_file():
                shutil.copyfile(manifest, manifests / f"{apk.stem}.xml")
            else:
                log.write(b"No decoded AndroidManifest.xml found.\n")
                failed = True
        failed |= result.returncode != 0
    print(f"JADX logs: {log_dir}")
    return int(failed)


if __name__ == "__main__":
    raise SystemExit(main())
