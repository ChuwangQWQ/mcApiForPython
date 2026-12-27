English | [简体中文](README_ZH.md)

# PyCraft

NeoForge 21.11.48 client mod for Minecraft 1.21.11. The mod bridges the Minecraft
client and local Python scripts over a loopback-only TCP/NDJSON connection.

## Requirements

- To build: JDK 21 and the Gradle wrapper included in this repository
- To run the Windows release JAR: no separate Python installation is required
- To run on Linux/macOS: a local Python 3.14 environment and the `mineclient`
  package from `pyscript/`

Build with:

```powershell
.\gradlew.bat build
```

Run the development client with:

```powershell
.\gradlew.bat runClient
```

## Python environment

The Windows release JAR includes a trimmed Windows x64 Python 3.14.7 runtime and
the complete `mineclient` library. On the first client start, the bundled
runtime is extracted to:

```text
<gameDir>/pycraft/runtime/python-win64/
```

The full tutorials are also installed to `<gameDir>/pycraft/docs/`:

- `USAGE.md` / `USAGE_EN.md`
- `helper.md` / `helper_EN.md`

The runtime is extracted only once per bundle version.

To override the bundled interpreter, set `python.executable` in the mod config
or set the `PYCRAFT_PYTHON` environment variable. The interpreter resolution
order is:

1. `python.executable`
2. `PYCRAFT_PYTHON`
3. the bundled runtime at
   `<gameDir>/pycraft/runtime/python-win64/python.exe` on Windows
4. `<gameDir>/.python/Scripts/python.exe` on Windows, or
   `<gameDir>/.python/bin/python` on Linux/macOS
5. `python` / `python3` from `PATH`

Linux and macOS currently do not bundle an interpreter. They require a system
Python plus the `mineclient/` package inside the script directory.

The config file is created as `config/pycraft-client.toml` under the game
directory:

```toml
[python]
executable = ""
script_dir = "pyscript"
connect_timeout_ms = 10000

[debug]
protocol = false
auto_start_script = ""
```

`auto_start_script` is an optional development hook. Leave it empty normally.

## Bridge smoke test

Place `pyscript/` in the game directory and set `debug.auto_start_script` to
`_echo_test`, then start the client. Stopping a script from the menu or closing
the game disconnects its bridge and terminates the process immediately; scripts
should write durable state continuously instead of relying on a graceful
`shutdown` message.

Expected client log lines include:

```text
Bridge listening on 127.0.0.1:21217
[py:_echo_test] hello_ok: {'type': 'hello_ok', 'script': '_echo_test'}
[py:_echo_test] pong: {'type': 'response', 'id': 1, 'result': {'ok': True, 'pong': ...}}
[py:_echo_test] state: {'type': 'response', 'id': 2, 'result': {}}
```

## Input injection test

Enter a world, copy `pyscript/` into the game directory, and set
`debug.auto_start_script = "_input_test"`. The script:

- holds virtual `W` for two seconds and then releases it;
- sets yaw/pitch to `90/10`;
- applies three relative yaw turns of `15` degrees;
- unlocks rotation so real mouse movement works again.

While the rotation lock is active, moving the real mouse must not change the
camera. After `unlock_rotation`, camera control returns to the mouse.

## State reader test

The bridge listens on fixed localhost port `21217`. After entering a world, run:

```powershell
& 'C:\Python314\python.exe' .\pyscript\_state_test.py
```

The script requests `player`, `level`, `options`, `screen`, `camera`, and `gui`
state, checks block/entity queries, and verifies unknown-scope and oversized
block-query errors.

## Chat push test

Enter a world and run:

```powershell
& 'C:\Python314\python.exe' .\pyscript\_chat_test.py
```

Player chat and `/say` messages should appear in the terminal as `[Player]` and
`[System]` entries. Formatting is stripped from `/tellraw`; ActionBar overlay
messages are intentionally ignored.

## GUI render test

Enter a world and run:

```powershell
& 'C:\Python314\python.exe' .\pyscript\_render_test.py
```

The scene displays a translucent panel, outline, gradient, two text lines, a
horizontal line, and a diamond item. It updates the first text after five
seconds and clears the scene three seconds later.

## Script menu

