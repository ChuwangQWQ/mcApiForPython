"""Parse user-friendly trigger names into dispatch keys."""

from __future__ import annotations

MOUSE_ALIASES = {
    "左键": 0,
    "left": 0,
    "leftclick": 0,
    "右键": 1,
    "right": 1,
    "rightclick": 1,
    "中键": 2,
    "middle": 2,
    "middleclick": 2,
    "后侧键": 3,
    "mouse4": 3,
    "侧键1": 3,
    "侧键_1": 3,
    "x1": 3,
    "xbutton1": 3,
    "前侧键": 4,
    "mouse5": 4,
    "侧键2": 4,
    "侧键_2": 4,
    "x2": 4,
    "xbutton2": 4,
    "鼠标6": 5,
    "鼠标_6": 5,
    "鼠标7": 6,
    "鼠标_7": 6,
    "鼠标8": 7,
    "鼠标_8": 7,
}

ANY_ALIASES = {"任意键", "任意", "any", "*"}

KEY_ALIASES = {
    "LSHIFT": "LEFT_SHIFT",
    "RSHIFT": "RIGHT_SHIFT",
    "LCTRL": "LEFT_CONTROL",
    "RCTRL": "RIGHT_CONTROL",
    "LALT": "LEFT_ALT",
    "RALT": "RIGHT_ALT",
    "ESC": "ESCAPE",
    "RETURN": "ENTER",
    "DEL": "DELETE",
    "INS": "INSERT",
    "PGUP": "PAGE_UP",
    "PGDN": "PAGE_DOWN",
    "↑": "UP",
    "↓": "DOWN",
    "←": "LEFT",
    "→": "RIGHT",
}


def parse(trigger: str) -> tuple[str, str | int | None, int]:
    """Return ``(kind, target, state)`` for a trigger string."""
    if not isinstance(trigger, str):
        raise TypeError(f"trigger must be str, got {type(trigger).__name__}")

    text = trigger.strip()
    if not text:
        raise ValueError("empty trigger")

    state = 1
    if text.endswith("_release"):
        state = 0
        text = text[:-len("_release")]
    elif text.endswith("_press"):
        text = text[:-len("_press")]
    text = text.strip()
    if not text:
        raise ValueError("empty trigger")

    lower = text.lower()
    if lower in ANY_ALIASES:
        return ("any", None, state)

    mouse_key = lower.replace(" ", "").replace("-", "")
    mouse_key = mouse_key.replace("侧键1", "侧键1").replace("侧键2", "侧键2")
    if text in MOUSE_ALIASES:
        return ("mouse", MOUSE_ALIASES[text], state)
    if mouse_key in MOUSE_ALIASES:
        return ("mouse", MOUSE_ALIASES[mouse_key], state)

    key = text.upper().replace(".", "_").replace("-", "_").replace(" ", "_")
    if key.startswith("KEY_KEYBOARD_"):
        key = key[len("KEY_KEYBOARD_"):]
    key = KEY_ALIASES.get(key, key)
    return ("key", key, state)
