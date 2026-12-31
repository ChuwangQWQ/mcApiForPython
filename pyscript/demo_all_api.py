# __PARAMS__
# {
#   "actions_enabled": {"type": "bool", "default": true},
#   "demo_delay":      {"type": "float", "default": 0.05, "min": 0.01, "max": 0.2, "precision": 0.01},
#   "auto_min_cps":    {"type": "int", "default": 5, "min": 1, "max": 20},
#   "auto_max_cps":    {"type": "int", "default": 10, "min": 1, "max": 20},
#   "mode":            {"type": "select", "default": "快速", "options": ["快速", "均衡", "精准"]}
# }
# __END_PARAMS__

"""
mineclient 简化 API 全功能示范。

本脚本覆盖：
- params.register / loop 自动参数更新
- register 的键盘、鼠标、释放和任意键触发
- 用通用 register_hold 自行实现周期动作和按住连点器
- register_tick 客户端周期回调
- press / release / tap
- mouse_down / mouse_up / click / left_click / right_click / middle_click
- set_rotation / turn_by / unlock_rotation
- set_scene / clear_scene 与全部渲染元素构造函数
- send_chat / send_command 聊天与指令发送
- sleep
- get_default_connection / set_default_connection

测试触发：
- F8 按下：键盘动作
- F9 释放：鼠标动作
- F6 按住/释放：通用 register_hold 周期 worker
- F7 按住/释放：开发者用 register_hold 自行实现左键连点器
- 前侧键按下：组合动作
- 后侧键释放：视角动作
- F4 按下：发送演示聊天消息和一条 /say 指令
- F10 按下：使用简化 API 绘制完整演示场景
- F11 按下：清除演示场景
- 任意键按下/释放：只打印日志，不执行游戏动作
"""

import os
import random

from mineclient import (
    Connection,
    clear_scene,
    click,
    get_default_connection,
    gradient,
    image,
    item,
    left_click,
    line,
    loop,
    middle_click,
    mouse_down,
    mouse_up,
    params,
    press,
    rect,
    rect_outline,
    register,
    register_hold,
    register_tick,
    release,
    right_click,
    send_chat,
    send_command,
    set_scene,
    set_rotation,
    set_default_connection,
    sleep,
    tap,
    text,
    turn_by,
    unlock_rotation,
)

live = params.register(
    actions_enabled=True,
    demo_delay=0.05,
    auto_min_cps=5,
    auto_max_cps=10,
    mode="快速",
)

# runner 已经自动创建并注册默认连接；保留独立运行时的兜底创建示例。
connection = get_default_connection()
if connection is None:
    timeout_ms = int(os.environ.get("PYCRAFT_CONNECT_TIMEOUT_MS", "10000"))
    connection = Connection(
        port=int(os.environ["PYCRAFT_PORT"]),
        script=os.environ["PYCRAFT_SCRIPT"],
        timeout=max(0.1, timeout_ms / 1000.0),
    )
    set_default_connection(connection)

print(
    f"[demo_all_api] loaded script={connection.script} "
    f"server_params={connection.server_params}",
    flush=True,
)


def require_actions():
    if not live.actions_enabled:
        print("[demo_all_api] actions_enabled=false，忽略动作", flush=True)
        return False
    return True


def on_keyboard_demo():
    """F8 按下：演示 press、release、tap、sleep。"""
    print("[demo_all_api] keyboard demo", flush=True)
    if not require_actions():
        return
    press("c")
    sleep(live.demo_delay)
    release("c")
    tap("x", delay=live.demo_delay)


def on_mouse_demo():
    """F9 释放：演示所有鼠标动作。"""
    print("[demo_all_api] mouse demo", flush=True)
    if not require_actions():
        return
    mouse_down(0)
    sleep(live.demo_delay)
    mouse_up(0)
    click(0, delay=live.demo_delay)
    left_click()
    right_click()
    middle_click()


