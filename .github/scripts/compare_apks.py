#!/usr/bin/env python3
"""Compare two APKs entry by entry, ignoring only signing metadata."""
import hashlib
import sys
import zipfile

SIGNING_NAMES = {"META-INF/MANIFEST.MF"}
SIGNING_SUFFIXES = (".SF", ".RSA", ".DSA", ".EC")


def is_signing_entry(name):
    upper = name.upper()
    return upper in SIGNING_NAMES or upper.endswith(SIGNING_SUFFIXES)


def entry_metadata(info):
    return (
        info.date_time,
        info.compress_type,
        info.create_system,
        info.external_attr,
        info.internal_attr,
        info.flag_bits,
        info.extra,
    )


def main():
    original_path = sys.argv[1]
    rebuilt_path = sys.argv[2]

    with zipfile.ZipFile(original_path) as original, zipfile.ZipFile(rebuilt_path) as rebuilt:
        original_names = [n for n in original.namelist() if not is_signing_entry(n)]
        rebuilt_names = [n for n in rebuilt.namelist() if not is_signing_entry(n)]

        problems = []
        if original_names != rebuilt_names:
            problems.append("APK entry lists or entry order differ")
            for name in set(original_names) - set(rebuilt_names):
                problems.append("Only in original: " + name)
            for name in set(rebuilt_names) - set(original_names):
                problems.append("Only in rebuilt: " + name)

        for name in original_names:
            if name not in rebuilt_names:
                continue
            original_info = original.getinfo(name)
            rebuilt_info = rebuilt.getinfo(name)
            if entry_metadata(original_info) != entry_metadata(rebuilt_info):
                problems.append("ZIP metadata differs: " + name)
            original_hash = hashlib.sha256(original.read(name)).hexdigest()
            rebuilt_hash = hashlib.sha256(rebuilt.read(name)).hexdigest()
            if original_hash != rebuilt_hash:
                problems.append("Content differs: " + name)

    if problems:
        print(f"{len(problems)} differences found:")
        for problem in problems:
            print("  " + problem)
        return 1

    print("All non-signing APK entries match!")
    return 0


if __name__ == "__main__":
    sys.exit(main())
