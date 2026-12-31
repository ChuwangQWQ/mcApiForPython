[简体中文](USAGE.md) | [English](USAGE_EN.md)

# PyCraft Python 脚本使用说明

这份文档面向直接编写脚本的用户，介绍如何启动脚本、声明参数、注册输入事件、执行键鼠动作，以及如何处理热加载和停止。

更完整的底层协议、状态字段和渲染原语见 [`helper.md`](helper.md)。

## 运行环境

Windows x64 发布版 JAR 已内置精简的 Python 3.14.7 解释器和完整的
`mineclient` 库，不需要单独安装 Python。

- Minecraft 首次启动时，运行环境会解压到 `pycraft/runtime/python-win64/`。
- 中英文教程会同步解压到 `pycraft/docs/`。
- 如果设置了 `python.executable` 或环境变量 `PYCRAFT_PYTHON`，会优先使用指定解释器。
- 未指定时，Windows 会优先使用内置解释器，然后才会查找 `.python` 虚拟环境或 `PATH`。
- Linux/macOS 当前不内置解释器，仍需要准备 Python 3.14 和脚本目录中的
  `mineclient/`。

## 重载与多开

按 `F12`（可在 Minecraft 控制设置中重新绑定）或点击脚本菜单标题栏的“重载”按钮，会：

1. 停止所有正在运行的 Python 脚本和旧 Bridge；
2. 重新检查内置 Python 运行库并重新读取 `config/pycraft-client.toml`；
3. 启动新 Bridge 并重新扫描 `pyscript/`；
4. 玩家位于世界中时，自动重启所有已启用脚本。

Bridge 首选 `[python] bridge_port = 21217`。如果该端口已被另一个客户端占用，当前实例会
自动选择空闲端口；脚本仍会自动获得正确的 `PYCRAFT_PORT`。因此可以在同一台电脑上多开
多个客户端。独立测试脚本如需连接非首个实例，请手动设置对应的 `PYCRAFT_PORT`。

## 1. 快速开始

1. 启动 Minecraft NeoForge 客户端；首次启动会自动安装内置 Python 和教程。
2. 进入世界后按 `P` 打开脚本控制台。
3. 左侧选择脚本分类。
4. 启动右侧对应脚本卡片的开关。
5. 脚本的 `stdout` / `stderr` 会出现在 Minecraft 日志中：

```text
[py:<script-id>] ...
```

脚本文件放在游戏运行目录的 `pyscript/` 下：

脚本菜单的外观可以在 `config/pycraft-client.toml` 的 `[ui]` 中调整：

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

修改配置后重启客户端生效。`card_height` 范围为 `44–96`，`font_scale` 范围为
`0.75–1.20`，`ui_scale` 范围为 `0.60–2.00`。`ui_scale` 会等比缩放整个 PyCraft
界面；如果放大后的窗口超出当前物理屏幕，会自动收缩以完整显示。PyCraft UI 按物理像素
设计，不受 Minecraft“界面尺寸”设置影响。

```text
pyscript/
├── demo_all_api.py
├── myclicker.py
├── clicker.py
├── _dynamic_param_test.py
├── _event_api_test.py
├── automation/
│   └── builder.py
└── mineclient/                 # 框架目录，不要删除
```

- `pyscript/` 根目录脚本显示在“根目录”。
- `pyscript/<分类>/` 显示为左侧一级分类。
- 脚本 ID 是不含 `.py` 的相对路径，例如 `automation/builder`。
- `mineclient/` 和 `pycraft_runner.py` 不会被当成用户脚本显示。

## 2. 最小脚本

```python
from mineclient import loop, press, register, release


def on_front_side():
    print("前侧键按下", flush=True)
    press("c")
    release("c")


register(on_front_side, "前侧键")
loop()
```

`mineclient.runner` 会自动连接 Java Bridge，所以简单脚本不需要自己创建 `Connection`，也不需要自己写 `while True`。

## 3. 带参数的脚本

