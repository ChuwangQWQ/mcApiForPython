#!/usr/bin/env python3
"""Step 02 bridge smoke-test script."""

from __future__ import annotations

import json
import os
import select
import socket
import time


port = int(os.environ.get("PYCRAFT_PORT", "21217"))
script = os.environ["PYCRAFT_SCRIPT"]
connect_timeout = int(os.environ.get("PYCRAFT_CONNECT_TIMEOUT_MS", "10000")) / 1000.0

sock = socket.create_connection(("127.0.0.1", port), timeout=connect_timeout)
sock.settimeout(None)
receive_buffer = b""


def send(message: dict[str, object]) -> None:
    sock.sendall((json.dumps(message, separators=(",", ":")) + "\n").encode("utf-8"))


def recv(timeout: float | None = None) -> dict[str, object] | None:
    global receive_buffer
    deadline = None if timeout is None else time.monotonic() + timeout
    while b"\n" not in receive_buffer:
        if deadline is not None:
            remaining = deadline - time.monotonic()
            if remaining <= 0:
                raise TimeoutError
            readable, _, _ = select.select([sock], [], [], remaining)
            if not readable:
                raise TimeoutError
        chunk = sock.recv(4096)
        if not chunk:
            return None
        receive_buffer += chunk

    line, receive_buffer = receive_buffer.split(b"\n", 1)
    return json.loads(line.decode("utf-8"))


send({"type": "hello", "script": script, "pid": os.getpid()})
print("hello_ok:", recv(), flush=True)

send({"type": "ping", "id": 1})
print("pong:", recv(), flush=True)

send({"type": "request", "id": 2, "method": "get_state", "args": {"scope": "player"}})
print("state:", recv(), flush=True)

deadline = time.monotonic() + 30
while time.monotonic() < deadline:
    try:
        message = recv(timeout=min(1.0, max(0.0, deadline - time.monotonic())))
    except TimeoutError:
        continue
    if message is None:
        break
    if message.get("type") == "shutdown":
        print("shutdown received", flush=True)
        break

sock.close()
