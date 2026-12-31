"""Display rolling one-second left and right CPS with the simplified render API."""

from __future__ import annotations

import time
from collections import deque

from mineclient import (
    get_gui,
    gradient,
    line,
    loop,
    rect,
    rect_outline,
    register,
    register_tick,
    set_scene,
    text,
)

WINDOW_SECONDS = 1.0
PANEL_MAX_WIDTH = 210
PANEL_HEIGHT = 44
PANEL_MARGIN = 8
GUI_REFRESH_SECONDS = 1.0

left_clicks: deque[float] = deque()
right_clicks: deque[float] = deque()

gui_width = PANEL_MAX_WIDTH + PANEL_MARGIN * 2
last_gui_refresh = float("-inf")
last_render_state: tuple[int, int, int] | None = None


def record_left_click() -> None:
    left_clicks.append(time.monotonic())


def record_right_click() -> None:
    right_clicks.append(time.monotonic())


def prune(clicks: deque[float], now: float) -> int:
    cutoff = now - WINDOW_SECONDS
    while clicks and clicks[0] < cutoff:
        clicks.popleft()
    return len(clicks)


def refresh_gui_width(now: float) -> None:
    global gui_width, last_gui_refresh
    if now - last_gui_refresh < GUI_REFRESH_SECONDS:
        return
    last_gui_refresh = now
    gui = get_gui()
    if gui.get("available"):
        width = int(gui.get("gui_width", 0))
        if width > 0:
            gui_width = width


def update_overlay() -> None:
    global last_render_state

    now = time.monotonic()
    left_cps = prune(left_clicks, now)
    right_cps = prune(right_clicks, now)
    refresh_gui_width(now)

    state = (left_cps, right_cps, gui_width)
    if state == last_render_state:
        return
    last_render_state = state

    panel_width = min(PANEL_MAX_WIDTH, max(150, gui_width - PANEL_MARGIN * 2))
    panel_x = max(PANEL_MARGIN, (gui_width - panel_width) // 2)
    panel_y = PANEL_MARGIN
    split_x = panel_x + panel_width // 2

    set_scene([
        rect(
            panel_x,
            panel_y,
            panel_width,
            PANEL_HEIGHT,
            "#0B0B13D9",
        ),
        rect_outline(
            panel_x,
            panel_y,
            panel_width,
            PANEL_HEIGHT,
            "#FFFFFF26",
        ),
        gradient(
            panel_x + 1,
            panel_y + 1,
            panel_width - 2,
            3,
            "#B29CFFFF",
            "#8F7CFF00",
        ),
        text(
            panel_x + 14,
            panel_y + 20,
            "左键 CPS",
            "#AFAABFFF",
            shadow=False,
        ),
        text(
            split_x - 8,
            panel_y + 18,
            str(left_cps),
            "#C8BEFFFF",
            shadow=True,
            align="right",
        ),
        line(
            split_x,
            panel_y + 14,
            split_x,
            panel_y + 34,
            "#FFFFFF2B",
        ),
        text(
            split_x + 10,
            panel_y + 20,
            "右键 CPS",
            "#AFAABFFF",
            shadow=False,
        ),
        text(
            panel_x + panel_width - 12,
            panel_y + 18,
            str(right_cps),
            "#85EBC0FF",
            shadow=True,
            align="right",
        ),
    ])


register(record_left_click, "左键")
register(record_right_click, "右键")
register_tick(update_overlay)
loop()
