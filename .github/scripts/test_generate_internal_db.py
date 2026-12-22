#!/usr/bin/env python3
"""Unit tests for generate_internal_db.py.

Run with: python -m unittest discover -s .github/scripts -p "test_*.py"
Requires only PyYAML, already listed in .github/scripts/requirements.txt.
"""

import os
import re
import sys
import unittest
from contextlib import redirect_stderr
from io import StringIO

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import generate_internal_db as g

SOURCE_ENUM_HEADER = (
    "enum class Source(\n"
    "    val displayName: String,\n"
    ") {\n"
    '    GOOGLE_PLAY_STORE("Google Play"),\n'
    "}\n"
)


class SourceHelpersTest(unittest.TestCase):
    def test_source_name_to_enum_maps_words(self):
        self.assertEqual(g.source_name_to_enum("Google Play"), "GOOGLE_PLAY")
        self.assertEqual(
            g.source_name_to_enum("F-Droid (IzzyOnDroid)"), "F_DROID_IZZYONDROID"
        )

    def test_source_name_to_enum_handles_digit_prefix(self):
        self.assertEqual(g.source_name_to_enum("123 Store"), "SOURCE_123_STORE")

    def test_privacyguides_to_source_known(self):
        self.assertEqual(
            g.privacyguides_to_source("Google Play"), "Source.GOOGLE_PLAY_STORE"
        )
        self.assertEqual(g.privacyguides_to_source("F-Droid"), "Source.FDROID")

    def test_privacyguides_to_source_extra_map_and_unknown(self):
        extra = {"Custom Store": "CUSTOM_STORE"}
        self.assertEqual(
            g.privacyguides_to_source("Custom Store", extra), "Source.CUSTOM_STORE"
        )
        self.assertIsNone(g.privacyguides_to_source("Custom Store"))
        # Known sources in SOURCE_MAP win over the extra map.
        self.assertEqual(
            g.privacyguides_to_source("Google Play", extra), "Source.GOOGLE_PLAY_STORE"
        )

    def test_kotlin_string_escape(self):
        self.assertEqual(
            g.kotlin_string_escape('a"b$c\\d\ne\tf'),
            'a\\"b\\$c\\\\d\\ne\\tf',
        )

    def test_build_display_name_map(self):
        mapping = g.build_display_name_map(SOURCE_ENUM_HEADER)
        self.assertEqual(mapping, {"Google Play": "GOOGLE_PLAY_STORE"})


class UnknownSourcesTest(unittest.TestCase):
    def test_find_unknown_sources_returns_sorted_names(self):
        data = [
            {
                "package": "com.example.app",
                "signature": [
                    {
                        "fingerprint": "AA:BB",
                        "sources": [
                            {"name": "Google Play"},
                            {"name": "Some New Store"},
                        ],
                    }
                ],
            }
        ]
        self.assertEqual(g.find_unknown_sources(data), ["Some New Store"])

    def test_find_unknown_sources_fallback_source_key(self):
        data = [
            {
                "package": "com.example.app",
                "signature": [{"fingerprint": "AA:BB", "source": "Mystery Store"}],
            }
        ]
        self.assertEqual(g.find_unknown_sources(data), ["Mystery Store"])

    def test_insert_source_enum_values_adds_new_entries(self):
        header, additions = g.insert_source_enum_values(SOURCE_ENUM_HEADER, ["Some New Store"])
        self.assertEqual(additions, {"Some New Store": "SOME_NEW_STORE"})
        self.assertIn('SOME_NEW_STORE("Some New Store")', header)

    def test_insert_source_enum_values_keeps_known(self):
        _, additions = g.insert_source_enum_values(SOURCE_ENUM_HEADER, ["Google Play"])
        self.assertEqual(additions, {"Google Play": "GOOGLE_PLAY_STORE"})


