"""Typed convenience access to game state exposed by the Java bridge."""

from __future__ import annotations

from typing import Any


def _connection(connection: Any = None) -> Any:
    if connection is not None:
        return connection
    from .events import get_default_connection

    current = get_default_connection()
    if current is None:
        raise RuntimeError("no default connection; use mineclient.runner")
    return current


def get_state(
    scope: str,
    *,
    connection: Any = None,
    timeout: float = 5.0,
    **args: Any,
) -> dict[str, Any]:
    """Request one state scope and return that scope's dictionary."""
    result = _connection(connection).request(
        "get_state",
        {"scope": scope, **args},
        timeout=timeout,
    )
    if not isinstance(result, dict):
        return {}
    value = result.get(scope, {})
    return value if isinstance(value, dict) else {}


def get_player(*, connection: Any = None, timeout: float = 5.0) -> dict[str, Any]:
    return get_state("player", connection=connection, timeout=timeout)


def get_level(
    *,
    connection: Any = None,
    timeout: float = 5.0,
    limit: int | None = None,
    box: dict[str, float] | None = None,
    blocks: list[Any] | None = None,
) -> dict[str, Any]:
    args: dict[str, Any] = {}
    if limit is not None:
        args["limit"] = limit
    if box is not None:
        args["box"] = box
    if blocks is not None:
        args["blocks"] = blocks
    return get_state(
        "level",
        connection=connection,
        timeout=timeout,
        **args,
    )


def get_options(*, connection: Any = None, timeout: float = 5.0) -> dict[str, Any]:
    return get_state("options", connection=connection, timeout=timeout)


def get_screen(*, connection: Any = None, timeout: float = 5.0) -> dict[str, Any]:
    return get_state("screen", connection=connection, timeout=timeout)


def get_camera(*, connection: Any = None, timeout: float = 5.0) -> dict[str, Any]:
    return get_state("camera", connection=connection, timeout=timeout)


def get_gui(*, connection: Any = None, timeout: float = 5.0) -> dict[str, Any]:
    return get_state("gui", connection=connection, timeout=timeout)


def get_input(
    *,
    connection: Any = None,
    timeout: float = 5.0,
    include_keys: bool = False,
) -> dict[str, Any]:
    return get_state(
        "input",
        connection=connection,
        timeout=timeout,
        keys=include_keys,
    )


def get_key_mappings(*, connection: Any = None) -> dict[str, str]:
    """Return ``mapping_name -> bound_key`` for all Minecraft key mappings."""
    options = get_options(connection=connection)
    mappings: dict[str, str] = {}
    for entry in options.get("key_mappings", []):
        if not isinstance(entry, dict):
            continue
        name = entry.get("name")
        bound = entry.get("bound")
        if isinstance(name, str) and isinstance(bound, str):
            mappings[name] = bound
    return mappings


def get_block(
    x: int,
    y: int,
    z: int,
    *,
    connection: Any = None,
) -> dict[str, Any] | None:
    """Read one block state through the level blocks query."""
    level = get_level(
        connection=connection,
        blocks=[[int(x), int(y), int(z)]],
    )
    blocks = level.get("blocks", [])
    if not blocks:
        return None
    block = blocks[0]
    return block if isinstance(block, dict) else None