def on_front_side_demo():
    """前侧键按下：键盘按下期间执行右键动作。"""
    print("[demo_all_api] front-side demo", flush=True)
    if not require_actions():
        return
    press("5")
    right_click()
    release("5")


def on_back_side_release_demo():
    """后侧键释放：演示绝对/相对视角和解除锁定。"""
    print("[demo_all_api] back-side release demo", flush=True)
    if not require_actions():
        return
    set_rotation(90.0, 0.0)
    sleep(live.demo_delay)
    turn_by(15.0, 5.0)
    sleep(live.demo_delay)
    unlock_rotation()


def on_chat_demo():
    """F4 按下：演示聊天消息和指令发送。"""
    print("[demo_all_api] chat demo", flush=True)
    if not require_actions():
        return
    send_chat("PyCraft simplified API chat demo")
    send_command("say PyCraft simplified API command demo")


def on_render_demo():
    """F10 按下：使用简化渲染 API 绘制完整场景。"""
    print("[demo_all_api] render demo", flush=True)
    if not require_actions():
        return
    set_scene([
        rect(10, 10, 260, 112, "#000000B8"),
        rect_outline(10, 10, 260, 112, "#8F7CFFCC"),
        gradient(12, 12, 256, 7, "#B29CFFFF", "#6553C9AA"),
        text(22, 28, "PyCraft simplified render API", "#FFFFFFFF", shadow=False),
        text(22, 46, "F11 clears this scene", "#B8B4C8FF", shadow=False),
        line(22, 64, 258, 64, "#FFFFFF55"),
        item(22, 76, "minecraft:diamond", 1),
        image(
            58,
            74,
            16,
            16,
            "minecraft:textures/gui/demo_background.png",
            texture_width=16,
            texture_height=16,
        ),
    ])


def on_clear_demo():
    """F11 按下：使用简化渲染 API 清空场景。"""
    print("[demo_all_api] clear render scene", flush=True)
    if not require_actions():
        return
    clear_scene()


def on_any_press():
    """任意键按下：只记录日志。"""
    print("[demo_all_api] any input pressed", flush=True)


def on_any_release():
    """任意键释放：只记录日志。"""
    print("[demo_all_api] any input released", flush=True)


hold_counter = 0
tick_counter = 0


def on_hold_tick():
    """F6 按住：register_hold 周期回调。"""
    global hold_counter
    if not require_actions():
        return
    hold_counter += 1
    if hold_counter % 5 == 0:
        print(f"[demo_all_api] hold tick {hold_counter}", flush=True)


CLICK_DELAY = 0.02


def perform_demo_click():
    mouse_down(0)
    sleep(CLICK_DELAY)
    mouse_up(0)


def next_demo_click_delay():
    low_cps, high_cps = sorted((
        max(1, int(live.auto_min_cps)),
        max(1, int(live.auto_max_cps)),
    ))
    target_interval = random.uniform(1.0 / high_cps, 1.0 / low_cps)
    return max(0.001, target_interval - CLICK_DELAY)


def on_tick():
    """每个 Java 客户端 tick 调用，可用于用户自定义触发逻辑。"""
    global tick_counter
    tick_counter += 1
    if live.actions_enabled and tick_counter % 100 == 0:
        print(f"[demo_all_api] tick {tick_counter}", flush=True)


register(on_keyboard_demo, "F8")
register(on_mouse_demo, "F9_release")
register(on_front_side_demo, "前侧键")
register(on_back_side_release_demo, "后侧键_release")
register(on_chat_demo, "F4")
register(on_render_demo, "F10")
register(on_clear_demo, "F11")
register(on_any_press, "任意键")
register(on_any_release, "任意键_release")
register_hold(
    on_hold_tick,
    "F6",
    interval=lambda: live.demo_delay,
    when=lambda: live.actions_enabled,
)
register_hold(
    perform_demo_click,
    trigger="F7",
    interval=next_demo_click_delay,
    when=lambda: live.actions_enabled,
)
register_tick(on_tick)

loop()
