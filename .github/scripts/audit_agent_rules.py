#!/usr/bin/env python3
"""Audit the agent rule contract.

Every behavioural rule must be machine readable. The canonical list lives in
rules/agent_rules.json and is rendered into AGENTS.md. Each rule carries either
a [gate: path#anchor] marker or an [advisory] marker.

The audit fails when:
  * a rule has neither marker,
  * a gate path or anchor does not exist,
  * AGENTS.md contains a list item outside the rule sections,
  * AGENTS.md and rules/agent_rules.json disagree,
  * rules/baseline.json would need to grow.

Run: python .github/scripts/audit_agent_rules.py
Render AGENTS.md sections from the canonical file: add --render
"""

from __future__ import annotations

import argparse
import hashlib
import json
import re
import subprocess
import sys
from pathlib import Path

RULE_ID_RE = re.compile(r"^R-[A-Z0-9]+-\d+$")
GATE_RE = re.compile(r"^- (R-[A-Z0-9]+-\d+) \[gate: ([^\]]+)\] (.+)$")
ADVISORY_RE = re.compile(
    r"^- (R-[A-Z0-9]+-\d+) \[advisory\] (.+?)\s+Reason:\s+(.+)$"
)
LIST_ITEM_RE = re.compile(r"^\s*(?:[-*+]|\d+[.)])\s+(.+)$")
HEADING_RE = re.compile(r"^(#{1,6})\s+(.+?)\s*$")

ENFORCED_SECTION = "Enforced Rules"
ADVISORY_SECTION = "Advisory Rules"
RULE_SECTIONS = (ENFORCED_SECTION, ADVISORY_SECTION)

AGENTS_IGNORE_PATTERNS = ("AGENTS.md", "**/AGENTS.md")
AGENTS_PATH_RE = re.compile(r"(^|/)AGENTS\.md$")

FORBIDDEN_DASHES = ("\u2014", "\u2013")


class AuditError(RuntimeError):
    pass


def repo_root() -> Path:
    return Path(__file__).resolve().parents[2]


def rules_path(root: Path) -> Path:
    return root / "rules" / "agent_rules.json"


def baseline_path(root: Path) -> Path:
    return root / "rules" / "baseline.json"


def agents_path(root: Path) -> Path:
    return root / "AGENTS.md"


def normalize(text: str) -> str:
    return " ".join(text.split()).casefold()


def rule_hash(text: str) -> str:
    return hashlib.sha256(normalize(text).encode("utf-8")).hexdigest()[:16]


def load_rules(path: Path) -> list:
    if not path.is_file():
        raise AuditError(f"missing rule file: {path}")
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except json.JSONDecodeError as exc:
        raise AuditError(f"{path} is not valid JSON: {exc}") from exc
    if data.get("version") != 1:
        raise AuditError(f"{path} must declare version 1")
    rules = data.get("rules")
    if not isinstance(rules, list) or not rules:
        raise AuditError(f"{path} must contain a non-empty rules list")
    return rules


def validate_rules(rules: list) -> None:
    problems = []
    seen_ids = set()
    seen_text = {}
    for index, rule in enumerate(rules):
        where = f"rules[{index}]"
        rule_id = rule.get("id", "")
        if not RULE_ID_RE.match(rule_id):
            problems.append(f"{where}: bad or missing id {rule_id!r}")
        elif rule_id in seen_ids:
            problems.append(f"{where}: duplicate id {rule_id}")
        seen_ids.add(rule_id)

        text = (rule.get("text") or "").strip()
        if not text:
            problems.append(f"{where}: missing text")
            continue
        if any(dash in text for dash in FORBIDDEN_DASHES):
            problems.append(f"{where}: text contains a dash character")
        normalized = normalize(text)
        if normalized in seen_text:
            problems.append(
                f"{where}: duplicates rule {seen_text[normalized]}"
            )
        seen_text[normalized] = rule_id

        kind = rule.get("kind")
        if kind == "gate":
            gate = (rule.get("gate") or "").strip()
            if not gate:
                problems.append(f"{where}: gate rule without a gate target")
        elif kind == "advisory":
            reason = (rule.get("reason") or "").strip()
            if len(reason) < 10:
                problems.append(f"{where}: advisory rule needs a real reason")
        else:
            problems.append(f"{where}: kind must be gate or advisory")
    if problems:
        raise AuditError("rule file defects:\n  " + "\n  ".join(problems))


