[English](README.md) | 简体中文

# mcApiForPython

适用于 Minecraft 1.21.11 的 NeoForge 21.11.48 客户端模组。模组通过仅限本机回环地址的
TCP/NDJSON 连接，在 Minecraft 客户端和本地 Python 脚本之间建立 Bridge。

## 构建与运行要求

- 构建：JDK 21 和本仓库包含的 Gradle Wrapper
- 运行 Windows 发布版 JAR：不需要单独安装 Python
- 在 Linux/macOS 上运行：需要本地 Python 3.14 环境以及 `pyscript/` 中的
  `mineclient` 包

构建：

```powershell
.\gradlew.bat build
```

启动开发客户端：

```powershell
.\gradlew.bat runClient
```

## Python 运行环境

Windows 发布版 JAR 内置精简后的 Windows x64 Python 3.14.7 和完整的
`mineclient` 库。客户端首次启动时会把内置运行时解压到：

```text
<gameDir>/pycraft/runtime/python-win64/
```

完整教程也会安装到 `<gameDir>/pycraft/docs/`：

- `USAGE.md` / `USAGE_EN.md`
- `helper.md` / `helper_EN.md`

每个 bundle 版本只会解压一次运行环境。

可以通过模组配置中的 `python.executable` 或环境变量 `PYCRAFT_PYTHON` 覆盖内置解释器。
解释器解析顺序为：

1. `python.executable`
2. `PYCRAFT_PYTHON`
3. Windows 内置运行时：
   `<gameDir>/pycraft/runtime/python-win64/python.exe`
4. Windows 的 `<gameDir>/.python/Scripts/python.exe`，或 Linux/macOS 的
   `<gameDir>/.python/bin/python`
5. `PATH` 中的 `python` / `python3`

Linux 和 macOS 当前不内置解释器，需要系统 Python 以及脚本目录中的
`mineclient/`。

配置文件会创建在游戏目录下的 `config/pycraft-client.toml`：

```toml
[python]
executable = ""
script_dir = "pyscript"
bridge_port = 21217
connect_timeout_ms = 10000

[debug]
protocol = false
auto_start_script = ""

[ui]
panel_max_width = 1320
panel_max_height = 960
sidebar_width = 176
sidebar_width_compact = 150
card_height = 48
font_scale = 1.0
ui_scale = 1.20
```

`auto_start_script` 是用于开发测试的可选入口，通常应保持为空。`[ui]` 用于控制脚本菜单
尺寸、侧栏宽度、折叠卡片高度和文字比例；修改后重启客户端生效。`ui_scale` 会对整个
PyCraft 界面进行等比缩放，可取 `0.60–2.00`，默认值为 `1.20`。

`bridge_port` 是首选的本机监听端口。如果端口已经被另一个客户端占用，PyCraft 会自动为当前
实例选择空闲端口。每个启动的脚本都会通过 `PYCRAFT_PORT` 获取所属实例的实际端口，因此
多个客户端可以同时运行。

PyCraft 菜单使用屏幕物理像素作为设计坐标，并抵消 Minecraft GUI Scale 的影响。修改游戏
“界面尺寸”不会改变 PyCraft 的实际显示大小和各元素比例。需要调整菜单大小时，请修改
配置文件中的 `ui_scale`，不要依赖游戏“界面尺寸”。

## 日志

PyCraft 独占 `pycraft` Log4j logger，日志只会写入：

```text
<游戏目录>/logs/pycraft.log
```

日志按天轮转，最多保留 10 个压缩归档。PyCraft logger 事件不会再传播到 `latest.log`、
`debug.log` 或 Minecraft 控制台。

## Bridge 冒烟测试

把 `pyscript/` 放入游戏目录，并把 `debug.auto_start_script` 设置为
`_echo_test`，然后启动客户端。通过菜单停止脚本或关闭游戏时，Bridge 会立即断开并终止
Python 进程；脚本应持续保存需要持久化的数据，不要依赖正常的 `shutdown` 消息。

客户端日志应包含：

```text
Bridge listening on 127.0.0.1:<实际端口>
[py:_echo_test] hello_ok: {'type': 'hello_ok', 'script': '_echo_test'}
[py:_echo_test] pong: {'type': 'response', 'id': 1, 'result': {'ok': True, 'pong': ...}}
[py:_echo_test] state: {'type': 'response', 'id': 2, 'result': {}}
```

