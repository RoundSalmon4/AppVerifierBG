#!/usr/bin/env python3
"""Deterministic repository policy checks.

Each rule in rules/agent_rules.json points at one test here. The PolicyTest
cases assert the clean repository passes. The NegativeFixtureTest cases build a
broken tree and assert the same function reports it, so a passing run proves
the gate can fail.

Run: python -m unittest discover -s .github/scripts -p "test_*.py"
"""

import os
import re
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import check_pr_base

REPO_ROOT = Path(__file__).resolve().parents[2]

BINARY_SUFFIXES = {
    ".png",
    ".jpg",
    ".jpeg",
    ".gif",
    ".webp",
    ".apk",
    ".jar",
    ".zip",
    ".keystore",
    ".svg",
    ".ttf",
    ".woff",
    ".woff2",
}

TRANSLATION_DIR_RE = re.compile(r"^values-[a-z]{2}(-r[A-Z]{2})?$")
TEMPORARY_SCRIPT_RE = re.compile(r"^(check|fix|demo|temp)_.*\.(py|sh|ps1|kt)$")
DASH_CHARS = ("\u2014", "\u2013")


def find_java_sources(root: Path) -> list:
    src = root / "app" / "src"
    if not src.is_dir():
        return []
    return sorted(
        str(path.relative_to(root)).replace("\\", "/")
        for path in src.rglob("*.java")
        if "build" not in path.parts
    )


def find_xml_layouts(root: Path) -> list:
    res = root / "app" / "src" / "main" / "res"
    if not res.is_dir():
        return []
    offenders = []
    if (res / "layout").exists():
        offenders.append("res/layout")
    for path in res.rglob("layout*/*.xml"):
        offenders.append(str(path.relative_to(root)).replace("\\", "/"))
    return sorted(offenders)


def find_translation_locales(root: Path) -> list:
    res = root / "app" / "src" / "main" / "res"
    if not res.is_dir():
        return ["missing res directory"]
    return sorted(
        entry.name
        for entry in res.iterdir()
        if entry.is_dir() and TRANSLATION_DIR_RE.match(entry.name)
    )


def find_dash_offenders(root: Path, files: list) -> list:
    offenders = []
    for name in files:
        path = root / name
        if not path.is_file():
            continue
        if path.suffix.lower() in BINARY_SUFFIXES:
            continue
        text = path.read_text(encoding="utf-8", errors="replace")
        if any(dash in text for dash in DASH_CHARS):
            offenders.append(name)
    return sorted(offenders)


def r8_deterministic(root: Path) -> bool:
    properties = root / "gradle.properties"
    if not properties.is_file():
        return False
    return "com.android.tools.r8.deterministic=true" in properties.read_text(
        encoding="utf-8"
    )


def internal_db_target(root: Path) -> str:
    generator = root / ".github" / "scripts" / "generate_internal_db.py"
    if not generator.is_file():
        return ""
    text = generator.read_text(encoding="utf-8")
    match = re.search(r"KOTLIN_SOURCE_FILE\s*=\s*\(?\s*\"([^\"]+)\"", text)
    return match.group(1) if match else ""


def find_temporary_scripts(names: list) -> list:
    return sorted(
        name for name in names if TEMPORARY_SCRIPT_RE.match(Path(name).name)
    )


def git_tracked(root: Path) -> list:
    output = subprocess.run(
        ["git", "ls-files", "-z"],
        cwd=str(root),
        capture_output=True,
        text=True,
        check=True,
    ).stdout
    return [name for name in output.split("\0") if name]


def tracked_text_files(root: Path) -> list:
    return [name for name in git_tracked(root) if Path(name).suffix.lower() not in BINARY_SUFFIXES]


class PolicyTest(unittest.TestCase):
    def test_no_java_sources(self):
        self.assertEqual([], find_java_sources(REPO_ROOT))

    def test_no_xml_layouts(self):
        self.assertEqual([], find_xml_layouts(REPO_ROOT))

    def test_no_translation_locales(self):
        self.assertEqual([], find_translation_locales(REPO_ROOT))

    def test_no_dash_characters(self):
        offenders = find_dash_offenders(REPO_ROOT, tracked_text_files(REPO_ROOT))
        self.assertEqual([], offenders, "em and en dashes are not allowed")

    def test_r8_deterministic_enabled(self):
        self.assertTrue(r8_deterministic(REPO_ROOT))

    def test_internal_db_matches_generator(self):
        target = internal_db_target(REPO_ROOT)
        self.assertTrue(target, "generator must declare KOTLIN_SOURCE_FILE")
        self.assertTrue((REPO_ROOT / target).is_file(), f"missing {target}")

    def test_no_temporary_scripts(self):
        self.assertEqual([], find_temporary_scripts(git_tracked(REPO_ROOT)))

    def test_pr_base_branch_policy(self):
        self.assertTrue(check_pr_base.pr_base_allowed(check_pr_base.EXPECTED))


class NegativeFixtureTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)

    def tearDown(self):
        self.tmp.cleanup()

    def write(self, relative, content=""):
        path = self.root / relative
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content, encoding="utf-8")
        return path

    def test_java_source_is_reported(self):
        self.write("app/src/main/kotlin/com/example/Legacy.java", "class Legacy {}")
        self.assertEqual(
            ["app/src/main/kotlin/com/example/Legacy.java"],
            find_java_sources(self.root),
        )

    def test_xml_layout_is_reported(self):
        self.write("app/src/main/res/layout/activity_main.xml", "<LinearLayout/>")
        self.assertIn("app/src/main/res/layout/activity_main.xml", find_xml_layouts(self.root))

    def test_translation_locale_is_reported(self):
        self.write("app/src/main/res/values-de/strings.xml", "<resources/>")
        self.assertEqual(["values-de"], find_translation_locales(self.root))

    def test_dash_character_is_reported(self):
        self.write("docs/note.md", "broken \u2014 dash\n")
        self.assertEqual(
            ["docs/note.md"],
            find_dash_offenders(self.root, ["docs/note.md"]),
        )

    def test_missing_r8_flag_is_reported(self):
        self.write("gradle.properties", "org.gradle.parallel=true\n")
        self.assertFalse(r8_deterministic(self.root))

    def test_generator_target_drift_is_reported(self):
        self.write(
            ".github/scripts/generate_internal_db.py",
            'KOTLIN_SOURCE_FILE = (\n    "app/src/main/kotlin/Somewhere.kt"\n)\n',
        )
        target = internal_db_target(self.root)
        self.assertEqual("app/src/main/kotlin/Somewhere.kt", target)
        self.assertFalse((self.root / target).is_file())

    def test_temporary_script_is_reported(self):
        names = ["check_apk_cert.py", "app/src/main/Main.kt"]
        self.assertEqual(["check_apk_cert.py"], find_temporary_scripts(names))

    def test_wrong_pr_base_is_reported(self):
        self.assertFalse(check_pr_base.pr_base_allowed("main"))


if __name__ == "__main__":
    unittest.main()
