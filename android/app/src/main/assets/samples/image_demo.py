"""
Generate an image with Pillow and save it into the workspace.

Pillow is bundled at build time. After running, open picture.png from Files.
"""

from pathlib import Path

from PIL import Image, ImageDraw

WIDTH, HEIGHT = 640, 400
image = Image.new("RGB", (WIDTH, HEIGHT), "#0b0f14")
draw = ImageDraw.Draw(image)

for y in range(HEIGHT):
    shade = int(16 + (y / HEIGHT) * 40)
    draw.line([(0, y), (WIDTH, y)], fill=(shade, shade + 6, shade + 12))

for i in range(0, WIDTH, 40):
    draw.line([(i, 0), (i, HEIGHT)], fill=(25, 37, 48))
for i in range(0, HEIGHT, 40):
    draw.line([(0, i), (WIDTH, i)], fill=(25, 37, 48))

draw.rounded_rectangle([60, 90, 580, 310], radius=24, outline="#43e19b", width=4)
draw.text((104, 130), ">_", fill="#43e19b")
draw.text((104, 200), "PyForge", fill="#e6edf3")
draw.text((104, 240), "generated on-device with Pillow", fill="#9fb0c0")

target = Path(__file__).resolve().parent / "picture.png"
image.save(target)
print(f"Saved {target.name} ({target.stat().st_size} bytes).")
print("Open Files -> picture.png to zoom around.")
