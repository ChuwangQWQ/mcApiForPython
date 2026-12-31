[简体中文](helper.md) | [English](helper_EN.md)

# Python 脚本开发 Helper

本文档以当前实际实现为准，整理 Python 脚本可使用的全部能力、函数签名、参数要求、返回结构和注意事项。

> `mineclient` 当前正式提供：
>
> - `mineclient.params`
> - `mineclient.connection.Connection`
> - `mineclient.events`
> - `mineclient.actions`
> - `mineclient.chat`
> - `mineclient.render`
> - `mineclient.state`
> - `mineclient.triggers`
> - `mineclient.runner`
>
> 游戏状态读取和声明式渲染已分别由 `mineclient.state`、`mineclient.render` 正式封装，并从
> `mineclient` 顶层导出。

## 1. 运行环境

Java 启动脚本时执行：

```text
python -u -m mineclient.runner --port <port> --script <script-id>
```

Windows x64 分发版中的 `python` 默认指向内置 Python 3.14.7，并已包含
`mineclient`。首次启动会解压到 `pycraft/runtime/python-win64/`；可以通过
`python.executable` 或 `PYCRAFT_PYTHON` 覆盖。Linux/macOS 使用系统 Python
时，需要保留脚本目录下的 `mineclient/`。

工作目录是游戏的 `pyscript/` 目录。脚本通过 `runpy.run_path(..., run_name="__main__")` 执行，因此顶层代码和 `if __name__ == "__main__":` 都可以使用。

环境变量：

| 变量 | 类型 | 含义 |
| --- | --- | --- |
| `PYCRAFT_PORT` | 字符串整数 | 当前客户端实例的实际 Bridge 端口；首选端口为 `21217`，冲突时自动分配 |
| `PYCRAFT_SCRIPT` | 字符串 | 脚本 ID，无 `.py` 后缀；分类脚本形如 `category/name` |
| `PYCRAFT_PARAMS` | JSON 字符串 | 启动时的参数快照，由 Java 从 TOML/默认值生成 |
| `PYCRAFT_CONNECT_TIMEOUT_MS` | 字符串整数 | Python 连接 Bridge 的超时时间 |
| `PYTHONIOENCODING` | `utf-8` | Java 强制设置 |
| `PYTHONUTF8` | `1` | Java 强制设置 |

标准输出和错误输出会被转发到 Minecraft 日志：

```text
[py:<script-id>] ...
```

`mineclient` 只使用 Python 标准库。脚本目录下 `mineclient/` 属于框架目录，不会显示在脚本菜单中。

`mineclient.runner` 会在执行用户脚本前自动创建默认 `Connection`。因此极简事件 API 脚本不需要重复创建连接；旧式显式创建 `Connection` 的脚本仍然兼容。

## 2. 最小脚本模板

```python
# __PARAMS__
# {
#   "enabled": {"type": "bool", "default": true},
#   "delay": {"type": "float", "default": 0.5, "min": 0.1, "max": 5.0, "precision": 0.1}
# }
# __END_PARAMS__

import os
import threading
import time

from mineclient import params
from mineclient.connection import Connection

live = params.register(enabled=True, delay=0.5)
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

try:
    while not stop.is_set() and connection.is_open:
        params.poll_updates()
        if live.enabled:
            print(f"delay={live.delay}", flush=True)
        time.sleep(0.1)
finally:
    connection.close()
```

## 3. 极简事件 API

```python
from mineclient import register, loop, press, release, right_click, sleep

def on_side():
    press("c")
    right_click()
    release("c")
    sleep(0.05)
    press("x")
    right_click()
    release("x")

register(on_side, "前侧键")
loop()
```

### 3.1 注册与主循环

| 函数名 | 签名 | 说明 |
| --- | --- | --- |
| `register` | `(fn, trigger) -> TriggerRegistration` | 注册无参数 handler，trigger 可为字符串或动态 provider |
| `register_hold` | `(fn, trigger, *, interval=0.0, when=None) -> HoldRegistration` | 按住 trigger 时在后台反复执行 fn |
| `register_tick` | `(fn) -> TickRegistration` | 每个客户端 tick（约 20Hz）调用 fn |
| `register_loop` | `(fn) -> LoopRegistration` | 注册由 `loop()` 启动的用户长期循环 |
| `get_keys` | `(connection=None) -> set[str]` | 返回当前键盘键与鼠标绑定名 |
| `looping` | 动态布尔对象 | 用户长期循环的退出条件 |
| `rebind` | `(registration, trigger) -> registration` | 修改已注册绑定的热键 |
| `loop` | `(connection=None) -> None` | 分发事件、更新参数并启动 `register_loop` worker；参数也可直接传一个用户循环函数 |
| `set_default_connection` | `(connection) -> None` | 设置 actions/register 使用的默认连接 |
| `get_default_connection` | `() -> Connection` | 获取默认连接 |

`register()` 注册的 `fn` 由 `loop()` 主线程同步执行。`fn` 中的 `sleep()` 会阻塞后续事件，只适合一次触发后的短动作序列。

### 3.2 Trigger 语法

```text
W                 # W 按下
W_release         # W 释放
SPACE             # 空格按下
左键 / 右键 / 中键
后侧键 / 前侧键
任意键             # 任意键盘或鼠标按下
任意键_release     # 任意键盘或鼠标释放
```

支持的鼠标别名：

```text
left, right, middle
mouse4 / x1 / xbutton1 / 侧键1 / 侧键 1 -> 后侧键
mouse5 / x2 / xbutton2 / 侧键2 / 侧键 2 -> 前侧键
鼠标6, 鼠标7, 鼠标8
```

同一个 trigger 可以注册多个 handler，按注册顺序执行。精确触发和“任意键”同时匹配时，两边都会执行。

### 3.3 动作函数

| 函数名 | 签名 | 说明 |
| --- | --- | --- |
| `press` | `(key) -> None` | 按下键盘键 |
| `release` | `(key) -> None` | 释放键盘键 |
| `tap` | `(key, delay=0.05) -> None` | 按下、等待、释放 |
| `mouse_down` | `(button=0) -> None` | 按下鼠标按钮 |
| `mouse_up` | `(button=0) -> None` | 释放鼠标按钮 |
| `click` | `(button=0, delay=0.02) -> None` | 鼠标按下、等待、释放 |
| `left_click` | `() -> None` | 左键点击 |
| `right_click` | `() -> None` | 右键点击 |
| `middle_click` | `() -> None` | 中键点击 |
| `set_rotation` | `(yaw, pitch) -> None` | 绝对设置视角并锁定 |
| `turn_by` | `(delta_yaw, delta_pitch) -> None` | 相对转动并锁定 |
| `unlock_rotation` | `() -> None` | 解除视角锁定 |
| `sleep` | `(seconds) -> None` | 阻塞当前 handler |

鼠标按钮数字：`0=左键`、`1=右键`、`2=中键`、`3=后侧键`、`4=前侧键`。

