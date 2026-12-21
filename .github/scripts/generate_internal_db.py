#!/usr/bin/env python3
"""Generate InternalVerificationInfoDatabase.kt from privacyguides/verified-apps data.yml."""

import argparse
import json
import os
import re
import sys
import codecs

import yaml

KOTLIN_SOURCE_FILE = (
    "app/src/main/kotlin/dev/soupslurpr/appverifier/InternalVerificationInfoDatabase.kt"
)
UPSTREAM_SEEN_FILE = "app/upstream_seen.json"

SOURCE_MAP = {
    "Accrescent": "ACCRESCENT",
    "Google Play": "GOOGLE_PLAY_STORE",
    "F-Droid": "FDROID",
    "F-Droid (Custom)": "FDROID",
    "F-Droid (IzzyOnDroid)": "FDROID_IZZYONDROID",
    "GitHub": "GITHUB",
    "Codeberg": "CODEBERG",
    "GitLab": "GITLAB",
    "App's F-Droid Repo": "APP_FDROID_REPO",
    "App's Website": "WEBSITE",
    "Google Pixel OS": "GOOGLE_PIXEL_OS",
    "Direct APK Link": "DIRECT_APK_LINK",
    "AppVerifier": "APPVERIFIER",
    "HTTPS Verified Domain": "VERIFIED_DOMAIN_HTTPS",
    "DNS Verified Domain": "VERIFIED_DOMAIN_DNS",
}


def source_name_to_enum(name):
    result = name.strip().upper()
    result = re.sub(r"[^A-Z0-9]", "_", result)
    result = re.sub(r"_+", "_", result)
    result = result.strip("_")
    if not result or result[0].isdigit():
        result = "SOURCE_" + result
    return result


def build_display_name_map(header_text):
    mapping = {}
    for match in re.finditer(r'^\s+(\w+)\(("[^"]*")\)', header_text, re.MULTILINE):
        display_name = match.group(2).strip('"')
        mapping[display_name] = match.group(1)
    return mapping


def kotlin_string_escape(s):
    s = s.replace("\\", "\\\\")
    s = s.replace("$", "\\$")
    s = s.replace('"', '\\"')
    s = s.replace("\n", "\\n")
    s = s.replace("\r", "\\r")
    s = s.replace("\t", "\\t")
    return s


PACKAGE_RE = re.compile(r"^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+$")
FINGERPRINT_RE = re.compile(r"^[0-9A-Fa-f]{2}(:[0-9A-Fa-f]{2})*$")
MIN_KEPT_SHARE = 0.9


def validate_package(name):
    return isinstance(name, str) and PACKAGE_RE.match(name) is not None


def validate_fingerprint(fingerprint):
    return isinstance(fingerprint, str) and FINGERPRINT_RE.match(fingerprint) is not None


def validate_source_name(name):
    return (
        isinstance(name, str)
        and bool(name.strip())
        and "\n" not in name
        and "\r" not in name
    )


def check_input(privacyguides_data):
    errors = []
    for app in privacyguides_data or []:
        package = app.get("package", "")
        if not validate_package(package):
            errors.append(f"invalid package name: {package!r}")
        for sig in app.get("signature", []) or []:
            sources = sig.get("sources") or [{"name": sig.get("source", "")}]
            for source in sources:
                name = source.get("name", "")
                if not validate_source_name(name):
                    errors.append(f"invalid source name for {package!r}: {name!r}")
            for fingerprint in str(sig.get("fingerprint", "") or "").splitlines():
                fingerprint = fingerprint.strip()
                if fingerprint and not validate_fingerprint(fingerprint):
                    errors.append(f"invalid fingerprint for {package!r}: {fingerprint!r}")
    if errors:
        raise ValueError("database validation failed:\n  " + "\n  ".join(errors[:20]))


def check_shrink(existing_count, new_count):
    if existing_count == 0:
        return
    minimum = max(1, int(existing_count * MIN_KEPT_SHARE))
    if new_count < minimum:
        raise ValueError(
            f"database would shrink from {existing_count} to {new_count} packages, "
            f"below the minimum of {minimum}"
        )


