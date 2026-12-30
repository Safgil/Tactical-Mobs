#!/usr/bin/env python3
"""Вид брони №31–40: слои 128×64, 3D-шлемы, крылья, иконки частей. Нужен Pillow. Запуск: python3 tools/gen_armor.py"""
import json, random, zlib
from pathlib import Path
from PIL import Image, ImageDraw

RES = Path(__file__).resolve().parent.parent / "src/main/resources"
ASSETS, DATA, MOD = RES / "assets/tacticalmobs", RES / "data/tacticalmobs", "tacticalmobs:"
# тёмный, основной, светлый, акцент, свечение, узор
SETS = {
    "dragon_armor":    ("#3b0d10", "#8e2320", "#cf4a2e", "#f2a93b", "#ffd75e", "scales"),
    "ice_armor":       ("#23587f", "#6fb6de", "#d4f4ff", "#ffffff", "#aef3ff", "facets"),
    "berserker_armor": ("#241c1d", "#5d5052", "#93827e", "#b3171f", "#ff4438", "scratch"),
    "shadow_armor":    ("#0c0a12", "#28223a", "#443a60", "#8b52e0", "#c493ff", "wisps"),
    "guardian_armor":  ("#343d48", "#8d99a5", "#cfd8e0", "#2f6bd0", "#7fc4ff", "plates"),
    "hunter_armor":    ("#2b1d0c", "#6d4c2a", "#9c7444", "#4f7f32", "#b6e36a", "leather"),
    "mage_armor":      ("#1b1446", "#41339a", "#6c5cd0", "#e8bc3c", "#8ef6ff", "runes"),
    "void_armor":      ("#07040c", "#1d1030", "#3a2160", "#a830e0", "#f08cff", "cracks"),
    "explorer_armor":  ("#4a3219", "#a47c4b", "#d2ad76", "#2d9c8c", "#fff1a6", "straps"),
    "phoenix_armor":   ("#6e1606", "#d8481a", "#ff8a24", "#ffd23e", "#fff3a0", "feathers"),
}
WINGS = {"dragon_armor": "bat", "ice_armor": "shard", "void_armor": "torn", "phoenix_armor": "feather"}
SLOTS = {"helmet": "head", "chestplate": "chest", "leggings": "legs", "boots": "feet"}
EMBLEMS = {  # 7×7
    "dragon_armor":    "1.....1|11...11|.11111.|.1.1.1.|.11111.|..111..|...1...",
    "ice_armor":       "...1...|.1.1.1.|..111..|1111111|..111..|.1.1.1.|...1...",
    "berserker_armor": "1..1..1|11.11.1|.11.11.|..11.11|...11.1|....11.|.....11",
    "shadow_armor":    "..111..|.11....|11.....|11.....|11.....|.11...1|..1111.",
    "guardian_armor":  "1111111|1..1..1|1..1..1|1111111|.1.1.1.|..111..|...1...",
    "hunter_armor":    "......1|...111.|..1111.|.11111.|.1111..|.111...|1......",
    "mage_armor":      "...1...|...1...|..111..|1111111|..111..|.11.11.|.1...1.",
    "void_armor":      "..111..|.1...1.|1..1..1|1.111.1|1..1..1|.1...1.|..111..",
    "explorer_armor":  "...1...|..111..|.1.1.1.|111.111|.1.1.1.|..111..|...1...",
    "phoenix_armor":   "1.....1|11.1.11|1111111|.11111.|..111..|..1.1..|.1...1.",
}

def rgb(h, a=255):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5)) + (a,)

def mix(a, b, t):
    t = max(0.0, min(1.0, t))
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(4))

class Style:
    def __init__(self, name):
        d, m, l, a, g, self.kind = SETS[name]
        self.d, self.m, self.l, self.a, self.g = map(rgb, (d, m, l, a, g))
        self.name = name