### 3.4 极简 API 注意事项

- `fn` 应该只执行一次动作序列，不要把长期 `while True` 写进 handler。
- `click()` 默认保留 20ms 的按下/释放间隔；不建议设为 0。
- `press("c")` 等虚拟输入不会再触发 `register(..., "C")`，Java 侧会过滤 `InputInjector` 发出的事件。
- `loop()` 自动调用 `params.poll_updates()`；动态参数无需手动轮询。
- 极简 API 使用 `add_handler()` 累加事件分发器；低层用户通过 `set_handler("event", ...)` 注册的 handler 不会被覆盖。
- 用户不要在 `loop()` 启动后再次用 `set_handler("event", ...)` 替换事件处理器。
- handler 中不要调用同一个连接的 `request()` 等待响应；请求收发与事件分发共用后台读线程，可能造成自等待。

### 3.5 按住与周期动作

`register_hold()` 用于“按住期间持续做某件事、松开立即停止”：

```python
from mineclient import loop, params, press, register_hold, release

live = params.register(enabled=True)
count = 0

def tick():
    global count
    count += 1
    print("held", count, flush=True)

register_hold(tick, "F6", interval=0.1)
loop()
```

- `function` 在独立 daemon worker 线程运行，不阻塞 `loop()`。
- `trigger` 可以是固定字符串，也可以是 `lambda: live.trigger_key` 这样的动态 provider。
- `interval` 可以是固定秒数，也可以是每次重新求值的 callable。
- `when` 是可选无参数条件 provider；返回 `False` 时保持按住状态但暂停执行。
- 释放按下该 trigger 的原始键/鼠标按钮时停止 worker。
- 修改动态 trigger 后，下一次按下使用新触发键；当前按住状态仍由原按键释放来结束。
- `loop()` 退出、连接关闭或调用 `_reset_handlers()` 时会停止全部 hold worker。
- 返回的 `HoldRegistration` 支持 `.stop()` 和只读属性 `.is_running`。

自动点击器应由开发者使用通用动作自行实现。例如：

```python
import random

from mineclient import loop, mouse_down, mouse_up, params, register_hold, sleep

live = params.register(
    max_cps=20,
    min_cps=10,
    trigger_key="后侧键",
)

CLICK_DELAY = 0.02

def apply_click():
    mouse_down(0)
    sleep(CLICK_DELAY)
    mouse_up(0)

def next_click_delay():
    low_cps, high_cps = sorted((max(1, live.min_cps), max(1, live.max_cps)))
    target_interval = random.uniform(1.0 / high_cps, 1.0 / low_cps)
    return max(0.001, target_interval - CLICK_DELAY)

register_hold(
    apply_click,
    trigger=lambda: live.trigger_key,
    interval=next_click_delay,
)
loop()
```

- 按住时在 `min_cps-max_cps` 区间随机连点。
- 松开后停止。
- 每次点击间隔会重新读取动态 CPS 参数。
- 该实现不会阻塞事件循环，由开发者完全控制按钮、随机算法与间隔。

### 3.6 动态热键绑定

`register()` 与 `register_hold()` 的 `trigger` 都可以是：

```python
# 固定字符串
register(on_action, "F8")

# 每次事件到来时读取的动态 provider
register(on_action, lambda: live.trigger_key)
```

注册函数返回绑定对象，可以显式重绑或注销：

```python
binding = register(on_action, "后侧键")

binding.set_trigger("前侧键")    # 立即更换热键
rebind(binding, "中键")         # 等价快捷函数
binding.get_trigger()           # 读取当前热键
binding.unregister()            # 取消绑定
```

动态 provider 的优势是无需手动调用 `rebind()`：例如 `lambda: live.trigger_key` 会在下一次输入事件到来时自动读取最新参数。

### 3.7 Tick 事件与用户自定义触发逻辑

Java 客户端每 tick 广播：

```python
{"type": "event", "name": "tick", "tick": 12345, "timestamp": 1760000000000}
```

简化 API：

```python
from mineclient import loop, register_tick

def on_tick():
    # 可在此读取动态参数、请求 get_state(input)，由用户自行决定触发条件
    pass

binding = register_tick(on_tick)
loop()
```

`register_tick()` 回调运行在 `loop()` 主线程，因此可以安全调用 `connection.request()`。它在 `params.poll_updates()` 之后执行，能读到本轮最新参数。

动态热键的推荐实现：

```python
def on_tick():
    trigger = live.trigger_key
    input_state = connection.request(
        "get_state",
        {"scope": "input", "keys": True},
    )["input"]
    # 用户自己比较 trigger 与 input_state，决定开始或停止动作
```

这允许运行中直接更换 trigger，并且不需要依赖旧的输入事件绑定。`tick` 约为 20Hz；实际键鼠 press/release 仍由即时 `key_input` / `mouse_input` 事件推送。

### 3.8 用户自定义长期循环

希望自己完全控制触发逻辑时，可以不用 `register()`，改为：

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
loop()
```

也可以直接：

```python
register_loop(main)
loop(main)
```

`loop(main)` 会识别 callable 参数，自动注册并启动该函数作为 daemon worker，同时内部继续处理 IPC、动态参数和事件。

- `looping` 始终反映事件循环是否运行。
- `get_keys()` 通过 `get_state(scope="input", keys=True)` 返回当前鼠标绑定名和键盘规范键名。
- 用户循环在独立线程执行，不阻塞事件分发。
- `loop()` 退出时把 `looping` 设为 false，并等待 worker 退出。
- 该模式可以让脚本每个循环重新读取 `live.trigger_key`，实现真正的运行中热键切换。
- 仓库根目录的 `pyscript/demo.py` 使用这种写法。

## 4. 可直接使用的脚本内 Helper

输入动作、游戏状态读取和渲染已分别在 `mineclient.actions`、`mineclient.state`、
`mineclient.render` 中提供。下面的封装仍可用于显式连接或直接发送底层协议；可以把需要的
内容复制到项目内的共享模块。

```python
from mineclient import params
from mineclient.connection import Connection


# ---------- 状态读取 ----------

def get_state(connection: Connection, scope: str, **args):
    result = connection.request(
        "get_state",
        {"scope": scope, **args},
    )
    return result.get(scope, {})


def get_player(connection: Connection):
    return get_state(connection, "player")


def get_level(
    connection: Connection,
    *,
    limit: int | None = None,
    box: dict | None = None,
    blocks: list | None = None,
):
    args = {}
    if limit is not None:
        args["limit"] = limit
    if box is not None:
        args["box"] = box
    if blocks is not None:
        args["blocks"] = blocks
    return get_state(connection, "level", **args)


def get_options(connection: Connection):
    return get_state(connection, "options")


def get_screen(connection: Connection):
    return get_state(connection, "screen")


def get_camera(connection: Connection):
    return get_state(connection, "camera")


def get_gui(connection: Connection):
    return get_state(connection, "gui")


def get_input(connection: Connection, *, include_keys: bool = False):
    return get_state(connection, "input", keys=include_keys)


