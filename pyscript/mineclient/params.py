"""Thread-safe live parameter storage for dynamically updated scripts."""

from __future__ import annotations

import json
import os
import queue
import threading
from collections.abc import Mapping
from typing import Any


class LiveParams:
    """Attribute-accessible parameter snapshot updated by the script main thread."""

    def __init__(self, initial: Mapping[str, Any]) -> None:
        object.__setattr__(self, "_values", dict(initial))
        object.__setattr__(self, "_lock", threading.Lock())

    def __getattr__(self, name: str) -> Any:
        values = object.__getattribute__(self, "_values")
        lock = object.__getattribute__(self, "_lock")
        with lock:
            if name in values:
                return values[name]
        raise AttributeError(f"No param named {name!r}")

    def __setattr__(self, name: str, value: Any) -> None:
        values = object.__getattribute__(self, "_values")
        lock = object.__getattribute__(self, "_lock")
        with lock:
            if name not in values:
                raise AttributeError(f"No param named {name!r}")
            values[name] = value

    def poll_updates(self) -> int:
        """Apply queued IPC updates; call this only from the script main thread."""
        values = object.__getattribute__(self, "_values")
        lock = object.__getattribute__(self, "_lock")
        applied = 0
        while True:
            try:
                name, value = _PENDING.get_nowait()
            except queue.Empty:
                break
            if name not in values:
                continue
            with lock:
                values[name] = value
            applied += 1
        return applied

    def names(self) -> list[str]:
        return list(object.__getattribute__(self, "_values").keys())

    def snapshot(self) -> dict[str, Any]:
        values = object.__getattribute__(self, "_values")
        lock = object.__getattribute__(self, "_lock")
        with lock:
            return dict(values)


_PENDING: queue.Queue[tuple[str | None, Any]] = queue.Queue()
_CURRENT: LiveParams | None = None


def register(class_or_defaults: type | None = None, /, **defaults: Any) -> LiveParams:
    """Register values from a PARAM class and/or keyword defaults."""
    global _CURRENT
    initial: dict[str, Any] = {}
    if class_or_defaults is not None:
        if not isinstance(class_or_defaults, type):
            raise TypeError("positional argument must be a PARAM class")
        annotations = getattr(class_or_defaults, "__annotations__", {})
        for name in annotations:
            if hasattr(class_or_defaults, name):
                initial[name] = getattr(class_or_defaults, name)
    initial.update(defaults)
    env_json = os.environ.get("PYCRAFT_PARAMS", "")
    if env_json:
        try:
            env_params = json.loads(env_json)
            if isinstance(env_params, dict):
                for name, value in env_params.items():
                    if name in initial:
                        initial[name] = value
        except json.JSONDecodeError as exception:
            print(f"[mineclient] invalid PYCRAFT_PARAMS: {exception}", flush=True)

    current = LiveParams(initial)
    _CURRENT = current
    return current


def poll_updates() -> int:
    """Convenience wrapper for the most recently registered LiveParams."""
    if _CURRENT is None:
        return 0
    return _CURRENT.poll_updates()


def apply_external(name: str | None, value: Any) -> None:
    """Queue an update from an IPC reader thread for main-thread consumption."""
    _PENDING.put((name, value))


def current() -> LiveParams | None:
    return _CURRENT
