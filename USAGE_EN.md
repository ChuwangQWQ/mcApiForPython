[简体中文](USAGE.md) | English

# PyCraft Python Scripting Guide

This guide is for users writing scripts directly. It covers starting scripts, declaring
parameters, registering input events, performing keyboard and mouse actions, and handling
hot reloads and shutdown.

For the complete protocol, state fields, and rendering primitives, see
[`helper_EN.md`](helper_EN.md).

## Runtime environment

The Windows x64 release JAR includes a trimmed Python 3.14.7 interpreter and the complete
`mineclient` library. A separate Python installation is not required.

- On the first Minecraft launch, the runtime is extracted to
  `pycraft/runtime/python-win64/`.
- The Chinese and English tutorials are installed to `pycraft/docs/`.
- If `python.executable` or the `PYCRAFT_PYTHON` environment variable is set, that
  interpreter is preferred.
- Otherwise, Windows uses the bundled interpreter first, then the `.python` virtual
  environment or `PATH`.
- Linux and macOS do not currently bundle an interpreter. Install Python 3.14 and keep the
  `mineclient/` package in the script directory.

## Reload and multiple clients

Press `F12` (rebindable in Minecraft Controls) or click `重载` in the script menu header to:

1. stop every running Python script and close the old Bridge;
2. check/reinstall the bundled Python runtime and reload `config/pycraft-client.toml`;
3. start a new Bridge and scan `pyscript/` again;
4. automatically restart every enabled script when the player is in a world.

The Bridge prefers `[python] bridge_port = 21217`. If another client already uses that port,
this instance automatically selects a free port. Launched scripts receive the correct actual
port through `PYCRAFT_PORT`, allowing multiple clients to run side by side. Standalone test
scripts must set `PYCRAFT_PORT` when connecting to a non-first instance.

## 1. Quick start

1. Launch the Minecraft NeoForge client. The first launch installs the bundled Python and
   documentation.
2. Enter a world and press `P` to open the script console.
3. Select a category in the left sidebar.
4. Turn on the switch on the desired script card.
5. Script `stdout` / `stderr` appears in the Minecraft log:

```text
[py:<script-id>] ...
```

Place scripts under `pyscript/` in the game directory:

The script menu appearance can be adjusted in the `[ui]` section of
`config/pycraft-client.toml`:

```toml
[ui]
panel_max_width = 1320
panel_max_height = 960
sidebar_width = 176
sidebar_width_compact = 150
card_height = 48
font_scale = 1.0
ui_scale = 1.20
```

Restart the client after editing. `card_height` accepts `44-96` and `font_scale` accepts
`0.75-1.20`; `ui_scale` accepts `0.60-2.00` and simultaneously scales the entire PyCraft
menu. If the enlarged interface exceeds the physical screen, it automatically contracts to
keep every control visible. PyCraft uses physical pixels for its design canvas, so changing
Minecraft's Interface Size does not change PyCraft's size or element proportions.

```text
pyscript/
├── demo_all_api.py
├── myclicker.py
├── clicker.py
├── _dynamic_param_test.py
├── _event_api_test.py
├── automation/
│   └── builder.py
└── mineclient/                 # Framework package; do not delete
```

- Scripts directly under `pyscript/` are shown under "Root".
- Directories under `pyscript/` become first-level categories on the left.
- A script ID is its relative path without `.py`, such as `automation/builder`.
- `mineclient/` and `pycraft_runner.py` are framework files and are not shown as scripts.

## 2. Minimal script

```python
from mineclient import loop, press, register, release


def on_front_side():
    print("front side button pressed", flush=True)
    press("c")
    release("c")


register(on_front_side, "前侧键")
loop()
```

`mineclient.runner` connects to the Java Bridge automatically, so simple scripts do not need
to create a `Connection` or write their own `while True` loop.

## 3. Script with parameters

```python
from mineclient import TYPES, loop, params, right_click, register, sleep


class PARAM:
    enabled: TYPES.BOOL = True
    delay: TYPES.FLOAT[0.01, 0.5] = 0.05
    mode: TYPES.SELECT["Fast", "Precise"] = "Fast"


live = params.register(PARAM)


def on_side():
    if not live.enabled:
        return
    right_click()
    sleep(live.delay)
    right_click()


register(on_side, "前侧键")
loop()
```