# ---------- 输入注入 ----------

def inject_key(connection: Connection, key: str | int, state: int):
    connection.send({
        "type": "inject",
        "action": "key",
        "key": key,
        "state": state,
    })


def key_press(connection: Connection, key: str | int):
    inject_key(connection, key, 1)


def key_release(connection: Connection, key: str | int):
    inject_key(connection, key, 0)


def key_tap(connection: Connection, key: str | int):
    key_press(connection, key)
    key_release(connection, key)


def inject_mouse_button(connection: Connection, button: int, state: int):
    connection.send({
        "type": "inject",
        "action": "mouse_button",
        "button": button,
        "state": state,
    })


def mouse_down(connection: Connection, button: int = 0):
    inject_mouse_button(connection, button, 1)


def mouse_up(connection: Connection, button: int = 0):
    inject_mouse_button(connection, button, 0)


def mouse_click(connection: Connection, button: int = 0):
    mouse_down(connection, button)
    mouse_up(connection, button)


def set_rotation(connection: Connection, yaw: float, pitch: float):
    connection.send({
        "type": "inject",
        "action": "set_rotation",
        "yaw": yaw,
        "pitch": pitch,
    })


def turn_by(connection: Connection, delta_yaw: float, delta_pitch: float):
    connection.send({
        "type": "inject",
        "action": "turn_by",
        "delta_yaw": delta_yaw,
        "delta_pitch": delta_pitch,
    })


def unlock_rotation(connection: Connection):
    connection.send({
        "type": "inject",
        "action": "unlock_rotation",
    })


# ---------- GUI 场景（显式 Connection 版本） ----------

def set_scene(connection: Connection, elements: list[dict]):
    connection.send({
        "type": "render",
        "action": "set_scene",
        "elements": elements,
    })


def clear_scene(connection: Connection):
    connection.send({
        "type": "render",
        "action": "clear",
    })


# ---------- 动态参数 ----------

def attach_live_params(connection: Connection):
    connection.set_handler(
        "set_param",
        lambda message: params.apply_external(
            message.get("name"),
            message.get("value"),
        ),
    )
```

## 5. 参数声明与动态参数

### 5.1 `class PARAM` 紧凑声明

推荐在脚本顶层声明 `PARAM` 类。参数值写在等号右侧，类型和约束写在一行注解中：

```python
from mineclient import TYPES, params


class PARAM:
    enabled: TYPES.BOOL = True
    delay: TYPES.FLOAT[0.10, 10.00] = 0.5
    count: TYPES.INT[1, 100] = 10
    title: TYPES.STRING[32] = "demo"
    hotkey: TYPES.KEY["W", "A", "S", "D"] = "W"
    mode: TYPES.SELECT["快速", "均衡", "精准"] = "均衡"


live = params.register(PARAM)
```

约束：

- `class PARAM` 必须位于顶层。
- 只读取类体第一层缩进中的 `字段: TYPES.类型 = 默认值` 行。
- 每个字段必须写在同一行。
- `params.register(PARAM)` 会读取类字段并应用 `PYCRAFT_PARAMS` 覆盖；也可以继续使用
  `params.register(enabled=..., delay=...)`。
- 修改运行中的脚本仍会重新解析 schema 并重启进程。

`TYPES` 写法：

| 注解 | 等价约束 |
| --- | --- |
| `TYPES.BOOL` | 布尔开关，不接受方括号参数 |
| `TYPES.INT` | 完整 `int` 范围 |
| `TYPES.INT[min, max]` | 整数范围和滑块 |
| `TYPES.FLOAT` | 完整浮点范围，精度 `0.01` |
| `TYPES.FLOAT[min, max]` | 浮点范围，精度默认 `0.01` |
| `TYPES.FLOAT[min, max, precision]` | 指定范围与步长 |
| `TYPES.STRING` | 字符串，最大长度 `256` |
| `TYPES.STRING[max_len]` | 指定最大长度 |
| `TYPES.KEY` | 任意合法键鼠按键 |
| `TYPES.KEY["W", "A"]` | 限制允许捕获的按键 |
| `TYPES.SELECT["快速", "精准"]` | 下拉选择列表，默认值必须在列表中 |

#### 旧版 `__PARAMS__` 注释块（继续支持）

旧脚本仍可在开头或顶层使用严格注释块：

```python
# __PARAMS__
# {
#   "speed":   {"type": "float", "default": 1.0, "min": 0.1, "max": 5.0, "precision": 0.1},
#   "enabled": {"type": "bool",  "default": true},
#   "name":    {"type": "string","default": "default", "max_len": 32},
#   "count":   {"type": "int",   "default": 10, "min": 1, "max": 100},
#   "hotkey":  {"type": "key",   "default": "W", "allowed": ["W", "A", "S", "D"]},
#   "mode":    {"type": "select", "default": "均衡", "options": ["快速", "均衡", "精准"]}
# }
# __END_PARAMS__
```

标记行去掉首尾空白后必须精确等于：

```text
# __PARAMS__
# __END_PARAMS__
```

没有声明块和 `class PARAM` 表示无参数，是合法的。存在声明块或 `PARAM` 类但内容无效时，
脚本仍可运行，但参数面板会显示错误并禁止编辑。两者同时存在时旧版 `__PARAMS__` 优先。

### 5.2 参数类型

旧版 JSON schema 类型：

| `type` | `default` | 可选字段 | 校验规则 |
| --- | --- | --- | --- |
| `int` | 整数，必填 | `min`、`max` | 默认取 `int` 最小/最大范围；值必须在范围内 |
| `float` | 数字，必填 | `min`、`max`、`precision` | `precision` 默认 `0.01`；值必须有限、在范围内且对齐步长 |
| `bool` | `true/false` | 无 | 布尔值 |
| `string` | 字符串 | `max_len` | `max_len` 默认 `256` |
| `key` | 键名字符串 | `allowed` | 键名会规范化；声明 `allowed` 时默认值也必须在集合中 |
| `select` | 选项字符串 | `options` | 选项不能为空或重复；默认值必须是其中一个选项 |

`float` 允许 TOML/UI 传入数字字符串，会转换为 `float`。`int` 同理。

### 5.3 `key` 类型与 `allowed`

紧凑写法：

```python
hotkey: TYPES.KEY["W", "A", "S", "D"] = "W"
```

旧版 JSON 写法：

```json
{
  "type": "key",
  "default": "w",
  "allowed": ["W", "A", "S", "D"]
}
```

- 大小写不敏感，`w` 会规范化为 `W`。
- `ESC` 在捕获时取消，不会写入参数。
- 捕获到不在 `allowed` 中的键时恢复旧值。
- `key` 参数还支持鼠标绑定名称，例如 `后侧键`、`前侧键`，以供 `clicker.py` 使用。
- `key` 注入 IPC 只接受真实键盘键名或数值键码；鼠标按钮必须使用 `action="mouse_button"`。

常用规范键名：

```text
A-Z
0-9
F1-F24
SPACE, ENTER, ESCAPE, TAB, BACKSPACE
INSERT, DELETE, HOME, END, PAGE_UP, PAGE_DOWN
UP, DOWN, LEFT, RIGHT
LEFT_SHIFT, RIGHT_SHIFT
LEFT_CONTROL, RIGHT_CONTROL
LEFT_ALT, RIGHT_ALT
CAPS_LOCK, NUM_LOCK, PRINT_SCREEN, PAUSE, SCROLL_LOCK, MENU
APOSTROPHE, COMMA, MINUS, PERIOD, SLASH, SEMICOLON, EQUAL
LEFT_BRACKET, BACKSLASH, RIGHT_BRACKET, GRAVE_ACCENT
KP_0-KP_9, KP_DECIMAL, KP_DIVIDE, KP_MULTIPLY
KP_SUBTRACT, KP_ADD, KP_ENTER, KP_EQUAL
```

常用别名会自动规范化：

```text
LSHIFT -> LEFT_SHIFT
RSHIFT -> RIGHT_SHIFT
LCTRL -> LEFT_CONTROL
RCTRL -> RIGHT_CONTROL
ESC -> ESCAPE
RETURN -> ENTER
MOUSE4 / 侧键 1 -> 后侧键
MOUSE5 / 侧键 2 -> 前侧键
```

鼠标绑定名称：

```text
左键, 右键, 中键, 后侧键, 前侧键, 鼠标 6, 鼠标 7, 鼠标 8
```

### 5.4 `select` 类型与选项

紧凑写法：

```python
mode: TYPES.SELECT["快速", "均衡", "精准"] = "均衡"
```

旧版 JSON：

```json
{"type": "select", "default": "均衡", "options": ["快速", "均衡", "精准"]}
```

- 点击参数面板中的当前值会展开下拉框。
- 选择一项后立即保存并收起下拉框。
- 选项不能为空、不能重复，默认值必须位于选项列表中。
- 可选值可以是中文、空格或其他显示字符串。

### 5.5 `mineclient.params.register`

```python
live = params.register(
    speed=1.0,
    enabled=True,
    name="default",
    count=10,
    hotkey="W",
)
```

签名：

```python
register(**defaults) -> LiveParams
```

规则：

1. `defaults` 中的参数名应与 `__PARAMS__` 保持一致。
2. Java 提供的 `PYCRAFT_PARAMS` 会覆盖同名 Python 默认值。
3. `PYCRAFT_PARAMS` 中脚本未注册的键会被忽略。
4. 每个进程应只注册一个主要 `LiveParams` 实例。

使用紧凑声明时直接传类：

```python
live = params.register(PARAM)
```

也可以显式覆盖类中的部分默认值：

```python
live = params.register(PARAM, delay=0.25)
```

### 5.6 `LiveParams`

属性读取：

```python
current_speed = live.speed
```

属性写入：

```python
live.speed = 2.0
```

注意：脚本本地写入只修改当前 Python 内存中的值，不会回传 TOML，也不会回传 Java。

方法：

| 函数名 | 签名 | 说明 |
| --- | --- | --- |
| `live.poll_updates` | `() -> int` | 在脚本主线程消费 queued `set_param`，返回成功应用数量 |
| `live.names` | `() -> list[str]` | 返回参数名 |
| `live.snapshot` | `() -> dict` | 返回线程安全的值拷贝 |

未知属性读取或写入会抛出 `AttributeError`。

### 5.7 模块级参数函数

| 函数名 | 签名 | 调用线程 | 说明 |
| --- | --- | --- | --- |
| `params.register` | `(**defaults) -> LiveParams` | 主线程 | 注册并读取 `PYCRAFT_PARAMS` |
| `params.apply_external` | `(name, value) -> None` | IPC 读线程 | 只把更新放入队列，不直接改值 |
| `params.poll_updates` | `() -> int` | 主线程 | 对当前注册对象应用队列更新 |
| `params.current` | `() -> LiveParams \| None` | 任意 | 获取最近注册对象 |

正确模式：

```python
connection.set_handler(
    "set_param",
    lambda message: params.apply_external(
        message.get("name"),
        message.get("value"),
    ),
)

