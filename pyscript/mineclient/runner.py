"""Script entry point used by the Java process manager."""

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
    script_root = Path.cwd().resolve()
    script_path = (script_root / f"{args.script}.py").resolve()
    if script_root != script_path and script_root not in script_path.parents:
        print(
            f"[mineclient.runner] script path escapes script directory: {script_path}",
            file=sys.stderr,
            flush=True,
        )
        return 2
    if not script_path.is_file():
        print(
            f"[mineclient.runner] script not found: {script_path}",
            file=sys.stderr,
            flush=True,
        )
        return 2

    os.environ.setdefault("PYCRAFT_PORT", str(args.port))
    os.environ.setdefault("PYCRAFT_SCRIPT", args.script)

    for import_directory in (script_path.parent, script_root):
        directory = str(import_directory)
        if directory not in sys.path:
            sys.path.insert(0, directory)

    from .connection import Connection
    from .events import register_loop, set_default_connection

    try:
        timeout = float(os.environ.get("PYCRAFT_CONNECT_TIMEOUT_MS", "10000")) / 1000.0
        connection = Connection(
            port=args.port,
            script=args.script,
            timeout=max(0.1, timeout),
        )
    except Exception as exception:
        print(
            f"[mineclient.runner] connection failed: {exception}",
            file=sys.stderr,
            flush=True,
        )
        return 1

    set_default_connection(connection)
    try:
        runpy.run_path(
            str(script_path),
            run_name="__main__",
            init_globals={"register_loop": register_loop},
        )
    except Exception as exception:
        print(
            f"[mineclient.runner] script raised: {exception}",
            file=sys.stderr,
            flush=True,
        )
        raise
    finally:
        connection.close()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