The legacy `# __PARAMS__` comment JSON remains supported whenever the file does not use
`class PARAM`.
Values can be changed dynamically from the parameter panel. `loop()` calls
`params.poll_updates()` automatically, so the handler sees new values on its next run.

Select a script on the left and right-click its card to expand the parameter panel. Right-click
again to collapse it. Changes are automatically saved to:

```text
config/pycraft/pyscript_params.toml
```

## 4. Parameter types

```python
class PARAM:
    switch: TYPES.BOOL = True
    count: TYPES.INT[1, 100] = 10
    speed: TYPES.FLOAT[0.1, 5.0, 0.1] = 1.0
    title: TYPES.STRING[32] = "demo"
    trigger: TYPES.KEY["W", "A", "S", "D"] = "W"
    mode: TYPES.SELECT["Fast", "Balanced", "Precise"] = "Balanced"
```

- `TYPES.INT`: no arguments or `[min, max]`.
- `TYPES.FLOAT`: no arguments, `[min, max]`, or `[min, max, precision]`; precision defaults to
  `0.01`.
- `TYPES.BOOL`: switch; no arguments.
- `TYPES.STRING`: no arguments or `[max_len]`; defaults to `256`.
- `TYPES.KEY`: no arguments or `[allowed_key_1, allowed_key_2, ...]`.
- `TYPES.SELECT`: at least one string option, for example
  `["Fast", "Balanced", "Precise"]`.

Legacy JSON definitions remain unchanged:

```json
{
  "switch":  {"type": "bool", "default": true},
  "count":   {"type": "int", "default": 10, "min": 1, "max": 100},
  "speed":   {"type": "float", "default": 1.0, "min": 0.1, "max": 5.0, "precision": 0.1},
  "title":   {"type": "string", "default": "demo", "max_len": 32},
  "trigger": {"type": "key", "default": "W", "allowed": ["W", "A", "S", "D"]},
  "mode":    {"type": "select", "default": "Balanced", "options": ["Fast", "Balanced", "Precise"]}
}
```

While capturing a `key`:

- Clicking the binding button displays `...`.
- The next keyboard or mouse input is captured.
- `ESC` cancels capture.
- A key outside `allowed` is rejected and the previous value remains.

## 5. Triggers

The `fn` passed to `register(fn, trigger)` must take no arguments.

| Trigger | Meaning |
| --- | --- |
| `"W"` | `W` pressed |
| `"W_release"` | `W` released |
| `"SPACE"` | Space pressed |
| `"左键"` | Left mouse button pressed |
| `"右键"` | Right mouse button pressed |
| `"中键"` | Middle mouse button pressed |
| `"后侧键"` | Mouse4 / back side button pressed |
| `"前侧键"` | Mouse5 / front side button pressed |
| `"任意键"` | Any keyboard or mouse button pressed |
| `"任意键_release"` | Any keyboard or mouse button released |

Mouse aliases:

```text
left / right / middle
mouse4 / x1 / xbutton1 / 侧键1 / 侧键 1
mouse5 / x2 / xbutton2 / 侧键2 / 侧键 2
```

Multiple handlers can be registered for the same trigger and run in registration order.

`任意键` matches both keyboard and mouse input. If an exact trigger and `任意键` both match,
both handlers run.

## 6. Input actions

```python
from mineclient import (
    press,
    release,
    tap,
    mouse_down,
    mouse_up,
    click,
    left_click,
    right_click,
    middle_click,
)
```

Keyboard:

```python
press("W")          # press
release("W")        # release
tap("SPACE", 0.05)  # press, wait, release
```

Mouse:

```python
mouse_down(0)               # press left button
mouse_up(0)                 # release left button
click(0, delay=0.02)        # complete left click
click(1, delay=0.02)        # complete right click
left_click()                # left click
right_click()               # right click
middle_click()              # middle click
```

Mouse button numbers:

```text
0 = left
1 = right
2 = middle
3 = back side button
4 = front side button
```

Keep a short delay in `click()`. If press and release are sent at exactly the same time, the
game may not recognize a valid click.

### 6.1 Continuous actions while held

`register_hold()` starts a background worker while the trigger is held:

```python
from mineclient import loop, register_hold

def tick():
    print("holding", flush=True)

register_hold(tick, "F6", interval=0.1)
loop()
```

The worker runs on a separate thread and does not block the main event loop. It stops when
the trigger is released.