while connection.is_open:
    params.poll_updates()
    speed = live.speed
    ...
```

不要在 IPC 读线程直接修改 `LiveParams`。参数更新应在脚本主循环中统一生效。

### 5.8 保存和生效时机

- 新启动脚本：当前 TOML 值通过 `PYCRAFT_PARAMS` 注入。
- 运行中脚本：参数面板保存时，Java 对全部 schema 参数发送 `set_param`。
- 滑块：松开鼠标时保存。
- 布尔开关和键捕获：立即保存。
- 文本框：按回车、失焦、折叠卡片或关闭菜单时保存。
- `key` 和参数名都使用字符串；非法值不会覆盖旧值。
- TOML 路径：`config/pycraft/pyscript_params.toml`。

## 6. `mineclient.connection.Connection`

### 6.1 构造

```python
connection = Connection(
    port=int(os.environ["PYCRAFT_PORT"]),
    script=os.environ["PYCRAFT_SCRIPT"],
    timeout=10.0,
)
```

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `port` | `int` | 是 | Bridge 端口 |
| `script` | `str` | 是 | 必须是当前脚本 ID |
| `timeout` | `float` | 否 | 连接和握手超时，默认 `10.0` 秒 |

构造过程会同步发送 `hello` 并等待 `hello_ok`。握手失败会抛出 `RuntimeError`。

握手成功后：

```python
connection.server_params  # hello_ok.params 的快照
connection.script         # 当前脚本 ID
```

### 6.2 方法和属性

| 成员 | 签名 | 说明 |
| --- | --- | --- |
| `set_handler` | `(message_type, handler) -> None` | 注册消息回调；回调在后台读线程执行 |
| `add_handler` | `(message_type, handler) -> None` | 追加回调，不覆盖同类型已有回调 |
| `start_reader` | `() -> None` | 启动后台读线程，必须在 `request()` 前调用 |
| `send` | `(message: dict) -> None` | 线程安全发送一条 JSON；无返回值 |
| `request` | `(method, args=None, timeout=5.0) -> Any` | 同步请求并返回 `result`；需要读线程已启动 |
| `is_open` | 属性 | 连接是否仍打开 |
| `wait_closed` | `(timeout=None) -> bool` | 等待连接关闭 |
| `close` | `() -> None` | 关闭连接并唤醒等待中的请求 |

异常：

| 异常 | 场景 |
| --- | --- |
| `BridgeRequestError` | Java 返回 `error` response |
| `TimeoutError` | 请求超时 |
| `ConnectionError` | 发送时或请求过程中连接关闭 |
| `RuntimeError` | 握手失败，或未启动读线程就调用 `request()` |

`request()` 只接受 Java 当前实现的 `get_state`：

```python
player = connection.request(
    "get_state",
    {"scope": "player"},
).get("player", {})
```

`send()` 用于无 ACK 的单向操作：`inject`、`render`。这些操作只会异步排到 Minecraft 主线程执行；发送成功不代表游戏动作已经完成。

### 6.3 回调线程注意

`set_handler` 回调由后台读线程执行：

- 可以使用 `params.apply_external()`。
- 可以把事件放入 `queue.Queue`，由主循环消费。
- 不要做耗时阻塞操作。
- **不要在回调中调用同一个 `connection.request()`**。响应也由该读线程处理，会造成自等待死锁。

## 7. 状态读取

### 7.0 内置 `mineclient.state` API

所有函数默认使用 runner 创建的连接，也可以传 `connection=...`。

| 函数名 | 签名 | 说明 |
| --- | --- | --- |
| `get_state` | `(scope, *, connection=None, timeout=5.0, **args)` | 通用请求 |
| `get_player` | `(*, connection=None, timeout=5.0)` | 玩家状态 |
| `get_level` | `(*, connection=None, timeout=5.0, limit=None, box=None, blocks=None)` | 世界状态 |
| `get_options` | `(*, connection=None, timeout=5.0)` | 游戏选项 |
| `get_screen` | `(*, connection=None, timeout=5.0)` | 当前 Screen |
| `get_camera` | `(*, connection=None, timeout=5.0)` | 相机状态 |
| `get_gui` | `(*, connection=None, timeout=5.0)` | GUI 尺寸 |
| `get_input` | `(*, connection=None, timeout=5.0, include_keys=False)` | 键鼠输入状态 |
| `get_key_mappings` | `(*, connection=None)` | `映射名 -> 当前绑定` |
| `get_block` | `(x, y, z, *, connection=None)` | 单个方块查询 |

示例：

```python
from mineclient import get_block, get_player

