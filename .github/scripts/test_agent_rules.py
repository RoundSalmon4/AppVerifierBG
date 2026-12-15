#!/usr/bin/env python3
"""Tests for audit_agent_rules.py.

Each case builds a throwaway repository so the audit runs end to end. The
negative cases assert the audit fails and names the intended defect.

Run: python -m unittest discover -s .github/scripts -p "test_*.py"
"""

import json
import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import audit_agent_rules as audit

FIXTURES = Path(__file__).resolve().parent / "fixtures" / "agent_rules"


def gate_rule(gate="gate.py", text="Keep the gate file present."):
    return {"id": "R-TEST-01", "kind": "gate", "text": text, "gate": gate}


def advisory_rule(text="Keep the tone calm.", reason="voice is semantic"):
    return {"id": "R-TEST-02", "kind": "advisory", "text": text, "reason": reason}


class AuditTestBase(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)
        (self.root / "rules").mkdir()
        (self.root / "gate.py").write_text("# gate\n", encoding="utf-8")
        self.write_rules([gate_rule(), advisory_rule()])
        self.write_json(
            self.root / "rules" / "baseline.json",
            {"version": 1, "entries": {}},
        )
        (self.root / ".gitignore").write_text(
            "AGENTS.md\n**/AGENTS.md\n", encoding="utf-8"
        )
        subprocess.run(["git", "init", "-q"], cwd=self.root, check=True)

    def tearDown(self):
        self.tmp.cleanup()

    def write_rules(self, rules):
        self.write_json(
            self.root / "rules" / "agent_rules.json",
            {"version": 1, "rules": rules},
        )

    def write_json(self, path, data):
        path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")

    def write_agents(self, fixture="valid_agents.md", text=None):
        body = text if text is not None else (FIXTURES / fixture).read_text(encoding="utf-8")
        (self.root / "AGENTS.md").write_text(body, encoding="utf-8")

    def run_audit(self, require=False, update=False):
        return audit.audit_repository(self.root, require, update)

    def assert_fails(self, fragment, **kwargs):
        with self.assertRaises(audit.AuditError) as ctx:
            self.run_audit(**kwargs)
        self.assertIn(fragment, str(ctx.exception))
        return str(ctx.exception)


class PositiveCaseTest(AuditTestBase):
    def test_valid_fixture_passes(self):
        self.write_agents()
        notes = self.run_audit(require=True)
        self.assertTrue(any("in sync" in note for note in notes))


class ProseOnlyRuleTest(AuditTestBase):
    def test_stray_bullet_fails(self):
        self.write_agents("stray_bullet.md")
        message = self.assert_fails("outside the rule sections")
        self.assertIn("Never skip the audit", message)

    def test_gate_rule_without_marker_fails(self):
        self.write_agents("missing_gate.md")
        self.assert_fails("outside the rule sections")

    def test_advisory_rule_without_marker_fails(self):
        self.write_agents("missing_advisory.md")
        self.assert_fails("outside the rule sections")


class GateReferenceTest(AuditTestBase):
    def test_missing_gate_file_fails(self):
        self.write_rules([gate_rule(gate="missing_gate.py"), advisory_rule()])
        self.write_agents(text=render([gate_rule(gate="missing_gate.py"), advisory_rule()]))
        self.assert_fails("gate target missing")

    def test_missing_anchor_fails(self):
        rule = gate_rule(gate="gate.py#no_such_anchor")
        self.write_rules([rule, advisory_rule()])
        self.write_agents(text=render([rule, advisory_rule()]))
        self.assert_fails("gate anchor")


class SchemaTest(AuditTestBase):
    def test_duplicate_rule_id_fails(self):
        self.write_rules([gate_rule(), gate_rule(text="A second rule.")])
        self.assert_fails("duplicate id")

    def test_advisory_needs_reason(self):
        self.write_rules([gate_rule(), advisory_rule(reason="short")])
        self.assert_fails("needs a real reason")

    def test_text_drift_fails(self):
        self.write_agents()
        self.write_rules([gate_rule(text="A different wording."), advisory_rule()])
        self.assert_fails("text drifted")