The optional `when=lambda: live.enabled` pauses the worker's action while the condition is
false.

Developers can also write their own loop:

```python
import random
import time
from mineclient import get_keys, left_click, loop, looping
from mineclient import params, register_loop, sleep

live = params.register(max_cps=20, min_cps=10, trigger_key="后侧键")

def main():
    while looping:
        if live.trigger_key in get_keys():
            started = time.monotonic()
            left_click()
            low, high = sorted((max(1, live.min_cps), max(1, live.max_cps)))
            remaining = 1.0 / random.uniform(low, high) - (time.monotonic() - started)
            if remaining > 0:
                sleep(remaining)
        else:
            sleep(0.02)

register_loop(main)
loop(main)
```

The repository's `myclicker.py` uses this pattern. It supports:

- randomized CPS auto-clicking while the trigger is held;
- immediate stop on release;
- changing maximum/minimum CPS while running;
- changing the trigger key while running, with the new key used on the next press.

### 6.2 Dynamic hotkey bindings

`register()` and `register_hold()` both accept dynamic triggers:

```python
from mineclient import params, register, rebind

live = params.register(hotkey="后侧键")
binding = register(on_action, lambda: live.hotkey)

# Without a parameter provider, the binding can also be changed manually:
rebind(binding, "前侧键")
binding.set_trigger("F8")
binding.unregister()
```

Both `TriggerRegistration` and `HoldRegistration` support:

```text
set_trigger(trigger)
get_trigger()
unregister()
```

To actively check a dynamic hotkey at runtime, move the trigger logic into a tick callback:

```python
from mineclient import get_default_connection, loop, params, register_tick

live = params.register(trigger_key="后侧键")
connection = get_default_connection()

def trigger_tick():
    trigger = live.trigger_key
    state = connection.request(
        "get_state",
        {"scope": "input", "keys": True},
    )["input"]
    # Check trigger in state and control actions yourself

register_tick(trigger_tick)
loop()
```

Java broadcasts one `tick` event per client tick, about 20Hz.
`params.poll_updates()` runs before tick callbacks, so a callback sees the latest values for
that tick. Real keyboard/mouse press and release events are still pushed immediately.

Use `register_tick()` for logic that needs a fixed tick frequency.

If you only need to poll a hotkey at your own pace, prefer a long-running loop:

```python
from mineclient import get_keys, left_click, loop, looping
from mineclient import params, register_loop, sleep

live = params.register(trigger_key="后侧键", min_cps=10, max_cps=20)

def main():
    while looping:
        if live.trigger_key in get_keys():
            left_click()
            sleep(1.0 / 15.0)
        sleep(0.03)

register_loop(main)
loop(main)
```

`loop()` starts `main()` in the background while continuing to process IPC, dynamic
parameters, and events. `looping` becomes false when the connection closes. `get_keys()`
returns the latest mouse binding names and keyboard key names, so a change to
`live.trigger_key` is used in the next loop iteration.

`pyscript/demo.py` and `pyscript/myclicker.py` in the repository use this pattern.

## 7. Camera actions

```python
from mineclient import set_rotation, turn_by, unlock_rotation
```

```python
set_rotation(90.0, 10.0)   # set absolute yaw/pitch
turn_by(15.0, 0.0)         # relative rotation
unlock_rotation()          # release the rotation lock
```

Notes:

- `pitch` is clamped to `[-90, 90]`.
- `set_rotation` / `turn_by` lock the real mouse camera input.
- Call `unlock_rotation()` when the action finishes.
- Java cleans up rotation locks and virtual input when a script stops.

Recommended structure:

```python
def on_side():
    set_rotation(90.0, 0.0)
    try:
        # Perform actions
        pass
    finally:
        unlock_rotation()
```

## 8. Full-feature demo script

The repository includes:

```text
pyscript/demo_all_api.py
```

Test triggers:

| Input | Behavior |
| --- | --- |
| `F8` pressed | `press`, `release`, `tap`, `sleep` |
| `F9` released | `mouse_down`, `mouse_up`, `click`, left/right/middle clicks |
| `F6` held/released | `register_hold()` periodic worker |
| `F7` held/released | developer implementation of randomized CPS left-click using `register_hold()` |
| `前侧键` pressed | right-click while a number key is held |
| `后侧键` released | set rotation, relative rotation, unlock |
| Any key pressed/released | log only |
| Every 100 client ticks | `register_tick()` logs a tick |

