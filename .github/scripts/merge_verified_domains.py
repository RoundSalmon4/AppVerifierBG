#!/usr/bin/env python3
"""Merge reconciled verified domain sources into the database without network calls.

Reads app/verified_domains.json (format: {"https": [...], "dns": [...]}) and injects
Source.VERIFIED_DOMAIN_HTTPS / Source.VERIFIED_DOMAIN_DNS into
InternalVerificationInfoDatabase.kt wherever missing.

Backwards compatible with legacy format: ["pkg", ...] (treated as HTTPS).
"""

from __future__ import annotations

import json
import os
import sys

from backfill_https_domains import add_domain_source_to_all_hashes

KOTLIN_FILE = (
    "app/src/main/kotlin/dev/soupslurpr/appverifier/InternalVerificationInfoDatabase.kt"
)
JSON_FILE = "app/verified_domains.json"


def load_verified(path):
    if not os.path.exists(path):
        return {"https": [], "dns": []}
    with open(path, "r", encoding="utf-8-sig") as f:
        data = json.load(f)
    if isinstance(data, list):
        return {"https": sorted(set(str(x) for x in data if isinstance(x, str))), "dns": []}
    if isinstance(data, dict):
        https = sorted(set(str(x) for x in data.get("https", []) if isinstance(x, str)))
        dns = sorted(set(str(x) for x in data.get("dns", []) if isinstance(x, str)))
        return {"https": https, "dns": dns}
    return {"https": [], "dns": []}


def main():
    verified = load_verified(JSON_FILE)
    https_pkgs = verified["https"]
    dns_pkgs = verified["dns"]
    if not https_pkgs and not dns_pkgs:
        print("verified_domains.json has no domain entries, nothing to merge", file=sys.stderr)
        return 0

    with open(KOTLIN_FILE, "r", encoding="utf-8") as f:
        kotlin_text = f.read()

    modified = 0
    already_had = 0
    for pkg in https_pkgs:
        new_text = add_domain_source_to_all_hashes(kotlin_text, pkg, "Source.VERIFIED_DOMAIN_HTTPS")
        if new_text is kotlin_text:
            already_had += 1
        else:
            kotlin_text = new_text
            modified += 1
    for pkg in dns_pkgs:
        new_text = add_domain_source_to_all_hashes(kotlin_text, pkg, "Source.VERIFIED_DOMAIN_DNS")
        if new_text is kotlin_text:
            already_had += 1
        else:
            kotlin_text = new_text
            modified += 1

    print(f"Merged {modified}, {already_had} already had", file=sys.stderr)

    if modified:
        with open(KOTLIN_FILE, "w", encoding="utf-8", newline="") as f:
            f.write(kotlin_text)

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
