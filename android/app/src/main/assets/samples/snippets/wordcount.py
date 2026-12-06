"""
Count the most common words in a text file.

Run it from the console:  exec(open("snippets/wordcount.py").read())
or open the file and press ▶.
"""

import collections
import re
from pathlib import Path

HERE = Path(__file__).resolve().parent.parent
TARGET = HERE / "README.md"
if not TARGET.exists():
    TARGET = HERE / "hello.py"

text = TARGET.read_text(encoding="utf-8", errors="replace").lower()
words = re.findall(r"[a-zA-Z_][a-zA-Z0-9_]+", text)
counts = collections.Counter(words)

print(f"File      : {TARGET.name}")
print(f"Words     : {len(words)}")
print(f"Unique    : {len(counts)}\n")
for word, count in counts.most_common(15):
    print(f"{count:>4}  {word}")
