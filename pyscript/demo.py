# __PARAMS__
# {
#   "max_cps":     {"type": "int", "default": 20, "min": 1, "max": 50},
#   "min_cps":     {"type": "int", "default": 10, "min": 1, "max": 50},
#   "trigger_key": {"type": "key", "default": "后侧键"}
# }
# __END_PARAMS__

from mineclient import (
    BridgeRequestError,
    get_default_connection,
    loop,
    mouse_down,
    mouse_up,
    left_click,
    params,
    register_tick,
    sleep,
    triggers,
    get_keys, #新增
    looping, #新增      
)

import random

live = params.register(
    max_cps=20,
    min_cps=10,
    trigger_key="后侧键",
)

def main():
    while looping:
        if live.trigger_key in get_keys():
            left_click()
            sleep(1/random.uniform(live.min_cps, live.max_cps))
        sleep(0.03)

register_loop(main) #新增
loop(main)