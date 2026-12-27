#!/usr/bin/env python3
"""Step 04 StateReader smoke-test script."""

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
request_id = 0


def send(message: dict[str, object]) -> None:
    stream.write((json.dumps(message, separators=(",", ":")) + "\n").encode("utf-8"))


def request(method: str, args: dict[str, object] | None = None) -> dict[str, object] | None:
    global request_id
    request_id += 1
    send({"type": "request", "id": request_id, "method": method, "args": args or {}})
    while True:
        line = stream.readline()
        if not line:
            return None
        message = json.loads(line.decode("utf-8"))
        if message.get("type") == "response" and message.get("id") == request_id:
            return message


send({"type": "hello", "script": "_state_test", "pid": os.getpid()})
stream.readline()

player_response = request("get_state", {"scope": "player"})
player = player_response["result"]["player"]
if player["available"]:
    position = player["position"]
    print(
        f"pos={position} yaw={player['yaw']} "
        f"health={player['health']}/{player['max_health']} food={player['food']}",
        flush=True,
    )
else:
    position = [0.0, 0.0, 0.0]
    print("player unavailable", flush=True)

gui = request("get_state", {"scope": "gui"})["result"]["gui"]
print(
    f"gui={gui['gui_width']}x{gui['gui_height']} scale={gui['gui_scale']}",
    flush=True,
)

camera = request("get_state", {"scope": "camera"})["result"]["camera"]
print(
    f"camera available={camera['available']} "
    f"pos={camera.get('position')} yaw={camera.get('yaw')} pitch={camera.get('pitch')}",
    flush=True,
)

level = request("get_state", {"scope": "level"})["result"]["level"]
if level["available"]:
    print(
        f"dim={level['dimension']} entities={len(level['entities'])} day={level['day_time']}",
        flush=True,
    )
else:
    print("level unavailable", flush=True)

block_x, block_y, block_z = (round(value) for value in position)
blocks = request(
    "get_state",
    {"scope": "level", "blocks": [[block_x, block_y, block_z]]},
)["result"]["level"]["blocks"]
print(f"block={blocks}", flush=True)

box_result = request(
    "get_state",
    {
        "scope": "level",
        "limit": 20,
        "box": {
            "x1": position[0] - 16,
            "y1": position[1] - 16,
            "z1": position[2] - 16,
            "x2": position[0] + 16,
            "y2": position[1] + 16,
            "z2": position[2] + 16,
        },
    },
)["result"]["level"]["entities"]
print(f"box_entities={len(box_result)}", flush=True)

send({"type": "inject", "action": "set_rotation", "yaw": 180.0, "pitch": 0.0})
time.sleep(0.2)
rotation_player = request("get_state", {"scope": "player"})["result"]["player"]
print(f"after set_rotation: yaw={rotation_player.get('yaw')}", flush=True)

options = request("get_state", {"scope": "options"})["result"]["options"]
print(
    f"fov={options['fov']} sensitivity={options['sensitivity']} "
    f"render_distance={options['render_distance']}",
    flush=True,
)

screen = request("get_state", {"scope": "screen"})["result"]["screen"]
print(f"screen={screen}", flush=True)

unknown = request("get_state", {"scope": "not_a_scope"})
print(f"unknown_scope={unknown}", flush=True)

oversized = request(
    "get_state",
    {"scope": "level", "blocks": [[0, 0, 0]] * 4097},
)
print(f"oversized_blocks={oversized}", flush=True)

send({"type": "inject", "action": "unlock_rotation"})
time.sleep(1)
stream.close()
sock.close()