## 输入注入测试

进入世界，把 `pyscript/` 复制到游戏目录，并设置
`debug.auto_start_script = "_input_test"`。该脚本会：

- 按住虚拟 `W` 两秒后松开；
- 把 yaw/pitch 设置为 `90/10`；
- 连续执行三次相对 yaw 旋转，每次 `15` 度；
- 解除视角锁定，使真实鼠标重新获得控制。

视角锁定期间移动真实鼠标不应改变相机；调用 `unlock_rotation` 后视角控制恢复。

## 状态读取测试

Bridge 首选本机端口 `21217`，冲突时会自动切换到其他空闲端口。进入世界后运行：

```powershell
& 'C:\Python314\python.exe' .\pyscript\_state_test.py
```

该脚本会请求 `player`、`level`、`options`、`screen`、`camera` 和 `gui` 状态，
检查方块/实体查询，并验证未知 scope 和超大 block 查询的错误处理。

## 聊天推送测试

进入世界后运行：

```powershell
& 'C:\Python314\python.exe' .\pyscript\_chat_test.py
```

玩家聊天和 `/say` 消息会以 `[Player]` 和 `[System]` 出现在终端中。`/tellraw` 的格式会
被移除；ActionBar 消息会被有意忽略。

## GUI 渲染测试

进入世界后运行：

```powershell
& 'C:\Python314\python.exe' .\pyscript\_render_test.py
```

场景包含半透明面板、描边、渐变、两行文字、一条水平线和钻石物品。五秒后第一行文字会
更新，再过三秒场景会被清空。

## 脚本菜单

进入世界后按 `P` 打开脚本管理器。模组会递归扫描游戏目录下的 `pyscript/`。一级文件夹
显示在左侧分类栏中；直接位于 `pyscript/` 的脚本归在“根目录”。`pycraft_runner.py`
是保留的基础设施文件，不会显示。每张脚本卡片都有开关，可立即启动或停止对应 Python
进程；右键卡片可展开或收起内联参数面板。

菜单是居中的浮动窗口，不会暂停游戏。界面使用内置 Noto Sans SC 字体，通过 Java2D
按当前 GUI 缩放渲染，不使用 Minecraft 原版字体栅格化方式。菜单打开时脚本和游戏世界
仍会继续运行。

## 脚本参数

推荐使用顶层 `PARAM` 类和 `TYPES` 注解声明参数：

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

`TYPES.FLOAT` 支持 `[min, max]` 或 `[min, max, precision]`，默认精度为 `0.01`。不写方括号
表示使用完整范围。`TYPES.INT`、`TYPES.STRING`、`TYPES.KEY` 和 `TYPES.SELECT` 同样
支持对应范围、长度、允许按键或选项列表。

没有使用 `class PARAM` 时，旧版 `# __PARAMS__` JSON 格式仍完全支持：

```python
# __PARAMS__
# {
#   "speed": {"type": "float", "default": 1.0, "min": 0.1, "max": 5.0, "precision": 0.1},
#   "count": {"type": "int", "default": 10, "min": 1, "max": 100},
#   "enabled": {"type": "bool", "default": true},
#   "name": {"type": "string", "default": "default", "max_len": 32},
#   "hotkey": {"type": "key", "default": "W"},
#   "mode": {"type": "select", "default": "均衡", "options": ["快速", "均衡", "精准"]}
# }
# __END_PARAMS__
```

右键脚本卡片可编辑参数。数值使用滑块，布尔值使用开关，字符串使用文本框，`key` 类型会
捕获下一次键盘或鼠标输入，`select` 类型会展开下拉框。参数经过校验并保存到
`config/pycraft/pyscript_params.toml`；非法值不会覆盖之前保存的有效值。如果同一文件同时
存在两种声明，旧版 `# __PARAMS__` 块优先。

## 动态参数

Java 进程管理器通过 `python -m mineclient.runner` 启动脚本。新进程通过
`PYCRAFT_PARAMS` 接收当前参数快照；运行中的脚本保存有效值时，Java 会为每个声明的参数
发送 `set_param` 消息。

脚本可在主循环中注册并轮询参数以启用动态更新：