class ParsingHelpersTest(unittest.TestCase):
    def test_extract_balanced(self):
        # start is the position just after the opening paren.
        self.assertEqual(g.extract_balanced("a(b(c)d)e", 2), 8)
        self.assertEqual(g.extract_balanced("abc", 0), 3)

    def test_extract_package_name(self):
        text = (
            "   listOf(\n"
            '    InternalDatabaseVerificationInfo(\n'
            '        "com.example.app",\n'
            "    )\n"
        )
        self.assertEqual(g.extract_package_name(text), "com.example.app")

    def test_check_schema_supported_silent(self):
        out = StringIO()
        with redirect_stderr(out):
            g.check_schema({"schema": 2})
            g.check_schema({"schema": 4})
        self.assertEqual(out.getvalue(), "")

    def test_check_schema_warns_on_unknown(self):
        out = StringIO()
        with redirect_stderr(out):
            g.check_schema({"schema": 9})
        self.assertIn("unexpected schema version 9", out.getvalue())


class FormatEntryTest(unittest.TestCase):
    def test_format_entry_generates_kotlin_block(self):
        signatures = [
            {"fingerprint": "AA:BB:CC", "sources": [{"name": "Google Play"}]}
        ]
        entry, fps = g.format_entry("com.example.app", signatures)
        self.assertEqual(fps, {"AA:BB:CC"})
        self.assertIn('"com.example.app"', entry)
        self.assertIn("Source.GOOGLE_PLAY_STORE", entry)
        self.assertIn('"AA:BB:CC"', entry)
        self.assertIn("false", entry)

    def test_format_entry_falls_back_to_source_key(self):
        signatures = [{"fingerprint": "DD:EE:FF", "source": "F-Droid"}]
        entry, fps = g.format_entry("com.example.app", signatures)
        self.assertEqual(fps, {"DD:EE:FF"})
        self.assertIn("Source.FDROID", entry)
        self.assertNotIn("Source.GOOGLE_PLAY_STORE", entry)

    def test_format_entry_skips_unknown_sources(self):
        signatures = [{"fingerprint": "AA:BB", "sources": [{"name": "Not Mapped"}]}]
        entry, fps = g.format_entry("com.example.app", signatures)
        self.assertIsNone(entry)
        self.assertEqual(fps, set())

    def test_format_entry_includes_issue_references(self):
        signatures = [
            {
                "fingerprint": "AA:BB:CC",
                "sources": [
                    {"name": "Google Play", "issue": "GH-198"},
                    {"name": "F-Droid", "issue": "CB-467"},
                ],
            }
        ]
        entry, fps = g.format_entry("com.example.app", signatures)
        self.assertEqual(fps, {"AA:BB:CC"})
        self.assertIn('"GH-198"', entry)
        self.assertIn('"CB-467"', entry)