def parse_gate(gate: str) -> tuple:
    if "#" in gate:
        path, anchor = gate.split("#", 1)
    else:
        path, anchor = gate, ""
    if not path:
        raise AuditError(f"gate has no path: {gate!r}")
    return path, anchor


def check_gates(root: Path, rules: list) -> None:
    problems = []
    for rule in rules:
        if rule["kind"] != "gate":
            continue
        path, anchor = parse_gate(rule["gate"])
        target = root / path
        if not target.is_file():
            problems.append(f"{rule['id']}: gate target missing: {path}")
            continue
        if anchor:
            content = target.read_text(encoding="utf-8", errors="replace")
            if anchor not in content:
                problems.append(
                    f"{rule['id']}: gate anchor {anchor!r} not found in {path}"
                )
    if problems:
        raise AuditError("broken gate references:\n  " + "\n  ".join(problems))


def is_git_repo(root: Path) -> bool:
    return (root / ".git").exists()


def run_git(root: Path, *args: str) -> subprocess.CompletedProcess:
    return subprocess.run(
        ["git", *args],
        cwd=str(root),
        capture_output=True,
        text=True,
        check=False,
    )


def agents_md_paths(paths: list) -> list:
    return sorted(path for path in paths if AGENTS_PATH_RE.search(path))


def assert_remote_clean(paths: list) -> None:
    offenders = agents_md_paths(paths)
    if offenders:
        raise AuditError(
            "remote default branch still contains AGENTS.md:\n  "
            + "\n  ".join(offenders)
        )


def ignore_patterns(root: Path) -> list:
    path = root / ".gitignore"
    if not path.is_file():
        return []
    patterns = []
    for raw in path.read_text(encoding="utf-8").splitlines():
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        patterns.append(line)
    return patterns


def check_agents_md_ignored(root: Path) -> None:
    missing = [
        pattern
        for pattern in AGENTS_IGNORE_PATTERNS
        if pattern not in ignore_patterns(root)
    ]
    if missing:
        raise AuditError(
            ".gitignore must ignore AGENTS.md locally. Missing: "
            + ", ".join(missing)
        )
    if not is_git_repo(root):
        return
    for probe in ("AGENTS.md", "nested/AGENTS.md"):
        result = run_git(root, "check-ignore", "-q", "--no-index", probe)
        if result.returncode != 0:
            raise AuditError(
                f"git check-ignore does not treat {probe} as ignored"
            )


def remote_default_branch(root: Path) -> str:
    result = run_git(root, "symbolic-ref", "-q", "refs/remotes/origin/HEAD")
    if result.returncode != 0:
        return ""
    ref = result.stdout.strip()
    prefix = "refs/remotes/origin/"
    return ref[len(prefix):] if ref.startswith(prefix) else ""


def check_remote_agents_md(root: Path) -> str:
    if not is_git_repo(root):
        return "remote check skipped: not a git repository"
    branch = remote_default_branch(root)
    if not branch:
        return "remote check skipped: origin default branch unknown"
    result = run_git(root, "ls-tree", "-r", "--name-only", f"origin/{branch}")
    if result.returncode != 0:
        return f"remote check skipped: cannot read origin/{branch}, run git fetch"
    assert_remote_clean(result.stdout.splitlines())
    return f"remote origin/{branch} is clean"


def check_agents_md_not_tracked(root: Path) -> None:
    try:
        result = subprocess.run(
            ["git", "ls-files", "--", "AGENTS.md"],
            cwd=str(root),
            capture_output=True,
            text=True,
            check=False,
        )
    except OSError as exc:
        raise AuditError(f"cannot run git ls-files: {exc}") from exc
    if result.returncode != 0:
        raise AuditError(f"git ls-files failed: {result.stderr.strip()}")
    if result.stdout.strip():
        raise AuditError("AGENTS.md is tracked. It must stay local only.")