def material(st, x, y, w, h, rnd):
    """Цвет точки: мягкий свет сверху слева, зерно и узор комплекта."""
    t = y / max(1, h - 1) * 0.75 + x / max(1, w - 1) * 0.25
    c = mix(st.l, st.m, t * 2) if t < 0.5 else mix(st.m, st.d, (t - 0.5) * 1.3)
    c = mix(c, st.d if rnd.random() < 0.5 else st.l, rnd.random() * 0.14)
    k = st.kind
    if k == "scales":
        sx, sy = (x + (y // 4) % 2 * 3) % 6, y % 4
        if (sy == 3 and 1 <= sx <= 4) or (sy == 2 and sx in (0, 5)):
            c = mix(c, st.d, 0.75)
        elif sy == 0 and sx in (2, 3):
            c = mix(c, st.a, 0.45)
    elif k == "facets":
        p, q = (x + y) % 11, (x - y) % 13
        if p == 0 or q == 0:
            c = mix(c, st.a, 0.7)
        elif p < 4 and q < 5:
            c = mix(c, st.l, 0.5)
    elif k == "scratch":
        if (x - y) % 13 in (0, 1) and (y // 7 + x // 9) % 2 == 0:
            c = st.a if (x - y) % 13 == 0 else mix(st.a, st.d, 0.5)
    elif k == "wisps":
        if (x + int(3 * ((y % 9) / 9.0) * ((y // 9) % 2 * 2 - 1))) % 9 == 0 and y % 14 > 4:
            c = mix(c, st.a, 0.55)
    elif k == "plates":
        if y % 8 == 6:
            c = st.d
        elif y % 8 == 7:
            c = mix(c, st.l, 0.7)
        elif y % 8 == 2 and x % 8 == 2:
            c = st.l
    elif k == "leather":
        if x % 10 == 2 and y % 3 != 2:
            c = mix(c, st.l, 0.8)
        elif (x * 3 + y * 7) % 29 == 0:
            c = st.d
        if y % 16 in (12, 13):
            c = mix(c, st.a, 0.8)
    elif k == "runes":
        if x % 7 in (2, 4) and y % 9 in (3, 4, 5) and (x * 5 + y // 9 * 3) % 4:
            c = st.g if (x + y) % 3 == 0 else st.a
    elif k == "cracks":
        v = (x + (3 if (y // 5) % 2 else -2) + y // 3) % 12
        if v == 0:
            c = st.g if y % 5 < 2 else st.a
        elif v == 1:
            c = mix(c, st.a, 0.35)
    elif k == "straps":
        if (x + y) % 17 < 3:
            c = mix(st.d, st.m, 0.35)
        if y % 14 == 5 and x % 6 < 2:
            c = st.a
    elif k == "feathers":
        sx, sy = (x + (y // 6) % 2 * 3) % 6, y % 6
        if sy >= 3 and abs(sx - 2.5) > 5 - sy:
            c = mix(c, st.d, 0.6)
        elif sy in (1, 2, 3, 4) and sx in (2, 3):
            c = mix(c, st.a, 0.65)
    return c

def panel(img, st, box, key, trim=True):
    """Пластина: материал, фаска и окантовка. box в точках 64×32, рисуется вдвое крупнее."""
    x0, y0, w, h = (v * 2 for v in box)
    rnd = random.Random(zlib.crc32(f"{st.name}/{key}".encode()))
    for y in range(h):
        for x in range(w):
            c = material(st, x, y, w, h, rnd)
            if trim:
                if y == 0 or x == 0:
                    c = mix(st.l, st.g, 0.25)
                elif y == h - 1 or x == w - 1:
                    c = st.d
                elif y == 1 or x == 1:
                    c = mix(c, st.d, 0.35)
            img.putpixel((x0 + x, y0 + y), c)

def emblem(img, st, ox, oy, scale=2):
    rows = EMBLEMS[st.name].split("|")
    pts = [(x, y) for y, r in enumerate(rows) for x, ch in enumerate(r) if ch == "1"]
    d = ImageDraw.Draw(img)
    for col, off in ((st.d, 1), (st.g, 0)):
        for x, y in pts:
            px, py = ox + x * scale + off, oy + y * scale + off
            d.rectangle((px, py, px + scale - 1, py + scale - 1), fill=col)

def layer_body(st):
    """Нагрудник, наплечники, наручи, сапоги. Голова пустая: шлем объёмный, отдельной моделью."""
    img = Image.new("RGBA", (128, 64))
    d = ImageDraw.Draw(img)
    for i, box in enumerate([(20, 16, 8, 4), (16, 20, 4, 12), (20, 20, 8, 12), (28, 20, 4, 12), (32, 20, 8, 12)]):
        panel(img, st, box, f"torso{i}")
    for x in range(48, 48 + 32):  # изогнутый вырез у шеи
        depth = max(0, 4 - abs(x - 47.5 - 16) // 3)
        for y in range(40, 40 + int(depth)):
            img.putpixel((x - 8 + 0, y), (0, 0, 0, 0))
    emblem(img, st, 41, 47)
    d.rectangle((32, 60, 79, 62), fill=st.d)  # ремень
    d.rectangle((45, 59, 50, 63), fill=st.a)
    panel(img, st, (44, 16, 4, 4), "shoulder_top")
    panel(img, st, (40, 20, 16, 5), "shoulder")
    for x in range(80, 112):  # зубчатый край наплечника
        for y in range(50, 50 + (3 - abs((x % 8) - 4))):
            img.putpixel((x, y), st.a if y == 50 else st.d)
    panel(img, st, (40, 28, 16, 3), "cuff")
    for i in range(4):
        d.rectangle((83 + i * 8, 58, 84 + i * 8, 59), fill=st.g)
    panel(img, st, (8, 16, 4, 4), "sole")
    panel(img, st, (0, 26, 16, 6), "boot")
    d.rectangle((0, 52, 31, 53), fill=st.a)
    d.rectangle((0, 62, 31, 63), fill=st.d)
    d.rectangle((10, 56, 13, 59), fill=st.g)
    return img

def layer_legs(st):
    img = Image.new("RGBA", (128, 64))
    d = ImageDraw.Draw(img)
    panel(img, st, (16, 27, 24, 5), "waist")
    panel(img, st, (4, 16, 4, 4), "leg_top")
    panel(img, st, (0, 20, 16, 10), "legs")
    d.rectangle((32, 54, 79, 55), fill=st.d)
    d.rectangle((44, 55, 51, 60), fill=st.a)
    d.rectangle((46, 57, 49, 58), fill=st.g)
    for ox in (8, 24):  # наколенники
        d.polygon([(ox, 49), (ox + 7, 49), (ox + 7, 53), (ox + 4, 56), (ox + 3, 56), (ox, 53)], fill=st.l, outline=st.d)
        d.rectangle((ox + 3, 51, ox + 4, 52), fill=st.g)
    return img

def wing(st, kind):
    """Крыло 20×40 в координатах развёртки элитр."""
    mask = Image.new("L", (20, 40))
    d = ImageDraw.Draw(mask)
    if kind == "bat":
        d.polygon([(0, 0), (19, 0), (19, 8), (17, 36), (14, 26), (11, 39), (8, 27), (4, 34), (2, 20), (0, 12)], fill=255)
    elif kind == "shard":
        d.polygon([(0, 0), (19, 0), (18, 22), (15, 18), (14, 39), (10, 20), (7, 32), (5, 15), (1, 24)], fill=255)
    elif kind == "torn":
        d.polygon([(0, 0), (19, 0), (19, 30), (16, 24), (15, 39), (12, 28), (9, 35), (8, 22), (3, 31), (4, 17), (0, 14)], fill=255)
        d.ellipse((6, 9, 10, 15), fill=0)
    else:
        d.polygon([(0, 0), (19, 0), (19, 14), (0, 8)], fill=255)
        for i, ln in enumerate((18, 24, 31, 39)):
            x = i * 5
            d.rounded_rectangle((x, 4, x + 4, ln), radius=2, fill=255)
    img = Image.new("RGBA", (20, 40))
    on = lambda x, y: 0 <= x < 20 and 0 <= y < 40 and mask.getpixel((x, y)) > 0
    for y in range(40):
        for x in range(20):
            if not on(x, y):
                continue
            c = mix(st.m, st.d, y / 60)
            if kind == "bat":
                c = mix(st.m, st.d, 0.45)
                if x in (2, 3) or abs(x - y // 3 - 3) == 0 or abs(x - y // 8 - 2) == 0 or y < 4:
                    c = st.l if y < 4 else st.a
            elif kind == "shard":
                c = mix(st.l, st.m, y / 39)
                if (x + y) % 7 == 0 or y < 3:
                    c = st.a
            elif kind == "torn":
                c = mix(st.d, st.m, (x % 6) / 6)
                if y < 3 or (x * 7 + y * 3) % 31 == 0:
                    c = st.g
            else:
                c = mix(st.a, st.m, y / 26) if y < 26 else mix(st.m, st.d, (y - 26) / 13)
                if x % 5 == 2 and y > 8:
                    c = st.g
                if x % 5 == 0 and y > 12:
                    c = st.d
            if not all(on(x + dx, y + dy) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                c = st.g if y > 20 else st.d
            img.putpixel((x, y), c)
    return img

def layer_wings(st, kind):
    img = Image.new("RGBA", (128, 64))
    w = wing(st, kind)
    img.paste(w, (72, 4))                                          # наружная сторона
    img.paste(w.transpose(Image.FLIP_LEFT_RIGHT), (48, 4))         # внутренняя
    return img

# ---------------------------------------------------------------- 3D-шлемы
# Координаты модели: голова занимает куб 4..12, лицо смотрит на север (меньшие z).
TILE = {"main": (0, 0), "dark": (8, 0), "accent": (0, 8), "glow": (8, 8)}

def box(x1, y1, z1, x2, y2, z2, mat="main", rot=None, glow=False):
    size = {"north": (x2 - x1, y2 - y1), "south": (x2 - x1, y2 - y1), "east": (z2 - z1, y2 - y1),
            "west": (z2 - z1, y2 - y1), "up": (x2 - x1, z2 - z1), "down": (x2 - x1, z2 - z1)}
    u, v = TILE[mat]
    faces = {f: {"uv": [u, v, u + round(min(8, max(1, w) * 0.8), 2), v + round(min(8, max(1, h) * 0.8), 2)],
                 "texture": "#t"} for f, (w, h) in size.items()}
    e = {"from": [x1, y1, z1], "to": [x2, y2, z2], "faces": faces}
    if rot:
        axis, angle, origin = rot
        e["rotation"] = {"axis": axis, "angle": angle, "origin": origin}
    if glow or mat == "glow":
        e["light_emission"] = 15
    return e

def pair(x1, y1, z1, x2, y2, z2, mat="main", rot=None, glow=False):
    """Деталь и её зеркальная копия относительно x=8."""
    other = None
    if rot:
        axis, angle, (ox, oy, oz) = rot
        other = (axis, angle if axis == "x" else -angle, [16 - ox, oy, oz])
    return [box(x1, y1, z1, x2, y2, z2, mat, rot, glow), box(16 - x2, y1, z1, 16 - x1, y2, z2, mat, other, glow)]

def shell():
    """Общий шлем: купол, затылок, бока, налобник и щитки, лицо открыто."""
    return [box(3.4, 11.4, 3.4, 12.6, 12.8, 12.6), box(3.4, 3.8, 11.6, 12.6, 11.4, 12.7),
            *pair(3.3, 5.5, 4.5, 4.3, 11.4, 11.6), box(3.3, 10, 3.2, 12.7, 11.6, 4.3, "dark"),
            *pair(3.3, 4, 3.3, 5, 7.5, 4.5, "dark")]

def helmet(name):
    if name == "dragon_armor":  # изогнутые рога и гребень
        extra = [*pair(2.4, 10, 7, 4.4, 14, 9, "accent", ("z", 22.5, [3.4, 10, 8])),
                 *pair(0.6, 13.2, 7.4, 2.1, 16.6, 8.6, "accent", ("x", 22.5, [1.4, 13.2, 8])),
                 *[box(7.3, 12.8, z, 8.7, 14.8 - i * 0.4, z + 1.2, "glow") for i, z in enumerate((4.6, 6.8, 9, 11.2))],
                 *pair(5, 10.4, 2.9, 6.6, 11.2, 3.3, "glow")]
    elif name == "ice_armor":  # венец из кристаллов
        extra = [box(7.1, 12.4, 3.2, 8.9, 17.5, 4.6, "glow"),
                 *pair(4.6, 12.4, 3.4, 6, 15.5, 4.8, "accent", ("z", 22.5, [5.3, 12.4, 4])),
                 *pair(3.2, 11.6, 5.6, 4.6, 15.4, 7, "glow", ("z", 45, [3.9, 11.6, 6])),
                 *pair(3.4, 11.6, 9, 4.6, 14, 10.2, "accent", ("z", 45, [4, 11.6, 9]))]
    elif name == "berserker_armor":  # бычьи рога
        extra = [*pair(0, 8.6, 6.8, 3.4, 10.8, 9, "dark"), *pair(-1.6, 9.8, 7.1, 0.6, 14, 8.7, "accent"),
                 *pair(-1.2, 13.4, 7.4, 0.2, 16, 8.4, "glow"), box(7.3, 6.8, 2.8, 8.7, 11.6, 3.4, "accent"),
                 box(7.2, 12.8, 3.6, 8.8, 13.8, 12.4, "dark")]
    elif name == "shadow_armor":  # капюшон с горящими глазами
        extra = [box(3, 12.4, 2.4, 13, 13.6, 13), *pair(2.6, 4.4, 2.8, 3.6, 12.4, 12.6),
                 box(3, 3.4, 12.4, 13, 12.4, 13.4), box(5.5, 9, 13.2, 10.5, 12.6, 15, "dark", ("x", -22.5, [8, 12, 13])),
                 box(4.3, 4, 3.5, 11.7, 6.6, 3.9, "dark"), *pair(5, 8, 3.2, 6.8, 9, 3.8, "glow")]
    elif name == "guardian_armor":  # плюмаж и забрало
        extra = [box(7.2, 12.8, 4, 8.8, 14.4, 12, "dark"), box(7, 14.4, 5, 9, 17.4, 12.6, "accent"),
                 box(7, 11, 12.6, 9, 16.4, 14.4, "accent", ("x", 22.5, [8, 15, 12.6])),
                 box(3.6, 7.3, 2.9, 12.4, 8, 3.5, "main"), box(7.5, 5, 2.8, 8.5, 10, 3.4, "main"),
                 *pair(2.6, 8, 6, 3.4, 11, 10, "glow")]
    elif name == "hunter_armor":  # оленьи рога и перо
        extra = [*pair(3.6, 12.2, 7.4, 4.6, 16.4, 8.4, "accent", ("z", 22.5, [4.1, 12.2, 8])),
                 *pair(1.2, 14.6, 7.5, 3.4, 15.4, 8.3, "accent"), *pair(1.2, 15.4, 7.5, 2, 17.2, 8.3, "accent"),
                 *pair(2.8, 16, 7.5, 3.6, 18.4, 8.3, "accent"),
                 box(2.6, 9, 9, 3.3, 15, 10.4, "glow", ("x", 22.5, [3, 9, 9.5])), box(3, 9.6, 3, 13, 10.4, 13, "dark")]
    elif name == "mage_armor":  # остроконечная шляпа с полями и звездой
        return [box(1.4, 11.2, 1.4, 14.6, 12, 14.6, "dark"), box(3.4, 12, 3.4, 12.6, 13.4, 12.6, "accent"),
                box(4, 13.4, 4, 12, 15.6, 12), box(5.2, 15.6, 5.4, 10.8, 17.8, 11),
                box(6.2, 17.6, 7, 9.8, 20, 10.6, "main", ("x", 22.5, [8, 17.6, 8])),
                box(7, 19.4, 9.6, 9, 21.4, 11.6, "dark", ("x", 45, [8, 19.4, 10])),
                box(7.2, 14, 3.4, 8.8, 15.6, 4, "glow", ("z", 45, [8, 14.8, 3.7])),
                *pair(3.4, 3.8, 11.6, 5, 11.2, 12.6)]
    elif name == "void_armor":  # парящий нимб и осколки
        extra = [box(4, 15.2, 4, 12, 16, 5, "glow"), box(4, 15.2, 11, 12, 16, 12, "glow"),
                 *pair(4, 15.2, 5, 5, 16, 11, "glow"),
                 *pair(0.6, 9, 7, 2.2, 13, 8.6, "accent", ("z", -22.5, [1.4, 11, 8])),
                 *pair(1.4, 5, 9, 2.6, 7.4, 10.2, "glow", ("z", 22.5, [2, 6, 9.6])),
                 box(7, 12.8, 3.4, 9, 14.6, 4.4, "accent", ("z", 45, [8, 13.7, 4])), *pair(5, 8.6, 3, 6.8, 9.3, 3.4, "glow")]
        return [box(3.4, 11.4, 3.4, 12.6, 12.8, 12.6, "dark"), box(3.4, 3.8, 11.6, 12.6, 11.4, 12.7, "dark"),
                *pair(3.3, 4, 3.6, 4.3, 11.4, 11.6, "dark"), box(3.3, 10, 3.2, 12.7, 11.6, 4.3), *extra]
    elif name == "explorer_armor":  # шляпа с полями, очки и фонарь
        return [box(1.8, 10.8, 1.8, 14.2, 11.6, 14.2), box(3.6, 11.6, 3.6, 12.4, 14.8, 12.4),
                box(3.4, 11.8, 3.4, 12.6, 12.8, 12.6, "dark"),
                *pair(4.4, 11.8, 2.8, 7.2, 13.8, 3.6, "accent"), *pair(5, 12.3, 2.6, 6.6, 13.3, 2.9, "glow"),
                box(7.2, 12.6, 2.9, 8.8, 13, 3.5, "dark"), box(12.4, 12.4, 6.4, 14, 14.6, 8.4, "glow"),
                box(3.4, 4.4, 11.6, 12.6, 10.8, 12.6, "dark")]
    else:  # феникс: гребень из перьев
        extra = [box(7.2, 12.6, 3.2, 8.8, 16, 4.8, "glow", ("x", -22.5, [8, 12.6, 4])),
                 box(7.3, 12.6, 5.4, 8.7, 18.4, 7, "accent", ("x", 22.5, [8, 12.6, 6])),
                 box(7.3, 12.6, 8, 8.7, 17.6, 9.6, "accent", ("x", 45, [8, 12.6, 9])),
                 box(7.4, 11, 11.4, 8.6, 16.4, 12.8, "main", ("x", 45, [8, 11, 12])),
                 *pair(2.2, 9, 8, 3.3, 14.6, 9.4, "accent", ("x", 45, [3, 9, 8.6])),
                 *pair(2.4, 8, 9.6, 3.3, 12.6, 10.8, "glow", ("x", 45, [3, 8, 10])),
                 box(7, 10.4, 2.7, 9, 12.4, 3.3, "glow", ("z", 45, [8, 11.4, 3]))]
    return shell() + extra

def helmet_texture(st):
    img = Image.new("RGBA", (64, 64))
    for mat, (u, v) in TILE.items():
        tile = Image.new("RGBA", (32, 32))
        rnd = random.Random(zlib.crc32(f"{st.name}/{mat}".encode()))
        for y in range(32):
            for x in range(32):
                if mat == "main":
                    c = material(st, x, y, 32, 32, rnd)
                elif mat == "dark":
                    c = mix(material(st, x, y, 32, 32, rnd), st.d, 0.65)
                elif mat == "accent":
                    c = mix(st.a, st.d, y / 70 + (0.3 if y % 5 == 4 else 0) + rnd.random() * 0.1)
                else:
                    c = mix(st.g, st.a, abs(x % 8 - 3.5) / 7 + rnd.random() * 0.15)
                tile.putpixel((x, y), c)
        img.paste(tile, (u * 4, v * 4))
    return img

# ---------------------------------------------------------------- иконки
SHAPES = {  # многоугольники на 32×32
    "chestplate": [[(3, 6), (10, 3), (13, 7), (18, 7), (21, 3), (28, 6), (30, 14), (24, 15), (23, 29), (8, 29), (7, 15), (1, 14)]],
    "leggings": [[(7, 3), (24, 3), (26, 29), (18, 29), (16, 14), (15, 14), (13, 29), (5, 29)]],
    "boots": [[(5, 7), (13, 7), (13, 27), (2, 27), (2, 21), (5, 19)], [(18, 7), (26, 7), (26, 19), (29, 21), (29, 27), (18, 27)]],
}
HORNS = {"dragon_armor": [(8, 10), (2, 2), (12, 7)], "berserker_armor": [(6, 14), (0, 8), (2, 2), (8, 10)],
         "ice_armor": [(12, 8), (16, 0), (20, 8)], "shadow_armor": [(10, 8), (20, 2), (24, 10)],
         "guardian_armor": [(12, 7), (14, 1), (25, 3), (20, 7)], "hunter_armor": [(9, 9), (5, 1), (8, 4), (11, 1), (12, 8)],
         "mage_armor": [(8, 13), (20, 0), (23, 13)], "void_armor": [(8, 3), (23, 3), (23, 5), (8, 5)],
         "explorer_armor": [(1, 14), (8, 10), (23, 10), (30, 14)], "phoenix_armor": [(12, 9), (14, 0), (17, 5), (22, 1), (21, 10)]}

def icon(piece, st):
    mask = Image.new("L", (32, 32))
    d = ImageDraw.Draw(mask)
    if piece == "helmet":
        d.pieslice((6, 6, 25, 27), 180, 360, fill=255)
        d.rectangle((6, 16, 25, 26), fill=255)
        d.rectangle((11, 18, 20, 26), fill=0)
        horn = HORNS[st.name]
        d.polygon(horn, fill=255)
        if st.name in ("dragon_armor", "berserker_armor", "hunter_armor"):
            d.polygon([(31 - x, y) for x, y in horn], fill=255)
    else:
        for poly in SHAPES[piece]:
            d.polygon(poly, fill=255)
    img = Image.new("RGBA", (32, 32))
    rnd = random.Random(zlib.crc32(f"{st.name}/{piece}".encode()))
    on = lambda x, y: 0 <= x < 32 and 0 <= y < 32 and mask.getpixel((x, y)) > 0
    for y in range(32):
        for x in range(32):
            if not on(x, y):
                continue
            c = material(st, x, y, 32, 32, rnd)
            if not all(on(x + dx, y + dy) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                c = mix(st.d, (0, 0, 0, 255), 0.35)
            elif not on(x - 2, y) or not on(x, y - 2):
                c = mix(c, st.g, 0.45)
            img.putpixel((x, y), c)
    if piece == "chestplate":
        emblem(img, st, 12, 13, 1)
    elif piece == "helmet":
        ImageDraw.Draw(img).rectangle((9, 15, 22, 16), fill=st.a)
    elif piece == "leggings":
        ImageDraw.Draw(img).rectangle((8, 5, 23, 6), fill=st.a)
    else:
        for x in (6, 19):
            ImageDraw.Draw(img).rectangle((x, 9, x + 6, 10), fill=st.a)
    return img

def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, ensure_ascii=False, indent=2) + "\n", "utf-8")

def save(img, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)

def model_ref(name):
    return {"type": "minecraft:model", "model": f"{MOD}item/{name}"}

def equippable(cid, comp):
    path = DATA / "recipe" / f"{cid}.json"
    recipe = json.loads(path.read_text("utf-8"))
    recipe["result"]["components"]["minecraft:item_model"] = MOD + cid
    recipe["result"]["components"]["minecraft:equippable"] = comp
    write(path, recipe)

def main():
    for name in SETS:
        st = Style(name)
        layers = {"humanoid": [{"texture": MOD + name}], "humanoid_leggings": [{"texture": MOD + name}]}
        save(layer_body(st), ASSETS / "textures/entity/equipment/humanoid" / f"{name}.png")
        save(layer_legs(st), ASSETS / "textures/entity/equipment/humanoid_leggings" / f"{name}.png")
        if name in WINGS:  # слой крыльев на нагруднике: игра рисует их на модели элитр
            layers["wings"] = [{"texture": MOD + name}]
            save(layer_wings(st, WINGS[name]), ASSETS / "textures/entity/equipment/wings" / f"{name}.png")
        write(ASSETS / "equipment" / f"{name}.json", {"layers": layers})
        save(helmet_texture(st), ASSETS / "textures/item" / f"{name}_helmet3d.png")
        write(ASSETS / "models/item" / f"{name}_helmet_3d.json", {
            "textures": {"t": f"{MOD}item/{name}_helmet3d", "particle": f"{MOD}item/{name}_helmet3d"},
            "elements": helmet(name),
            "display": {"head": {"scale": [1.6, 1.6, 1.6]},  # 1 единица модели = 1 пиксель головы
                        "thirdperson_righthand": {"rotation": [70, 45, 0], "translation": [0, 2, 0], "scale": [0.4, 0.4, 0.4]},
                        "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.45, 0.45, 0.45]}}})
        for piece, slot in SLOTS.items():
            cid = f"{name}_{piece}"
            save(icon(piece, st), ASSETS / "textures/item" / f"{cid}.png")
            write(ASSETS / "models/item" / f"{cid}.json",
                  {"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD}item/{cid}"}})
            if piece == "helmet":  # в инвентаре плоская иконка, на голове и в руке объёмная модель
                write(ASSETS / "items" / f"{cid}.json", {"model": {
                    "type": "minecraft:select", "property": "minecraft:display_context",
                    "cases": [{"when": ["gui", "ground", "fixed"], "model": model_ref(cid)}],
                    "fallback": model_ref(cid + "_3d")}})
                equippable(cid, {"slot": slot})  # без asset_id игра рисует на голове саму модель
            else:
                write(ASSETS / "items" / f"{cid}.json", {"model": model_ref(cid)})
                equippable(cid, {"slot": slot, "asset_id": MOD + name})
    # №96: у крыльев феникса теперь своя текстура и на спине
    write(ASSETS / "equipment/phoenix_wings.json", {"layers": {"wings": [{"texture": MOD + "phoenix_armor"}]}})
    equippable("phoenix_wings", {"slot": "chest", "asset_id": MOD + "phoenix_wings", "damage_on_hurt": False})

if __name__ == "__main__":
    main()