Demo parameters:

| Parameter | Default | Description |
| --- | --- | --- |
| `actions_enabled` | `true` | When false, handlers only log and do not perform game actions |
| `demo_delay` | `0.05` | Delay between actions |
| `auto_min_cps` | `5` | Minimum CPS for the F7 auto clicker |
| `auto_max_cps` | `10` | Maximum CPS for the F7 auto clicker |

## 9. Event and threading model

The compact API works as follows:

```text
Java broadcasts key_input / mouse_input
        ↓
Connection background reader enqueues events
        ↓
loop() main thread removes events
        ↓
invoke matching register() handlers
```

Handlers run synchronously on the `loop()` main thread:

- `sleep(0.1)` blocks later events for about 100ms.
- Handlers should not contain a long-running loop.
- Handlers should not perform file, network, or lengthy computation.
- Keep handlers to short action sequences.
- `loop()` handles dynamic parameters and the event queue every iteration.

Virtual input from Python's `press()`, `click()`, and similar functions does not trigger
`register()` again. Java filters its own injected input to prevent recursion.

## 10. Dynamic parameters

`params.register()` reads the Java-provided `PYCRAFT_PARAMS` and overrides Python defaults.

```python
live = params.register(speed=1.0, enabled=True)
```

Attribute access:

```python
if live.enabled:
    current = live.speed
```

Local assignment:

```python
live.speed = 2.0
```

Local assignment only changes the current Python process and is not written back to TOML.

`loop()` calls `params.poll_updates()` automatically. If a script uses an explicit
`Connection` without `loop()`, register the IPC handler yourself:

```python
connection.set_handler(
    "set_param",
    lambda message: params.apply_external(
        message.get("name"),
        message.get("value"),
    ),
)
```

Then call this from the script's main loop:

```python
params.poll_updates()
```

## 11. Hot reload and restart

Java recursively watches `pyscript/` and category folders and coalesces rapid save events for
300ms.

New script:

- appears in the script menu automatically;
- starts disabled;
- receives default parameter values from its schema.

Modified script:

- `__PARAMS__` is parsed again;
- compatible parameter values are retained;
- out-of-range or incompatible values fall back to the new defaults;
- new parameters use defaults;
- removed parameters are deleted from the config;
- a running script is stopped and restarted with the new parameters.

Deleted script:

- its running process is stopped;
- it is removed from the menu;
- its TOML parameter section is preserved.

When a parameter is reset or removed, the script card shows a yellow marker. Expand then
collapse the parameter card to acknowledge and clear it.

## 12. Automatic restore

After enabling a script and closing the game, the script starts automatically the next time
you enter a world if:

- `enabled=true`, and
- its schema is valid.

New scripts are not automatically restored; you must enable them manually first.

## 13. Stop behavior

When a script switch is turned off:

1. Parameters and enabled state are already saved.
2. The Bridge connection is closed immediately.
3. Java clears the script's rendered scene, virtual input, and rotation lock.
4. The Python process is terminated in the background.
5. If it is still alive after about 300ms, it is forcefully terminated.

Do not rely on Python `finally` or a `shutdown` callback to save critical data. Persist data
continuously while the script runs, or immediately after important actions.

## 14. Reading game state and explicit Connection

State readers are built into `mineclient.state` and are also exported from the package root:

```python
from mineclient import get_block, get_gui, get_player

player = get_player()
gui = get_gui()
if player.get("available"):
    x, y, z = player["position"]
    block = get_block(int(x), int(y) - 1, int(z))
```

Available functions: `get_state`, `get_player`, `get_level`, `get_options`, `get_screen`,
`get_camera`, `get_gui`, `get_input`, `get_key_mappings`, and `get_block`.

The Bridge reader must already be running. They can be used directly inside
`register_loop()`, `register_tick()`, or compact event handlers. Explicit `Connection`
scripts must call `start_reader()` first.

Declarative scene rendering is built into `mineclient.render` and is also exported from the
package root. It uses the runner-provided default connection automatically, so scripts do not
need to send raw `render` protocol messages:

