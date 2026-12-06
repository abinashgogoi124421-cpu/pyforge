"""
Read the sample CSV, compute a small report, and write it next to this file.

This uses only the standard library, so it runs on a fresh install.
"""

import csv
from collections import defaultdict
from pathlib import Path

HERE = Path(__file__).resolve().parent
SOURCE = HERE / "data" / "students.csv"
REPORT = HERE / "report.txt"

print(f"Reading {SOURCE.name} …\n")

scores = defaultdict(list)
rows = []

with SOURCE.open(newline="", encoding="utf-8") as handle:
    reader = csv.DictReader(handle)
    for row in reader:
        mark = int(row["score"])
        scores[row["name"]].append(mark)
        rows.append((row["name"], row["subject"], mark))

print(f"{'Student':<10} {'Average':>8} {'Best':>6}")
print("-" * 28)
for student in sorted(scores):
    marks = scores[student]
    print(f"{student:<10} {sum(marks) / len(marks):>8.1f} {max(marks):>6}")

subject_totals = defaultdict(list)
for _, subject, mark in rows:
    subject_totals[subject].append(mark)

print("\nBy subject")
print("-" * 28)
for subject, marks in sorted(subject_totals.items()):
    print(f"{subject:<12} mean {sum(marks) / len(marks):.1f}  n={len(marks)}")

top = sorted(rows, key=lambda item: item[2], reverse=True)[:3]
print("\nTop three papers")
for name, subject, mark in top:
    print(f"  {mark:>3}  {name} · {subject}")

lines = ["PyForge sample report", "=" * 28]
lines += [f"{name}: {sum(marks) / len(marks):.1f}" for name, marks in sorted(scores.items())]
REPORT.write_text("\n".join(lines) + "\n", encoding="utf-8")
print(f"\nWrote {REPORT.name} ({REPORT.stat().st_size} bytes).")
print("Open the Files tab to view it.")
