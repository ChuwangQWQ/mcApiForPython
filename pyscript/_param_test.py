# __PARAMS__
# {
#   "speed":   {"type": "float", "default": 1.0, "min": 0.1, "max": 5.0, "precision": 0.1},
#   "enabled": {"type": "bool",  "default": true},
#   "name":    {"type": "string","default": "default", "max_len": 32},
#   "count":   {"type": "int",   "default": 10, "min": 1, "max": 100},
#   "hotkey":  {"type": "key",   "default": "W"}
# }
# __END_PARAMS__

import json
import os
import socket
import time


def main() -> None:
    print("param test script started", flush=True)
    sock = socket.create_connection(
        ("127.0.0.1", int(os.environ["PYCRAFT_PORT"])),
        timeout=10,
    )
    stream = sock.makefile("rwb", buffering=0)
    stream.write(
        (
            json.dumps(
                {
                    "type": "hello",
                    "script": os.environ.get("PYCRAFT_SCRIPT", "_param_test"),
                    "pid": os.getpid(),
                }
            )
            + "\n"
        ).encode("utf-8")
    )
    stream.readline()
    print("param test script ready", flush=True)
    time.sleep(60)
    sock.close()


if __name__ == "__main__":
    main()
