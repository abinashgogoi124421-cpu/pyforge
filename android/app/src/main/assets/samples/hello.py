"""
Welcome to PyForge.

Tap ▶ in the top bar to run this file. The output appears in the panel below.
`input()` opens a native Android dialog instead of waiting on a terminal.
"""

print("Hello from CPython, running on your phone.")
print("=" * 46)

name = input("What should I call you? ")
print(f"\nNice to meet you, {name}.")

for step in range(1, 4):
    print(f"  step {step}: still running on-device")

print("\nEdit this file and press ▶ again. Everything is local.")