```python
from mineclient import clear_scene, rect, rect_outline, set_scene, text

set_scene([
    rect(10, 10, 220, 54, "#000000AA"),
    rect_outline(10, 10, 220, 54, "#8F7CFFAA"),
    text(20, 18, "Hello from simplified API", "#FFFFFFFF"),
    text(20, 36, "Rendered by mineclient.render", "#AAAAAAFF"),
])

# Replace or clear the complete scene
clear_scene()
```

Available functions: `set_scene`, `clear_scene`, `rect`, `rect_outline` (alias `outline`),
`gradient`, `text`, `line`, `item`, and `image`. Every function accepts `connection=...`, so
explicit connections are supported too.

### Sending chat messages and commands

```python
from mineclient import send_chat, send_command

send_chat("Hello from a player chat message")
send_command("say This is a server command")
send_command("/say A leading slash is also accepted")
```

- `send_chat()` sends ordinary chat only, accepts at most 256 UTF-16 code units, and cannot
  start with `/`.
- `send_command()` sends a command, accepts an optional leading `/`, and accepts at most 32500
  UTF-16 code units.
- Empty content, newlines, and other control characters are rejected.
- Commands remain subject to server permissions and command rules.
- Sending has no ACK for the server-side result; use chat events or state when a result is
  needed.

Chat event listeners can still use the runner-provided default connection:

```python
from mineclient import get_default_connection

connection = get_default_connection()
connection.set_handler("event", lambda message: print(message, flush=True))
connection.start_reader()
```

To manage a connection yourself:

```python
import os
import threading

from mineclient import params
from mineclient.connection import Connection

live = params.register(enabled=True)
stop = threading.Event()
connection = Connection(
    port=int(os.environ["PYCRAFT_PORT"]),
    script=os.environ["PYCRAFT_SCRIPT"],
)
connection.set_handler(
    "set_param",
    lambda message: params.apply_external(
        message.get("name"),
        message.get("value"),
    ),
)
connection.set_handler("shutdown", lambda _message: stop.set())
connection.start_reader()
```

For all state fields, rendering element arguments, and chat event formats, see
[`helper_EN.md`](helper_EN.md).

## 15. Troubleshooting

### Nothing happens when I press the trigger

1. Confirm the script switch is enabled.
2. Check the Minecraft log for errors from `[py:<script>]`.
3. Confirm the trigger spelling is correct.
4. Confirm the key is in the canonical key table, for example use `LEFT_SHIFT`, not an
   unknown alias.
5. Confirm `actions_enabled=true`.

### A handler triggers recursively

Virtual input injected by `press()` or `click()` does not trigger `register()`. If a handler
still fires or repeats unexpectedly, check whether `"任意键"` is registered, because the
original real input still matches the any-key trigger.

### My script changes are not applied

1. Wait for the 300ms debounce window.
2. Check the log for schema parsing errors.
3. Confirm the file extension is `.py`.
4. Confirm you edited `pyscript/` under the game directory, not another copy under the
   project root.

### Parameter changes have no effect

1. Compact API scripts must call `loop()`.
2. Explicit `Connection` scripts must call `params.poll_updates()`.
3. Confirm the names passed to `params.register()` match `__PARAMS__`.
4. Confirm a valid value was saved; invalid input does not overwrite the old value.

### The rotation lock does not release

Call `unlock_rotation()`. If the script is stopped, Java forcefully clears the global rotation
lock.

### The menu does not show my script

1. The file must be under the game's `pyscript/` directory.
2. The extension must be `.py`.
3. `mineclient/` is treated as a framework directory and is not displayed.
4. Check the client log for script scan and WatchService messages.

### Where are the logs

PyCraft's own logs and script output are written only to:

```text
<gameDir>/logs/pycraft.log
```

They are no longer written to `latest.log`, `debug.log`, or the Minecraft console. Logs roll
daily and keep up to 10 compressed archives.

## 16. Further reading

- [`helper_EN.md`](helper_EN.md): complete Python API and protocol reference.
- [`pyscript/demo_all_api.py`](pyscript/demo_all_api.py): full compact API demo.
- [`pyscript/cps_overlay.py`](pyscript/cps_overlay.py): rolling left/right CPS overlay example.
- [`pyscript/clicker.py`](pyscript/clicker.py): auto clicker example.
- [`pyscript/_dynamic_param_test.py`](pyscript/_dynamic_param_test.py): dynamic parameter example.
- [`pyscript/_event_api_test.py`](pyscript/_event_api_test.py): minimal event API example.
