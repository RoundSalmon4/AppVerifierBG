#!/usr/bin/env python3
"""Check that packaged native libraries keep their ELF symbol tables."""
import sys
import zipfile

TARGET_LIBRARY = "libdatastore_shared_counter.so"


def main():
    apk_path = sys.argv[1]
    missing_symbols = []
    found_target = False

    with zipfile.ZipFile(apk_path) as apk:
        for name in apk.namelist():
            if not name.startswith("lib/") or not name.endswith(".so"):
                continue
            data = apk.read(name)
            if not data.startswith(b"\x7fELF"):
                continue
            if name.endswith("/" + TARGET_LIBRARY):
                found_target = True
            if b".symtab" not in data:
                missing_symbols.append(name)

    if not found_target:
        print("ERROR: " + TARGET_LIBRARY + " was not found in the APK")
        return 1

    if missing_symbols:
        print(f"{len(missing_symbols)} native libraries are stripped:")
        for name in missing_symbols:
            print("  " + name)
        return 1

    print("All packaged native libraries retain symbol tables!")
    return 0


if __name__ == "__main__":
    sys.exit(main())
