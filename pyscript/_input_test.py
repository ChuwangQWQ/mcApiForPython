#!/usr/bin/env python3
"""Step 03 input injection smoke-test script."""

from __future__ import annotations

import json
import os
import socket
import time


sock = socket.create_connection(
    ("127.0.0.1", int(os.environ.get("PYCRAFT_PORT", "21217"))),
    timeout=10,
)
stream = sock.makefile("rwb", buffering=0)


def send(message: dict[str, object]) -> None:
    stream.write((json.dumps(message, separators=(",", ":")) + "\n").encode("utf-8"))


def recv() -> dict[str, object] | None:
    line = stream.readline()
    return json.loads(line.decode("utf-8")) if line else None


send({"type": "hello", "script": "_input_test", "pid": os.getpid()})
recv()

print("按下 W", flush=True)
send({"type": "inject", "action": "key", "key": 87, "state": 1})
time.sleep(2)
print("松开 W", flush=True)
send({"type": "inject", "action": "key", "key": 87, "state": 0})

print("视角转到 yaw=90, pitch=10", flush=True)
send({"type": "inject", "action": "set_rotation", "yaw": 90.0, "pitch": 10.0})
time.sleep(2)

print("每次 turn_by +15 度 yaw，共 3 次", flush=True)
for _ in range(3):
    send({"type": "inject", "action": "turn_by", "delta_yaw": 15.0, "delta_pitch": 0.0})
    time.sleep(0.5)

print("解除视角锁定", flush=True)
send({"type": "inject", "action": "unlock_rotation"})

time.sleep(2)
stream.close()
sock.close()
