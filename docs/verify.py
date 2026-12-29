"""Read the bundled synthetic screenshots and check every channel, including alpha."""
from pathlib import Path
from PIL import Image


def read(name, size):
    with Image.open(Path(__file__).with_name(name)) as image:
        if image.mode != "RGBA" or image.size != size:
            raise SystemExit(f"Unexpected {name} format or dimensions")
        return image.tobytes()


width = 720
with_bars = read("with-bars.png", (width, 5100))
plain = read("plain.png", (width, 4860))
stride = width * 4
if with_bars[139 * stride : -101 * stride] != plain:
    raise SystemExit("Body pixels differ")
print(f"{len(plain) // 4:,} matching body pixels")
