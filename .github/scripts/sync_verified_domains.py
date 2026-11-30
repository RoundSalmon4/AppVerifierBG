#!/usr/bin/env python3
"""Reconcile domain verification sources from upstream data sources.

Sources of truth (both, reconciled):
- privacyguides/verified-apps data-verified-domains.yml (domain/method/fingerprint records)
- privacyguides/verified-apps data.yml (known package fingerprints and domain source labels)

For each package in data-verified-domains.yml, we add VERIFIED_DOMAIN_HTTPS and/or
VERIFIED_DOMAIN_DNS to matching Hashes blocks in InternalVerificationInfoDatabase.kt only
when the verified-domains fingerprint overlaps a fingerprint known for that package in
data.yml. This prevents domain claims from being attached to unrelated signing keys.

The script also writes app/verified_domains.json with the reconciled method map so
merge steps can reapply sources after generate_internal_db.py regenerates the Kotlin DB.
"""

from __future__ import annotations

import argparse
import json
import os
import re
import sys

import yaml

from backfill_https_domains import (
    DEFAULT_KOTLIN,
    build_data_yml_fingerprint_map,
    find_all_hashes_in_entry,
    find_entry_by_package,
    load_data_yaml,
    normalize_fingerprint,
    source_list_bounds_in_hashes,
)

DEFAULT_JSON = "app/verified_domains.json"
DOMAIN_SOURCE_BY_METHOD = {
    "https": "Source.VERIFIED_DOMAIN_HTTPS",
    "dns": "Source.VERIFIED_DOMAIN_DNS",
}


def load_verified_domains(path: str):
    with open(path, "r", encoding="utf-8-sig") as f:
        data = yaml.safe_load(f)
    if not isinstance(data, dict):
        return []
    domains = data.get("domains", [])
    return domains if isinstance(domains, list) else []


def build_verified_domain_map(domains, data_yml_fps):
    methods_by_pkg: dict[str, set[str]] = {}
    fingerprints_by_pkg_method: dict[tuple[str, str], set[str]] = {}
    skipped_missing_pkg = []
    skipped_no_overlap = []

    for domain in domains:
        if not isinstance(domain, dict):
            continue
        method = str(domain.get("method", "")).strip().lower()
        source_name = DOMAIN_SOURCE_BY_METHOD.get(method)
        if not source_name:
            continue
        for pkg_entry in domain.get("packages", []) or []:
            if not isinstance(pkg_entry, dict):
                continue
            pkg = str(pkg_entry.get("package", "")).strip()
            if not pkg:
                continue
            fps = {
                normalize_fingerprint(fp)
                for fp in pkg_entry.get("fingerprints", []) or []
                if isinstance(fp, str) and normalize_fingerprint(fp)
            }
            if not fps:
                continue
            data_fps = data_yml_fps.get(pkg)
            if data_fps is None:
                skipped_missing_pkg.append((pkg, method))
                continue
            overlap = fps & data_fps
            if not overlap:
                skipped_no_overlap.append((pkg, method))
                continue
            methods_by_pkg.setdefault(pkg, set()).add(method)
            fingerprints_by_pkg_method.setdefault((pkg, method), set()).update(overlap)

    return methods_by_pkg, fingerprints_by_pkg_method, skipped_missing_pkg, skipped_no_overlap


