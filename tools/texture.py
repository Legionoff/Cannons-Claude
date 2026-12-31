#!/usr/bin/env python3
"""Generates the cannon texture: four 128x128 material areas (original pixel art)."""
import random
from PIL import Image

random.seed(7)
img = Image.new('RGBA', (256, 256))


def fill(ox, oy, base, noise, plank=0, grain=False):
    for y in range(128):
        row = random.randint(-8, 8) if grain else 0
        for x in range(128):
            if (x % 2 == 0):
                n = random.randint(-noise, noise)
            d = n + row
            if plank and y % plank == plank - 1:
                d -= 34
            if plank and (x + (y // plank) * 11) % 23 == 0:
                d -= 26
            img.putpixel((ox + x, oy + y), tuple(max(0, min(255, c + d)) for c in base) + (255,))


fill(0, 0, (132, 92, 50), 10, plank=4, grain=True)    # oak carriage
fill(128, 0, (82, 56, 32), 9, plank=5, grain=True)    # dark wood: wheels, trail
fill(0, 128, (62, 64, 70), 9)                          # iron barrel
fill(128, 128, (38, 39, 44), 6)                        # dark iron: bands, rims, bore
img.save('src/main/resources/assets/cannons/textures/entity/cannon.png')