```python
from mineclient import TYPES, loop, params, right_click, register, sleep


class PARAM:
    enabled: TYPES.BOOL = True
    delay: TYPES.FLOAT[0.01, 0.5] = 0.05
    mode: TYPES.SELECT["快速", "精准"] = "快速"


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

旧版 `# __PARAMS__` 注释 JSON 仍然支持；如果文件里没有 `class PARAM`，会按原方式解析。
参数面板中可以动态修改值。`loop()` 会自动调用 `params.poll_updates()`，handler 下一次执行时即可读到新值。

左侧选择脚本，右键脚本卡片展开参数面板，再次右键收回。参数修改会自动保存到：

```text
config/pycraft/pyscript_params.toml
```

## 4. 参数类型

```python
class PARAM:
    switch: TYPES.BOOL = True
    count: TYPES.INT[1, 100] = 10
    speed: TYPES.FLOAT[0.1, 5.0, 0.1] = 1.0
    title: TYPES.STRING[32] = "demo"
    trigger: TYPES.KEY["W", "A", "S", "D"] = "W"
    mode: TYPES.SELECT["快速", "均衡", "精准"] = "均衡"
```

- `TYPES.INT`：无参数或 `[min, max]`。
- `TYPES.FLOAT`：无参数、`[min, max]` 或 `[min, max, precision]`；默认精度 `0.01`。
- `TYPES.BOOL`：开关，不接受参数。
- `TYPES.STRING`：无参数或 `[max_len]`，默认长度 `256`。
- `TYPES.KEY`：无参数或 `[允许键1, 允许键2, ...]`。
- `TYPES.SELECT`：必须提供至少一个字符串选项，例如 `["快速", "均衡", "精准"]`。

旧版 JSON 类型定义仍保持原字段：

```json
{
  "switch":  {"type": "bool", "default": true},
  "count":   {"type": "int", "default": 10, "min": 1, "max": 100},
  "speed":   {"type": "float", "default": 1.0, "min": 0.1, "max": 5.0, "precision": 0.1},
  "title":   {"type": "string", "default": "demo", "max_len": 32},
  "trigger": {"type": "key", "default": "W", "allowed": ["W", "A", "S", "D"]},
  "mode":    {"type": "select", "default": "均衡", "options": ["快速", "均衡", "精准"]}
}
```

`key` 捕获时：

- 点击绑定按钮后显示 `...`。
- 下一次键盘或鼠标输入会被捕获。
- `ESC` 取消。
- 不在 `allowed` 中的键会被拒绝并恢复旧值。

## 5. 触发器

`register(fn, trigger)` 的 `fn` 必须是无参数函数。

| Trigger | 含义 |
| --- | --- |
| `"W"` | `W` 按下 |
| `"W_release"` | `W` 释放 |
| `"SPACE"` | 空格按下 |
| `"左键"` | 鼠标左键按下 |
| `"右键"` | 鼠标右键按下 |
| `"中键"` | 鼠标中键按下 |
| `"后侧键"` | Mouse4 / 后侧键按下 |
| `"前侧键"` | Mouse5 / 前侧键按下 |
| `"任意键"` | 任意键盘或鼠标按下 |
| `"任意键_release"` | 任意键盘或鼠标释放 |

鼠标别名：

```text
left / right / middle
mouse4 / x1 / xbutton1 / 侧键1 / 侧键 1
mouse5 / x2 / xbutton2 / 侧键2 / 侧键 2
```

同一个 trigger 可以注册多个 handler，按注册顺序执行。

`任意键` 会同时匹配键盘和鼠标。精确触发和 `任意键` 同时匹配时，两边都会执行。

## 6. 输入动作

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

键盘：

```python
press("W")          # 按下
release("W")        # 释放
tap("SPACE", 0.05)  # 按下，等待，释放
```

鼠标：

```python
mouse_down(0)               # 左键按下
mouse_up(0)                 # 左键释放
click(0, delay=0.02)        # 左键完整点击
click(1, delay=0.02)        # 右键完整点击
left_click()                # 左键点击
right_click()               # 右键点击
middle_click()              # 中键点击
```

鼠标按钮编号：

```text
0 = 左键
1 = 右键
2 = 中键
3 = 后侧键
4 = 前侧键
```