def add_domain_source_to_matched_hashes(kotlin_text: str, package: str, source_name: str, allowed_fps: set[str]) -> str:
    entry_bounds = find_entry_by_package(kotlin_text, package)
    if not entry_bounds:
        print(f"  skip {package} {source_name}: entry not found", file=sys.stderr)
        return kotlin_text

    entry_start, entry_end = entry_bounds
    hashes_blocks = find_all_hashes_in_entry(kotlin_text, entry_start, entry_end)

    modifications = []
    for hs, he in hashes_blocks:
        block_text = kotlin_text[hs:he]
        block_fps = set(re.findall(r'"((?:[0-9A-F]{2}:)+[0-9A-F]{2})"', block_text))
        if not block_fps & allowed_fps:
            continue
        sl_bounds = source_list_bounds_in_hashes(kotlin_text, hs)
        if sl_bounds is None:
            continue
        sl_open, sl_close = sl_bounds
        if source_name in kotlin_text[sl_open:sl_close]:
            continue
        close_paren = sl_close - 1
        last_nl = kotlin_text.rfind("\n", sl_open, close_paren)
        if last_nl == -1:
            modifications.append((close_paren, f", {source_name}"))
        else:
            modifications.append((last_nl + 1, f"                    {source_name},\n"))
            if kotlin_text[last_nl - 1] != ",":
                modifications.append((last_nl, ","))

    if not modifications:
        return kotlin_text

    modifications.sort(key=lambda x: -x[0])
    for pos, insert_text in modifications:
        kotlin_text = kotlin_text[:pos] + insert_text + kotlin_text[pos:]
    print(f"  modified: {package} {source_name} ({len(modifications)} edits)", file=sys.stderr)
    return kotlin_text




def write_verified_domains_json(path: str, methods_by_pkg: dict[str, set[str]]):
    data = {
        "https": sorted(pkg for pkg, methods in methods_by_pkg.items() if "https" in methods),
        "dns": sorted(pkg for pkg, methods in methods_by_pkg.items() if "dns" in methods),
    }
    with open(path, "w", encoding="utf-8") as f:
        json.dump(data, f, indent=2)
        f.write("\n")
    print(
        f"Exported {len(data['https'])} HTTPS and {len(data['dns'])} DNS packages to {path}",
        file=sys.stderr,
    )


def main():
    parser = argparse.ArgumentParser(description="Sync domain verification sources from upstream data files")
    parser.add_argument("--data-yml", required=True, help="Path to privacyguides/verified-apps data.yml")
    parser.add_argument("--verified-domains-yml", required=True, help="Path to privacyguides/verified-apps data-verified-domains.yml")
    parser.add_argument("--kotlin", default=DEFAULT_KOTLIN, help=f"Path to InternalVerificationInfoDatabase.kt (default: {DEFAULT_KOTLIN})")
    parser.add_argument("--verified-json", default=DEFAULT_JSON, help=f"Path to verified domains JSON output (default: {DEFAULT_JSON})")
    args = parser.parse_args()

    data_entries = load_data_yaml(args.data_yml)
    data_yml_fps = build_data_yml_fingerprint_map(data_entries)
    domains = load_verified_domains(args.verified_domains_yml)
    methods_by_pkg, fps_by_pkg_method, missing_pkg, no_overlap = build_verified_domain_map(domains, data_yml_fps)

    with open(args.kotlin, "r", encoding="utf-8") as f:
        kotlin_text = f.read()

    modified = 0
    for pkg in sorted(methods_by_pkg):
        for method in sorted(methods_by_pkg[pkg]):
            source_name = DOMAIN_SOURCE_BY_METHOD[method]
            allowed_fps = fps_by_pkg_method.get((pkg, method), set())
            if not allowed_fps:
                continue
            new_text = add_domain_source_to_matched_hashes(kotlin_text, pkg, source_name, allowed_fps)
            if new_text is not kotlin_text:
                kotlin_text = new_text
                modified += 1

    if modified:
        with open(args.kotlin, "w", encoding="utf-8", newline="") as f:
            f.write(kotlin_text)

    write_verified_domains_json(args.verified_json, methods_by_pkg)

    print(f"Domain packages reconciled: {len(methods_by_pkg)}", file=sys.stderr)
    print(f"HTTPS packages: {len([p for p,m in methods_by_pkg.items() if 'https' in m])}", file=sys.stderr)
    print(f"DNS packages: {len([p for p,m in methods_by_pkg.items() if 'dns' in m])}", file=sys.stderr)
    print(f"Skipped missing in data.yml: {len(missing_pkg)}", file=sys.stderr)
    print(f"Skipped no fingerprint overlap: {len(no_overlap)}", file=sys.stderr)
    print(f"Kotlin modifications: {modified}", file=sys.stderr)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
