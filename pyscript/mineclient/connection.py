"""Minimal NDJSON bridge connection used by Python scripts."""

from __future__ import annotations

import json
import os
import socket
import threading
from collections.abc import Callable
from typing import Any


class BridgeRequestError(RuntimeError):
    """Raised when the Java bridge returns an error response."""


class _PendingRequest:
    def __init__(self) -> None:
        self.event = threading.Event()
        self.message: dict[str, Any] | None = None


class Connection:
    """Thread-safe client connection with a background reader thread."""

    def __init__(self, port: int, script: str, timeout: float = 10.0) -> None:
        self.script = script
        self.sock = socket.create_connection(("127.0.0.1", port), timeout=timeout)
        self._reader = self.sock.makefile("rb")
        self._send_lock = threading.Lock()
        self._request_lock = threading.Lock()
        self._pending: dict[int, _PendingRequest] = {}
        self._next_request_id = 0
        self._handlers: dict[str, list[Callable[[dict[str, Any]], None]]] = {}
        self._reader_thread: threading.Thread | None = None
        self._running = False
        self._closed = threading.Event()

        self._send_raw({"type": "hello", "script": script, "pid": os.getpid()})
        hello_ok = self._recv_one()
        if not hello_ok or hello_ok.get("type") != "hello_ok":
            self.close()
            raise RuntimeError(f"handshake failed: {hello_ok}")
        if hello_ok.get("script") not in (None, script):
            self.close()
            raise RuntimeError(
                f"handshake script mismatch: expected {script!r}, "
                f"received {hello_ok.get('script')!r}"
            )
        raw_params = hello_ok.get("params", {})
        self.server_params = dict(raw_params) if isinstance(raw_params, dict) else {}
        self.sock.settimeout(None)

    @property
    def is_open(self) -> bool:
        return not self._closed.is_set()

    def set_handler(
        self,
        message_type: str,
        handler: Callable[[dict[str, Any]], None],
    ) -> None:
        self._handlers[message_type] = [handler]

    def add_handler(
        self,
        message_type: str,
        handler: Callable[[dict[str, Any]], None],
    ) -> None:
        self._handlers.setdefault(message_type, []).append(handler)

    def send(self, message: dict[str, Any]) -> None:
        if not self.is_open:
            raise ConnectionError("bridge connection is closed")
        with self._send_lock:
            self._send_raw(message)

    def request(
        self,
        method: str,
        args: dict[str, Any] | None = None,
        timeout: float = 5.0,
    ) -> Any:
        if self._reader_thread is None or not self._reader_thread.is_alive():
            raise RuntimeError("start_reader() must be called before request()")
        with self._request_lock:
            self._next_request_id += 1
            request_id = self._next_request_id
            pending = _PendingRequest()
            self._pending[request_id] = pending
        try:
            self.send({
                "type": "request",
                "id": request_id,
                "method": method,
                "args": args or {},
            })
            if not pending.event.wait(timeout):
                raise TimeoutError(f"bridge request {method!r} timed out")
            response = pending.message
        finally:
            with self._request_lock:
                self._pending.pop(request_id, None)

        if response is None:
            raise ConnectionError("bridge connection closed while waiting for response")
        if "error" in response:
            raise BridgeRequestError(str(response["error"]))
        return response.get("result")

    def _send_raw(self, message: dict[str, Any]) -> None:
        line = (json.dumps(message, ensure_ascii=False) + "\n").encode("utf-8")
        self.sock.sendall(line)

    def _recv_one(self) -> dict[str, Any] | None:
        try:
            line = self._reader.readline()
        except OSError:
            return None
        if not line:
            return None
        try:
            message = json.loads(line.decode("utf-8"))
        except (UnicodeDecodeError, json.JSONDecodeError):
            return None
        return message if isinstance(message, dict) else None

    def start_reader(self) -> None:
        if self._reader_thread is not None and self._reader_thread.is_alive():
            return
        self._running = True
        self._reader_thread = threading.Thread(
            target=self._read_loop,
            name=f"mineclient-reader-{self.script}",
            daemon=True,
        )
        self._reader_thread.start()

    def _read_loop(self) -> None:
        while self._running and self.is_open:
            message = self._recv_one()
            if message is None:
                break
            message_type = message.get("type", "")
            if message_type == "response":
                self._complete_request(message)
            handlers = self._handlers.get(message_type, ())
            for handler in handlers:
                try:
                    handler(message)
                except Exception as exception:
                    print(
                        f"[mineclient] handler for {message_type} raised: {exception}",
                        flush=True,
                    )
        self._running = False
        self._closed.set()
        self._fail_pending()

    def wait_closed(self, timeout: float | None = None) -> bool:
        return self._closed.wait(timeout)

    def close(self) -> None:
        self._running = False
        self._closed.set()
        self._fail_pending()
        try:
            self.sock.shutdown(socket.SHUT_RDWR)
        except OSError:
            pass
        try:
            self.sock.close()
        except Exception:
            pass
        reader_thread = self._reader_thread
        if (
            reader_thread is not None
            and reader_thread.is_alive()
            and reader_thread is not threading.current_thread()
        ):
            reader_thread.join(timeout=0.5)
        if reader_thread is None or not reader_thread.is_alive():
            try:
                self._reader.close()
            except Exception:
                pass

    def _complete_request(self, message: dict[str, Any]) -> None:
        request_id = message.get("id")
        if not isinstance(request_id, int):
            return
        with self._request_lock:
            pending = self._pending.get(request_id)
        if pending is None:
            return
        pending.message = message
        pending.event.set()

    def _fail_pending(self) -> None:
        with self._request_lock:
            pending_requests = list(self._pending.values())
        for pending in pending_requests:
            if pending.message is None:
                pending.message = {"error": "bridge connection closed"}
            pending.event.set()
