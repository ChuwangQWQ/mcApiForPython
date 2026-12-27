# __PARAMS__
# {
#   "max_cps":     {"type": "int", "default": 20, "min": 1, "max": 50},
#   "min_cps":     {"type": "int", "default": 10, "min": 1, "max": 50},
#   "trigger_key": {"type": "key", "default": "后侧键"}
# }
# __END_PARAMS__

"""开发者自行实现的动态热键按住连点器。"""

import random
import time

from mineclient import (
    get_keys,
    left_click,
    loop,
    looping,
    params,
    register_loop,
    sleep,
)

live = params.register(
    max_cps=20,
    min_cps=10,
    trigger_key="后侧键",
)


def main():
    while looping:
        if live.trigger_key in get_keys():
            started = time.monotonic()
            left_click()

            low_cps, high_cps = sorted((
                max(1, int(live.min_cps)),
                max(1, int(live.max_cps)),
            ))
            target_interval = 1.0 / random.uniform(low_cps, high_cps)
            remaining = target_interval - (time.monotonic() - started)
            if remaining > 0:
                sleep(remaining)
        else:
            sleep(0.02)


register_loop(main)
loop(main)
