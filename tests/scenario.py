"""Run against a freshly started stack, or set endpoint URLs to test separate JVMs."""
from concurrent.futures import ThreadPoolExecutor
from urllib.parse import urlencode
from urllib.request import urlopen
from urllib.error import HTTPError
from uuid import uuid4
import json
import os
import time

stock = os.getenv("STOCK_URL", "http://localhost:8083/api/stock")
orders = os.getenv("ORDERS_URL", "http://localhost:8083/api/orders")
sku = "CASE-" + uuid4().hex[:10].upper()

def call(url, **fields):
    body = urlencode(fields).encode() if fields else None
    with urlopen(url, data=body, timeout=8) as response:
        return json.load(response)

call(stock, sku=sku, qty=10)
keys = [str(uuid4()), str(uuid4())]
def place(key):
    return call(orders, id=key, sku=sku, qty=7)

with ThreadPoolExecutor(4) as executor:
    list(executor.map(place, keys * 2))

for attempt in range(60):
    found = [r for r in call(orders) if r["id"] in keys]
    if len(found) == 2 and all(r["status"] != "PENDING" for r in found):
        break
    time.sleep(.25)

assert sorted(r["status"] for r in found) == ["CONFIRMED", "DECLINED"], found
assert next(s["available"] for s in call(stock) if s["sku"] == sku) == 3
try:
    call(orders, id=keys[0], sku=sku, qty=8)
except HTTPError as error:
    assert error.code == 409
else:
    raise AssertionError("Conflicting retry was accepted")

print("PASS duplicate submissions, competing reservations, final stock and conflicting replay")