def parse_agents_md(text: str) -> dict:
    """Split AGENTS.md into rule bullets and stray list items."""
    enforced = []
    advisory = []
    strays = []
    section = None
    in_fence = False
    for number, raw in enumerate(text.splitlines(), start=1):
        line = raw.rstrip()
        if line.strip().startswith("```"):
            in_fence = not in_fence
            continue
        if in_fence:
            continue
        heading = HEADING_RE.match(line)
        if heading:
            section = heading.group(2)
            continue
        bullet = LIST_ITEM_RE.match(line)
        if not bullet:
            continue
        body = bullet.group(1).strip()
        if not body:
            continue
        if section == ENFORCED_SECTION:
            match = GATE_RE.match(line)
            if not match:
                strays.append((number, body))
                continue
            enforced.append(
                {
                    "id": match.group(1),
                    "gate": match.group(2).strip(),
                    "text": match.group(3).strip(),
                    "line": number,
                }
            )
        elif section == ADVISORY_SECTION:
            match = ADVISORY_RE.match(line)
            if not match:
                strays.append((number, body))
                continue
            advisory.append(
                {
                    "id": match.group(1),
                    "text": match.group(2).strip(),
                    "reason": match.group(3).strip(),
                    "line": number,
                }
            )
        else:
            strays.append((number, body))
    return {"enforced": enforced, "advisory": advisory, "strays": strays}


def compare_agents_md(rules: list, parsed: dict) -> None:
    problems = []
    expected_gate = {r["id"]: r for r in rules if r["kind"] == "gate"}
    expected_adv = {r["id"]: r for r in rules if r["kind"] == "advisory"}

    seen_gate = {}
    for entry in parsed["enforced"]:
        if entry["id"] in seen_gate:
            problems.append(f"AGENTS.md line {entry['line']}: duplicate {entry['id']}")
        seen_gate[entry["id"]] = entry
    seen_adv = {}
    for entry in parsed["advisory"]:
        if entry["id"] in seen_adv:
            problems.append(f"AGENTS.md line {entry['line']}: duplicate {entry['id']}")
        seen_adv[entry["id"]] = entry

    for rule_id in sorted(set(expected_gate) - set(seen_gate)):
        problems.append(f"AGENTS.md is missing gate rule {rule_id}")
    for rule_id in sorted(set(seen_gate) - set(expected_gate)):
        problems.append(f"AGENTS.md has unknown gate rule {rule_id}")
    for rule_id in sorted(set(expected_adv) - set(seen_adv)):
        problems.append(f"AGENTS.md is missing advisory rule {rule_id}")
    for rule_id in sorted(set(seen_adv) - set(expected_adv)):
        problems.append(f"AGENTS.md has unknown advisory rule {rule_id}")

    for rule_id in sorted(set(expected_gate) & set(seen_gate)):
        want = expected_gate[rule_id]
        got = seen_gate[rule_id]
        if normalize(want["text"]) != normalize(got["text"]):
            problems.append(f"AGENTS.md {rule_id}: text drifted from canonical file")
        if want["gate"] != got["gate"]:
            problems.append(f"AGENTS.md {rule_id}: gate drifted from canonical file")
    for rule_id in sorted(set(expected_adv) & set(seen_adv)):
        want = expected_adv[rule_id]
        got = seen_adv[rule_id]
        if normalize(want["text"]) != normalize(got["text"]):
            problems.append(f"AGENTS.md {rule_id}: text drifted from canonical file")
        if normalize(want["reason"]) != normalize(got["reason"]):
            problems.append(f"AGENTS.md {rule_id}: reason drifted from canonical file")

    if problems:
        raise AuditError(
            "AGENTS.md does not match rules/agent_rules.json:\n  "
            + "\n  ".join(problems)
        )


def load_baseline(path: Path) -> dict:
    if not path.is_file():
        return {"version": 1, "entries": {}}
    data = json.loads(path.read_text(encoding="utf-8"))
    entries = data.get("entries")
    if not isinstance(entries, dict):
        raise AuditError(f"{path} entries must be an object")
    return {"version": data.get("version", 1), "entries": entries}