player = get_player()
if player.get("available"):
    x, y, z = player["position"]
    block = get_block(int(x), int(y) - 1, int(z))
```

状态函数内部调用 `connection.request()`，要求后台 reader 已启动：

- 在 `register_loop()` / `register_tick()` / 简化事件 handler 中可直接调用。
- 使用显式 `Connection` 时，先调用 `connection.start_reader()`。
- 不要在连接创建前直接于脚本顶层读取状态。

统一入口：

```python
connection.request(
    "get_state",
    {"scope": "<scope>", ...},
)
```

返回结构：

```python
{"<scope>": { ... }}
```

所有请求都调度到 Minecraft 主线程读取。调用频率越高，对客户端主线程压力越大，脚本应自行控制轮询频率。

### 7.1 `scope="player"`

```python
player = get_player(connection)
```

无额外参数。

可用字段：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `available` | `bool` | 不在世界/玩家未加载时为 `false` |
| `position` | `[float, float, float]` | 玩家坐标，保留 3 位小数 |
| `yaw` / `pitch` | `float` | 视角角度，保留 2 位小数 |
| `velocity` | `[float, float, float]` | 当前速度向量 |
| `on_ground` | `bool` | 是否着地 |
| `in_water` | `bool` | 是否在水中 |
| `fall_flying` | `bool` | 是否鞘翅飞行 |
| `sprinting` | `bool` | 是否疾跑 |
| `sneaking` | `bool` | 是否潜行 |
| `health` / `max_health` | `float` | 当前/最大生命值 |
| `food` | `int` | 饥饿值 |
| `saturation` | `float` | 饱和度 |
| `air_supply` | `int` | 氧气值 |
| `armor` | `int` | 护甲值 |
| `experience_level` | `int` | 经验等级 |
| `experience_progress` | `float` | 当前等级进度 |
| `total_experience` | `int` | 总经验 |
| `uuid` | `str` | 玩家 UUID |
| `name` | `str` | 计分板名称 |
| `permission_level` | `int` | 权限等级 0-4 |
| `main_hand` | `dict \| None` | 主手物品 |
| `off_hand` | `dict \| None` | 副手物品 |
| `inventory` | `list[dict]` | 非空背包槽位 |

物品对象：

```python
{
    "item": "minecraft:diamond",
    "count": 4,
    "custom_name": "可选字段",
    "slot": 0,  # 仅 inventory / screen slots 中存在
}
```

空手为 `None`。背包只返回非空槽位；Java 侧不暴露 NBT、附魔列表等详细信息。

### 7.2 `scope="level"`

```python
level = get_level(
    connection,
    limit=50,
    box={
        "x1": -16.0, "y1": 60.0, "z1": -16.0,
        "x2": 16.0, "y2": 90.0, "z2": 16.0,
    },
    blocks=[[0, 64, 0], {"x": 1, "y": 64, "z": 0}],
)
```

可选参数：

| 参数 | 类型 | 限制 | 说明 |
| --- | --- | --- | --- |
| `limit` | `int` | `>=1`，内部最大 200 | 实体数量上限 |
| `box` | `dict` | 六个数 | `x1,y1,z1,x2,y2,z2` 浮点边界 |
| `blocks` | `list` | 最多 4096 项 | 每项为 `[x,y,z]` 或 `{x,y,z}` 整数 |

不传 `box` 时查询玩家周围 64 格实体。返回可用字段：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `available` | `bool` | 世界是否可用 |
| `dimension` | `str` | 维度 ID |
| `day_time` | `int` | 世界时间 |
| `rain_level` / `thunder_level` | `float` | 0-1 天气强度 |
| `sea_level` | `int` | 海平面高度 |
| `min_build_height` | `int` | 最低建筑高度 |
| `max_build_height` | `int` | 最高建筑高度（上限） |
| `entities` | `list[dict]` | 实体摘要 |
| `blocks` | `list[dict]` | 仅在请求 `blocks` 时存在 |

实体摘要字段：

```text
id, uuid, type, position, yaw, pitch
health, max_health  # LivingEntity 才有
player_name         # 玩家实体才有
```

方块查询结果字段：

```text
x, y, z, block, brightness
```

`brightness` 是方块光照亮度，不是天空光照。实体摘要不包含 NBT、装备、 AI 或容器内容。

### 7.3 `scope="options"`

```python
options = get_options(connection)
```

字段：

```text
available, fov, sensitivity, render_distance, gamma
gui_scale, attack_indicator, key_mappings
```

`key_mappings` 每项：

```python
{"name": "key.attack", "bound": "key.mouse.left"}
```

`name` 是按键映射翻译键，`bound` 是 Minecraft 物理键名。仅可读取，不能通过此接口修改设置。

### 7.4 `scope="screen"`

```python
screen = get_screen(connection)
```

字段：

```text
available, type, title, is_container
```

容器界面还会返回：

```text
container_size
slots: [{item, count, custom_name?, slot, x, y}, ...]
```

`slots` 只包含非空槽位。该接口只读，不执行点击、拖拽、Shift 移动或关闭界面。

### 7.5 `scope="camera"`

```python
camera = get_camera(connection)
```

字段：

```text
available, position, yaw, pitch, detached, fov
```

相机与玩家视角分开。`detached=true` 时相机坐标可能与玩家不同。

### 7.6 `scope="gui"`

```python
gui = get_gui(connection)
```

字段：

| 字段 | 说明 |
| --- | --- |
| `available` | 窗口是否可用 |
| `gui_width` / `gui_height` | 逻辑 GUI 坐标尺寸；渲染场景使用该坐标系 |
| `gui_scale` | 当前 GUI 缩放 |
| `screen_width` / `screen_height` | 实际窗口像素尺寸 |

### 7.7 `scope="input"`

```python
mouse = get_input(connection)
full = get_input(connection, include_keys=True)
```

参数：

| 参数 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `keys` | `bool` | `false` | 是否扫描并返回当前按下的键盘键 |

返回字段：

```python
{
    "available": True,
    "mouse_buttons": [0, 3],
    "mouse_labels": ["左键", "后侧键"],
    "keys": ["W", "LEFT_SHIFT"]  # 仅 keys=True 时实际扫描
}
```

鼠标按钮编号：

| 编号 | 名称 |
| --- | --- |
| `0` | 左键 |
| `1` | 右键 |
| `2` | 中键 |
| `3` | 后侧键 |
| `4` | 前侧键 |
| `5-7` | 鼠标 6-8 |

键盘状态会逐个查询键码，默认关闭。只有触发键是键盘键时才传 `keys=True`。

## 8. 输入注入

输入注入采用单向 `inject` 消息，没有 ACK。Java 会把动作调度到 Minecraft 主线程执行。

### 8.1 键盘

```python
connection.send({
    "type": "inject",
    "action": "key",
    "key": "W",  # 键名或 GLFW 整数键码
    "state": 1,
})
```

`state`：

| 值 | 含义 |
| --- | --- |
| `0` | 释放 |
| `1` | 按下 |
| `2` | 重复/保持按下（键盘） |

要求：

- `key` 可以是键名字符串或非负整数值。
- 键名按 `KeyNames` 规范化。
- 鼠标绑定名称不能用于 `action="key"`。
- 发出按下后必须配对释放，或依赖脚本停止时 Java 的全局清理。

### 8.2 鼠标按钮

```python
connection.send({
    "type": "inject",
    "action": "mouse_button",
    "button": 0,
    "state": 1,
})
```

- `button` 必须是非负整数；常用 `0/1/2/3/4`。
- `state` 只允许 `0` 释放、`1` 按下。
- 一次点击通常连续发送 `1` 和 `0`。

### 8.3 视角控制

绝对设置：

```python
set_rotation(connection, 90.0, 10.0)
```

相对转动：

```python
turn_by(connection, 15.0, 0.0)
```

解除锁定：

```python
unlock_rotation(connection)
```

规则：

- 单位都是度。
- `pitch` 会被限制到 `[-90, 90]`。
- `set_rotation` 和 `turn_by` 会启用全局视角锁定，阻止真实鼠标输入覆盖目标视角。
- 完成自动转向后应调用 `unlock_rotation()`。
- `VirtualInput` 和 `RotationController` 是全局状态，一个脚本停止时会清理所有脚本的虚拟输入和视角锁定。

## 9. GUI 渲染场景

### 9.1 设置与清除

简化 API 已从 `mineclient` 顶层导出 `set_scene`、`clear_scene` 和全部元素构造函数。runner
会自动提供默认连接，因此普通脚本不需要取得 `Connection`：

```python
from mineclient import (
    clear_scene,
    gradient,
    image,
    item,
    line,
    rect,
    rect_outline,
    set_scene,
    text,
)

