"""Acquire the owner-supplied JXL APK paths using read-only SSH commands."""
import argparse
import hashlib
import json
import os
from pathlib import Path, PurePosixPath
import re
import shlex
import subprocess
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[1]
RESEARCH = ROOT / "research"
ANDROID_PATH = "export PATH=/system/bin:/system/xbin:$PATH; "


def fetch(remote, destination, run):
    quoted = shlex.quote(remote)
    metadata = run(f"wc -c < {quoted} && sha256sum {quoted}").stdout.split()
    size, digest = int(metadata[0]), metadata[1].decode()
    destination.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=destination.parent) as scratch:
        candidate = destination
        if not destination.exists():
            candidate = Path(scratch) / "transfer"
            with candidate.open("wb") as stream:
                run(f"cat {quoted}", stdout=stream)
        with candidate.open("rb") as stream:
            actual_digest = hashlib.sha256()
            for block in iter(lambda: stream.read(1024 * 1024), b""):
                actual_digest.update(block)
        if candidate.stat().st_size != size or actual_digest.hexdigest() != digest:
            raise ValueError(f"Size or SHA-256 mismatch for {destination.name}")
        if candidate != destination:
            os.link(candidate, destination)
    return {"path": remote, "local": str(destination.relative_to(RESEARCH)),
            "bytes": size, "sha256": digest}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--target", required=True, help="SSH alias or user@host")
    parser.add_argument("--port", type=int, default=8022)
    args = parser.parse_args()
    logs = RESEARCH / "logs"
    logs.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="jxl-ssh-", dir="/tmp") as scratch:
        socket = str(Path(scratch) / "ctl")
        ssh = ["ssh", "-a", "-x", "-o", "ClearAllForwardings=yes",
               "-o", "StrictHostKeyChecking=yes", "-o", "ConnectTimeout=8",
               "-o", "ControlMaster=auto", "-o", f"ControlPath={socket}",
               "-o", "ControlPersist=60", "-p", str(args.port), "--", args.target]
        with tempfile.NamedTemporaryFile(mode="w+b", prefix="acquire-", suffix=".log",
                                         dir=logs, delete=False) as errors:
            report_path = Path(errors.name).with_suffix(".json")
            report = {"apks": [], "errors": []}

            def run(command, stdout=subprocess.PIPE):
                return subprocess.run(ssh + [ANDROID_PATH + command], stdout=stdout,
                                      stderr=errors, check=True)

            def record_error(path, error):
                report["errors"].append({"path": path, "error": str(error)})
                print(f"{path}: {error}")

            try:
                run("id")
                for remote in (ROOT / "tools/apk-paths.txt").read_text().splitlines():
                    remote_path = PurePosixPath(remote)
                    destination = RESEARCH / "apks" / remote_path.name
                    try:
                        row = fetch(remote, destination, run)
                        report["apks"].append(row)
                        with zipfile.ZipFile(destination) as apk:
                            row["dex_entries"] = [
                                name for name in apk.namelist()
                                if re.fullmatch(r"classes(?:[0-9]+)?\.dex", name)
                            ]
                        print(f"{destination.name}: {row['bytes']} bytes, "
                              f"{len(row['dex_entries'])} DEX entries")
                        if row["dex_entries"]:
                            continue
                        parent = shlex.quote(str(remote_path.parent))
                        output = run(f"find {parent} -type f").stdout.decode()
                        row["optimized_candidates"] = [
                            name for name in output.splitlines()
                            if PurePosixPath(name).suffix in {".odex", ".vdex", ".oat", ".art"}
                            and PurePosixPath(name).is_relative_to(remote_path.parent)
                            and ".." not in PurePosixPath(name).parts
                        ]
                        row["optimized_files"] = []
                        for name in row["optimized_candidates"]:
                            relative = PurePosixPath(name).relative_to(remote_path.parent)
                            artifact = RESEARCH / "apks" / "optimized" / remote_path.stem / relative
                            try:
                                row["optimized_files"].append(fetch(name, artifact, run))
                            except (OSError, ValueError, subprocess.CalledProcessError) as error:
                                record_error(name, error)
                    except (OSError, ValueError, IndexError, zipfile.BadZipFile,
                            subprocess.CalledProcessError) as error:
                        record_error(remote, error)
            except subprocess.CalledProcessError as error:
                report["errors"].append({"stage": "SSH probe", "exit": error.returncode})
                print("SSH probe failed. Check the command log.")
            finally:
                if Path(socket).exists():
                    subprocess.run(["ssh", "-S", socket, "-O", "exit", "--", args.target],
                                   stdout=errors, stderr=errors, check=False)
                report_path.write_text(json.dumps(report, indent=2) + "\n")
                print(f"Report: {report_path}\nCommand log: {errors.name}")
    return int(bool(report["errors"]))


if __name__ == "__main__":
    raise SystemExit(main())
