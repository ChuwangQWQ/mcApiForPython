"""Small input action helpers using the default runner connection."""

from __future__ import annotations

import time

from . import events


def _connection():
    connection = events.get_default_connection()
    if connection is None:
        raise RuntimeError("no default connection; use mineclient.runner")
    return connection


def press(key: str | int) -> None:
    _connection().send({
        "type": "inject",
        "action": "key",
        "key": key,
        "state": 1,
    })


def release(key: str | int) -> None:
    _connection().send({
        "type": "inject",
        "action": "key",
        "key": key,
        "state": 0,
    })


def tap(key: str | int, delay: float = 0.05) -> None:
    press(key)
    time.sleep(delay)
    release(key)


def mouse_down(button: int = 0) -> None:
    _connection().send({
        "type": "inject",
        "action": "mouse_button",
        "button": button,
        "state": 1,
    })


def mouse_up(button: int = 0) -> None:
    _connection().send({
        "type": "inject",
        "action": "mouse_button",
        "button": button,
        "state": 0,
    })


def click(button: int = 0, delay: float = 0.02) -> None:
    if not isinstance(button, int):
        raise TypeError("button must be an integer")
    mouse_down(button)
    time.sleep(delay)
    mouse_up(button)


def left_click() -> None:
    click(0)


def right_click() -> None:
    click(1)


def middle_click() -> None:
    click(2)


def set_rotation(yaw: float, pitch: float) -> None:
    _connection().send({
        "type": "inject",
        "action": "set_rotation",
        "yaw": float(yaw),
        "pitch": float(pitch),
    })


def turn_by(delta_yaw: float, delta_pitch: float) -> None:
    _connection().send({
        "type": "inject",
        "action": "turn_by",
        "delta_yaw": float(delta_yaw),
        "delta_pitch": float(delta_pitch),
    })


def unlock_rotation() -> None:
    _connection().send({
        "type": "inject",
        "action": "unlock_rotation",
    })


def sleep(seconds: float) -> None:
    time.sleep(float(seconds))
