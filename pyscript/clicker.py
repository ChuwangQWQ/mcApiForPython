# __PARAMS__
# {
#   "trigger_key": {"type": "key",   "default": "后侧键"},
#   "max_cps":     {"type": "int",   "default": 12, "min": 1, "max": 50},
#   "min_cps":     {"type": "int",   "default": 8,  "min": 1, "max": 50}
# }
# __END_PARAMS__

from __future__ import annotations

import os
import random
import threading
import time
from typing import Any

from mineclient import get_default_connection, params
from mineclient.connection import BridgeRequestError, Connection

LEFT_MOUSE_BUTTON = 0
GLFW_PRESS = 1
GLFW_RELEASE = 0

MOUSE_TRIGGERS = {
    "左键",
    "右键",
    "中键",
    "后侧键",
    "前侧键",
    "鼠标 6",
    "鼠标 7",
    "鼠标 8",
}

KEY_ALIASES = {
    "LSHIFT": "LEFT_SHIFT",
    "RSHIFT": "RIGHT_SHIFT",
    "LCTRL": "LEFT_CONTROL",
    "RCTRL": "RIGHT_CONTROL",
    "LALT": "LEFT_ALT",
    "RALT": "RIGHT_ALT",
    "ESC": "ESCAPE",
    "↑": "UP",
    "↓": "DOWN",
    "←": "LEFT",
    "→": "RIGHT",
}


def connect() -> Connection:
    existing = get_default_connection()
    if isinstance(existing, Connection):
        return existing
    timeout_ms = int(os.environ.get("PYCRAFT_CONNECT_TIMEOUT_MS", "10000"))
    return Connection(
        port=int(os.environ["PYCRAFT_PORT"]),
        script=os.environ["PYCRAFT_SCRIPT"],
        timeout=max(0.1, timeout_ms / 1000.0),
    )


def normalize_trigger(value: Any) -> str:
    text = str(value).strip()
    if text in MOUSE_TRIGGERS:
        return text
    upper = text.upper().replace(" ", "_")
    return KEY_ALIASES.get(upper, upper)


def is_pressed(input_state: dict[str, Any], trigger: str) -> bool:
    if trigger in MOUSE_TRIGGERS:
        return trigger in input_state.get("mouse_labels", [])
    normalized_keys = {
        normalize_trigger(name)
        for name in input_state.get("keys", [])
    }
    return trigger in normalized_keys


def send_click(connection: Connection, pressed: bool) -> None:
    connection.send({
        "type": "inject",
        "action": "mouse_button",
        "button": LEFT_MOUSE_BUTTON,
        "state": GLFW_PRESS if pressed else GLFW_RELEASE,
    })


def main() -> None:
    live = params.register(
        trigger_key="后侧键",
        max_cps=12,
        min_cps=8,
    )
    stop_event = threading.Event()
    connection = connect()
    connection.set_handler(
        "set_param",
        lambda message: params.apply_external(
            message.get("name"),
            message.get("value"),
        ),
    )
    connection.set_handler("shutdown", lambda _message: stop_event.set())
    connection.start_reader()

    active = False
    trigger_was_down = False
    next_click_at = 0.0
    last_logged: tuple[str, int, int] | None = None

    try:
        while not stop_event.is_set() and connection.is_open:
            params.poll_updates()

            trigger = normalize_trigger(live.trigger_key)
            max_cps = max(1, int(live.max_cps))
            min_cps = max(1, int(live.min_cps))
            low_cps, high_cps = sorted((min_cps, max_cps))

            current_config = (trigger, low_cps, high_cps)
            if current_config != last_logged:
                print(
                    f"[clicker] trigger={trigger} cps={low_cps}-{high_cps}",
                    flush=True,
                )
                last_logged = current_config
                if active:
                    active = False
                    trigger_was_down = False
                    send_click(connection, False)

            include_keys = trigger not in MOUSE_TRIGGERS
            try:
                state_result = connection.request(
                    "get_state",
                    {"scope": "input", "keys": include_keys},
                    timeout=1.0,
                )
            except TimeoutError:
                active = False
                trigger_was_down = False
                send_click(connection, False)
                continue

            input_state = state_result.get("input", {}) if isinstance(state_result, dict) else {}
            trigger_down = is_pressed(input_state, trigger)
            now = time.monotonic()

            if trigger_down and not trigger_was_down:
                active = True
                next_click_at = now
            elif not trigger_down and trigger_was_down:
                active = False
            trigger_was_down = trigger_down

            if active and now >= next_click_at:
                send_click(connection, True)
                send_click(connection, False)
                interval = random.uniform(1.0 / high_cps, 1.0 / low_cps)
                next_click_at = now + interval

            time.sleep(0.003)
    except (ConnectionError, BridgeRequestError):
        pass
    finally:
        if connection.is_open:
            try:
                send_click(connection, False)
            except ConnectionError:
                pass
        connection.close()
        print("[clicker] stopped", flush=True)


if __name__ == "__main__":
    main()