set_scene([
    rect(10, 10, 200, 70, "#000000AA"),
    rect_outline(10, 10, 200, 70, "#FFFFFFFF"),
    gradient(12, 12, 196, 8, "#FF0000FF", "#0000FFFF"),
    text(20, 24, "Hello from Python", "#FFFFFFFF"),
    line(10, 56, 210, 56, "#FF00FFFF"),
    item(18, 58, "minecraft:diamond", 1),
])

clear_scene()
```

通用签名：

| 函数 | 签名 | 说明 |
| --- | --- | --- |
| `set_scene` | `(elements, *, connection=None) -> None` | 全量替换当前脚本场景 |
| `clear_scene` | `(*, connection=None) -> None` | 清除当前脚本场景 |
| `rect` | `(x, y, width, height, color="#FFFFFFFF") -> dict` | 实心矩形 |
| `rect_outline` / `outline` | `(x, y, width, height, color="#FFFFFFFF") -> dict` | 矩形描边 |
| `gradient` | `(x, y, width, height, top_color, bottom_color) -> dict` | 垂直渐变 |
| `text` | `(x, y, text, color="#FFFFFFFF", *, shadow=True, align="left") -> dict` | 文本 |
| `line` | `(x1, y1, x2, y2, color="#FFFFFFFF") -> dict` | 水平或垂直线 |
| `item` | `(x, y, item, count=1) -> dict` | 物品图标 |
| `image` | `(x, y, width, height, texture, *, texture_width=None, texture_height=None) -> dict` | 客户端纹理 |

`set_scene()` 会把元素浅复制为标准字典列表后发送。`connection=...` 可覆盖 runner 的默认连接。
颜色、尺寸、对齐、物品数量等构造参数由 Python 侧提前校验；直接传入的自定义元素字典仍由
Java 逐项解析，非法元素会被丢弃并写日志。

显式连接版本：

```python
from mineclient.render import set_scene, clear_scene

set_scene(elements, connection=connection)
clear_scene(connection=connection)
```

底层消息：

```python
connection.send({
    "type": "render",
    "action": "set_scene",
    "elements": [...],
})