def find_unknown_sources(privacyguides_data):
    unknown = set()
    for app in privacyguides_data:
        for sig in app.get("signature", []):
            sources = sig.get("sources", [])
            if sources:
                for s in sources:
                    name = s.get("name", "").strip()
                    if name and name not in SOURCE_MAP:
                        unknown.add(name)
            else:
                name = sig.get("source", "").strip()
                if name and name not in SOURCE_MAP:
                    unknown.add(name)
    return sorted(unknown)


def insert_source_enum_values(header, new_enum_names):
    enum_match = re.search(
        r"^(enum class Source\(.*?\)\s*\{)(.*?)(\})",
        header,
        re.MULTILINE | re.DOTALL,
    )
    if not enum_match:
        print("  warning: could not find Source enum in header", file=sys.stderr)
        return header, {}

    existing_enum_text = enum_match.group(2)
    existing_display_map = build_display_name_map(header)

    additions = {}
    for name in new_enum_names:
        if name in existing_display_map:
            additions[name] = existing_display_map[name]
            continue
        enum_val = source_name_to_enum(name)
        unique_val = enum_val
        suffix = 1
        while unique_val in existing_enum_text or unique_val in additions:
            unique_val = f"{enum_val}_{suffix}"
            suffix += 1
        additions[name] = unique_val

    if not additions:
        return header, {}

    new_entries = []
    for name in sorted(additions.keys()):
        if additions[name] in existing_enum_text:
            continue
        new_entries.append(f"    {additions[name]}(\"{kotlin_string_escape(name)}\")")

    if new_entries:
        existing_clean = existing_enum_text.rstrip().rstrip(",")
        new_enum_lines = existing_clean + ",\n" + ",\n".join(new_entries) + ",\n"
        header = header[: enum_match.start(2)] + new_enum_lines + header[enum_match.end(2) :]
    return header, additions


def privacyguides_to_source(name, extra_map=None):
    name = name.strip()
    if name in SOURCE_MAP:
        return "Source." + SOURCE_MAP[name]
    if extra_map and name in extra_map:
        return "Source." + extra_map[name]
    return None


def load_yaml_file(path):
    with open(path, encoding="utf-8") as f:
        return yaml.safe_load(f)


def load_upstream_seen(path):
    try:
        with open(path, encoding="utf-8") as f:
            data = json.load(f)
    except (FileNotFoundError, json.JSONDecodeError):
        return set()
    if isinstance(data, dict):
        data = data.get("packages", [])
    if not isinstance(data, list):
        return set()
    return {p for p in data if isinstance(p, str) and p}


