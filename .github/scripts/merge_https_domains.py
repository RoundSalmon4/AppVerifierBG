#!/usr/bin/env python3
"""Backward-compatible wrapper around merge_verified_domains.py."""
from merge_verified_domains import main


if __name__ == "__main__":
    raise SystemExit(main())
