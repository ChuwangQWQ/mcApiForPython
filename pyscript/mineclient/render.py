"""Declarative GUI rendering helpers for the simplified PyCraft API."""

from __future__ import annotations

import re
from collections.abc import Iterable, Mapping
from typing import Any

_COLOR_PATTERN = re.compile(r"^[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?$")
_ALIGNMENTS = {"left", "center", "right"}


def _connection(connection: Any = None) -> Any:
    if connection is not None:
        return connection
    from .events import get_default_connection

    current = get_default_connection()
    if current is None:
        raise RuntimeError("no default connection; use mineclient.runner")
    return current


def _integer(value: Any, name: str) -> int:
    if isinstance(value, bool) or not isinstance(value, int):
        raise TypeError(f"{name} must be an integer")
    return value


def _non_negative(value: Any, name: str) -> int:
    number = _integer(value, name)
    if number < 0:
        raise ValueError(f"{name} must be non-negative")
    return number


def _positive(value: Any, name: str) -> int:
    number = _integer(value, name)
    if number <= 0:
        raise ValueError(f"{name} must be positive")
    return number


def _string(value: Any, name: str) -> str:
    if not isinstance(value, str):
        raise TypeError(f"{name} must be a string")
    return value


def _color(value: Any, name: str = "color") -> str:
    text = _string(value, name).strip()
    raw = text[1:] if text.startswith("#") else text
    if not _COLOR_PATTERN.fullmatch(raw):
        raise ValueError(f"{name} must use #RRGGBB or #RRGGBBAA")
    return "#" + raw.upper()


def set_scene(elements: Iterable[Mapping[str, Any]], *, connection: Any = None) -> None:
    """Replace the current script scene with an iterable of element dictionaries."""
    if isinstance(elements, (str, bytes, Mapping)):
        raise TypeError("elements must be an iterable of dictionaries")
    normalized: list[dict[str, Any]] = []
    for index, element in enumerate(elements):
        if not isinstance(element, Mapping):
            raise TypeError(f"render element {index} must be a dictionary")
        normalized.append(dict(element))
    _connection(connection).send({
        "type": "render",
        "action": "set_scene",
        "elements": normalized,
    })


def clear_scene(*, connection: Any = None) -> None:
    """Clear the current script's rendered scene."""
    _connection(connection).send({
        "type": "render",
        "action": "clear",
    })


def rect(
    x: int,
    y: int,
    width: int,
    height: int,
    color: str = "#FFFFFFFF",
) -> dict[str, Any]:
    """Create a filled rectangle element."""
    return {
        "kind": "rect",
        "x": _integer(x, "x"),
        "y": _integer(y, "y"),
        "w": _non_negative(width, "width"),
        "h": _non_negative(height, "height"),
        "color": _color(color),
    }


def rect_outline(
    x: int,
    y: int,
    width: int,
    height: int,
    color: str = "#FFFFFFFF",
) -> dict[str, Any]:
    """Create an outlined rectangle element."""
    return {
        "kind": "rect_outline",
        "x": _integer(x, "x"),
        "y": _integer(y, "y"),
        "w": _non_negative(width, "width"),
        "h": _non_negative(height, "height"),
        "color": _color(color),
    }


outline = rect_outline


def gradient(
    x: int,
    y: int,
    width: int,
    height: int,
    top_color: str,
    bottom_color: str,
) -> dict[str, Any]:
    """Create a vertical linear gradient element."""
    return {
        "kind": "gradient",
        "x": _integer(x, "x"),
        "y": _integer(y, "y"),
        "w": _non_negative(width, "width"),
        "h": _non_negative(height, "height"),
        "top_color": _color(top_color, "top_color"),
        "bottom_color": _color(bottom_color, "bottom_color"),
    }


def text(
    x: int,
    y: int,
    text: str,
    color: str = "#FFFFFFFF",
    *,
    shadow: bool = True,
    align: str = "left",
) -> dict[str, Any]:
    """Create a text element."""
    if not isinstance(shadow, bool):
        raise TypeError("shadow must be a boolean")
    normalized_align = _string(align, "align").lower()
    if normalized_align not in _ALIGNMENTS:
        raise ValueError("align must be 'left', 'center', or 'right'")
    return {
        "kind": "text",
        "x": _integer(x, "x"),
        "y": _integer(y, "y"),
        "text": _string(text, "text"),
        "color": _color(color),
        "shadow": shadow,
        "align": normalized_align,
    }


def line(
    x1: int,
    y1: int,
    x2: int,
    y2: int,
    color: str = "#FFFFFFFF",
) -> dict[str, Any]:
    """Create a horizontal or vertical line element."""
    start_x = _integer(x1, "x1")
    start_y = _integer(y1, "y1")
    end_x = _integer(x2, "x2")
    end_y = _integer(y2, "y2")
    if start_x != end_x and start_y != end_y:
        raise ValueError("only horizontal or vertical lines are supported")
    return {
        "kind": "line",
        "x1": start_x,
        "y1": start_y,
        "x2": end_x,
        "y2": end_y,
        "color": _color(color),
    }


def item(
    x: int,
    y: int,
    item: str,
    count: int = 1,
) -> dict[str, Any]:
    """Create a Minecraft item icon element."""
    normalized_count = _integer(count, "count")
    if not 1 <= normalized_count <= 99:
        raise ValueError("count must be between 1 and 99")
    return {
        "kind": "item",
        "x": _integer(x, "x"),
        "y": _integer(y, "y"),
        "item": _string(item, "item"),
        "count": normalized_count,
    }


def image(
    x: int,
    y: int,
    width: int,
    height: int,
    texture: str,
    *,
    texture_width: int | None = None,
    texture_height: int | None = None,
) -> dict[str, Any]:
    """Create a texture element using a client resource identifier."""
    resolved_width = _positive(
        width if texture_width is None else texture_width,
        "texture_width",
    )
    resolved_height = _positive(
        height if texture_height is None else texture_height,
        "texture_height",
    )
    return {
        "kind": "image",
        "x": _integer(x, "x"),
        "y": _integer(y, "y"),
        "w": _non_negative(width, "width"),
        "h": _non_negative(height, "height"),
        "texture": _string(texture, "texture"),
        "texture_width": resolved_width,
        "texture_height": resolved_height,
    }


__all__ = [
    "clear_scene",
    "gradient",
    "image",
    "item",
    "line",
    "outline",
    "rect",
    "rect_outline",
    "set_scene",
    "text",
]
