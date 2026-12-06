"""
A quick tour of what the embedded interpreter can do.

No terminal, no server: press ▶ and read the output panel.
"""

import json
import os
import platform
import random
import statistics
from pathlib import Path

print("Interpreter")
print("-----------")
print("version :", platform.python_version())
print("machine :", platform.machine())
print("cwd     :", os.getcwd())

print("\nCollections")
print("-----------")
languages = ["Python", "Kotlin", "JavaScript", "Rust"]
lengths = {name: len(name) for name in languages}
print("dict    :", lengths)
print("sorted  :", sorted(lengths, key=lengths.get, reverse=True))

numbers = [random.randint(1, 100) for _ in range(12)]
print("numbers :", numbers)
print("mean    :", round(statistics.mean(numbers), 2))
print("median  :", statistics.median(numbers))


def fib(n: int) -> int:
    a, b = 0, 1
    for _ in range(n):
        a, b = b, a + b
    return a


print("\nFunctions, types, and files")
print("---------------------------")
print("fib(20) :", fib(20))

folder = Path(__file__).parent
data = folder / "data" / "students.csv"
print("exists  :", data.exists(), "->", data.name)

with open(data, encoding="utf-8") as handle:
    header = handle.readline().strip().split(",")
    first = handle.readline().strip().split(",")
print("columns :", header)
print("first   :", first)

print("\nBundled packages")
print("----------------")
try:
    import numpy as np

    grid = np.arange(12).reshape(3, 4)
    print("numpy   :", np.__version__)
    print("array   :\n", grid)
except Exception as exc:
    print("numpy missing:", exc)

try:
    import PIL

    print("pillow  :", PIL.__version__)
except Exception as exc:
    print("pillow missing:", exc)

payload = {"app": "PyForge", "offline": True, "score": 10}
print("\njson    :", json.dumps(payload, indent=2))