def check_strays(parsed: dict, baseline: dict, update: bool) -> dict:
    """Fail on list items outside the rule sections.

    Baseline entries are keyed by the normalized text hash of a grandfathered
    item. The baseline may only shrink.
    """
    current = {}
    for number, body in parsed["strays"]:
        current[rule_hash(body)] = {"line": number, "text": body}

    entries = dict(baseline["entries"])
    unknown = sorted(set(current) - set(entries))
    if unknown:
        details = "\n  ".join(
            f"line {current[h]['line']}: {current[h]['text']}" for h in unknown
        )
        raise AuditError(
            "list items outside the rule sections need a marker or removal:\n  "
            + details
        )

    stale = sorted(set(entries) - set(current))
    if stale and not update:
        raise AuditError(
            "baseline has entries with no matching rule. Shrink the baseline:\n  "
            + "\n  ".join(stale)
        )
    for key in stale:
        entries.pop(key, None)
    return {"version": 1, "entries": entries}


def render_agents_md(text: str, rules: list) -> str:
    gate_lines = [
        f"- {r['id']} [gate: {r['gate']}] {r['text']}"
        for r in rules
        if r["kind"] == "gate"
    ]
    adv_lines = [
        f"- {r['id']} [advisory] {r['text']} Reason: {r['reason']}"
        for r in rules
        if r["kind"] == "advisory"
    ]
    output = []
    section = None
    skipping = False
    for raw in text.splitlines():
        heading = HEADING_RE.match(raw.rstrip())
        if heading:
            section = heading.group(2)
            skipping = section in RULE_SECTIONS
            output.append(raw)
            if skipping:
                output.append("")
                output.extend(gate_lines if section == ENFORCED_SECTION else adv_lines)
                output.append("")
            continue
        if skipping:
            continue
        output.append(raw)
    rendered = "\n".join(output)
    while "\n\n\n" in rendered:
        rendered = rendered.replace("\n\n\n", "\n\n")
    return rendered.rstrip() + "\n"


def audit_repository(
    root: Path,
    require_agents: bool,
    update_baseline: bool,
    check_remote: bool = True,
) -> list:
    """Run every structural check. Returns human readable notes."""
    notes = []
    rules = load_rules(rules_path(root))
    validate_rules(rules)
    check_gates(root, rules)
    check_agents_md_not_tracked(root)
    check_agents_md_ignored(root)
    if check_remote:
        notes.append(check_remote_agents_md(root))
    notes.append(f"validated {len(rules)} rules")

    agents = agents_path(root)
    if agents.is_file():
        parsed = parse_agents_md(agents.read_text(encoding="utf-8"))
        updated = check_strays(parsed, load_baseline(baseline_path(root)), update_baseline)
        compare_agents_md(rules, parsed)
        if update_baseline:
            baseline_path(root).write_text(
                json.dumps(updated, indent=2, sort_keys=True) + "\n",
                encoding="utf-8",
            )
            notes.append("baseline updated")
        notes.append(
            f"AGENTS.md in sync: {len(parsed['enforced'])} gate, "
            f"{len(parsed['advisory'])} advisory"
        )
    elif require_agents:
        raise AuditError(f"AGENTS.md is required but missing: {agents}")
    else:
        notes.append("AGENTS.md not present, structural rules only")
    return notes


def main(argv: list = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--repo-root", default=str(repo_root()))
    parser.add_argument(
        "--require-agents-md",
        action="store_true",
        help="fail when AGENTS.md is missing (use for local preflight)",
    )
    parser.add_argument(
        "--render",
        action="store_true",
        help="rewrite the rule sections of AGENTS.md from the canonical file",
    )
    parser.add_argument(
        "--update-baseline",
        action="store_true",
        help="remove stale baseline entries. Never adds entries.",
    )
    parser.add_argument(
        "--no-remote",
        action="store_true",
        help="skip the remote default branch check (offline use)",
    )
    args = parser.parse_args(argv)
    root = Path(args.repo_root).resolve()

    try:
        if args.render:
            agents = agents_path(root)
            if not agents.is_file():
                raise AuditError(f"cannot render without {agents}")
            rules = load_rules(rules_path(root))
            validate_rules(rules)
            agents.write_text(
                render_agents_md(agents.read_text(encoding="utf-8"), rules),
                encoding="utf-8",
            )
            print("rendered AGENTS.md rule sections")
        notes = audit_repository(
            root,
            args.require_agents_md,
            args.update_baseline,
            check_remote=not args.no_remote,
        )
    except AuditError as exc:
        print(f"agent rule audit failed:\n{exc}", file=sys.stderr)
        return 1

    for note in notes:
        print(note)
    print("agent rule audit passed")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