Enter a world and press `P` to open the script manager. Scripts are discovered
recursively from `pyscript/` under the game directory. First-level folders are
shown as categories in the left sidebar; scripts directly in `pyscript/` are
grouped under `根目录`. `pycraft_runner.py` is reserved infrastructure and is not
listed. Each script card has an on/off switch that immediately starts or stops
the corresponding Python process; right-clicking a card expands or collapses
its inline parameter panel.

The menu is a centered floating window instead of a full-screen menu and uses
the bundled Noto Sans SC font rendered through Java2D at the current GUI scale
rather than Minecraft's built-in font rasterizer. It does not pause the game,
so other scripts and the game world continue running while it is open.

## Script parameters

A script can declare editable parameters in a leading or top-level comment
block:

```python
# __PARAMS__
# {
#   "speed": {"type": "float", "default": 1.0, "min": 0.1, "max": 5.0, "precision": 0.1},
#   "count": {"type": "int", "default": 10, "min": 1, "max": 100},
#   "enabled": {"type": "bool", "default": true},
#   "name": {"type": "string", "default": "default", "max_len": 32},
#   "hotkey": {"type": "key", "default": "W"}
# }
# __END_PARAMS__
```

Right-click a script card to edit its declared values inline. Numeric values
use sliders, booleans use switches, strings use text fields, and `key` values
capture the next keyboard or mouse input. Values are validated and persisted in
`config/pycraft/pyscript_params.toml`. Invalid values retain the previous saved
value.

## Dynamic parameters

The Java process manager starts scripts through `python -m mineclient.runner`.
New processes receive the current parameter snapshot in `PYCRAFT_PARAMS`; for a
running process, saving a valid value sends a `set_param` message for every
declared parameter.

Scripts opt into live updates by registering and polling values in their main
loop:

```python
import threading
from mineclient import params
from mineclient.connection import Connection

live = params.register(speed=1.0, count=10)
stop = threading.Event()
connection = Connection(port=21217, script="_dynamic_param_test")
connection.set_handler(
    "set_param",
    lambda message: params.apply_external(message.get("name"), message.get("value")),
)
connection.set_handler("shutdown", lambda _message: stop.set())
connection.start_reader()

while stop.wait(0.05) is False:
    params.poll_updates()
    print(live.speed, live.count)
```

`poll_updates()` must run on the script main thread. The IPC reader only queues
updates, so values are applied safely between script loop iterations.

## Auto clicker script

`pyscript/clicker.py` is ready to run from the script menu. It declares:

```text
trigger_key  default 后侧键
max_cps      default 12, range 1-50
min_cps      default 8,  range 1-50
```

Holding the trigger injects left-mouse press/release pairs with a random
interval between the configured minimum and maximum CPS. Releasing the trigger
stops clicking. The values can be changed while the script is running.

The script polls the lightweight `get_state(scope="input")` endpoint for mouse
buttons. Keyboard triggers are also supported; that request additionally scans
keyboard state.

## Hot reload and key bindings

The mod recursively watches `pyscript/` and its first-level category folders
with `WatchService`. File events are debounced for 300 ms:

- a new `.py` file is added disabled and receives default parameter values;
- deleting a script stops its process and removes it from the menu while
  preserving its TOML section;
- modifying a script reparses `__PARAMS__`, preserves compatible values,
  resets incompatible values, removes deleted parameters, and restarts a
  running enabled script with the new schema.

When a schema change resets or removes values, the script card shows an amber
indicator. Expanding and collapsing its parameter panel acknowledges the
change and clears the indicator.

`key` parameters are normalized case-insensitively and may optionally restrict
captured bindings:

```json
{"type": "key", "default": "W", "allowed": ["W", "A", "S", "D"]}
```

`ESC` cancels binding capture. A captured key outside `allowed` is rejected and
the previous value remains. Enabled scripts are automatically started after
the player joins a world.

## Minimal event API

Scripts can use the compact event-driven API without creating a connection
manually:

```python
from mineclient import register, loop, press, release, right_click, sleep

def on_side():
    press("c")
    right_click()
    release("c")
    sleep(0.05)

register(on_side, "前侧键")
loop()
```

Real keyboard and mouse press/release events are broadcast by the client
mixins. Virtual input sent from Python is filtered to prevent recursive
handlers. `loop()` dispatches registered handlers on the script thread and
automatically polls dynamic parameters.

`pyscript/_event_api_test.py` is included as a smoke-test script. See
[`helper.md`](helper.md) or [`helper_EN.md`](helper_EN.md) for the complete
Python API reference.