建议保留 `click()` 的短暂延迟。按下和释放完全同时发送时，游戏可能无法识别为一次有效点击。

### 6.1 按住连续动作

`register_hold()` 会在按住触发键期间启动后台 worker：

```python
from mineclient import loop, register_hold

def tick():
    print("holding", flush=True)

register_hold(tick, "F6", interval=0.1)
loop()
```

worker 在独立线程执行，不会阻塞主事件循环。松开触发键后停止。

可选 `when=lambda: live.enabled` 可在条件为 false 时暂停 worker 内的实际动作。

开发者也可以直接写用户循环，例如：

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

仓库中的 `myclicker.py` 就是这种写法。它支持：

- 按住触发键随机 CPS 连点；
- 松开立即停止；
- 运行中修改最大/最小 CPS；
- 运行中修改触发键，下一次按下生效。

### 6.2 动态热键绑定

`register()` 和 `register_hold()` 都接受动态 trigger：

```python
from mineclient import params, register, rebind

live = params.register(hotkey="后侧键")
binding = register(on_action, lambda: live.hotkey)

# 不使用参数 provider 时，也可以手动重绑：
rebind(binding, "前侧键")
binding.set_trigger("F8")
binding.unregister()
```

`TriggerRegistration` 与 `HoldRegistration` 都支持：

```text
set_trigger(trigger)
get_trigger()
unregister()
```

如果需要在运行中主动检查动态热键，可以把触发逻辑放到 tick 回调：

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
    # 用户自己判断 trigger 是否按下，并控制动作

register_tick(trigger_tick)
loop()
```

Java 每个客户端 tick 广播一次 `tick` 事件，约 20Hz。`params.poll_updates()` 会在 tick 回调前执行，因此回调可读取本轮最新参数。实际键鼠按下/释放仍由即时输入事件推送。

`register_tick()` 适合需要固定 tick 频率的用户逻辑。

如果只需要按自己的节奏轮询热键，更推荐直接写长期循环：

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

`loop()` 会在后台启动 `main()`，同时继续处理 IPC、动态参数和事件；连接关闭时 `looping` 自动变为 false。`get_keys()` 每次读取最新鼠标绑定名和键盘键名，因此修改 `live.trigger_key` 后，下一轮循环就会使用新热键。

仓库根目录的 `pyscript/demo.py` 和 `pyscript/myclicker.py` 都使用这种模式。

## 7. 视角动作

```python
from mineclient import set_rotation, turn_by, unlock_rotation
```

```python
set_rotation(90.0, 10.0)   # 设置绝对 yaw/pitch
turn_by(15.0, 0.0)         # 相对转动
unlock_rotation()          # 解除视角锁定
```

注意：

- `pitch` 会被限制在 `[-90, 90]`。
- `set_rotation` / `turn_by` 会锁定真实鼠标视角。
- 动作结束后应调用 `unlock_rotation()`。
- 脚本被停止时，Java 会兜底清理视角锁定和虚拟输入。

推荐结构：

```python
def on_side():
    set_rotation(90.0, 0.0)
    try:
        # 执行动作
        pass
    finally:
        unlock_rotation()
```

## 8. 全功能示范脚本

仓库包含：

```text
pyscript/demo_all_api.py
```

测试触发：

| 输入 | 行为 |
| --- | --- |
| `F8` 按下 | `press`、`release`、`tap`、`sleep` |
| `F9` 释放 | `mouse_down`、`mouse_up`、`click`、左右中键点击 |
| `F6` 按住/释放 | `register_hold()` 周期 worker |
| `F7` 按住/释放 | 开发者用 `register_hold()` 自行实现的随机 CPS 左键连点 |
| `前侧键` 按下 | 按住数字键期间执行右键 |
| `后侧键` 释放 | 设置视角、相对旋转、解除锁定 |
| 任意键按下/释放 | 只打印日志 |
| 每 100 个客户端 tick | `register_tick()` 打印一次 tick 日志 |

示范脚本参数：

| 参数 | 默认值 | 说明 |
| --- | --- | --- |
| `actions_enabled` | `true` | 关闭后所有 handler 只打印，不执行游戏动作 |
| `demo_delay` | `0.05` | 动作之间的等待时间 |
| `auto_min_cps` | `5` | F7 自动点击器最小 CPS |
| `auto_max_cps` | `10` | F7 自动点击器最大 CPS |

## 9. 事件与线程模型

简化 API 的模型：

```text
Java 广播 key_input / mouse_input
        ↓