class BaselineTest(AuditTestBase):
    def test_new_stray_fails_even_with_empty_baseline(self):
        self.write_agents("stray_bullet.md")
        self.assert_fails("need a marker or removal")

    def test_grandfathered_stray_passes(self):
        self.write_agents("stray_bullet.md")
        parsed = audit.parse_agents_md((self.root / "AGENTS.md").read_text(encoding="utf-8"))
        entries = {
            audit.rule_hash(text): {"line": line, "text": text}
            for line, text in parsed["strays"]
        }
        self.write_json(
            self.root / "rules" / "baseline.json",
            {"version": 1, "entries": entries},
        )
        self.run_audit()

    def test_stale_baseline_entry_fails(self):
        self.write_agents()
        self.write_json(
            self.root / "rules" / "baseline.json",
            {"version": 1, "entries": {"deadbeef00000000": {"text": "gone"}}},
        )
        self.assert_fails("Shrink the baseline")

    def test_update_baseline_removes_stale_entries(self):
        self.write_agents()
        self.write_json(
            self.root / "rules" / "baseline.json",
            {"version": 1, "entries": {"deadbeef00000000": {"text": "gone"}}},
        )
        self.run_audit(update=True)
        data = json.loads((self.root / "rules" / "baseline.json").read_text(encoding="utf-8"))
        self.assertEqual({}, data["entries"])

    def test_update_baseline_never_adds_entries(self):
        self.write_agents("stray_bullet.md")
        with self.assertRaises(audit.AuditError):
            self.run_audit(update=True)


class LocalOnlyTest(AuditTestBase):
    def test_ignore_rules_required(self):
        (self.root / ".gitignore").write_text("AGENTS.md\n", encoding="utf-8")
        self.assert_fails("Missing: **/AGENTS.md")

    def test_ignore_rules_present(self):
        self.write_agents()
        notes = self.run_audit(require=True)
        self.assertTrue(any("in sync" in note for note in notes))

    def test_nested_agents_path_is_detected(self):
        self.assertEqual(
            ["docs/AGENTS.md", "docs/sub/AGENTS.md"],
            audit.agents_md_paths(["README.md", "docs/AGENTS.md", "docs/sub/AGENTS.md"]),
        )

    def test_remote_tree_is_clean(self):
        with self.assertRaises(audit.AuditError):
            audit.assert_remote_clean(["AGENTS.md", "app/Main.kt"])
        audit.assert_remote_clean(["app/Main.kt", "README.md"])

    def test_remote_check_reports_when_unavailable(self):
        note = audit.check_remote_agents_md(self.root)
        self.assertIn("skipped", note)


class AgentsTrackingTest(AuditTestBase):
    def test_tracked_agents_md_fails(self):
        self.write_agents()
        # Force the add: the ignore rules are expected to block a plain add.
        subprocess.run(["git", "add", "-f", "AGENTS.md"], cwd=self.root, check=True)
        self.assert_fails("AGENTS.md is tracked")

    def test_missing_agents_md_fails_when_required(self):
        self.assert_fails("AGENTS.md is required", require=True)

    def test_missing_agents_md_is_fine_in_ci_mode(self):
        notes = self.run_audit(require=False)
        self.assertTrue(any("structural rules only" in note for note in notes))


def render(rules):
    gate = [
        f"- {r['id']} [gate: {r['gate']}] {r['text']}"
        for r in rules
        if r["kind"] == "gate"
    ]
    adv = [
        f"- {r['id']} [advisory] {r['text']} Reason: {r['reason']}"
        for r in rules
        if r["kind"] == "advisory"
    ]
    return (
        "# Test\n\n## Enforced Rules\n\n"
        + "\n".join(gate)
        + "\n\n## Advisory Rules\n\n"
        + "\n".join(adv)
        + "\n"
    )


if __name__ == "__main__":
    unittest.main()
