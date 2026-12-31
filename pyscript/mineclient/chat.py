"""Send player chat messages and commands through the default Bridge connection."""

from __future__ import annotations

import unicodedata
from typing import Any

MAX_CHAT_LENGTH = 256
MAX_COMMAND_LENGTH = 32_500


def _connection(connection: Any = None) -> Any:
    if connection is not None:
        return connection
    from .events import get_default_connection

    current = get_default_connection()
    if current is None:
        raise RuntimeError("no default connection; use mineclient.runner")
    return current


def _text(value: Any, field: str) -> str:
    if not isinstance(value, str):
        raise TypeError(f"{field} must be a string")
    if not value.strip():
        raise ValueError(f"{field} must not be blank")
    if any(unicodedata.category(character) == "Cc" for character in value):
        raise ValueError(f"{field} must not contain control characters")
    return value


def _utf16_length(value: str) -> int:
    return len(value.encode("utf-16-le")) // 2


def send_chat(message: str, *, connection: Any = None) -> None:
    """Send an ordinary chat message as the local player."""
    text = _text(message, "message")
    if text.lstrip().startswith("/"):
        raise ValueError("chat messages cannot start with '/'; use send_command()")
    if _utf16_length(text) > MAX_CHAT_LENGTH:
        raise ValueError(f"chat message exceeds {MAX_CHAT_LENGTH} characters")
    _connection(connection).send({
        "type": "inject",
        "action": "chat",
        "text": text,
    })


def send_command(command: str, *, connection: Any = None) -> None:
    """Send a client/server command; a leading slash is optional."""
    text = _text(command, "command").strip()
    if text.startswith("/"):
        text = text[1:].lstrip()
    if not text:
        raise ValueError("command must not be empty")
    if _utf16_length(text) > MAX_COMMAND_LENGTH:
        raise ValueError(f"command exceeds {MAX_COMMAND_LENGTH} characters")
    _connection(connection).send({
        "type": "inject",
        "action": "command",
        "command": text,
    })


__all__ = [
    "MAX_CHAT_LENGTH",
    "MAX_COMMAND_LENGTH",
    "send_chat",
    "send_command",
]