Connection 后台读线程入队
        ↓
loop() 主线程取出事件
        ↓
调用匹配的 register() handler
```

handler 在 `loop()` 主线程同步执行：

- `sleep(0.1)` 会阻塞后续事件约 100ms。
- handler 不应写长期循环。
- handler 不应做文件、网络或长时间计算。
- handler 使用短动作序列即可。
- `loop()` 每轮自动处理动态参数和事件队列。

Python 的 `press()`、`click()` 等虚拟输入不会再次触发 `register()`，Java 侧会过滤自己发出的输入，避免递归。

## 10. 动态参数

`params.register()` 读取 Java 提供的 `PYCRAFT_PARAMS`，覆盖 Python 默认值。

```python
live = params.register(speed=1.0, enabled=True)
```

属性访问：

```python
if live.enabled:
    current = live.speed
```

脚本本地赋值：

```python
live.speed = 2.0
```

本地赋值只影响当前 Python 进程，不会写回 TOML。

`loop()` 会自动调用 `params.poll_updates()`。如果脚本使用显式 `Connection` 而没有调用 `loop()`，则必须自己注册：

```python
connection.set_handler(
    "set_param",
    lambda message: params.apply_external(
        message.get("name"),
        message.get("value"),
    ),
)
```

并在脚本主循环中调用：

```python
params.poll_updates()
```

## 11. 热加载与重启

Java 递归监听 `pyscript/` 和分类目录，300ms 内合并连续保存事件。

新建脚本：

- 自动出现在脚本菜单。
- 默认关闭。
- 参数使用 schema 默认值。

修改脚本：

- 自动重新解析 `__PARAMS__`。
- 兼容参数保留。
- 超范围或不兼容参数回退新默认值。
- 新增参数使用默认值。
- 删除参数从配置移除。
- 运行中的脚本会停止并按新参数重新启动。

删除脚本：

- 运行中的进程被停止。
- 脚本从菜单移除。
- TOML 中的参数节保留。

参数发生 reset/remove 时，脚本卡片显示黄色提示点。右键展开参数卡片后再收回即可确认并清除提示。

## 12. 自动恢复

开启脚本开关并关闭游戏后，再次进入世界时：

- `enabled=true` 且 schema 正常的脚本会自动启动。
- 新建脚本不会自动恢复，必须先手动开启。

## 13. 停止行为

点击脚本开关关闭时：

1. 参数与开关状态已经保存。
2. Bridge 连接立即断开。
3. Java 清理该脚本渲染场景、虚拟输入和视角锁定。
4. Python 进程在后台终止。
5. 约 300ms 内仍未退出时强制终止。

不要依赖 Python `finally` 或 `shutdown` 回调保存关键数据。需要持久化的数据应在脚本运行期间持续写入，或在关键动作后立即写入。

## 14. 游戏状态读取与显式 Connection

状态读取已内置在 `mineclient.state`，顶层也直接导出：

```python
from mineclient import get_block, get_gui, get_player

player = get_player()
gui = get_gui()
if player.get("available"):
    x, y, z = player["position"]
    block = get_block(int(x), int(y) - 1, int(z))
```

可用函数：`get_state`、`get_player`、`get_level`、`get_options`、`get_screen`、`get_camera`、`get_gui`、`get_input`、`get_key_mappings`、`get_block`。

这些函数需要在 Bridge reader 启动后调用。放进 `register_loop()`、`register_tick()` 或简化事件 handler 中即可直接使用；显式 `Connection` 脚本应先调用 `start_reader()`。

声明式场景渲染已内置在 `mineclient.render`，顶层同样直接导出。它会自动使用 runner 的默认
连接，不需要手写 `render` 协议消息：

```python
from mineclient import clear_scene, rect, rect_outline, set_scene, text