def write_upstream_seen(path, packages):
    text = json.dumps(sorted(packages), indent=2) + "\n"
    try:
        with open(path, encoding="utf-8") as f:
            if f.read() == text:
                return
    except FileNotFoundError:
        pass
    directory = os.path.dirname(path)
    if directory:
        os.makedirs(directory, exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write(text)


def extract_balanced(text, start):
    depth = 1
    i = start
    while i < len(text):
        c = text[i]
        if c == "(":
            depth += 1
        elif c == ")":
            depth -= 1
            if depth == 0:
                return i + 1
        elif c in "'\"`":
            delim = c
            i += 1
            while i < len(text):
                if text[i] == "\\":
                    i += 2
                    continue
                if text[i] == delim:
                    break
                i += 1
        i += 1
    return len(text)


def parse_entries(kotlin_text):
    marker = "val internalVerificationInfoDatabase"
    marker_pos = kotlin_text.find(marker)
    if marker_pos == -1:
        return {}, kotlin_text, ""

    pf_marker = "\nprivate fun __db_c"
    pf_pos = kotlin_text.find(pf_marker)
    true_prefix_end = pf_pos if pf_pos != -1 and pf_pos < marker_pos else marker_pos
    prefix = kotlin_text[:true_prefix_end]

    map_marker = "val internalVerificationInfoDatabaseMap"
    map_pos = kotlin_text.find(map_marker)
    footer = kotlin_text[map_pos:] if map_pos != -1 else ""

    entries = {}
    search_pos = 0
    while True:
        pos = kotlin_text.find(
            "setOf(\n    InternalDatabaseVerificationInfo(", search_pos
        )
        if pos == -1:
            break
        content_start = pos + 6
        block_end = extract_balanced(kotlin_text, content_start)
        body = kotlin_text[content_start:block_end]

        idx = 0
        entry_marker = "InternalDatabaseVerificationInfo("
        while idx < len(body):
            entry_start = body.find(entry_marker, idx)
            if entry_start == -1:
                break
            cs2 = entry_start + len(entry_marker)
            entry_end = extract_balanced(body, cs2)
            if entry_end <= cs2:
                break
            line_start = body.rfind("\n", 0, entry_start)
            line_start = 0 if line_start == -1 else line_start + 1
            entry_text = body[line_start:entry_end]
            pkg = extract_package_name(entry_text)
            if pkg:
                entries[pkg] = entry_text
            idx = entry_end
        search_pos = block_end

    return entries, prefix, footer


def extract_package_name(text):
    m = re.search(r'(?<=")[^"]+(?=")', text)
    return m.group(0) if m else None


S4 = "    "
S8 = "        "
S12 = "            "
S16 = "                "
S20 = "                    "


def format_entry(package, signatures, extra_map=None):
    fp_to_sources = {}
    fp_to_issues = {}

    for sig in signatures:
        raw_fingerprint = sig.get("fingerprint", "").strip()
        if not raw_fingerprint:
            continue

        sources = sig.get("sources", [])
        if sources:
            source_entries = sources
        else:
            source_entries = [{"name": sig.get("source", "").strip()}]
        source_names = [s.get("name", "").strip() for s in source_entries]
        issues = {
            s.get("issue", "").strip()
            for s in source_entries
            if s.get("issue", "").strip()
        }

        for raw_name in source_names:
            source = privacyguides_to_source(raw_name, extra_map)
            if source is None:
                continue
            for fingerprint in raw_fingerprint.splitlines():
                fingerprint = fingerprint.strip()
                if not fingerprint:
                    continue
                if fingerprint not in fp_to_sources:
                    fp_to_sources[fingerprint] = set()
                fp_to_sources[fingerprint].add(source)
                if issues:
                    fp_to_issues.setdefault(fingerprint, set()).update(issues)

    if not fp_to_sources:
        return None, set()

    source_set_to_fps = {}
    for fingerprint, sources in fp_to_sources.items():
        key = frozenset(sources)
        if key not in source_set_to_fps:
            source_set_to_fps[key] = []
        source_set_to_fps[key].append(fingerprint)

    hashes_blocks = []
    for source_set, fingerprints in sorted(
        source_set_to_fps.items(), key=lambda x: sorted(x[1])[0]
    ):
        sorted_sources = sorted(source_set)
        sorted_fps = sorted(fingerprints)
        source_lines = ",\n".join(f"{S20}{s}" for s in sorted_sources)
        fp_lines = ",\n".join(f'{S20}"{kotlin_string_escape(fp.upper())}"' for fp in sorted_fps)
        block_issues = sorted({
            issue for fp in sorted_fps for issue in fp_to_issues.get(fp, set())
        })
        issue_lines = ",\n".join(
            f'{S20}"{kotlin_string_escape(issue)}"' for issue in block_issues
        )

        hashes_blocks.append(
            f"""{S12}Hashes(
{S16}listOf(
{source_lines}
{S16}),
{S16}listOf(
{fp_lines}
{S16}),
{S16}false,
{S16}issues = listOf(
{issue_lines}
{S16})
{S12})"""
        )

    if len(fp_to_sources) > 1:
        all_sources: set[str] = set()
        for sources in fp_to_sources.values():
            all_sources.update(sources)
        sorted_sources = sorted(all_sources)
        sorted_all_fps = sorted(fp_to_sources.keys())

        source_lines = ",\n".join(f"{S20}{s}" for s in sorted_sources)
        fp_lines = ",\n".join(f'{S20}"{kotlin_string_escape(fp.upper())}"' for fp in sorted_all_fps)
        block_issues = sorted({
            issue for fp in sorted_all_fps for issue in fp_to_issues.get(fp, set())
        })
        issue_lines = ",\n".join(
            f'{S20}"{kotlin_string_escape(issue)}"' for issue in block_issues
        )

        hashes_blocks.append(
            f"""{S12}Hashes(
{S16}listOf(
{source_lines}
{S16}),
{S16}listOf(
{fp_lines}
{S16}),
{S16}false,
{S16}issues = listOf(
{issue_lines}
{S16})
{S12})"""
        )

    joined = ",\n".join(hashes_blocks)

    return (
        f"{S4}InternalDatabaseVerificationInfo(\n"
        f'{S8}"{kotlin_string_escape(package)}",\n'
        f"{S8}listOf(\n"
        f"{joined}\n"
        f"{S8})\n"
        f"{S4})",
        set(fp_to_sources.keys()),
    )


def extract_hashes_blocks(entry_text):
    blocks = []
    idx = 0
    marker = f"{S12}Hashes("
    while True:
        pos = entry_text.find(marker, idx)
        if pos == -1:
            break
        content_start = pos + len(marker)
        block_end = extract_balanced(entry_text, content_start)
        blocks.append(entry_text[pos:block_end])
        idx = block_end
    return blocks


def fingerprint_from_hashes(hashes_text):
    m = re.search(r'listOf\(\s*\n\s*"([A-F0-9:]+)"', hashes_text)
    return m.group(1) if m else None


def insert_preserved_hashes(new_entry_text, preserved_blocks):
    closing = f"\n{S8})"
    pos = new_entry_text.rfind(closing)
    if pos == -1:
        return new_entry_text
    preserved_text = ",\n".join(preserved_blocks)
    return new_entry_text[:pos] + ",\n" + preserved_text + new_entry_text[pos:]


# Split into chunks of 200 entries to keep each <clinit> method
# well under the JVM 64KB bytecode limit.
_CHUNK_SIZE = 200

_PRESERVED_DECL = "val internalVerificationInfoDatabasePreservedPackages"


def render_preserved_packages(packages):
    if not packages:
        return f"{_PRESERVED_DECL}: Set<String> = emptySet()"
    lines = [f"{_PRESERVED_DECL}: Set<String> = setOf("]
    for package in sorted(packages):
        lines.append(f'    "{kotlin_string_escape(package)}",')
    lines.append(")")
    return "\n".join(lines)


def replace_preserved_declaration(footer, packages):
    marker_pos = footer.find(_PRESERVED_DECL)
    if marker_pos != -1:
        footer = footer[:marker_pos]
    return footer.rstrip() + "\n\n" + render_preserved_packages(packages)


def generate_kotlin(
    existing_entries,
    privacyguides_data,
    prefix,
    footer,
    extra_map=None,
    ever_upstream=None,
):
    updated = {}
    preserved_packages = set()

    pg_packages = set()
    for app in privacyguides_data:
        pkg = app.get("package", "")
        if pkg:
            pg_packages.add(pkg)

    for app in privacyguides_data:
        pkg = app.get("package", "")
        signatures = app.get("signature", [])
        if not pkg or not signatures:
            continue
        new_entry, new_fps = format_entry(pkg, signatures, extra_map)
        if new_entry is None:
            continue

        preserved = []
        seen_fps = set()

        if pkg in existing_entries:
            old_blocks = extract_hashes_blocks(existing_entries[pkg])
            for b in old_blocks:
                fp = fingerprint_from_hashes(b)
                if fp and fp not in new_fps and fp not in seen_fps:
                    preserved.append(b)
                    seen_fps.add(fp)

        if preserved:
            new_entry = insert_preserved_hashes(new_entry, preserved)
        updated[pkg] = new_entry

    for pkg, entry in existing_entries.items():
        if pkg in pg_packages and pkg in updated:
            continue
        if ever_upstream is not None and pkg not in ever_upstream:
            # Provenance: keep only entries upstream listed at some point.
            continue
        updated[pkg] = entry
        if pkg not in pg_packages:
            preserved_packages.add(pkg)

    sorted_entries = sorted(updated.items(), key=lambda x: x[0].lower())

    chunks = [
        sorted_entries[i : i + _CHUNK_SIZE]
        for i in range(0, len(sorted_entries), _CHUNK_SIZE)
    ]

    lines = [prefix.rstrip()]
    lines.append("")
    for ci, chunk in enumerate(chunks):
        lines.append(
            f"private fun __db_c{ci}(): Set<InternalDatabaseVerificationInfo> ="
        )
        lines.append("    setOf(")
        for _, entry in chunk:
            lines.append(entry.rstrip() + ",")
        lines.append("    )")
        lines.append("")

    chunk_refs = " + ".join(f"__db_c{i}()" for i in range(len(chunks)))
    lines.append(
        "val internalVerificationInfoDatabase =\n"
        f"    {chunk_refs}"
    )
    lines.append("")
    lines.append(replace_preserved_declaration(footer, preserved_packages))
    return "\n".join(lines), preserved_packages


SUPPORTED_SCHEMA_VERSIONS = {2, 3, 4}


def check_schema(raw):
    schema = raw.get("schema") if isinstance(raw, dict) else None
    if schema is not None and schema not in SUPPORTED_SCHEMA_VERSIONS:
        print(
            f"  warning: unexpected schema version {schema}, "
            f"expected one of {sorted(SUPPORTED_SCHEMA_VERSIONS)}",
            file=sys.stderr,
        )


def main():
    parser = argparse.ArgumentParser(
        description="Sync InternalVerificationInfoDatabase.kt from privacyguides/verified-apps."
    )
    parser.add_argument(
        "--data-yml",
        metavar="PATH",
        required=True,
        help="Path to attestation-verified privacyguides/verified-apps data.yml",
    )
    args = parser.parse_args()

    privacyguides_data = load_yaml_file(args.data_yml)

    check_schema(privacyguides_data)
    if isinstance(privacyguides_data, dict):
        privacyguides_data = privacyguides_data.get("packages", [])
    check_input(privacyguides_data)

    upstream_packages = {
        app.get("package", "") for app in privacyguides_data if app.get("package")
    }
    ever_upstream = load_upstream_seen(UPSTREAM_SEEN_FILE) | upstream_packages
    write_upstream_seen(UPSTREAM_SEEN_FILE, ever_upstream)

    with open(KOTLIN_SOURCE_FILE, "rb") as f:
        raw = f.read()
    bom = raw[:4]
    if bom.startswith(codecs.BOM_UTF16_LE):
        encoding = "utf-16-le"
    elif bom.startswith(codecs.BOM_UTF16_BE):
        encoding = "utf-16-be"
    else:
        encoding = "utf-8"
    kotlin_text = raw.decode(encoding).lstrip("\ufeff")

    existing_entries, prefix, footer = parse_entries(kotlin_text)

    unknown = find_unknown_sources(privacyguides_data)
    if unknown:
        prefix, extra_map = insert_source_enum_values(prefix, unknown)
        if extra_map:
            SOURCE_MAP.update(extra_map)
    else:
        extra_map = None

    existing_enum_vals = set(re.findall(r'^\s+(\w+)\(', prefix, re.MULTILINE))
    missing_enum_vals = [
        (name, enum_val) for name, enum_val in SOURCE_MAP.items()
        if enum_val not in existing_enum_vals
    ]
    if missing_enum_vals:
        body = ""
        for name, enum_val in missing_enum_vals:
                body += f"    {enum_val}(\"{kotlin_string_escape(name)}\"),\n"
        enum_match = re.search(
            r"^(enum class Source\(.*?\)\s*\{)(.*?)(\})",
            prefix, re.MULTILINE | re.DOTALL,
        )
        if enum_match:
            existing_body = enum_match.group(2).rstrip().rstrip(",")
            new_body = existing_body + ",\n" + body
            prefix = prefix[:enum_match.start(2)] + new_body + prefix[enum_match.end(2):]

    new_kotlin, preserved_packages = generate_kotlin(
        existing_entries, privacyguides_data, prefix, footer, extra_map,
        ever_upstream=ever_upstream,
    )
    new_entries, _, _ = parse_entries(new_kotlin)
    check_shrink(len(existing_entries), len(new_entries))

    if preserved_packages:
        print(
            f"  preserved {len(preserved_packages)} entries absent upstream "
            f"but seen before: {', '.join(sorted(preserved_packages))}"
        )

    with open(KOTLIN_SOURCE_FILE, "w", encoding="utf-8", newline="") as f:
        f.write(new_kotlin)


if __name__ == "__main__":
    main()
