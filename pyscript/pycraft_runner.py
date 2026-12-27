#!/usr/bin/env python3
"""Minimal launcher used while developing the Java/Python bridge."""

from __future__ import annotations

import argparse
import os
from pathlib import Path
import runpy
import sys


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Run a PyCraft Python script")
    parser.add_argument("--port", required=True, type=int)
    parser.add_argument("--script", required=True)
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    os.environ.setdefault("PYCRAFT_PORT", str(args.port))
    os.environ.setdefault("PYCRAFT_SCRIPT", args.script)

    script_root = Path(__file__).resolve().parent
    script_path = (script_root / f"{args.script}.py").resolve()
    if script_root != script_path and script_root not in script_path.parents:
        print(f"script path escapes script directory: {script_path}", file=sys.stderr)
        return 2
    if not script_path.is_file():
        print(f"script not found: {script_path}", file=sys.stderr)
        return 2

    runpy.run_path(str(script_path), run_name="__main__")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