set_scene([
    rect(10, 10, 220, 54, "#000000AA"),
    rect_outline(10, 10, 220, 54, "#8F7CFFAA"),
    text(20, 18, "Hello from simplified API", "#FFFFFFFF"),
    text(20, 36, "Rendered by mineclient.render", "#AAAAAAFF"),
])

# 全量更新或清除场景
clear_scene()
```

可用函数：`set_scene`、`clear_scene`、`rect`、`rect_outline`（别名 `outline`）、`gradient`、
`text`、`line`、`item`、`image`。所有函数都支持 `connection=...`，显式连接脚本也可使用。

### 发送聊天消息与指令

```python
from mineclient import send_chat, send_command

send_chat("你好，这是一条玩家聊天消息")
send_command("say 这是一条服务器指令")
send_command("/say 前导斜杠也可以")
```

- `send_chat()` 只发送普通聊天，最长 256 个 UTF-16 单元，不能以 `/` 开头。
- `send_command()` 发送指令，`/` 可省略，最长 32500 个 UTF-16 单元。
- 不允许空消息、换行或其他控制字符。
- 指令仍受服务器权限和命令规则限制。
- 发送没有服务器执行结果的 ACK；需要结果时应读取聊天事件或状态。

聊天事件监听仍可使用 runner 提供的默认 `Connection`：

```python
from mineclient import get_default_connection

connection = get_default_connection()
connection.set_handler("event", lambda message: print(message, flush=True))
connection.start_reader()
```

如果需要自己管理连接：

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

完整状态字段、渲染元素参数和聊天事件格式见 [`helper.md`](helper.md)。

## 15. 常见问题

### 按触发键没有反应

1. 确认脚本开关已开启。
2. 查看日志中的 `[py:<script>]` 是否报错。
3. 确认 trigger 拼写正确。
4. 确认该键在权威键名表中，例如使用 `LEFT_SHIFT`，不要使用未知别名。
5. 确认 `actions_enabled=true`。

### handler 递归触发

通过 `press()`、`click()` 注入的虚拟输入不会触发 `register()`。如果仍未触发或重复，检查是否注册了 `"任意键"`，因为真实按下的原始键仍会匹配 `任意键`。

### 脚本修改后没有更新

1. 等待约 300ms debounce。
2. 查看日志是否出现 schema 解析错误。
3. 确认文件扩展名是 `.py`。
4. 确认修改的是游戏运行目录下的 `pyscript/`，而不是项目根目录的另一份副本。

### 参数修改没有生效

1. 简化 API 必须调用 `loop()`。
2. 显式 `Connection` 脚本必须调用 `params.poll_updates()`。
3. 确认 Python 中 `params.register()` 的参数名与 `__PARAMS__` 一致。
4. 确认合法值已保存；非法输入不会覆盖旧值。

### 视角锁定没有解除

调用 `unlock_rotation()`。如果脚本被停止，Java 会强制解除全局视角锁定。

### 菜单中看不到脚本

1. 文件必须位于游戏的 `pyscript/` 下。
2. 扩展名必须为 `.py`。
3. `mineclient/` 属于框架目录，不会显示。
4. 查看客户端日志中的脚本扫描和 WatchService 信息。

### 日志在哪里

PyCraft 自己的日志和脚本输出只会写入：

```text
<游戏目录>/logs/pycraft.log
```

它们不会再写入 `latest.log`、`debug.log` 或 Minecraft 控制台。日志按天轮转，最多保留
10 个压缩归档。

## 16. 进一步阅读

- [`helper.md`](helper.md)：完整 Python API 与协议参考。
- [`pyscript/demo_all_api.py`](pyscript/demo_all_api.py)：简化 API 全功能示范。
- [`pyscript/cps_overlay.py`](pyscript/cps_overlay.py)：左右键滚动 CPS 悬浮显示示例。
- [`pyscript/clicker.py`](pyscript/clicker.py)：连点器示例。
- [`pyscript/_dynamic_param_test.py`](pyscript/_dynamic_param_test.py)：动态参数示例。
- [`pyscript/_event_api_test.py`](pyscript/_event_api_test.py)：事件 API 最小示例。
