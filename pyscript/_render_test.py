#!/usr/bin/env python3
"""Step 06 declarative GUI render smoke-test script."""

from __future__ import annotations

import json
import os
import socket
import time


port = int(os.environ.get("PYCRAFT_PORT", "21217"))
sock = socket.create_connection(("127.0.0.1", port), timeout=10)
stream = sock.makefile("rwb", buffering=0)
request_id = 0


def send(message: dict[str, object]) -> None:
    stream.write((json.dumps(message, separators=(",", ":")) + "\n").encode("utf-8"))


def request(method: str, args: dict[str, object] | None = None) -> dict[str, object]:
    global request_id
    request_id += 1
    send({"type": "request", "id": request_id, "method": method, "args": args or {}})
    while True:
        line = stream.readline()
        if not line:
            raise RuntimeError("bridge connection closed")
        message = json.loads(line.decode("utf-8"))
        if message.get("type") == "response" and message.get("id") == request_id:
            return message


send({"type": "hello", "script": "_render_test", "pid": os.getpid()})
stream.readline()

gui = request("get_state", {"scope": "gui"})["result"]["gui"]
width = gui["gui_width"]
height = gui["gui_height"]
print(f"gui={width}x{height}", flush=True)

elements = [
    {"kind": "rect", "x": 10, "y": 10, "w": 200, "h": 70, "color": "#000000AA"},
    {
        "kind": "rect_outline",
        "x": 10,
        "y": 10,
        "w": 200,
        "h": 70,
        "color": "#FFFFFFFF",
    },
    {
        "kind": "gradient",
        "x": 12,
        "y": 12,
        "w": 196,
        "h": 8,
        "top_color": "#FF0000FF",
        "bottom_color": "#0000FFFF",
    },
    {
        "kind": "text",
        "x": 20,
        "y": 24,
        "text": "Hello from Python",
        "color": "#FFFFFFFF",
        "shadow": True,
        "align": "left",
    },
    {
        "kind": "text",
        "x": 20,
        "y": 40,
        "text": f"GUI: {width}x{height}",
        "color": "#AAAAAAFF",
        "shadow": False,
        "align": "left",
    },
    {"kind": "line", "x1": 10, "y1": 56, "x2": 210, "y2": 56, "color": "#FF00FFFF"},
    {"kind": "item", "x": 18, "y": 58, "item": "minecraft:diamond", "count": 1},
]

invalid_elements = [
    {"kind": "rect", "x": 0, "y": 0, "w": 10, "h": 10, "color": "#GGGGGG"},
    {"kind": "item", "x": 0, "y": 0, "item": "minecraft:not_a_real_item", "count": 1},
]

send({"type": "render", "action": "set_scene", "elements": elements + invalid_elements})
time.sleep(5)

elements[3]["text"] = "Updated!"
send({"type": "render", "action": "set_scene", "elements": elements})
time.sleep(3)

send({"type": "render", "action": "clear"})
time.sleep(2)

stream.close()
sock.close()