connection.send({
    "type": "render",
    "action": "clear",
})
```

注意：

- `set_scene` 是**全量替换**，不是增量更新。
- Java 每帧按 `elements` 数组顺序重绘。
- 只在场景发生变化时发送，不要每帧重复发送相同场景。
- 坐标使用 `get_gui()["gui_width"]`、`gui_height` 的逻辑坐标。
- 单个非法元素会被丢弃并记录日志，其他合法元素仍可显示。
- 连接断开或脚本停止时 Java 会自动清除该脚本场景。
- 当前 `text` 渲染原语使用 Minecraft 原版字体；脚本菜单 UI 的 Java2D 字体不会自动用于场景文本。

### 9.2 颜色

颜色字符串支持：

```text
#RRGGBB
#RRGGBBAA
```

`RR/GG/BB/AA` 都是十六进制。`AA` 是透明度，`00` 全透明，`FF` 不透明。

### 9.3 元素类型

#### `rect`

```python
rect(10, 10, 200, 70, "#000000AA")
# {"kind": "rect", "x": 10, "y": 10, "w": 200, "h": 70, "color": "#000000AA"}
```

必填：`x,y,w,h,color`；`w/h >= 0`。

#### `rect_outline` / `outline`

```python
rect_outline(10, 10, 200, 70, "#FFFFFFFF")
# {"kind": "rect_outline", "x": 10, "y": 10, "w": 200, "h": 70, "color": "#FFFFFFFF"}
```

`outline` 是 `rect_outline` 的别名。

#### `gradient`

```python
gradient(12, 12, 196, 8, "#FF0000FF", "#0000FFFF")
```

底层字典支持别名 `color1` / `color2`。当前是垂直线性渐变。

#### `text`

```python
text(20, 24, "Hello from Python", "#FFFFFFFF", shadow=True, align="left")
```

可选：

- `shadow` 默认 `true`。
- `align` 默认 `left`，可用 `left/center/right`。
- `x` 是文本对齐基准点。

#### `line`

```python
line(10, 56, 210, 56, "#FF00FFFF")
```

只支持水平线或垂直线。`line()` 遇到对角线会直接抛出 `ValueError`；直接发送底层字典时，
该元素会被 Java 丢弃。

#### `item`

```python
item(18, 58, "minecraft:diamond", 1)
```

`count` 默认 `1`，范围 `1-99`。`item` 必须是已注册物品 ID。

#### `image`

```python
image(
    0, 0, 64, 64,
    "pycraft:textures/gui/example.png",
    texture_width=64,
    texture_height=64,
)
```

字段：

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `texture` | 是 | 可加载的资源纹理 Identifier |
| `w` / `h` | 是 | 绘制尺寸，非负 |
| `texture_width` / `texture_height` | 否 | 当前 UV 计算使用；默认等于 `w/h` |

当前实现按 `min(1, w/texture_width)` 与 `min(1, h/texture_height)` 计算采样终点。若要完整显示纹理，建议令 `w >= texture_width` 且 `h >= texture_height`，或与纹理尺寸保持一致。

不支持 `file://` 或任意本地路径图片，只能使用客户端资源管理器可加载的纹理 ID。

## 10. 事件与推送

### 10.1 聊天事件

先注册回调，再启动读线程：

```python
def on_message(message):
    if message.get("type") != "event" or message.get("name") != "chat":
        return
    print(message["text"])

connection.set_handler("event", on_message)
connection.start_reader()
```

聊天 payload：

```python
{
    "type": "event",
    "name": "chat",
    "text": "纯文本内容",
    "is_player": True,
    "is_system": False,
    "timestamp": 1760000000000,
    "sender_uuid": "可选，仅玩家消息有",
}
```

字段：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `text` | `str` | 去除样式后的纯文本 |
| `is_player` | `bool` | 是否玩家聊天 |
| `is_system` | `bool` | 是否系统消息 |
| `timestamp` | `int` | Java 毫秒时间戳 |
| `sender_uuid` | `str` | 仅玩家聊天存在 |

限制：

- 所有聊天事件广播给所有已连接脚本。
- 不包含玩家自己正在发送的聊天输入。
- 不包含 ActionBar。
- 不包含标题/副标题。
- 当前没有从 Python 发送聊天消息的接口。
- Java 不保存聊天历史。

### 10.2 动态参数事件

```python
{"type": "set_param", "script": "...", "name": "speed", "value": 2.5}
```

处理器应调用：

```python
params.apply_external(message.get("name"), message.get("value"))
```

然后由主线程 `params.poll_updates()` 应用。

### 10.3 `ping`

`Connection.request()` 当前只发送 `request/get_state`，没有独立的 `ping()` 方法。需要时可以直接发送并处理 `response`：

```python
def on_response(message):
    if message.get("id") == 9001:
        print(message.get("result"))

connection.set_handler("response", on_response)
connection.send({"type": "ping", "id": 9001})
```

Java 返回：

```python
{
    "type": "response",
    "id": 9001,
    "result": {"ok": True, "pong": 1760000000000},
}
```

### 10.4 键盘与鼠标输入事件

真实键盘/鼠标事件由 Java 推送给所有连接：

```python
{"type": "event", "name": "key_input", "key": "W", "state": 1, "timestamp": 1760000000000}
{"type": "event", "name": "mouse_input", "button": 3, "state": 1, "timestamp": 1760000000000}
```

`state`：`1` 按下、`0` 释放。长按重复（GLFW repeat）不会推送。

另外，`event` 中还存在：

```python
{"type": "event", "name": "tick", "tick": 12345, "timestamp": 1760000000000}
```

`tick` 是客户端 20Hz 周期事件，`tick` 字段单调递增。

`mineclient.loop()` 会消费这些事件并分发到 `register()` 注册的 handler。Python 通过 `press()` / `click()` 注入的虚拟输入带有 `InputInjector` 线程标记，不会再次推送，避免递归触发。

### 10.5 其他消息

| 消息 | 当前状态 |
| --- | --- |
| `hello` | `Connection` 构造时自动发送 |
| `hello_ok` | `Connection` 构造时自动消费，参数进入 `server_params` |
| `response` | `Connection.request()` 内部消费 |
| `shutdown` | `Connection` 可以注册 handler，但当前手动停止采用立即断连/终止，不保证收到 |
| `reload` | 协议常量保留，当前不会自动发送 |

不要依赖 Python `finally` 或 `shutdown` 回调保存关键状态。脚本应持续写入持久数据。

完整 PyCraft 重载由客户端完成：按 `F12` 或点击脚本菜单中的“重载”。旧脚本进程和 Bridge
会被停止，随后重新加载配置、扫描目录并恢复已启用脚本。该操作不通过 Python `reload` 协议
消息触发。

### 10.6 发送聊天消息与指令

`mineclient.chat` 提供发送当前玩家聊天和指令的函数，并已在 `mineclient` 顶层导出：

```python
from mineclient import send_chat, send_command

send_chat("你好，这是 Python 发送的聊天消息")
send_command("say 这是服务器指令")
send_command("/say 前导斜杠也可以")
```

签名：

| 函数 | 签名 | 说明 |
| --- | --- | --- |
| `send_chat` | `(message, *, connection=None) -> None` | 以当前玩家身份发送普通聊天消息 |
| `send_command` | `(command, *, connection=None) -> None` | 以当前玩家身份发送指令，`/` 可省略 |

规则：

- 必须处于世界中且玩家已经连接到服务器。
- 消息会在 Minecraft 主线程排队发送。
- `send_chat()` 只发送普通聊天，不能以 `/` 开头；普通聊天最长为 256 个 UTF-16 单元。
- `send_command()` 会移除可选的前导 `/`，再调用 `ClientPacketListener.sendCommand()`；
  最长 32500 个 UTF-16 单元。
- 两者都不允许空内容、换行或其他控制字符。
- 指令仍受服务器权限、游戏规则和命令解析限制。
- 发送是单向操作，没有服务器执行结果的 ACK。
- 传入 `connection=...` 可用于显式 `Connection` 脚本。

## 11. 脚本目录、热加载与自动恢复

### 11.1 目录分类

