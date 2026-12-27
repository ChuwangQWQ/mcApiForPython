#!/usr/bin/env python3
"""Step 05 chat push smoke-test script."""

from __future__ import annotations

import json
import os
import socket
import threading


port = int(os.environ.get("PYCRAFT_PORT", "21217"))
sock = socket.create_connection(("127.0.0.1", port), timeout=10)
stream = sock.makefile("rwb", buffering=0)


def send(message: dict[str, object]) -> None:
    stream.write((json.dumps(message, separators=(",", ":")) + "\n").encode("utf-8"))


send({"type": "hello", "script": "_chat_test", "pid": os.getpid()})
hello_response = stream.readline()
if hello_response:
    print("connected:", json.loads(hello_response.decode("utf-8")), flush=True)


def reader() -> None:
    try:
        while True:
            line = stream.readline()
            if not line:
                print("connection closed", flush=True)
                return
            message = json.loads(line.decode("utf-8"))
            if message.get("type") != "event" or message.get("name") != "chat":
                continue

            text = message.get("text", "")
            if message.get("is_player"):
                sender = message.get("sender_uuid", "?")
                print(f"[Player] {text} (sender={sender})", flush=True)
            else:
                print(f"[System] {text}", flush=True)
    except (OSError, ValueError) as exception:
        print(f"reader stopped: {exception}", flush=True)


thread = threading.Thread(target=reader, daemon=True)
thread.start()
print("Waiting for chat messages... Press Ctrl+C to stop.", flush=True)

try:
    event = threading.Event()
    while True:
        event.wait(1.0)
except KeyboardInterrupt:
    pass
finally:
    stream.close()
    sock.close()
