from mineclient import *
from time import sleep
from random import randint


def on_front_side():
    print("[event_api_test] front side pressed", flush=True)
    click()


register(on_front_side, "前侧键")
loop()
