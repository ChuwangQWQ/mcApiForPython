"""Trigger registration, dynamic hotkeys, event queueing, and main loop."""

from __future__ import annotations

import queue
import threading
import time
from collections.abc import Callable
from typing import Any

from . import params
from . import triggers

TriggerProvider = str | Callable[[], str]


class _LoopingFlag:
    def __bool__(self) -> bool:
        return _running

    def __repr__(self) -> str:
        return f"looping={bool(self)}"


looping = _LoopingFlag()

_handlers: list[TriggerRegistration] = []
_hold_handlers: list[HoldRegistration] = []
_tick_handlers: list[TickRegistration] = []
_loop_handlers: list[LoopRegistration] = []
_loop_threads: list[threading.Thread] = []
_event_queue: queue.Queue[tuple[str, str | int | None, int]] = queue.Queue()
_default_connection: Any = None
_attached_connection: Any = None
_running = False


def set_default_connection(connection: Any) -> None:
    global _default_connection
    _default_connection = connection


def get_default_connection() -> Any:
    return _default_connection


def _resolve_trigger(provider: TriggerProvider) -> tuple[str, str | int | None, int]:
    value = provider() if callable(provider) else provider
    return triggers.parse(str(value))


class TriggerRegistration:
    """A dynamic one-shot hotkey binding."""

    def __init__(self, function: Callable[[], Any], trigger: TriggerProvider) -> None:
        self.function = function
        self.trigger = trigger
        self.active = True

    def set_trigger(self, trigger: TriggerProvider) -> TriggerRegistration:
        self.trigger = trigger
        return self

    def get_trigger(self) -> str:
        return str(self.trigger() if callable(self.trigger) else self.trigger)

    def unregister(self) -> None:
        self.active = False
        try:
            _handlers.remove(self)
        except ValueError:
            pass

    def matches(self, kind: str, target: str | int | None, state: int) -> bool:
        trigger_kind, trigger_target, trigger_state = _resolve_trigger(self.trigger)
        if trigger_state != state:
            return False
        return trigger_kind == "any" or (
            trigger_kind == kind and trigger_target == target
        )

    def __call__(self) -> Any:
        return self.function()


class TickRegistration:
    """A callback invoked once for every Java client tick event."""

    def __init__(self, function: Callable[[], Any]) -> None:
        self.function = function
        self.active = True

    def unregister(self) -> None:
        self.active = False
        try:
            _tick_handlers.remove(self)
        except ValueError:
            pass

    def __call__(self) -> Any:
        return self.function()


class LoopRegistration:
    """A long-running user loop executed while the event loop is active."""

    def __init__(self, function: Callable[[], Any]) -> None:
        self.function = function
        self.active = True

    def unregister(self) -> None:
        self.active = False
        try:
            _loop_handlers.remove(self)
        except ValueError:
            pass

    def __call__(self) -> Any:
        return self.function()


