#!/usr/bin/env python3
"""Send one command through the SSH tunnel to the JXL companion."""
import argparse
import getpass
import socket


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("command", choices=("read", "up", "down", "restore"))
    parser.add_argument("--port", type=int, default=8765, help="Local SSH forwarding port")
    args = parser.parse_args()
    token = getpass.getpass("JXL session token: ")
    if len(token) != 32 or not all(char.isascii() and (char.isalnum() or char in "-_") for char in token):
        parser.error("Expected the 32-character token displayed on the head unit.")
    try:
        with socket.create_connection(("127.0.0.1", args.port), timeout=12) as connection:
            connection.sendall(f"{token} {args.command.upper()}\n".encode("ascii"))
            with connection.makefile("rb") as replies:
                response = replies.readline(256)
    except OSError as error:
        raise SystemExit(f"Session unavailable: {error}. Check stock volume before any retry.")
    if not response.endswith(b"\n"):
        raise SystemExit("Incomplete response. Check stock volume before any retry.")
    result = response.decode("ascii").strip()
    print(result)
    return 0 if result.startswith("OK ") else 1


if __name__ == "__main__":
    raise SystemExit(main())
