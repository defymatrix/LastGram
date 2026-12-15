#!/usr/bin/env python3
"""Create a signed LastGram display registry using an offline maintainer RSA key.

Input JSON: [{"user_id": "123", "role": "SUPPORTER", "number": 1}].
An optional document_id overrides the role's default artwork. Only include consenting users.
"""
import argparse
import json
import pathlib
import struct
import subprocess
import tempfile
import time

ROLE_DOCUMENT_IDS = {
    "DEVELOPER": "5839389161424953557",
    "CONTRIBUTOR": "5838966991909560657",
    "SUPPORTER": "5838989016501855229",
    "FOUNDING": "5839028710589604437",
}
ROLES = set(ROLE_DOCUMENT_IDS)
LIMIT = 256 * 1024

def integer(value, allow_zero=False):
    if type(value) not in (int, str):
        raise ValueError("Invalid integer type")
    text = str(value)
    if not text.isascii() or not text.isdigit() or str(int(text)) != text:
        raise ValueError("Noncanonical integer")
    n = int(text)
    if not (int(not allow_zero) <= n <= (1 << 63) - 1):
        raise ValueError("Integer out of range")
    return n

def build_payload(entries, revision, issued, days):
    if not isinstance(entries, list) or len(entries) > 4000 or not 1 <= days <= 90:
        raise ValueError("Invalid list or validity period")
    seen, numbers, rows = set(), set(), []
    for item in entries:
        if not isinstance(item, dict) or set(item) not in (
            {"user_id", "role", "number"}, {"user_id", "role", "number", "document_id"}
        ):
            raise ValueError("Invalid entry fields")
        uid = integer(item["user_id"])
        role = item["role"]
        if not isinstance(role, str) or role not in ROLES:
            raise ValueError("Invalid role")
        number = integer(item["number"], allow_zero=True)
        doc = integer(item.get("document_id", ROLE_DOCUMENT_IDS[role]))
        if uid in seen or number > (1 << 31) - 1:
            raise ValueError("Invalid role, duplicate ID or supporter number")
        if number and (number in numbers or role not in {"SUPPORTER", "FOUNDING"}):
            raise ValueError("Duplicate or invalid supporter number")
        seen.add(uid)
        if number:
            numbers.add(number)
        rows.append((uid, role, number, doc))
    header = ["LGSR1", str(integer(revision)), str(integer(issued)), str(issued + days * 86400)]
    payload = ("\n".join(header + [f"{u},{r},{n},{d}" for u, r, n, d in sorted(rows)]) + "\n").encode("ascii")
    if len(payload) + 516 > LIMIT:
        raise ValueError("Registry too large")
    return payload

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--entries", required=True, type=pathlib.Path)
    parser.add_argument("--key", required=True, type=pathlib.Path, help="Private PEM key; keep outside the repository")
    parser.add_argument("--revision", required=True, type=int)
    parser.add_argument("--days", type=int, default=30)
    parser.add_argument("--out", required=True, type=pathlib.Path)
    args = parser.parse_args()
    payload = build_payload(json.loads(args.entries.read_text(encoding="utf-8")),
                            args.revision, int(time.time()), args.days)
    with tempfile.TemporaryDirectory() as folder:
        path = pathlib.Path(folder) / "payload"
        path.write_bytes(payload)
        signature = subprocess.check_output(["openssl", "dgst", "-sha256", "-sign", str(args.key.resolve()), str(path)])
    if len(signature) not in (256, 384, 512):
        raise ValueError("Expected a 2048/3072/4096-bit RSA signature")
    with args.out.open("xb") as out:
        out.write(struct.pack(">I", len(payload)) + payload + signature)
    print("Signed registry created; publish only the output and public key, never the private key.")

if __name__ == "__main__":
    main()