class HoldRegistration:
    """Background action that runs while its trigger is held."""

    def __init__(
        self,
        function: Callable[[], Any],
        trigger: TriggerProvider,
        interval: float | Callable[[], float] = 0.0,
        condition: Callable[[], bool] | None = None,
    ) -> None:
        self.function = function
        self.trigger = trigger
        self.interval = interval
        self.condition = condition
        self.active = True
        self._stop_event = threading.Event()
        self._thread: threading.Thread | None = None
        self.active_source: tuple[str, str | int | None] | None = None

    @property
    def is_running(self) -> bool:
        return self._thread is not None and self._thread.is_alive()

    def set_trigger(self, trigger: TriggerProvider) -> HoldRegistration:
        self.trigger = trigger
        return self

    def get_trigger(self) -> str:
        return str(self.trigger() if callable(self.trigger) else self.trigger)

    def stop(self) -> None:
        self._stop_event.set()
        self.active_source = None

    def unregister(self) -> None:
        self.active = False
        self.stop()
        try:
            _hold_handlers.remove(self)
        except ValueError:
            pass

    def start(self, source: tuple[str, str | int | None]) -> None:
        if self.is_running:
            return
        self._stop_event.clear()
        self.active_source = source
        self._thread = threading.Thread(
            target=self._run,
            name="mineclient-hold",
            daemon=True,
        )
        self._thread.start()

    def _run(self) -> None:
        try:
            while not self._stop_event.is_set():
                connection = _default_connection
                if connection is not None and not connection.is_open:
                    break
                if self.condition is not None and not bool(self.condition()):
                    delay = self.interval() if callable(self.interval) else self.interval
                    self._stop_event.wait(max(0.01, float(delay)))
                    continue
                self.function()
                if self._stop_event.is_set():
                    break
                delay = self.interval() if callable(self.interval) else self.interval
                delay = max(0.0, float(delay))
                if delay > 0.0:
                    self._stop_event.wait(delay)
        except Exception as exception:
            print(
                f"[mineclient] hold handler raised: {exception}",
                flush=True,
            )
        finally:
            self.active_source = None


def register(
    function: Callable[[], Any],
    trigger: TriggerProvider,
) -> TriggerRegistration:
    """Register a dynamic one-shot hotkey; trigger may be a string or provider."""
    if not callable(function):
        raise TypeError("handler must be callable")
    registration = TriggerRegistration(function, trigger)
    _handlers.append(registration)
    return registration


def register_hold(
    function: Callable[[], Any],
    trigger: TriggerProvider,
    *,
    interval: float | Callable[[], float] = 0.0,
    when: Callable[[], bool] | None = None,
) -> HoldRegistration:
    """Run ``function`` repeatedly in a worker while a dynamic hotkey is held."""
    if not callable(function):
        raise TypeError("handler must be callable")
    hold = HoldRegistration(function, trigger, interval, when)
    _hold_handlers.append(hold)
    return hold


def register_tick(function: Callable[[], Any]) -> TickRegistration:
    """Register a callback invoked on each 20Hz client tick."""
    if not callable(function):
        raise TypeError("handler must be callable")
    registration = TickRegistration(function)
    _tick_handlers.append(registration)
    return registration


def register_loop(function: Callable[[], Any]) -> LoopRegistration:
    """Register a user loop started and stopped by loop()."""
    if not callable(function):
        raise TypeError("loop handler must be callable")
    registration = LoopRegistration(function)
    _loop_handlers.append(registration)
    return registration


def get_keys(connection: Any = None) -> set[str]:
    """Return currently pressed canonical keyboard names and mouse labels."""
    from .state import get_input

    try:
        input_state = get_input(
            connection=connection,
            timeout=1.0,
            include_keys=True,
        )
    except (ConnectionError, TimeoutError, RuntimeError):
        return set()
    if not input_state.get("available"):
        return set()
    return set(input_state.get("keys", [])) | set(input_state.get("mouse_labels", []))


def rebind(
    registration: TriggerRegistration | HoldRegistration,
    trigger: TriggerProvider,
) -> TriggerRegistration | HoldRegistration:
    """Change the hotkey of an existing registration."""
    if not isinstance(registration, (TriggerRegistration, HoldRegistration)):
        raise TypeError("registration must come from register() or register_hold()")
    registration.set_trigger(trigger)
    return registration


def _dispatch_event(message: dict[str, Any]) -> None:
    name = message.get("name")
    if name == "key_input":
        _event_queue.put((
            "key",
            message.get("key"),
            int(message.get("state", 0)),
        ))
    elif name == "mouse_input":
        _event_queue.put((
            "mouse",
            message.get("button"),
            int(message.get("state", 0)),
        ))
    elif name == "tick":
        _event_queue.put((
            "tick",
            message.get("tick"),
            int(message.get("timestamp", 0)),
        ))


