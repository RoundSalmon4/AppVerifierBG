#!/usr/bin/env python3
"""Reject pull requests that do not target the maintenance branch.

The test suite covers pr_base_allowed, and static-analysis.yml runs this script
with the pull request base ref.
"""

import sys

EXPECTED = "feature/all-enhancements"


def pr_base_allowed(base: str) -> bool:
    return base == EXPECTED


def main(argv: list) -> int:
    if len(argv) != 2:
        print(f"usage: {argv[0]} BASE_REF", file=sys.stderr)
        return 2
    base = argv[1]
    if pr_base_allowed(base):
        print(f"PR base branch valid: {base}")
        return 0
    print(
        f"Pull requests must target {EXPECTED}, got {base}",
        file=sys.stderr,
    )
    return 1


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
