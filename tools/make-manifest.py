#!/usr/bin/env python3
"""make-manifest.py — build latest.json for ScreenShare / MouseBattery (shared schema).

Usage:
  tools/make-manifest.py --version 1.2.0 --version-code 10200 \
      --asset name=ScreenShareAndroid-v1.2.0.apk --asset name=ScreenShareTV-v1.2.0.apk \
      [--notes "..." ] [--out dist/latest.json] [--base-url https://github.com/OWNER/REPO/releases/download/v1.2.0]

The manifest is intentionally dependency-free JSON so any client (Kotlin/Java, C#) can
parse it without extra libraries. `sig` is left empty here; it is filled by the release
signing step (RSA-2048 / SHA256withRSA over the canonical JSON without the `sig` field).
"""
import argparse
import hashlib
import json
import os
import sys


def sha256_of(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1024 * 256), b""):
            h.update(chunk)
    return h.hexdigest()


def main() -> int:
    p = argparse.ArgumentParser()
    p.add_argument("--version", required=True)
    p.add_argument("--version-code", type=int, required=True)
    p.add_argument("--asset", action="append", default=[], metavar="NAME=PATH")
    p.add_argument("--notes", default="")
    p.add_argument("--base-url", default="")
    p.add_argument("--out", default="dist/latest.json")
    p.add_argument("--channel", default="stable")
    args = p.parse_args()

    assets = []
    for spec in args.asset:
        if "=" not in spec:
            sys.exit(f"bad --asset (need NAME=PATH): {spec}")
        name, path = spec.split("=", 1)
        if not os.path.isfile(path):
            sys.exit(f"asset file missing: {path}")
        assets.append({
            "name": name,
            "url": f"{args.base_url.rstrip('/')}/{name}" if args.base_url else name,
            "size": os.path.getsize(path),
            "sha256": sha256_of(path),
        })
    if not assets:
        sys.exit("no --asset given")

    manifest = {
        "version": args.version,
        "versionCode": args.version_code,
        "channel": args.channel,
        "notes": args.notes,
        "assets": assets,
        "sig": "",
    }
    os.makedirs(os.path.dirname(os.path.abspath(args.out)), exist_ok=True)
    with open(args.out, "w", encoding="utf-8") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=2, sort_keys=True)
        f.write("\n")
    print(f"wrote {args.out}")
    for a in assets:
        print(f"  {a['name']}  {a['size']} B  {a['sha256']}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