def _dispatch_param(message: dict[str, Any]) -> None:
    params.apply_external(
        message.get("name"),
        message.get("value"),
    )


def _fire(kind: str, target: str | int | None, state: int) -> None:
    if kind == "tick":
        for registration in list(_tick_handlers):
            if not registration.active:
                continue
            try:
                registration.function()
            except Exception as exception:
                print(
                    f"[mineclient] tick handler raised: {exception}",
                    flush=True,
                )
        return
    _fire_holds(kind, target, state)
    for registration in list(_handlers):
        if not registration.active:
            continue
        try:
            if not registration.matches(kind, target, state):
                continue
            registration.function()
        except Exception as exception:
            print(
                f"[mineclient] handler raised: {exception}",
                flush=True,
            )


def _fire_holds(kind: str, target: str | int | None, state: int) -> None:
    for hold in list(_hold_handlers):
        if not hold.active:
            continue
        if state == 0:
            if hold.active_source == (kind, target):
                hold.stop()
            continue
        if hold.is_running:
            continue
        try:
            trigger_kind, trigger_target, _ = _resolve_trigger(hold.trigger)
        except Exception as exception:
            print(
                f"[mineclient] invalid hold trigger: {exception}",
                flush=True,
            )
            continue
        if (
            (trigger_kind == kind and trigger_target == target)
            or trigger_kind == "any"
        ):
            hold.start((kind, target))


def loop(connection: Any = None) -> None:
    """Run parameter updates and trigger dispatch until the connection closes."""
    global _running, _attached_connection, _default_connection

    if callable(connection):
        if not any(
                registration.active and registration.function is connection
                for registration in _loop_handlers
        ):
            register_loop(connection)
        connection = None

    current = connection or _default_connection
    if current is None:
        raise RuntimeError(
            "no connection: pass Connection to loop() or use mineclient.runner"
        )
    if _default_connection is None:
        _default_connection = current

    if _attached_connection is not current:
        if hasattr(current, "add_handler"):
            current.add_handler("event", _dispatch_event)
            current.add_handler("set_param", _dispatch_param)
            current.add_handler("shutdown", lambda _message: _shutdown())
        else:
            current.set_handler("event", _dispatch_event)
            current.set_handler("set_param", _dispatch_param)
            current.set_handler("shutdown", lambda _message: _shutdown())
        _attached_connection = current

    current.start_reader()
    _running = True
    _loop_threads.clear()
    for registration in list(_loop_handlers):
        if registration.active:
            thread = threading.Thread(
                target=_run_loop_handler,
                args=(registration,),
                name="mineclient-user-loop",
                daemon=True,
            )
            _loop_threads.append(thread)
            thread.start()
    try:
        while _running and current.is_open:
            params.poll_updates()
            try:
                while True:
                    kind, target, state = _event_queue.get_nowait()
                    _fire(kind, target, state)
            except queue.Empty:
                pass
            time.sleep(0.01)
    except KeyboardInterrupt:
        pass
    finally:
        _running = False
        for hold in _hold_handlers:
            hold.stop()
        for thread in _loop_threads:
            thread.join(timeout=0.5)
        _loop_threads.clear()


def _shutdown() -> None:
    global _running
    _running = False
    for hold in _hold_handlers:
        hold.stop()


def _run_loop_handler(registration: LoopRegistration) -> None:
    try:
        registration.function()
    except Exception as exception:
        print(
            f"[mineclient] user loop raised: {exception}",
            flush=True,
        )


def _reset_handlers() -> None:
    """Clear registrations and queued events; intended for unit tests."""
    global _attached_connection
    _handlers.clear()
    for hold in _hold_handlers:
        hold.stop()
    _hold_handlers.clear()
    _tick_handlers.clear()
    _loop_handlers.clear()
    _loop_threads.clear()
    while True:
        try:
            _event_queue.get_nowait()
        except queue.Empty:
            break
    _attached_connection = None