```python
import os
import threading
from mineclient import params
from mineclient.connection import Connection

live = params.register(speed=1.0, count=10)
stop = threading.Event()
connection = Connection(
    port=int(os.environ["PYCRAFT_PORT"]),
    script=os.environ["PYCRAFT_SCRIPT"],
)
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

`poll_updates()` 必须在脚本主线程调用。IPC reader 只把更新放入队列，因此参数会在脚本循环
迭代之间安全生效。

## 自动连点器脚本

`pyscript/clicker.py` 可直接从脚本菜单运行。它声明了：

```text
trigger_key  default 后侧键
max_cps      default 12, range 1-50
min_cps      default 8,  range 1-50
```

按住触发键时，会按照最小和最大 CPS 之间的随机间隔注入鼠标左键按下/释放。松开触发键
立即停止。脚本运行期间可动态修改这些参数。

脚本会轮询轻量级的 `get_state(scope="input")` 端点读取鼠标按钮；也支持键盘触发键，
此模式会额外扫描键盘状态。

## 热加载与按键绑定

模组使用 `WatchService` 递归监听 `pyscript/` 及一级分类目录，并把 300ms 内的连续文件
事件合并：

- 新 `.py` 文件默认禁用，并填入参数默认值；
- 删除脚本会停止对应进程并从菜单移除，但保留 TOML 配置节；
- 修改脚本会重新解析 `__PARAMS__`，保留兼容参数、重置不兼容参数、删除已失效参数，
  并以新 schema 重启正在运行的已启用脚本。

当 schema 变更导致参数被重置或删除时，脚本卡片会显示黄色提示。展开并收起参数面板后，
提示会被确认并清除。

`key` 参数不区分大小写，也可以通过 `allowed` 限制允许捕获的按键：

```json
{"type": "key", "default": "W", "allowed": ["W", "A", "S", "D"]}
```

`ESC` 可取消绑定捕获。捕获到不在 `allowed` 中的按键时，会拒绝新值并保留旧值。玩家进入
世界后，已启用的脚本会自动启动。

## 重载 PyCraft

按 `F12`（可在 Minecraft 控制设置中重新绑定），或点击脚本菜单标题栏的“重载”按钮，
即可在不重启 Minecraft 的情况下重载 PyCraft。重载会：

- 停止所有当前 Python 进程并关闭旧 Bridge；
- 重新安装内置运行库并重新读取 `pycraft-client.toml`；
- 启动新 Bridge，并重新扫描 `pyscript/`；
- 如果玩家正在世界中，自动恢复所有已启用脚本。

它刷新的是 PyCraft 后端与脚本服务，不会退出或重建 Minecraft 世界。

## 简化渲染 API

无需自行管理 `Connection`，即可组合并发送渲染场景：

```python
from mineclient import clear_scene, rect, rect_outline, set_scene, text

set_scene([
    rect(10, 10, 220, 54, "#000000AA"),
    rect_outline(10, 10, 220, 54, "#8F7CFFAA"),
    text(20, 18, "PyCraft", "#FFFFFFFF"),
])

clear_scene()
```

包顶层还导出 `gradient`、`line`、`item` 和 `image` 元素构造函数。所有函数都支持
`connection=...`，可用于显式连接脚本。

## 发送聊天和指令

可以直接让当前玩家发送聊天消息和指令：

```python
from mineclient import send_chat, send_command

send_chat("你好，这是来自 PyCraft 的消息")
send_command("say 这是来自 PyCraft 的服务器指令")
send_command("/say 前导斜杠可以省略")
```

`send_chat()` 不接受以 `/` 开头的文本。`send_command()` 同时接受
`send_command("say ...")` 和 `send_command("/say ...")`。两者都会检查内容和长度，在
Minecraft 主线程发送，并继续受服务器权限和正常命令规则限制。

## 极简事件 API

脚本可以使用紧凑的事件驱动 API，无需手动创建连接：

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

客户端 Mixin 会广播真实键盘和鼠标的按下/释放事件。Python 发出的虚拟输入会被过滤，防止
递归触发处理器。`loop()` 在脚本线程分发注册的 handler，并自动轮询动态参数。

仓库包含 `pyscript/_event_api_test.py` 冒烟测试脚本。完整 Python API 参考见
[`helper.md`](helper.md) 或 [`helper_EN.md`](helper_EN.md)。