```text
pyscript/
├── clicker.py                 # 分类：根目录
├── _dynamic_param_test.py     # 分类：根目录
├── automation/
│   └── builder.py             # 分类：automation
├── combat/
│   └── target_assist.py       # 分类：combat
└── mineclient/                # 框架目录，不显示
```

- 左侧一级目录来自 `pyscript/` 的直接子目录。
- `pyscript/` 根目录脚本归入“根目录”。
- 更深的子目录会归入同一个一级分类。
- 脚本 ID 是相对 `pyscript/` 的路径，去掉 `.py`，并使用 `/`：

```text
clicker
automation/builder
combat/target_assist
```

`PYCRAFT_SCRIPT`、握手 `script` 字段和 `Connection(..., script=...)` 必须使用完整脚本 ID。

### 11.2 热加载

Java 递归监听脚本目录，并对同一路径应用 300ms debounce。

新建脚本：

- 参数使用 schema 默认值。
- `enabled` 强制为 `false`。
- 菜单自动出现，用户需要手动开启。

修改脚本：

- 解析新 schema。
- 兼容参数值保留。
- 超范围或不兼容值回退新默认值。
- 删除的参数从配置移除。
- 新增参数使用默认值。
- 运行中的脚本会停止并按新参数重启。
- 如果 reset/remove 发生，脚本卡片显示黄色标记；展开并折叠参数面板后确认清除。

删除脚本：

- 运行中的进程被停止。
- 脚本从菜单移除。
- TOML 配置节保留，方便误删恢复。

### 11.3 自动恢复

玩家登录世界后，`enabled=true` 且 schema 正常的脚本会自动启动。

脚本崩溃或连接意外断开时：

- Java 清理该脚本的渲染场景、虚拟输入和视角锁定。
- 菜单保留开启状态，但运行状态显示停止。
- 用户关闭再开启开关可重新启动。

## 12. 常见组合模式

### 12.1 等待玩家进入世界

```python
while connection.is_open:
    player = get_player(connection)
    if player.get("available"):
        break
    time.sleep(0.25)
```

### 12.2 读取背包物品

```python
player = get_player(connection)
if player.get("available"):
    for stack in player.get("inventory", []):
        print(stack["slot"], stack["item"], stack["count"])
```

### 12.3 查询周围实体

```python
level = get_level(
    connection,
    limit=30,
    box={
        "x1": player["position"][0] - 16,
        "y1": player["position"][1] - 8,
        "z1": player["position"][2] - 16,
        "x2": player["position"][0] + 16,
        "y2": player["position"][1] + 8,
        "z2": player["position"][2] + 16,
    },
)
```

### 12.4 连续点击

```python
mouse_down(connection, 0)
time.sleep(0.05)
mouse_up(connection, 0)
```

发送按下和释放只表示动作进入主线程队列，脚本中的 `time.sleep` 控制消息发送间隔，不保证 Minecraft 帧与时间完全精确。

### 12.5 临时视角锁定

```python
set_rotation(connection, 90.0, 10.0)
try:
    # 执行动作
    pass
finally:
    unlock_rotation(connection)
```

脚本被立即终止时可能来不及执行 `finally`，但 Java 停止流程会统一解除视角锁定。

## 13. 综合示例

```python
# __PARAMS__
# {
#   "enabled": {"type": "bool", "default": true},
#   "label":   {"type": "string", "default": "Helper Demo", "max_len": 32},
#   "interval":{"type": "float", "default": 0.25, "min": 0.05, "max": 2.0, "precision": 0.05}
# }
# __END_PARAMS__

import os
import threading
import time

from mineclient import params
from mineclient.connection import Connection

live = params.register(enabled=True, label="Helper Demo", interval=0.25)
stop = threading.Event()
chat_buffer = []

connection = Connection(
    port=int(os.environ["PYCRAFT_PORT"]),
    script=os.environ["PYCRAFT_SCRIPT"],
)
connection.set_handler(
    "set_param",
    lambda message: params.apply_external(message.get("name"), message.get("value")),
)
connection.set_handler(
    "event",
    lambda message: chat_buffer.append(message.get("text", ""))
    if message.get("name") == "chat"
    else None,
)
connection.set_handler("shutdown", lambda _message: stop.set())
connection.start_reader()

try:
    while not stop.is_set() and connection.is_open:
        params.poll_updates()

        player_result = connection.request("get_state", {"scope": "player"})
        player = player_result.get("player", {})
        if not player.get("available"):
            time.sleep(0.25)
            continue

        lines = [
            {
                "kind": "rect",
                "x": 10, "y": 10, "w": 220, "h": 44,
                "color": "#000000AA",
            },
            {
                "kind": "text",
                "x": 18, "y": 16,
                "text": live.label,
                "color": "#FFFFFFFF",
            },
            {
                "kind": "text",
                "x": 18, "y": 32,
                "text": f"{player['position'][0]:.1f}, {player['position'][2]:.1f}",
                "color": "#AAAAAAFF",
            },
        ]
        connection.send({
            "type": "render",
            "action": "set_scene",
            "elements": lines if live.enabled else [],
        })

        for chat in chat_buffer:
            print(f"chat: {chat}", flush=True)
        chat_buffer.clear()
        time.sleep(live.interval)
finally:
    if connection.is_open:
        connection.send({"type": "render", "action": "clear"})
    connection.close()
```

## 14. 重要限制与注意事项

1. `Connection.request()` 只能调用 Java 当前支持的 `get_state`；传入其他 method 会抛出 `BridgeRequestError`。
2. `inject` 和 `render` 是无 ACK 的单向消息，Java 侧解析失败通常只写日志。
3. 所有输入注入和状态读取最终都在 Minecraft 主线程执行，不要高频无节制轮询。
4. `VirtualInput`、`RotationController`、`RenderController` 是跨脚本全局设计中的共享资源；停止一个脚本会清理全局虚拟输入和视角锁定。
5. 当前不能修改游戏设置、点击容器槽位、修改背包、查询实体 NBT、读取本地图片或控制方块。
6. 当前不能取消聊天事件或修改聊天内容。
7. `input.keys=True` 每次会扫描键码范围，只应在键盘触发场景使用。
8. `level.box` 返回实体上限 200；`blocks` 上限 4096；单次请求没有自动节流。
9. `image` 不是本地文件接口；只能引用客户端资源管理器可加载的纹理 ID。
10. `set_scene` 非法元素逐项丢弃；所有场景在脚本停止或连接断开时自动清除。
11. 参数更新由 IPC 读线程入队，必须由主循环调用 `poll_updates()`。
12. 键盘捕获中 `ESC` 取消；`allowed` 不匹配时保留旧值。
13. 手动关闭脚本会立即断开连接并在后台终止进程，最多约 300ms 强制清理。不要依赖 `finally` 保存关键数据。
14. 修改运行中的脚本会停止并按新 schema/参数重启，不会执行 `importlib.reload`。
15. 新建脚本默认关闭；已启用脚本只在玩家进入世界后自动恢复。
16. 日志使用 `print(..., flush=True)` 可及时出现在 Minecraft 日志中。
