# __PARAMS__
# {
#   "speed":   {"type": "float", "default": 1.0, "min": 0.1, "max": 5.0, "precision": 0.1},
#   "enabled": {"type": "bool",  "default": true},
#   "name":    {"type": "string","default": "default", "max_len": 32},
#   "count":   {"type": "int",   "default": 10, "min": 1, "max": 100},
#   "hotkey":  {"type": "key",   "default": "W", "allowed": ["W", "A", "S", "D"]}
# }
# __END_PARAMS__

import os
import threading
import time

from mineclient import get_default_connection, params
from mineclient.connection import Connection


def _connect() -> Connection:
    existing = get_default_connection()
    if isinstance(existing, Connection):
        return existing
    timeout_ms = int(os.environ.get("PYCRAFT_CONNECT_TIMEOUT_MS", "10000"))
    return Connection(
        port=int(os.environ["PYCRAFT_PORT"]),
        script=os.environ["PYCRAFT_SCRIPT"],
        timeout=max(0.1, timeout_ms / 1000.0),
    )


p = params.register(
    speed=1.0,
    enabled=True,
    name="default",
    count=10,
    hotkey="W",
)

stop_event = threading.Event()
conn = _connect()
conn.set_handler(
    "set_param",
    lambda message: params.apply_external(
        message.get("name"),
        message.get("value"),
    ),
)
conn.set_handler("shutdown", lambda _message: stop_event.set())
conn.start_reader()

print(
    f"[script] started with speed={p.speed} enabled={p.enabled}",
    flush=True,
)

last_print = 0.0
while not stop_event.is_set() and conn.is_open:
    params.poll_updates()
    now = time.monotonic()
    if now - last_print >= 2.0:
        print(
            f"[script] speed={p.speed} enabled={p.enabled} "
            f"name={p.name!r} count={p.count} hotkey={p.hotkey!r}",
            flush=True,
        )
        last_print = now
    time.sleep(0.05)

conn.close()
print("[script] exiting", flush=True)
