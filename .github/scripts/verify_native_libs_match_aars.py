#!/usr/bin/env python3
"""Verify APK native libraries match their resolved AAR sources."""
import hashlib
import sys
import zipfile
from pathlib import Path


def native_libraries(archive, root):
    libraries = {}
    for name in archive.namelist():
        if not name.startswith(root) or not name.endswith(".so"):
            continue
        parts = name.split("/")
        if len(parts) != 3:
            continue
        key = (parts[1], parts[2])
        libraries[key] = hashlib.sha256(archive.read(name)).hexdigest()
    return libraries


def main():
    if len(sys.argv) != 3:
        print("usage: verify_native_libs_match_aars.py APK AAR_LIST")
        return 2

    apk_path = Path(sys.argv[1])
    aar_list_path = Path(sys.argv[2])

    with zipfile.ZipFile(apk_path) as apk:
        apk_libs = native_libraries(apk, "lib/")

    aar_libs = {}
    for line in aar_list_path.read_text(encoding="utf-8").splitlines():
        value = line.strip()
        if not value:
            continue
        aar_path = Path(value)
        if not aar_path.is_file():
            print("ERROR: AAR not found: " + str(aar_path))
            return 1
        with zipfile.ZipFile(aar_path) as aar:
            for key, digest in native_libraries(aar, "jni/").items():
                aar_libs.setdefault(key, []).append((aar_path.name, digest))

    problems = []
    matched = []
    for key, digest in apk_libs.items():
        sources = aar_libs.get(key, [])
        if not sources:
            problems.append("No AAR source for " + "/".join(key))
            continue
        matching = [name for name, source_digest in sources if source_digest == digest]
        if matching:
            matched.append("/".join(key) + " <- " + matching[0])
        else:
            names = ", ".join(sorted({name for name, _ in sources}))
            problems.append("Content differs from AAR source: " + "/".join(key) + " (" + names + ")")

    for key in aar_libs:
        if key not in apk_libs:
            problems.append("AAR native library not packaged: " + "/".join(key))

    print("APK native libraries: " + str(len(apk_libs)))
    print("AAR native libraries: " + str(len(aar_libs)))
    for item in sorted(matched):
        print("Matched " + item)
    if problems:
        print(str(len(problems)) + " native library source mismatch(es):")
        for problem in sorted(problems):
            print("  " + problem)
        return 1

    print("All packaged native libraries match AAR sources!")
    return 0


if __name__ == "__main__":
    sys.exit(main())