class GenerateAndParseRoundTripTest(unittest.TestCase):
    DATA = [
        {
            "package": "com.alpha.app",
            "signature": [{"fingerprint": "AA:11", "sources": [{"name": "Google Play"}]}],
        },
        {
            "package": "com.beta.app",
            "signature": [{"fingerprint": "BB:22", "source": "F-Droid"}],
        },
    ]
    FOOTER = (
        "val internalVerificationInfoDatabaseMap:\n"
        "    Map<String, InternalDatabaseVerificationInfo> = emptyMap()\n"
    )

    def test_generate_kotlin_roundtrip_via_parse_entries(self):
        kotlin = g.generate_kotlin({}, self.DATA, "// db header", self.FOOTER)
        self.assertIn('"com.alpha.app"', kotlin)
        self.assertIn('"com.beta.app"', kotlin)
        self.assertIn("private fun __db_c0", kotlin)
        self.assertIn("__db_c0()", kotlin)

        entries, prefix, footer = g.parse_entries(kotlin)
        self.assertEqual(
            set(entries.keys()), {"com.alpha.app", "com.beta.app"}
        )
        self.assertIn("// db header", prefix)
        self.assertIn("internalVerificationInfoDatabaseMap", footer)

    def test_generate_kotlin_drops_existing_entry_when_missing_upstream(self):
        existing = {
            "com.gamma.app": (
                "    InternalDatabaseVerificationInfo(\n"
                '        "com.gamma.app",\n'
                "        listOf(\n"
                "            Hashes(\n"
                "                listOf(\n"
                "                    Source.APPVERIFIER\n"
                "                ),\n"
                "                listOf(\n"
                '                    "99:88"\n'
                "                ),\n"
                "                false\n"
                "            )\n"
                "        )\n"
                "    )"
            )
        }
        kotlin = g.generate_kotlin(existing, self.DATA, "// header", self.FOOTER)
        self.assertNotIn('"com.gamma.app"', kotlin)
        entries, _, _ = g.parse_entries(kotlin)
        self.assertNotIn("com.gamma.app", entries)
        self.assertEqual(set(entries.keys()), {"com.alpha.app", "com.beta.app"})

    def test_generate_kotlin_drops_old_hash_blocks_for_listed_package(self):
        existing = {
            "com.alpha.app": (
                "    InternalDatabaseVerificationInfo(\n"
                '        "com.alpha.app",\n'
                "        listOf(\n"
                "            Hashes(\n"
                "                listOf(\n"
                "                    Source.GOOGLE_PLAY_STORE\n"
                "                ),\n"
                "                listOf(\n"
                '                    "AA:11"\n'
                "                ),\n"
                "                false\n"
                "            ),\n"
                "            Hashes(\n"
                "                listOf(\n"
                "                    Source.FDROID\n"
                "                ),\n"
                "                listOf(\n"
                '                    "99:88"\n'
                "                ),\n"
                "                false\n"
                "            )\n"
                "        )\n"
                "    )"
            )
        }
        kotlin = g.generate_kotlin(existing, self.DATA, "// header", self.FOOTER)
        entries, _, _ = g.parse_entries(kotlin)
        entry = entries["com.alpha.app"]
        self.assertIn('"AA:11"', entry)
        self.assertNotIn('"99:88"', entry)
        self.assertEqual(entry.count("Hashes("), 1)


class ValidationTest(unittest.TestCase):
    def test_validate_package(self):
        self.assertTrue(g.validate_package("com.example.app"))
        self.assertTrue(g.validate_package("org.privacy_guides.app2"))
        self.assertFalse(g.validate_package(""))
        self.assertFalse(g.validate_package("example"))
        self.assertFalse(g.validate_package("com..app"))
        self.assertFalse(g.validate_package("com.example.app; DROP"))

    def test_validate_fingerprint(self):
        self.assertTrue(g.validate_fingerprint("AA:BB:CC"))
        self.assertTrue(g.validate_fingerprint("aa:bb:cc:dd"))
        self.assertFalse(g.validate_fingerprint(""))
        self.assertFalse(g.validate_fingerprint("AA:BB:ZZ"))
        self.assertFalse(g.validate_fingerprint("AA:BB:"))
        self.assertFalse(g.validate_fingerprint("AABBCC"))

    def test_validate_source_name(self):
        self.assertTrue(g.validate_source_name("Google Play"))
        self.assertFalse(g.validate_source_name(""))
        self.assertFalse(g.validate_source_name("Bad\nName"))

    def test_check_input_accepts_valid_data(self):
        g.check_input([
            {
                "package": "com.example.app",
                "signature": [{"fingerprint": "AA:BB", "source": "Google Play"}],
            }
        ])

    def test_check_input_rejects_invalid_package(self):
        with self.assertRaises(ValueError):
            g.check_input([
                {
                    "package": "not a package",
                    "signature": [{"fingerprint": "AA:BB", "source": "Google Play"}],
                }
            ])

    def test_check_input_rejects_invalid_fingerprint(self):
        with self.assertRaises(ValueError):
            g.check_input([
                {
                    "package": "com.example.app",
                    "signature": [{"fingerprint": "GG:HH", "source": "Google Play"}],
                }
            ])

    def test_check_shrink_allows_small_loss(self):
        g.check_shrink(100, 95)
        g.check_shrink(100, 100)
        g.check_shrink(0, 0)

    def test_check_shrink_rejects_large_loss(self):
        with self.assertRaises(ValueError):
            g.check_shrink(100, 50)


if __name__ == "__main__":
    unittest.main()