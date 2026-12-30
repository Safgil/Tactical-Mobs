#!/usr/bin/env python3
"""Генератор 50 построек Tactical Mobs: шаблоны .nbt, генерация в мире и лут.

Запуск из корня проекта:  python3 tools/gen_structures.py
Всё детерминировано: повторный запуск даёт те же файлы.
"""
import gzip, json, math, random, struct, sys, zlib
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from decor import decorate, extras, stairs, slab

DATA_VERSION = 4903  # Minecraft 26.2
ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else Path(__file__).resolve().parent.parent) / "src/main/resources"
DATA = ROOT / "data/tacticalmobs"
MC = "minecraft:"

# ---------------------------------------------------------------- NBT
class Byte(int): pass
class Short(int): pass
class Float(float): pass

def tag_of(v):
    if isinstance(v, Byte): return 1
    if isinstance(v, Short): return 2
    if isinstance(v, int): return 3
    if isinstance(v, Float): return 5
    if isinstance(v, float): return 6
    if isinstance(v, str): return 8
    if isinstance(v, list): return 9
    if isinstance(v, dict): return 10
    raise TypeError(v)

def payload(v):
    t = tag_of(v)
    if t in (1, 2, 3, 5, 6):
        return struct.pack(">" + {1: "b", 2: "h", 3: "i", 5: "f", 6: "d"}[t], v)
    if t == 8:
        b = v.encode("utf-8"); return struct.pack(">H", len(b)) + b
    if t == 9:
        e = tag_of(v[0]) if v else 0
        return struct.pack(">bi", e, len(v)) + b"".join(payload(x) for x in v)
    return b"".join(struct.pack(">b", tag_of(x)) + payload(k) + payload(x) for k, x in v.items()) + b"\0"

# ---------------------------------------------------------------- построитель
DIRS = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}
OPP = {"north": "south", "south": "north", "west": "east", "east": "west"}

class B:
    def __init__(self):
        self.g, self.ent, self.spots, self.doors = {}, [], [], []

    def set(self, x, y, z, block, nbt=None, **p):
        self.g[(x, y, z)] = (block, p, nbt)

    def get(self, x, y, z):
        return self.g.get((x, y, z), (None, {}, None))[0]

    def fill(self, x1, y1, z1, x2, y2, z2, block, **p):
        for x in range(x1, x2 + 1):
            for y in range(y1, y2 + 1):
                for z in range(z1, z2 + 1):
                    self.set(x, y, z, block, **p)

    def mix(self, x1, y1, z1, x2, y2, z2, blocks, rnd):
        for x in range(x1, x2 + 1):
            for y in range(y1, y2 + 1):
                for z in range(z1, z2 + 1):
                    self.set(x, y, z, rnd.choice(blocks))

# ---------------------------------------------------------------- формы
# Каждая форма ставит блоки и складывает в b.spots места на полу (x, y, z),
# где можно разместить сундуки, спавнеры, охрану и ловушки. Последнее место - сокровищница.

def floor_spots(b, x1, z1, x2, z2, y):
    cells = [(x, y, z) for x in range(x1, x2 + 1) for z in range(z1, z2 + 1)
             if b.get(x, y, z) in (None, "air", "water") and b.get(x, y - 1, z) not in (None, "air", "water")]
    b.spots += cells

def room(b, m, x1, y1, z1, x2, y2, z2, rnd, air="air", ruin=0.0):
    b.mix(x1, y1, z1, x2, y1, z2, m["floor"], rnd)
    for y in range(y1 + 1, y2):
        for x in range(x1, x2 + 1):
            for z in range(z1, z2 + 1):
                edge = x in (x1, x2) or z in (z1, z2)
                corner = x in (x1, x2) and z in (z1, z2)
                if not edge:
                    b.set(x, y, z, air)
                elif corner:
                    b.set(x, y, z, m["pillar"])
                elif ruin and rnd.random() < ruin * (y - y1) / max(1, y2 - y1 - 1):
                    b.set(x, y, z, air)
                else:
                    pilaster = (x - x1 if z in (z1, z2) else z - z1) % 4 == 0
                    top = y == y2 - 1 and y2 - y1 >= 5
                    b.set(x, y, z, m["pillar"] if (top or pilaster) and not ruin else rnd.choice(m["wall"]))

def door(b, x, y, z, air="air"):
    b.doors.append((x, y, z))
    b.set(x, y, z, air); b.set(x, y + 1, z, air)

def windows(b, m, x1, y, z1, x2, z2):
    cx, cz = (x1 + x2) // 2, (z1 + z2) // 2
    for x, z in ((x1, cz), (x2, cz), (cx, z1)):
        b.set(x, y, z, m["window"]); b.set(x, y + 1, z, m["window"])

def lamp(b, m, x, y, z):
    b.set(x, y, z, m["light"], **({"hanging": "false"} if m["light"].endswith("lantern") and m["light"] != "sea_lantern" else {}))

def stair(b, x, y, z, name, facing, shape="straight"):
    b.set(x, y, z, name, facing=facing, half="bottom", shape=shape, waterlogged="false")

def pyramid_roof(b, m, x1, y, z1, x2, z2):
    st, sl = stairs(m["roof"]), slab(m["roof"])
    if st:  # свес крыши за стены
        for x in range(x1 - 1, x2 + 2):
            for z in range(z1 - 1, z2 + 2):
                if (x in (x1 - 1, x2 + 1) or z in (z1 - 1, z2 + 1)) and b.get(x, y, z) is None:
                    b.set(x, y, z, sl, type="top", waterlogged="false")
    while x1 <= x2 and z1 <= z2:
        b.fill(x1, y, z1, x2, y, z2, m["roof"])
        if st and x1 < x2 and z1 < z2:
            for x in range(x1 + 1, x2):
                stair(b, x, y, z1, st, "south"); stair(b, x, y, z2, st, "north")
            for z in range(z1 + 1, z2):
                stair(b, x1, y, z, st, "east"); stair(b, x2, y, z, st, "west")
            stair(b, x1, y, z1, st, "south", "outer_left"); stair(b, x2, y, z1, st, "south", "outer_right")
            stair(b, x1, y, z2, st, "north", "outer_right"); stair(b, x2, y, z2, st, "north", "outer_left")
        elif sl:
            b.fill(x1, y, z1, x2, y, z2, sl, type="bottom", waterlogged="false")
        x1 += 1; z1 += 1; x2 -= 1; z2 -= 1; y += 1

def cabin(b, m, r, w=7, h=5, porch=False):
    room(b, m, 0, 0, 0, w - 1, h, w - 1, r)
    pyramid_roof(b, m, 0, h, 0, w - 1, w - 1)
    door(b, w // 2, 1, w - 1); windows(b, m, 0, 2, 0, w - 1, w - 1)
    lamp(b, m, 1, 1, w - 2)
    b.set(1, 1, 1, "crafting_table"); b.set(2, 1, 1, m["deco"])
    floor_spots(b, 1, 1, w - 2, w - 2, 1)
    if porch:
        b.fill(1, 0, w, w - 2, 0, w + 1, m["floor"][0])
        for x in (1, w - 2):
            b.fill(x, 1, w + 1, x, 2, w + 1, m["fence"]); b.set(x, 3, w + 1, m["light"])

def tower(b, m, r, s=7, floors=3, ruin=0.0):
    fh = 5
    for f in range(floors):
        y = f * fh
        room(b, m, 0, y, 0, s - 1, y + fh, s - 1, r, ruin=ruin if f == floors - 1 else 0.0)
        windows(b, m, 0, y + 2, 0, s - 1, s - 1)
        floor_spots(b, 1, 2, s - 2, s - 2, y + 1)
        lamp(b, m, s - 2, y + 1, 1)
    top = floors * fh
    b.mix(0, top, 0, s - 1, top, s - 1, m["floor"], r)
    for i in range(s):
        for p in ((i, 0), (i, s - 1), (0, i), (s - 1, i)):
            if i % 2 == 0 and r.random() >= ruin:
                b.set(p[0], top + 1, p[1], rnd_wall(m, r))
    for y in range(1, top + 1):  # сквозная лестница
        b.set(1, y, 1, "ladder", facing="south")
        b.set(1, y, 0, m["wall"][0])
    door(b, s // 2, 1, s - 1)
    floor_spots(b, 2, 2, s - 3, s - 3, top + 1)

def rnd_wall(m, r):
    return r.choice(m["wall"])

def camp(b, m, r, tents=3):
    b.mix(0, 0, 0, 14, 0, 14, m["floor"], r)
    b.set(7, 1, 7, "campfire", lit="true")
    for dx, dz in ((-2, 0), (2, 0), (0, 2)):
        b.set(7 + dx, 1, 7 + dz, m["pillar"])
    for tx, tz in [(1, 1), (9, 1), (1, 9), (9, 9)][:tents]:
        for i in range(5):
            h = 1 + min(i, 4 - i)
            for dz in range(4):
                st = stairs(m["roof"])
                if st and i != 2:
                    stair(b, tx + i, h, tz + dz, st, "east" if i < 2 else "west")
                else:
                    b.set(tx + i, h, tz + dz, m["roof"])
        floor_spots(b, tx + 1, tz, tx + 3, tz + 3, 1)
    for x, z in ((0, 0), (14, 0), (0, 14), (14, 14)):
        b.fill(x, 1, z, x, 2, z, m["fence"]); b.set(x, 3, z, m["light"])
    b.set(12, 1, 7, m["deco"]); b.set(2, 1, 7, "hay_block")

def ring(b, m, r, rad=6, pillars=8, altar=True):
    c = rad + 1
    for x in range(2 * c + 1):
        for z in range(2 * c + 1):
            if (x - c) ** 2 + (z - c) ** 2 <= (rad + .5) ** 2:
                b.set(x, 0, z, r.choice(m["floor"]))
    for i in range(pillars):
        a = 2 * math.pi * i / pillars
        x, z = c + round(rad * math.cos(a)), c + round(rad * math.sin(a))
        hh = r.randint(2, 5)
        for y in range(1, hh + 1):
            b.set(x, y, z, rnd_wall(m, r))
        b.set(x, hh + 1, z, m["light"] if i % 2 == 0 else m["pillar"])
    if altar:
        b.fill(c - 1, 1, c - 1, c + 1, 1, c + 1, m["pillar"])
        b.set(c, 2, c, m["deco"])
    floor_spots(b, c - 3, c - 3, c + 3, c + 3, 1)

def graveyard(b, m, r, n=15):
    b.mix(0, 0, 0, n - 1, 0, n - 1, m["floor"], r)
    for i in range(n):
        for x, z in ((i, 0), (i, n - 1), (0, i), (n - 1, i)):
            if not (z == n - 1 and abs(x - n // 2) < 2):
                b.set(x, 1, z, m["fence"])
    for x in range(2, n - 2, 3):
        for z in range(2, n - 5, 3):
            if r.random() < .8:
                b.set(x, 1, z, m["wall"][0]); b.set(x, 1, z + 1, r.choice(["podzol", "coarse_dirt"]))
                if r.random() < .35:
                    b.set(x, 2, z, m["deco"])
    room(b, m, n // 2 - 2, 0, n - 6, n // 2 + 2, 4, n - 3, r)
    pyramid_roof(b, m, n // 2 - 2, 4, n - 6, n // 2 + 2, n - 3)
    door(b, n // 2, 1, n - 3)
    floor_spots(b, 1, 1, n - 2, n - 7, 1)
    floor_spots(b, n // 2 - 1, n - 5, n // 2 + 1, n - 4, 1)

def pyramid(b, m, r, size=17):
    hh = size // 2
    for i in range(hh):
        a, z = i, size - 1 - i
        b.mix(a, i, a, z, i, z, m["wall"], r)
    room(b, m, 4, 0, 4, size - 5, 5, size - 5, r)
    c = size // 2
    for zz in range(size - 5, size):
        door(b, c, 1, zz); b.set(c, 0, zz, m["floor"][0])
    for x, z in ((5, 5), (size - 6, 5), (5, size - 6), (size - 6, size - 6)):
        lamp(b, m, x, 1, z)
    b.set(c, hh, c, m["pillar"]); b.set(c, hh + 1, c, m["light"])
    floor_spots(b, 5, 5, size - 6, size - 6, 1)

def fort(b, m, r, n=23, keep_floors=2):
    b.mix(0, 0, 0, n - 1, 0, n - 1, m["floor"], r)
    for i in range(n):
        for x, z in ((i, 0), (i, n - 1), (0, i), (n - 1, i)):
            b.fill(x, 1, z, x, 4, z, rnd_wall(m, r))
            if (x + z) % 2 == 0:
                b.set(x, 5, z, m["wall"][0])
    for cx, cz in ((0, 0), (n - 5, 0), (0, n - 5), (n - 5, n - 5)):
        room(b, m, cx, 0, cz, cx + 4, 7, cz + 4, r)
        b.mix(cx, 7, cz, cx + 4, 7, cz + 4, m["floor"], r)
        door(b, cx + (4 if cx == 0 else 0), 1, cz + 2)
        lamp(b, m, cx + 2, 8, cz + 2)
        floor_spots(b, cx + 1, cz + 1, cx + 3, cz + 3, 1)
    for dx in (-1, 0, 1):
        for y in (1, 2, 3):
            b.set(n // 2 + dx, y, n - 1, "air")
    k1, k2 = n // 2 - 4, n // 2 + 4
    for f in range(keep_floors):
        y = f * 5
        room(b, m, k1, y, k1, k2, y + 5, k2, r)
        windows(b, m, k1, y + 2, k1, k2, k2)
        for x, z in ((k1 + 1, k2 - 1), (k2 - 1, k2 - 1)):
            lamp(b, m, x, y + 1, z)
    pyramid_roof(b, m, k1, keep_floors * 5, k1, k2, k2)
    door(b, n // 2, 1, k2)
    for y in range(1, (keep_floors - 1) * 5 + 1):
        b.set(k1 + 1, y, k1 + 1, "ladder", facing="south")
    floor_spots(b, 6, n - 6, n - 7, n - 2, 1)
    for f in range(keep_floors):
        floor_spots(b, k1 + 2, k1 + 1, k2 - 1, k2 - 2, f * 5 + 1)

def hall(b, m, r, w=11, l=19, h=8, ruin=0.0, spire=False):
    room(b, m, 0, 0, 0, w - 1, h, l - 1, r, ruin=ruin)
    for y in range(h, h + w // 2 + 1):
        i = y - h
        for z in range(l):
            for x in (i, w - 1 - i):
                if r.random() >= ruin:
                    st = stairs(m["roof"])
                    if st and x != w - 1 - x:
                        stair(b, x, y, z, st, "east" if x == i else "west")
                    else:
                        b.set(x, y, z, m["roof"])
            if z in (0, l - 1):
                for x in range(i + 1, w - 1 - i):
                    b.set(x, y, z, rnd_wall(m, r))
    for z in range(3, l - 3, 4):
        for x in (2, w - 3):
            b.fill(x, 1, z, x, h - 1, z, m["pillar"])
        for x in (0, w - 1):
            b.fill(x, 2, z, x, 4, z, m["window"])
        lamp(b, m, 3, 1, z)
    door(b, w // 2, 1, l - 1); door(b, w // 2 - 1, 1, l - 1)
    b.fill(2, 1, 1, w - 3, 1, 3, m["floor"][0])
    b.set(w // 2, 2, 1, m["deco"])
    floor_spots(b, 3, 5, w - 4, l - 3, 1)
    floor_spots(b, 2, 2, w - 3, 3, 2)
    if spire:
        tw = w // 2 - 2
        for y in range(h, h + 12):
            for x in range(tw, tw + 5):
                for z in range(l - 5, l):
                    if x in (tw, tw + 4) or z in (l - 5, l - 1):
                        b.set(x, y, z, rnd_wall(m, r))
        pyramid_roof(b, m, tw, h + 12, l - 5, tw + 4, l - 1)

def ship(b, m, r, l=21, water=False, broken=0.0):
    air = "water" if water else "air"
    for z in range(l):
        half = max(1, min(4, z // 2 + 1, (l - z) // 2 + 1))
        for x in range(4 - half, 5 + half):
            b.set(x, 0, z, m["floor"][0])
            for y in (1, 2, 3):
                edge = x in (4 - half, 4 + half) or z in (0, l - 1)
                if edge:
                    if r.random() >= broken * y / 3:
                        b.set(x, y, z, rnd_wall(m, r))
                    elif water:
                        b.set(x, y, z, "water")
                else:
                    b.set(x, y, z, air)
            if z < 6 or z > l - 7 or r.random() > broken + .35:
                b.set(x, 4, z, m["floor"][-1])
    for mz, mh in ((6, 9), (13, 12)):
        h = int(mh * (1 - broken / 2))
        b.fill(4, 1, mz, 4, 4 + h, mz, m["pillar"])
        for y in range(4 + h - 4, 4 + h):
            for x in range(1, 8):
                if x != 4 and r.random() >= broken:
                    b.set(x, y, mz, "white_wool")
    if not water:
        lamp(b, m, 4, 1, 2); lamp(b, m, 4, 1, l - 3)
        for y in (1, 2, 3, 4):
            b.set(3, y, 10, "ladder", facing="east"); b.set(2, y, 10, m["pillar"])
    floor_spots(b, 3, 3, 5, l - 4, 1)

def lighthouse(b, m, r):
    for y in range(0, 21):
        rad = 4.5 if y < 7 else 3.8 if y < 14 else 3.2
        for x in range(11):
            for z in range(11):
                d = math.hypot(x - 5, z - 5)
                if d <= rad:
                    if y in (0, 7, 14, 20):
                        b.set(x, y, z, m["floor"][0])
                    elif d > rad - 1.1:
                        b.set(x, y, z, m["wall"][(y // 3) % len(m["wall"])])
                    else:
                        b.set(x, y, z, "air")
    for y in range(1, 21):
        b.set(5, y, 3, "ladder", facing="south"); b.set(5, y, 2, m["pillar"])
    for y in (1, 2):
        for z in range(7, 11):
            b.set(5, y, z, "air")
    b.set(5, 21, 5, "sea_lantern"); b.set(5, 22, 5, "sea_lantern")
    for x, z in ((3, 3), (7, 3), (3, 7), (7, 7)):
        b.fill(x, 21, z, x, 23, z, m["fence"])
    pyramid_roof(b, m, 2, 24, 2, 8, 8)
    for y in (1, 8, 15):
        floor_spots(b, 3, 4, 7, 7, y)
        lamp(b, m, 6, y, 6)

def arena(b, m, r, rad=12, tiers=4):
    c = rad + tiers
    for x in range(2 * c + 1):
        for z in range(2 * c + 1):
            d = math.hypot(x - c, z - c)
            if d > c + .3:
                continue
            b.set(x, 0, z, r.choice(m["floor"]))
            if d > rad:
                h = min(tiers + 1, int(d - rad) + 1)
                if abs(x - c) > 2:
                    for y in range(1, h + 1):
                        b.set(x, y, z, rnd_wall(m, r))
    for i in range(8):
        a = 2 * math.pi * (i + .5) / 8
        x, z = c + round((rad - 3) * math.cos(a)), c + round((rad - 3) * math.sin(a))
        b.fill(x, 1, z, x, 3, z, m["pillar"]); b.set(x, 4, z, m["light"])
    floor_spots(b, c - 6, c - 6, c + 6, c + 6, 1)
    b.fill(c - 2, 1, c - 2, c + 2, 1, c + 2, m["floor"][0])
    floor_spots(b, c - 1, c - 1, c + 1, c + 1, 2)

def dungeon(b, m, r, cols=2, rows=2, cell=9, depth=13, hut=True):
    """Подземные комнаты. depth - на какой высоте шаблона находится поверхность."""
    for i in range(cols):
        for j in range(rows):
            x, z = i * (cell - 1), j * (cell - 1)
            room(b, m, x, 0, z, x + cell - 1, 5, z + cell - 1, r)
            b.mix(x, 5, z, x + cell - 1, 5, z + cell - 1, m["wall"], r)
            lamp(b, m, x + 1, 1, z + cell - 2)
    mid = cell // 2
    for i in range(cols):
        for j in range(rows):
            x, z = i * (cell - 1), j * (cell - 1)
            if i < cols - 1:
                door(b, x + cell - 1, 1, z + mid)
            if j < rows - 1:
                door(b, x + mid, 1, z + cell - 1)
    for i in range(cols):
        for j in range(rows):
            x, z = i * (cell - 1), j * (cell - 1)
            floor_spots(b, x + 1, z + 1, x + cell - 2, z + cell - 2, 1)
    b.spots = [p for p in b.spots if not (p[0] <= 3 and p[2] <= 3)]
    if hut:  # вход: колодец с лестницей и метка на поверхности
        for y in range(1, depth + 1):
            for x in range(1, 4):
                for z in range(1, 4):
                    if (x, z) != (2, 2) and y >= 5:
                        b.set(x, y, z, rnd_wall(m, r))
            b.set(2, y, 2, "ladder", facing="south")
            b.set(2, y, 1, m["pillar"])
        for x, z in ((0, 0), (4, 0), (0, 4), (4, 4)):
            b.fill(x, depth, z, x, depth + 3, z, m["pillar"])
        pyramid_roof(b, m, 0, depth + 4, 0, 4, 4)
        lamp(b, m, 0, depth + 4 - 1, 2)

def mine(b, m, r, l=25):
    for x, z, w, d in ((0, 10, l, 5), (10, 0, 5, l)):
        b.mix(x, 0, z, x + w - 1, 0, z + d - 1, m["floor"], r)
        b.fill(x, 1, z, x + w - 1, 3, z + d - 1, "air")
    for i in range(1, l, 4):
        for a, c in (((i, 10), (i, 14)), ((10, i), (14, i))):
            if not 9 < i < 15:
                for x, z in (a, c):
                    b.fill(x, 1, z, x, 2, z, m["fence"]); b.set(x, 3, z, m["pillar"])
    for i in range(l):
        if not 9 < i < 15:
            b.set(i, 1, 12, "rail", shape="east_west"); b.set(12, 1, i, "rail", shape="north_south")
    for _ in range(40):
        x, z = r.choice([(r.randrange(l), r.choice((10, 14))), (r.choice((10, 14)), r.randrange(l))])
        if b.get(x, 1, z) == "air":
            b.set(x, 1, z, r.choice(["cobweb", "cobweb", m["deco"]]))
    floor_spots(b, 1, 11, l - 2, 11, 1); floor_spots(b, 11, 1, 11, l - 2, 1); floor_spots(b, 11, 11, 13, 13, 1)

def windmill(b, m, r):
    tower(b, m, r, s=7, floors=3)
    for i in range(1, 8):
        for dx, dy in ((i, i), (-i, i), (i, -i), (-i, -i)):
            b.set(3 + dx, 12 + dy, 7, "white_wool")
    b.set(3, 12, 7, m["pillar"])

def bridge(b, m, r, l=29):
    for x in range(l):
        hump = max(0, 3 - abs(x - l // 2) // 4)
        y = 3 + hump
        b.fill(x, y, 1, x, y, 5, m["floor"][0])
        for z in (1, 5):
            b.set(x, y + 1, z, m["fence"])
        if x % 7 == 0:
            for z in (1, 5):
                b.fill(x, 0, z, x, y, z, m["pillar"]); b.set(x, y + 2, z, m["light"])
    for sx in (0, l - 5):
        room(b, m, sx, 3, 0, sx + 4, 8, 6, r)
        pyramid_roof(b, m, sx, 8, 0, sx + 4, 6)
        door(b, sx, 4, 3); door(b, sx + 4, 4, 3)
        b.mix(sx, 0, 0, sx + 4, 2, 6, m["wall"], r)
        floor_spots(b, sx + 1, 1, sx + 3, 5, 4)

def island(b, m, r, floors=3):
    """Многоэтажный шпиль на широком основании (Незер и Край)."""
    for y, rad in ((0, 9), (1, 8)):
        for x in range(19):
            for z in range(19):
                if math.hypot(x - 9, z - 9) <= rad + .3:
                    b.set(x, y, z, r.choice(m["floor"]))
    for f in range(floors):
        a, s = 3 + f, 13 - 2 * f
        y = 1 + f * 6
        room(b, m, a, y, a, a + s - 1, y + 6, a + s - 1, r)
        windows(b, m, a, y + 2, a, a + s - 1, a + s - 1)
        floor_spots(b, a + 2, a + 2, a + s - 3, a + s - 3, y + 1)
        lamp(b, m, a + s - 2, y + 1, a + s - 2)
        if f == 0:
            door(b, 9, y + 1, a + s - 1)
    top = 1 + floors * 6
    b.fill(3 + floors - 1, top, 3 + floors - 1, 15 - floors + 1, top, 15 - floors + 1, m["floor"][0])
    for y in range(2, 1 + (floors - 1) * 6 + 1):
        x = 3 + floors  # лестница внутри всех этажей
        b.set(x, y, x, "ladder", facing="south"); b.set(x, y, x - 1, m["pillar"])
    for x, z in ((3, 3), (15, 3), (3, 15), (15, 15)):
        b.fill(x, 1, z, x, 9, z, m["pillar"]); b.set(x, 10, z, m["light"])

SHAPES = dict(cabin=cabin, tower=tower, camp=camp, ring=ring, graveyard=graveyard, pyramid=pyramid,
              fort=fort, hall=hall, ship=ship, lighthouse=lighthouse, arena=arena, dungeon=dungeon,
              mine=mine, windmill=windmill, bridge=bridge, island=island)

# ---------------------------------------------------------------- материалы
def mat(wall, floor, pillar, roof, fence, light="lantern", window="glass_pane", deco="barrel"):
    return dict(wall=wall.split(), floor=floor.split(), pillar=pillar, roof=roof, fence=fence,
                light=light, window=window, deco=deco)

M = dict(
    oak=mat("oak_planks", "cobblestone oak_planks", "oak_log", "dark_oak_planks", "oak_fence"),
    spruce=mat("spruce_planks", "spruce_planks cobblestone", "spruce_log", "dark_oak_planks", "spruce_fence"),
    birch=mat("birch_planks", "birch_planks", "birch_log", "oak_planks", "birch_fence", deco="bookshelf"),
    jungle=mat("jungle_planks mossy_cobblestone", "mossy_cobblestone", "jungle_log", "jungle_planks", "jungle_fence"),
    acacia=mat("acacia_planks", "coarse_dirt packed_mud", "acacia_log", "orange_terracotta", "acacia_fence"),
    mangrove=mat("mangrove_planks", "mud_bricks", "mangrove_log", "mud_bricks", "mangrove_fence", window="iron_bars"),
    cherry=mat("cherry_planks white_concrete", "cherry_planks", "cherry_log", "pink_terracotta", "cherry_fence"),
    pale=mat("pale_oak_planks", "pale_moss_block pale_oak_planks", "pale_oak_log", "dark_oak_planks", "pale_oak_fence", "soul_lantern"),
    dark=mat("dark_oak_planks cobbled_deepslate", "dark_oak_planks", "dark_oak_log", "deepslate_tiles", "dark_oak_fence", "soul_lantern", "iron_bars"),
    stone=mat("stone_bricks stone_bricks mossy_stone_bricks cracked_stone_bricks", "stone_bricks cobblestone", "polished_andesite", "spruce_planks", "cobblestone_wall", window="iron_bars", deco="cauldron"),
    mossy=mat("mossy_stone_bricks mossy_cobblestone cracked_stone_bricks", "mossy_cobblestone moss_block", "chiseled_stone_bricks", "moss_block", "mossy_cobblestone_wall", window="iron_bars", deco="decorated_pot"),
    sand=mat("sandstone cut_sandstone smooth_sandstone", "smooth_sandstone", "chiseled_sandstone", "orange_terracotta", "sandstone_wall", deco="decorated_pot"),
    redsand=mat("red_sandstone cut_red_sandstone", "smooth_red_sandstone", "chiseled_red_sandstone", "terracotta", "red_sandstone_wall", deco="decorated_pot"),
    brick=mat("bricks", "bricks granite", "polished_granite", "nether_bricks", "brick_wall", deco="furnace"),
    mud=mat("mud_bricks packed_mud", "packed_mud", "muddy_mangrove_roots", "mud_bricks", "mud_brick_wall", deco="decorated_pot"),
    ice=mat("packed_ice snow_block blue_ice", "snow_block packed_ice", "blue_ice", "snow_block", "spruce_fence", "soul_lantern"),
    prism=mat("prismarine prismarine_bricks", "dark_prismarine", "dark_prismarine", "dark_prismarine", "prismarine_wall", "sea_lantern", "iron_bars", "wet_sponge"),
    wreck=mat("spruce_planks spruce_planks oak_planks", "dark_oak_planks oak_planks", "stripped_spruce_log", "dark_oak_planks", "spruce_fence"),
    deep=mat("deepslate_bricks cracked_deepslate_bricks deepslate_tiles", "polished_deepslate deepslate_tiles", "chiseled_deepslate", "deepslate_tiles", "deepslate_brick_wall", "soul_lantern", "iron_bars", "cauldron"),
    tuff=mat("tuff_bricks tuff_bricks polished_tuff", "polished_tuff", "chiseled_tuff", "waxed_oxidized_cut_copper", "tuff_brick_wall", window="iron_bars", deco="blast_furnace"),
    copper=mat("waxed_cut_copper waxed_weathered_cut_copper", "waxed_exposed_cut_copper", "waxed_chiseled_copper", "waxed_oxidized_cut_copper", "tuff_wall", deco="smithing_table"),
    quartz=mat("quartz_bricks smooth_quartz", "smooth_quartz", "quartz_pillar", "prismarine_bricks", "diorite_wall", "sea_lantern", "glass_pane", "bookshelf"),
    nether=mat("nether_bricks cracked_nether_bricks", "nether_bricks", "chiseled_nether_bricks", "red_nether_bricks", "nether_brick_fence", "soul_lantern", "iron_bars", "cauldron"),
    black=mat("polished_blackstone_bricks cracked_polished_blackstone_bricks gilded_blackstone", "polished_blackstone", "chiseled_polished_blackstone", "blackstone", "polished_blackstone_wall", "lantern", "iron_bars", "gold_block"),
    basalt=mat("polished_basalt smooth_basalt", "smooth_basalt magma_block", "polished_basalt", "blackstone", "blackstone_wall", "soul_lantern", "iron_bars", "lodestone"),
    end=mat("end_stone_bricks", "end_stone_bricks purpur_block", "purpur_pillar", "purpur_block", "end_stone_brick_wall", "sea_lantern", "purple_stained_glass_pane", "bookshelf"),
    obsid=mat("obsidian crying_obsidian obsidian", "end_stone_bricks", "purpur_pillar", "obsidian", "end_stone_brick_wall", "sea_lantern", "purple_stained_glass_pane", "respawn_anchor"),
)

# ---------------------------------------------------------------- 50 построек
# (id, название, форма, параметры, материал, биомы, режим, охрана, именная находка, тематический лут)
# именная находка: (предмет, имя, {чары}); лут: "предмет:мин-макс:вес"
def S(i, name, shape, m, biomes, mobs, sig, loot, mode="surface", **kw):
    return dict(id=i, name=name, shape=shape, mat=m, biomes=biomes.split(), mobs=mobs.split(), sig=sig,
                loot=loot.split(), mode=mode, kw=kw)

PLAINS = "plains sunflower_plains meadow"
FOREST = "forest flower_forest birch_forest"
TAIGA = "taiga old_growth_pine_taiga old_growth_spruce_taiga"
SNOW = "snowy_plains snowy_taiga grove ice_spikes"
HILLS = "windswept_hills windswept_forest windswept_gravelly_hills stony_peaks meadow"
DESERT = "desert"
BADLANDS = "badlands eroded_badlands wooded_badlands"
SAVANNA = "savanna savanna_plateau windswept_savanna"
JUNGLE = "jungle sparse_jungle bamboo_jungle"
SWAMP = "swamp mangrove_swamp"
BEACH = "beach snowy_beach stony_shore"
OCEAN = "ocean deep_ocean cold_ocean deep_cold_ocean lukewarm_ocean deep_lukewarm_ocean warm_ocean"
ANYLAND = PLAINS + " " + FOREST + " " + TAIGA + " " + SAVANNA

TIERS = [
 [  # 1: обычные
  S("hunter_lodge", "Охотничья сторожка", "cabin", "spruce", TAIGA, "", ("bow", "Лук следопыта", {"power": 1}),
    "leather:2-5:10 arrow:4-12:10 cooked_rabbit:1-3:8 rabbit_hide:1-4:5 lead:1-2:3", porch=True),
  S("fisher_shack", "Рыбацкая хижина", "cabin", "oak", BEACH + " river", "", ("fishing_rod", "Удочка старого рыбака", {"lure": 1}),
    "cod:2-6:10 salmon:1-4:8 string:2-5:8 ink_sac:1-3:4 oak_boat:1-1:3 nautilus_shell:1-1:1", w=5, porch=True),
  S("abandoned_farm", "Заброшенный хутор", "cabin", "birch", PLAINS, "", ("iron_hoe", "Мотыга прадеда", {"unbreaking": 2}),
    "wheat:3-9:10 carrot:2-6:8 potato:2-6:8 wheat_seeds:4-10:6 pumpkin_seeds:2-4:4 bone_meal:3-8:6", w=9),
  S("traveler_camp", "Стоянка путника", "camp", "oak", PLAINS + " " + SAVANNA, "", ("compass", "Компас странника", {}),
    "bread:2-5:10 torch:4-12:10 map:1-1:4 paper:2-6:6 apple:1-4:8 saddle:1-1:1", tents=2),
  S("lumber_camp", "Лагерь лесорубов", "camp", "birch", FOREST, "", ("iron_axe", "Топор артельщика", {"efficiency": 2}),
    "oak_log:4-12:10 birch_log:4-12:8 stick:4-12:8 oak_sapling:1-4:6 stripped_oak_log:2-6:4 cookie:2-5:5", tents=3),
  S("old_well", "Старый колодец", "ring", "stone", PLAINS + " " + FOREST, "", ("bucket", "Счастливое ведро", {}),
    "iron_nugget:3-12:10 gold_nugget:2-8:8 copper_ingot:2-6:8 emerald:1-2:3 clay_ball:3-8:6", rad=3, pillars=4),
  S("druid_circle", "Круг друидов", "ring", "mossy", FOREST + " dark_forest", "", ("wooden_sword", "Ветвь друида", {"knockback": 2}),
    "glow_berries:2-6:8 sweet_berries:2-6:8 poppy:1-4:5 moss_block:3-8:6 honeycomb:1-3:5 azalea:1-2:4"),
  S("swamp_stilts", "Болотная лачуга", "cabin", "mangrove", SWAMP, "", ("glass_bottle", "Склянка знахарки", {}),
    "red_mushroom:2-5:8 brown_mushroom:2-5:8 slime_ball:1-3:6 lily_pad:2-5:5 spider_eye:1-3:6 sugar_cane:2-6:6", porch=True),
  S("snow_shelter", "Снежное укрытие", "cabin", "ice", SNOW, "", ("iron_shovel", "Лопата полярника", {"efficiency": 2}),
    "snowball:4-12:10 coal:2-7:8 cooked_beef:1-3:6 leather_boots:1-1:4 spruce_sapling:1-3:5", w=5),
  S("nomad_tents", "Шатры кочевников", "camp", "sand", DESERT, "", ("leather_helmet", "Платок кочевника", {"protection": 2}),
    "cactus:2-5:8 green_dye:1-4:5 rabbit:1-3:6 sand:4-12:5 lapis_lazuli:2-5:4 emerald:1-3:3", tents=4),
 ],
 [  # 2: необычные
  S("bandit_outpost", "Разбойничья застава", "tower", "spruce", ANYLAND, "pillager", ("crossbow", "Арбалет атамана", {"quick_charge": 2}),
    "arrow:8-20:10 emerald:2-6:8 iron_ingot:2-5:8 tripwire_hook:1-3:4 tnt:1-2:2", floors=2),
  S("watch_tower", "Дозорная вышка", "tower", "stone", HILLS, "skeleton", ("spyglass", "Труба дозорного", {}),
    "spectral_arrow:4-12:8 flint:2-6:6 feather:3-9:8 iron_chain:2-5:4 bell:1-1:1", floors=3, s=5),
  S("graveyard", "Забытое кладбище", "graveyard", "stone", PLAINS + " " + TAIGA, "zombie skeleton", ("iron_shovel", "Лопата могильщика", {"smite": 3}),
    "bone:4-10:10 rotten_flesh:3-9:8 soul_sand:2-5:4 skeleton_skull:1-1:1 gold_ingot:1-3:5 name_tag:1-1:3"),
  S("sun_shrine", "Святилище солнца", "ring", "sand", DESERT + " " + SAVANNA, "husk", ("golden_sword", "Жезл полудня", {"fire_aspect": 1}),
    "gold_ingot:2-6:10 glowstone_dust:3-9:8 sunflower:1-4:5 golden_carrot:2-5:6 clock:1-1:3", pillars=10),
  S("jungle_hut", "Хижина травника", "cabin", "jungle", JUNGLE, "spider", ("shears", "Ножницы травника", {"efficiency": 3}),
    "cocoa_beans:3-8:8 melon_seeds:2-5:6 bamboo:6-16:8 vine:3-9:6 glistering_melon_slice:1-4:4", w=9, porch=True),
  S("savanna_fort", "Частокол скотоводов", "camp", "acacia", SAVANNA, "pillager vindicator", ("iron_sword", "Тесак загонщика", {"looting": 1}),
    "saddle:1-1:4 lead:1-3:6 cooked_mutton:2-6:8 leather:3-8:8 white_wool:2-6:6 iron_horse_armor:1-1:3", tents=4),
  S("old_windmill", "Старая мельница", "windmill", "oak", PLAINS, "zombie", ("iron_hoe", "Серп мельника", {"fortune": 2}),
    "bread:4-10:10 hay_block:2-6:8 cake:1-1:3 pumpkin_pie:1-3:6 sugar:3-8:6 emerald:1-4:5"),
  S("beach_wreck", "Выброшенный баркас", "ship", "wreck", BEACH, "drowned", ("iron_sword", "Абордажная сабля", {"sweeping_edge": 2}),
    "iron_nugget:6-18:8 emerald:2-6:8 paper:3-9:6 compass:1-1:3 tnt:1-3:3 map:1-1:5", broken=0.4, l=17),
  S("flooded_mine", "Старательская штольня", "mine", "oak", ANYLAND + " " + HILLS, "spider zombie", ("iron_pickaxe", "Кирка старателя", {"fortune": 1}),
    "raw_iron:3-9:10 raw_copper:4-12:8 coal:4-12:10 rail:6-16:6 powered_rail:2-6:4 minecart:1-1:3", mode="deep"),
  S("root_cellar", "Ведьмин погреб", "dungeon", "mud", SWAMP + " dark_forest", "witch zombie", ("stick", "Корявый посох ведьмы", {"knockback": 3}),
    "redstone:3-9:8 glowstone_dust:2-6:6 nether_wart:1-4:4 gunpowder:2-6:8 fermented_spider_eye:1-2:4 potion/healing:1-1:5", mode="shallow", cols=2, rows=1),
 ],
 [  # 3: редкие
  S("ruined_chapel", "Разрушенная часовня", "hall", "mossy", ANYLAND, "zombie skeleton", ("golden_helmet", "Венец отшельника", {"protection": 3, "unbreaking": 3}),
    "golden_apple:1-2:5 gold_ingot:2-7:8 lapis_lazuli:4-12:8 experience_bottle:3-9:6 candle:2-6:5", ruin=0.35, h=6, l=15),
  S("sand_pyramid", "Малая пирамида", "pyramid", "sand", DESERT, "husk skeleton", ("golden_pickaxe", "Кирка фараона", {"fortune": 3, "efficiency": 4}),
    "gold_ingot:3-9:10 emerald:2-7:8 bone:4-9:6 golden_horse_armor:1-1:4 tnt:2-4:4 diamond:1-2:3"),
  S("jungle_temple", "Заросший зиккурат", "pyramid", "jungle", JUNGLE, "spider cave_spider zombie", ("crossbow", "Духовая смерть", {"piercing": 4}),
    "emerald:3-9:10 diamond:1-2:3 glow_berries:4-10:6 jungle_sapling:2-6:4 ominous_bottle:1-1:2 spectral_arrow:6-14:6", size=19),
  S("mason_keep", "Застава каменотёсов", "fort", "stone", HILLS + " " + PLAINS, "pillager vindicator", ("iron_pickaxe", "Молот каменотёса", {"efficiency": 4, "unbreaking": 3}),
    "iron_block:1-2:3 stone_bricks:16-40:5 anvil:1-1:3 iron_ingot:4-10:10 shield:1-1:5 emerald:2-6:6", n=19, keep_floors=2),
  S("lighthouse", "Мёртвый маяк", "lighthouse", "quartz", BEACH, "drowned skeleton", ("trident", "Гарпун смотрителя", {"loyalty": 2}),
    "prismarine_shard:4-12:8 prismarine_crystals:3-9:8 glowstone:2-6:6 nautilus_shell:1-2:4 heart_of_the_sea:1-1:1 clock:1-1:4"),
  S("frozen_tower", "Ледяная башня", "tower", "ice", SNOW, "stray skeleton", ("diamond_boots", "Сапоги ледоступа", {"frost_walker": 2}),
    "blue_ice:4-12:6 diamond:1-3:4 tipped_arrow:4-10:5 rabbit_stew:1-1:6 iron_ingot:3-8:8 powder_snow_bucket:1-1:3", floors=3, ruin=0.3),
  S("crypt", "Склеп рыцарей", "dungeon", "stone", ANYLAND, "zombie skeleton", ("iron_chestplate", "Латы павшего рыцаря", {"protection": 3, "thorns": 1}),
    "iron_ingot:4-11:10 iron_sword:1-1:5 chainmail_chestplate:1-1:4 bone_block:2-5:5 diamond:1-2:3 iron_horse_armor:1-1:4", mode="shallow", cols=2, rows=2),
  S("sunken_brig", "Затонувший бриг", "ship", "wreck", OCEAN, "drowned", ("diamond_helmet", "Шлем водолаза", {"respiration": 3, "aqua_affinity": 1}),
    "gold_ingot:3-8:8 emerald:3-8:8 sea_pickle:2-6:4 nautilus_shell:1-3:5 turtle_scute:1-3:3 diamond:1-2:3", mode="ocean", water=True, broken=0.3),
  S("clay_ziggurat", "Терракотовый курган", "pyramid", "redsand", BADLANDS, "husk spider", ("iron_shovel", "Совок золотоискателя", {"fortune": 3}),
    "raw_gold:5-14:10 terracotta:8-20:4 gold_block:1-1:3 brush:1-1:4 redstone:4-10:6 powered_rail:4-10:5", size=15),
  S("old_bridge", "Мост мытарей", "bridge", "brick", PLAINS + " river " + FOREST, "pillager witch", ("iron_sword", "Клинок мытаря", {"looting": 3}),
    "emerald:5-14:10 gold_nugget:8-20:8 iron_ingot:3-8:6 lead:1-2:4 name_tag:1-1:4 emerald_block:1-1:2"),
 ],
 [  # 4: эпические
  S("black_citadel", "Чёрная цитадель", "fort", "dark", "dark_forest " + TAIGA, "vindicator evoker pillager", ("diamond_sword", "Приговор коменданта", {"sharpness": 4, "looting": 2}),
    "diamond:2-5:8 emerald_block:1-2:5 golden_apple:1-3:6 ominous_bottle:1-2:4 totem_of_undying:1-1:1", n=23),
  S("necro_catacombs", "Катакомбы некроманта", "dungeon", "deep", ANYLAND, "skeleton zombie cave_spider", ("diamond_hoe", "Коса некроманта", {"sharpness": 5, "unbreaking": 3}),
    "bone_block:4-10:6 soul_lantern:2-5:4 echo_shard:1-3:4 diamond:2-4:6 skeleton_skull:1-1:3 wither_rose:1-2:2", mode="shallow", cols=3, rows=2),
  S("war_arena", "Арена гладиаторов", "arena", "redsand", BADLANDS + " " + SAVANNA + " " + DESERT, "vindicator husk skeleton", ("diamond_chestplate", "Панцирь чемпиона", {"protection": 4}),
    "golden_apple:2-4:8 diamond_horse_armor:1-1:5 iron_block:1-3:5 diamond:2-5:6 music_disc_pigstep:1-1:2 shield:1-1:4", rad=10),
  S("dwarf_forge", "Кузница гномов", "hall", "tuff", HILLS, "vindicator zombie", ("diamond_pickaxe", "Наследие горного короля", {"efficiency": 5, "fortune": 2}),
    "iron_block:2-4:8 gold_block:1-3:6 diamond:2-6:8 ancient_debris:1-1:2 netherite_upgrade_smithing_template:1-1:1 anvil:1-1:4", w=13, l=21),
  S("copper_workshop", "Медная мастерская", "tower", "copper", PLAINS + " " + SAVANNA, "bogged skeleton breeze", ("diamond_axe", "Топор изобретателя", {"efficiency": 4, "unbreaking": 3}),
    "copper_block:4-10:8 redstone_block:1-4:6 breeze_rod:1-4:6 wind_charge:4-12:8 observer:2-5:5", floors=4, s=9),
  S("pale_manor", "Усадьба в бледном саду", "hall", "pale", "pale_garden dark_forest", "witch evoker zombie", ("diamond_axe", "Секира бледного хозяина", {"sharpness": 4, "silk_touch": 1}),
    "resin_clump:6-16:8 book:2-6:6 amethyst_shard:4-10:6 diamond:2-4:6 music_disc_5:1-1:1 experience_bottle:8-20:6", w=13, l=23, spire=True),
  S("tide_sanctum", "Приливное святилище", "ring", "prism", OCEAN, "drowned guardian", ("trident", "Зуб прилива", {"impaling": 5, "loyalty": 3}),
    "heart_of_the_sea:1-1:3 nautilus_shell:2-5:6 sea_lantern:3-9:5 diamond:2-5:6 sponge:2-6:5 turtle_helmet:1-1:3", mode="ocean", rad=9, pillars=12),
  S("deep_vault", "Глубинное хранилище", "mine", "deep", ANYLAND + " " + HILLS + " " + DESERT, "cave_spider skeleton zombie", ("diamond_leggings", "Поножи кладоискателя", {"swift_sneak": 3, "protection": 3}),
    "diamond:3-7:10 raw_gold:6-16:6 echo_shard:1-4:4 emerald:5-12:6 sculk_catalyst:1-2:2 recovery_compass:1-1:2", mode="deep", l=33),
  S("blaze_bastion", "Бастион пепла", "fort", "black", "nether_wastes crimson_forest", "piglin_brute blaze wither_skeleton", ("golden_axe", "Секира пепельного вождя", {"sharpness": 5, "efficiency": 4}),
    "gold_block:2-5:8 ancient_debris:1-2:3 magma_cream:3-8:6 netherite_scrap:1-2:3 golden_carrot:6-16:6 blaze_rod:2-6:6", mode="nether", n=19),
  S("soul_spire", "Шпиль потерянных душ", "island", "basalt", "soul_sand_valley basalt_deltas warped_forest", "wither_skeleton skeleton", ("diamond_boots", "Шаг по душам", {"soul_speed": 3, "feather_falling": 4}),
    "quartz:8-24:8 ghast_tear:1-3:5 soul_soil:6-16:4 netherite_scrap:1-2:3 diamond:2-4:5 wither_skeleton_skull:1-1:1", mode="nether"),
 ],
 [  # 5: легендарные
  S("nightmare_throne", "Трон кошмара", "hall", "black", "dark_forest pale_garden old_growth_spruce_taiga", "wither_skeleton evoker vindicator", ("netherite_sword", "Конец кошмара", {"sharpness": 5, "looting": 3, "mending": 1}),
    "netherite_ingot:1-2:4 diamond_block:1-2:5 enchanted_golden_apple:1-1:3 totem_of_undying:1-1:5 end_crystal:1-2:3", w=17, l=31, h=11, spire=True),
  S("iron_kingdom", "Крепость железного короля", "fort", "tuff", PLAINS + " " + HILLS, "vindicator evoker pillager", ("netherite_chestplate", "Доспех железного короля", {"protection": 4, "unbreaking": 3}),
    "diamond_block:1-3:6 iron_block:4-9:8 netherite_upgrade_smithing_template:1-1:4 emerald_block:2-6:6 enchanted_golden_apple:1-1:2", n=31, keep_floors=3),
  S("abyss_labyrinth", "Лабиринт бездны", "dungeon", "deep", ANYLAND + " " + DESERT + " " + SNOW, "cave_spider skeleton zombie creeper", ("netherite_pickaxe", "Ключ от бездны", {"efficiency": 5, "fortune": 3, "mending": 1}),
    "diamond:6-14:10 echo_shard:3-8:6 ancient_debris:1-3:4 netherite_scrap:2-4:4 music_disc_otherside:1-1:2", mode="shallow", cols=4, rows=4),
  S("frost_palace", "Дворец вечной зимы", "island", "ice", SNOW + " frozen_peaks snowy_slopes", "stray vindicator evoker", ("netherite_boots", "Следы вечной зимы", {"frost_walker": 2, "protection": 4, "mending": 1}),
    "diamond:5-12:10 blue_ice:8-20:4 enchanted_golden_apple:1-1:3 netherite_ingot:1-1:3 diamond_block:1-2:4"),
  S("sun_tomb", "Гробница солнечного царя", "pyramid", "sand", DESERT, "husk skeleton wither_skeleton", ("netherite_helmet", "Маска солнечного царя", {"protection": 4, "respiration": 3, "mending": 1}),
    "gold_block:4-10:10 enchanted_golden_apple:1-2:4 emerald_block:2-5:6 netherite_scrap:2-4:5 diamond_block:1-2:4", size=31),
  S("colosseum", "Колизей павших", "arena", "quartz", PLAINS + " " + SAVANNA, "vindicator wither_skeleton ravager", ("netherite_axe", "Гнев колизея", {"sharpness": 5, "efficiency": 5, "mending": 1}),
    "netherite_ingot:1-2:4 diamond:6-16:10 totem_of_undying:1-1:4 golden_apple:4-9:8 wither_skeleton_skull:1-1:3", rad=16, tiers=6),
  S("leviathan_wreck", "Флагман левиафана", "ship", "prism", OCEAN, "drowned guardian", ("trident", "Гнев левиафана", {"riptide": 3, "impaling": 5, "mending": 1}),
    "heart_of_the_sea:1-1:6 diamond_block:1-2:5 gold_block:3-7:6 netherite_ingot:1-1:3 nautilus_shell:4-8:5", mode="ocean", water=True, broken=0.15, l=33),
  S("infernal_cathedral", "Собор преисподней", "hall", "nether", "nether_wastes crimson_forest soul_sand_valley warped_forest", "wither_skeleton blaze piglin_brute", ("netherite_hoe", "Жнец преисподней", {"sharpness": 5, "fire_aspect": 2, "mending": 1}),
    "netherite_ingot:1-3:6 ancient_debris:2-4:6 wither_skeleton_skull:1-2:4 nether_star:1-1:1 gold_block:4-8:6", mode="nether", w=15, l=29, h=10),
  S("end_observatory", "Обсерватория Края", "island", "end", "end_highlands end_midlands", "enderman shulker endermite", ("elytra", "Крылья звездочёта", {"unbreaking": 3, "mending": 1}),
    "shulker_shell:2-4:8 ender_pearl:4-12:8 diamond:5-12:8 netherite_scrap:2-4:4 end_crystal:1-3:4", mode="end"),
  S("void_library", "Библиотека пустоты", "tower", "obsid", "end_highlands end_barrens", "enderman shulker endermite", ("diamond_sword", "Перо пустоты", {"sharpness": 5, "looting": 3, "sweeping_edge": 3, "mending": 1}),
    "experience_bottle:20-48:10 shulker_box:1-1:3 ender_eye:3-9:6 bookshelf:6-16:5 nether_star:1-1:1 echo_shard:2-6:5", mode="end", floors=5, s=11),
 ],
]

ARTIFACTS = [
    ["moon_blade", "frost_blade", "wither_sting", "executioner", "vein_pick", "lumber_axe", "runner_leggings", "salamander", "frost_bomb", "return_scroll"],
    ["thunder_bow", "guard_totem", "giant_hammer", "guard_cuirass", "wind_boots", "night_helmet", "hunter_beacon", "heart_kit", "medkit", "berserk"],
]
# какой артефакт где лежит (по смыслу)
ART = dict(black_citadel="executioner", necro_catacombs="wither_sting", war_arena="runner_leggings",
           dwarf_forge="vein_pick", copper_workshop="frost_bomb", pale_manor="lumber_axe", tide_sanctum="frost_blade",
           deep_vault="return_scroll", blaze_bastion="salamander", soul_spire="moon_blade",
           nightmare_throne="guard_totem", iron_kingdom="guard_cuirass", abyss_labyrinth="night_helmet",
           frost_palace="medkit", sun_tomb="thunder_bow", colosseum="giant_hammer", leviathan_wreck="heart_kit",
           infernal_cathedral="berserk", end_observatory="wind_boots", void_library="hunter_beacon")

# особая охрана там, где лежит слишком ценная вещь: охранники, владыка и его здоровье
ELITE = {"end_observatory": dict(guards=["shulker"] * 8 + ["vindicator"] * 4, boss="vindicator", hp=200.0)}

# уровень: название, редкость (spacing, separation), сундуки, спавнеры, охрана, ловушки
TIER = [
    dict(name="Обычная",     spacing=32, sep=12,  chests=1, spawners=0, guards=0,  traps=0),
    dict(name="Необычная",   spacing=44, sep=16, chests=2, spawners=1, guards=2,  traps=0),
    dict(name="Редкая",      spacing=64, sep=22, chests=3, spawners=2, guards=4,  traps=2),
    dict(name="Эпическая",   spacing=90, sep=32, chests=4, spawners=4, guards=6,  traps=4),
    dict(name="Легендарная", spacing=128, sep=44, chests=6, spawners=6, guards=10, traps=6),
]

# общий лут уровня: (предмет, мин, макс, вес)
COMMON = [
    [("bread",1,4,12),("coal",2,6,10),("stick",2,8,8),("apple",1,3,8),("torch",4,10,8),("iron_nugget",2,8,6),("iron_ingot",1,2,2)],
    [("iron_ingot",2,5,12),("cooked_beef",2,5,10),("arrow",6,16,8),("gold_ingot",1,3,6),("emerald",1,4,6),("iron_pickaxe",1,1,3),("diamond",1,1,1)],
    [("iron_ingot",3,8,10),("gold_ingot",2,6,8),("diamond",1,3,6),("golden_apple",1,1,4),("experience_bottle",2,8,6),("ender_pearl",1,3,4),("saddle",1,1,2)],
    [("diamond",2,5,10),("golden_apple",1,3,8),("experience_bottle",6,16,8),("ender_pearl",2,6,6),("diamond_horse_armor",1,1,3),("netherite_scrap",1,1,2),("obsidian",4,12,4)],
    [("diamond",4,10,10),("golden_apple",3,6,8),("experience_bottle",16,32,8),("netherite_scrap",1,3,5),("enchanted_golden_apple",1,1,2),("totem_of_undying",1,1,2),("diamond_block",1,1,3)],
]
# зачарованное снаряжение уровня: (предметы, уровень чар, шанс)
GEAR = [
    ([], 0, 0),
    (["iron_sword","iron_helmet","bow","iron_boots"], 8, 0.25),
    (["iron_chestplate","iron_leggings","crossbow","diamond_sword","book"], 18, 0.5),
    (["diamond_helmet","diamond_boots","diamond_pickaxe","bow","book"], 30, 0.8),
    (["diamond_chestplate","diamond_leggings","diamond_sword","diamond_axe","book"], 39, 1.0),
]

# ---------------------------------------------------------------- лут
def num(a, b):
    return a if a == b else {"type": MC + "uniform", "min": a, "max": b}

def entry(name, a=1, b=1, weight=1):
    if name.startswith("potion/"):
        e = {"type": MC + "item", "name": MC + "potion", "weight": weight,
             "functions": [{"function": MC + "set_potion", "id": MC + name.split("/")[1]}]}
        return e
    e = {"type": MC + "item", "name": MC + name, "weight": weight}
    stack = 1 if name in UNSTACKABLE else STACK.get(name, 64)
    b = min(b, stack); a = min(a, b)
    if b > 1:
        e["functions"] = [{"function": MC + "set_count", "count": num(a, b)}]
    return e

STACK = {"ender_pearl": 16, "snowball": 16, "bucket": 16, "egg": 16}
UNSTACKABLE = set()

def chance(p):
    return [{"condition": MC + "random_chance", "chance": p}]

def signature(s, tier):
    item, name, ench = s["sig"]
    colors = ["white", "green", "aqua", "light_purple", "gold"]
    fns = [{"function": MC + "set_components", "components": {
        MC + "custom_name": {"translate": name, "italic": False, "color": colors[tier]},
        MC + "lore": [{"translate": "Находка: " + s["name"], "italic": False, "color": "gray"}]}}]
    if ench:
        fns.append({"function": MC + "set_enchantments", "enchantments": {MC + k: v for k, v in ench.items()}})
    return {"type": MC + "item", "name": MC + item, "functions": fns}

def artifact(key):
    res = json.loads((DATA / "recipe" / (key + ".json")).read_text("utf-8"))["result"]
    e = {"type": MC + "item", "name": res["id"],
         "functions": [{"function": MC + "set_components", "components": res["components"]}]}
    if res.get("count", 1) > 1:
        e["functions"].append({"function": MC + "set_count", "count": res["count"]})
    return e

def theme(s):
    out = []
    for spec in s["loot"]:
        name, rng, w = spec.rsplit(":", 2)
        a, b = map(int, rng.split("-"))
        out.append(entry(name, a, b, int(w)))
    return out

def tables(s, tier):
    """Обычный сундук и сокровищница одной постройки."""
    common = [entry(*c) for c in COMMON[tier]]
    normal = [{"rolls": num(2 + tier // 2, 4 + tier // 2), "entries": theme(s)},
              {"rolls": num(2, 3 + tier // 2), "entries": common}]
    treasure = [{"rolls": num(3 + tier // 2, 5 + tier // 2), "entries": theme(s)},
                {"rolls": num(2 + tier // 2, 3 + tier), "entries": common}]
    # именная находка
    sig = {"rolls": 1, "entries": [signature(s, tier)]}
    p = [0.35, 0.5, 0.7, 0.85, 1.0][tier]
    if p < 1: sig["conditions"] = chance(p)
    treasure.append(sig)
    items, level, p = GEAR[tier]
    if items:
        gear = {"rolls": 1 if tier < 4 else 2, "entries": [{"type": MC + "item", "name": MC + i, "functions": [
            {"function": MC + "enchant_with_levels", "levels": level, "options": "#minecraft:on_random_loot"}]} for i in items]}
        if p < 1: gear["conditions"] = chance(p)
        treasure.append(gear)
    if s["id"] in ART:
        a = {"rolls": 1, "entries": [artifact(ART[s["id"]])]}
        a["conditions"] = chance(0.10 if tier == 3 else 0.35)
        treasure.append(a)
    return {"type": MC + "chest", "pools": normal}, {"type": MC + "chest", "pools": treasure}

# ---------------------------------------------------------------- наполнение
def neighbours(x, y, z):
    for d, (dx, dz) in DIRS.items():
        yield d, (x + dx, y, z + dz)

def chest_facing(b, pos):
    """Сундук смотрит от стены в свободную клетку."""
    for d, p in neighbours(*pos):
        back = (2 * pos[0] - p[0], pos[1], 2 * pos[2] - p[2])
        if b.get(*p) in ("air", "water", None) and b.get(*back) not in ("air", "water", None):
            return d
    return "south"

def add_mob(b, mob, pos, s, boss=False, tier=0, hp=None):
    x, y, z = pos
    nbt = {"id": MC + mob, "PersistenceRequired": Byte(1)}
    if boss:
        hp = hp or {3: 60.0, 4: 150.0}[tier]
        title = ("Страж: " if tier == 3 else "Владыка: ") + s["name"]
        nbt.update({"CustomName": {"translate": title, "color": "gold" if tier == 4 else "light_purple"},
                    "CustomNameVisible": Byte(1), "Health": Float(hp),
                    "attributes": [{"id": MC + "max_health", "base": hp},
                                   {"id": MC + "knockback_resistance", "base": 0.6},
                                   {"id": MC + "scale", "base": 1.15 if tier == 3 else 1.3}]})
    b.ent.append({"pos": [x + .5, float(y), z + .5], "blockPos": [x, y, z], "nbt": nbt})

def spawner(b, pos, mob, tier):
    entity = {"entity": {"id": MC + mob},
              "custom_spawn_rules": {"block_light_limit": {"min_inclusive": 0, "max_inclusive": 11},
                                     "sky_light_limit": {"min_inclusive": 0, "max_inclusive": 15}}}
    b.set(*pos, "spawner", nbt={"id": MC + "mob_spawner", "Delay": Short(20), "MinSpawnDelay": Short(300 - tier * 30),
                                "MaxSpawnDelay": Short(800 - tier * 60), "SpawnCount": Short(1 + tier // 2),
                                "MaxNearbyEntities": Short(3 + tier), "RequiredPlayerRange": Short(14),
                                "SpawnRange": Short(3), "SpawnData": entity})

NO_SPAWNER = {"ravager", "evoker", "piglin_brute", "shulker", "guardian", "breeze", "vindicator"}

def populate(b, s, tier, r):
    t = TIER[tier]
    water = s["mode"] == "ocean"
    spots = list(dict.fromkeys(p for p in b.spots if b.get(*p) in (None, "air", "water")))
    used = []
    # над сундуком нужна свободная клетка, иначе он не откроется
    spots = [p for p in spots if b.get(p[0], p[1] + 1, p[2]) in (None, "air", "water")]
    # не загораживаем двери и лестницы
    ladders = [p for p, v in b.g.items() if v[0] == "ladder"]
    spots = [p for p in spots if all(abs(p[0] - d[0]) + abs(p[2] - d[2]) > 1 or p[1] != d[1]
                                     for d in b.doors + ladders)]

    def take(pref=None, dist=2):
        for d in (dist, 1, 0):
            free = [p for p in spots if p not in used and all(
                abs(p[0] - q[0]) + abs(p[2] - q[2]) > d or p[1] != q[1] for q in used)]
            if free:
                p = max(free, key=pref) if pref else r.choice(free)
                used.append(p)
                return p
        return None

    def against_wall(p):
        return sum(b.get(*n) not in ("air", "water", None) for _, n in neighbours(*p))

    def put_chest(pos, table):
        b.set(*pos, "chest", nbt={"id": MC + "chest", "LootTable": "tacticalmobs:chests/structures/" + table},
              facing=chest_facing(b, pos), type="single", waterlogged="true" if water else "false")

    # сокровищница: самое высокое (в подземельях самое дальнее) место
    far = (lambda p: p[0] + p[2] + against_wall(p)) if s["shape"] == "dungeon" else (lambda p: p[1] * 100 + against_wall(p))
    vault = take(far)
    put_chest(vault, s["id"] + "_treasure")
    for _ in range(t["chests"] - 1):
        p = take(lambda p: against_wall(p) * 10 + r.random() * 9, 3)
        if p: put_chest(p, s["id"])

    mobs = s["mobs"]
    if not mobs:
        return
    near = lambda p: -(abs(p[0] - vault[0]) + abs(p[1] - vault[1]) * 4 + abs(p[2] - vault[2]))
    elite = ELITE.get(s["id"], {})
    if tier >= 3:
        boss = elite.get("boss") or {"end": "enderman", "ocean": "drowned", "nether": "wither_skeleton"}.get(s["mode"], "vindicator")
        p = take(near, 1)
        if p: add_mob(b, boss, p, s, True, tier, elite.get("hp"))
    pool = [m for m in mobs if m not in NO_SPAWNER] or ["zombie"]
    for i in range(t["spawners"]):
        p = take(None, 3)
        if p: spawner(b, p, pool[i % len(pool)], tier)
    guards = elite.get("guards") or [mobs[i % len(mobs)] for i in range(t["guards"])]
    for mob in guards:
        p = take(None, 1)
        if p: add_mob(b, mob, p, s)

    # ловушки: нажимная плита и раздатчик в соседней стене
    if water:
        return
    cand = [p for p in spots if p not in used]
    r.shuffle(cand)
    made = 0
    for p in cand:
        if made >= t["traps"]:
            break
        x, y, z = p
        if b.get(x, y - 1, z) in ("air", "water", None, "spawner", "chest") or b.get(*p) != "air":
            continue
        for d, n in neighbours(*p):
            if b.get(*n) in s_walls(s) and all(abs(x - q[0]) + abs(z - q[2]) > 2 or y != q[1] for q in used):
                ammo = "tipped_arrow" if tier == 4 else "arrow"
                item = {"Slot": Byte(0), "id": MC + ammo, "count": 4 + 2 * tier}
                if tier == 4:
                    item["components"] = {MC + "potion_contents": {"potion": MC + "poison"}}
                b.set(*n, "dispenser", nbt={"id": MC + "dispenser", "Items": [item]}, facing=OPP[d], triggered="false")
                b.set(*p, "stone_pressure_plate", powered="false")
                used.append(p); made += 1
                break

def s_walls(s):
    return set(M[s["mat"]]["wall"])

# ---------------------------------------------------------------- соединения и запись
def solid(name):
    if name is None or name in ("air", "water", "ladder", "cobweb", "rail", "campfire", "chest"):
        return False
    return not any(k in name for k in ("lantern", "plate", "sapling")) or name == "sea_lantern"

def is_link(name, other):
    if other is None: return False
    wallish = lambda n: n.endswith("_wall")
    pane = lambda n: n.endswith("_pane") or n == "iron_bars"
    if name.endswith("_fence"):
        return other.endswith("_fence") or (solid(other) and not wallish(other) and not pane(other))
    if wallish(name) or pane(name):
        return wallish(other) or pane(other) or (solid(other) and not other.endswith("_fence"))
    return False

def connect(b):
    for pos, (name, p, nbt) in list(b.g.items()):
        x, y, z = pos
        if name.endswith("_fence") or name.endswith("_pane") or name == "iron_bars":
            props = {d: str(is_link(name, b.get(*n))).lower() for d, n in neighbours(*pos)}
        elif name.endswith("_wall"):
            props = {d: "low" if is_link(name, b.get(*n)) else "none" for d, n in neighbours(*pos)}
            straight = (props["north"] == props["south"] != "none" and props["east"] == props["west"] == "none") or \
                       (props["east"] == props["west"] != "none" and props["north"] == props["south"] == "none")
            above = b.get(x, y + 1, z)
            props["up"] = str(not straight or solid(above) or bool(above and "lantern" in above)).lower()
        else:
            continue
        b.g[pos] = (name, {**p, **props}, nbt)

def to_nbt(b):
    mx = [min(p[i] for p in b.g) for i in range(3)]
    size = [max(p[i] for p in b.g) - mx[i] + 1 for i in range(3)]
    palette, index, blocks = [], {}, []
    for pos in sorted(b.g, key=lambda p: (p[1], p[0], p[2])):
        name, props, nbt = b.g[pos]
        key = (name, tuple(sorted(props.items())))
        if key not in index:
            index[key] = len(palette)
            e = {"Name": MC + name}
            if props: e["Properties"] = {k: str(v) for k, v in props.items()}
            palette.append(e)
        blk = {"pos": [pos[i] - mx[i] for i in range(3)], "state": index[key]}
        if nbt: blk["nbt"] = nbt
        blocks.append(blk)
    ents = [{"pos": [e["pos"][i] - mx[i] for i in range(3)], "blockPos": [e["blockPos"][i] - mx[i] for i in range(3)],
             "nbt": e["nbt"]} for e in b.ent]
    root = {"DataVersion": DATA_VERSION, "size": size, "palette": palette, "blocks": blocks, "entities": ents}
    return gzip.compress(b"\x0a\x00\x00" + payload(root), mtime=0), size

def write_json(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, ensure_ascii=False, indent=2) + "\n", "utf-8")

def worldgen(s):
    sid = s["id"]
    d = {"type": MC + "jigsaw", "biomes": [MC + x for x in dict.fromkeys(s["biomes"])], "spawn_overrides": {},
         "step": "surface_structures", "start_pool": "tacticalmobs:structures/" + sid, "size": 1,
         "max_distance_from_center": 80, "use_expansion_hack": False, "start_height": {"absolute": 0}}
    mode = s["mode"]
    if mode in ("surface", "end"):
        d["project_start_to_heightmap"] = "WORLD_SURFACE_WG"; d["terrain_adaptation"] = "beard_thin"
    elif mode == "ocean":
        d["project_start_to_heightmap"] = "OCEAN_FLOOR_WG"
    elif mode == "shallow":  # пол на 13 блоков ниже поверхности, вход доходит до неё
        d["project_start_to_heightmap"] = "WORLD_SURFACE_WG"; d["start_height"] = {"absolute": -13}
        d["step"] = "underground_structures"
    elif mode == "deep":
        d["start_height"] = {"type": MC + "uniform", "min_inclusive": {"absolute": -40}, "max_inclusive": {"absolute": 0}}
        d["step"] = "underground_structures"
    elif mode == "nether":
        d["start_height"] = {"type": MC + "uniform", "min_inclusive": {"absolute": 36}, "max_inclusive": {"absolute": 70}}
        d["terrain_adaptation"] = "beard_box"
    return d

# Ценности лежат только в главном сундуке эпических и легендарных построек, в ограниченном количестве
RICH = {MC + n for n in ("diamond", "diamond_block", "netherite_ingot", "netherite_scrap", "netherite_block",
                         "ancient_debris", "totem_of_undying", "enchanted_golden_apple", "nether_star")}

def _stack(name, low, high):
    e = {"type": MC + "item", "name": MC + name}
    if high > 1:
        e["functions"] = [{"function": MC + "set_count", "count": {"type": MC + "uniform", "min": low, "max": high}}]
    return e

def balance(table, tier, main_chest):
    if tier < 3:
        return table
    pools = []
    for pool in table["pools"]:
        entries = [e for e in pool["entries"] if e.get("name") not in RICH]
        if entries:
            pools.append({**pool, "entries": entries})
    if main_chest:
        low, high = (6, 10) if tier == 3 else (26, 34)
        pools.append({"rolls": 1, "entries": [_stack("diamond", low, high)]})
        if tier == 4:
            pools.append({"rolls": 1, "entries": [_stack("netherite_ingot", 1, 1)]})
            pools.append({"rolls": 1, "entries": [_stack("totem_of_undying", 1, 1), _stack("enchanted_golden_apple", 1, 1)]})
    return {**table, "pools": pools}

def main():
    doc = ["# Постройки Tactical Mobs", "",
           "50 построек, по 10 на уровень. Появляются только в новых чанках.",
           "Найти: `/locate structure tacticalmobs:<id>` или любую из уровня: `/locate structure #tacticalmobs:tier5`.", ""]
    for tier, group in enumerate(TIERS):
        t = TIER[tier]
        doc += [f"## Уровень {tier + 1}: {t['name'].lower()}", "",
                f"Одна попытка на участок {t['spacing']}×{t['spacing']} чанков. Сундуков: {t['chests']}, спавнеров: {t['spawners']}, "
                f"охраны: {t['guards']}, ловушек: до {t['traps']}.", "",
                "| id | Название | Где | Именная находка | Предмет мода |", "|---|---|---|---|---|"]
        for s in group:
            sid = s["id"]
            r = random.Random(zlib.crc32(sid.encode()))
            b = B()
            SHAPES[s["shape"]](b, M[s["mat"]], r, **s["kw"])
            if s["mode"] == "ocean" and s["shape"] != "ship":  # под водой пустот нет
                for pos, (name, p, nbt) in list(b.g.items()):
                    if name == "air": b.g[pos] = ("water", {"level": "0"}, None)
            populate(b, s, tier, r)
            decorate(b, s, M[s["mat"]]["pillar"])
            extras(b, s, M[s["mat"]])
            connect(b)
            if s["mode"] == "ocean":
                for pos, (name, p, nbt) in list(b.g.items()):
                    if name == "water": b.g[pos] = (name, {"level": "0"}, nbt)
                    elif name.endswith(("_wall", "_pane", "_fence")) or name in ("iron_bars", "sea_lantern") and name != "sea_lantern":
                        b.g[pos] = (name, {**p, "waterlogged": "true"}, nbt)
            raw, size = to_nbt(b)
            assert max(size[0], size[2]) <= 48 and size[1] <= 48, (sid, size)
            f = DATA / "structure" / (sid + ".nbt"); f.parent.mkdir(parents=True, exist_ok=True); f.write_bytes(raw)
            write_json(DATA / f"worldgen/template_pool/structures/{sid}.json", {"fallback": MC + "empty", "elements": [
                {"weight": 1, "element": {"element_type": MC + "single_pool_element", "location": "tacticalmobs:" + sid,
                                          "processors": MC + "empty", "projection": "rigid"}}]})
            write_json(DATA / f"worldgen/structure/{sid}.json", worldgen(s))
            normal, treasure = tables(s, tier)
            normal, treasure = balance(normal, tier, False), balance(treasure, tier, True)
            if t["chests"] > 1:
                write_json(DATA / f"loot_table/chests/structures/{sid}.json", normal)
            write_json(DATA / f"loot_table/chests/structures/{sid}_treasure.json", treasure)
            where = {"surface": "поверхность", "shallow": "подземелье со входом сверху", "deep": "глубоко под землёй",
                     "ocean": "дно океана", "nether": "Незер", "end": "Край"}[s["mode"]]
            art = "—"
            if sid in ART:
                res = json.loads((DATA / "recipe" / (ART[sid] + ".json")).read_text("utf-8"))["result"]
                art = res["components"][MC + "custom_name"]["text"] + (" (10%)" if tier == 3 else " (35%)")
            doc.append(f"| `{sid}` | {s['name']} | {where} | {s['sig'][1]} | {art} |")
        doc.append("")
        write_json(DATA / f"worldgen/structure_set/tier{tier + 1}.json", {
            "structures": [{"structure": "tacticalmobs:" + s["id"], "weight": 1} for s in group],
            "placement": {"type": MC + "random_spread", "spacing": t["spacing"], "separation": t["sep"],
                          "salt": 730100 + tier * 7919}})
        write_json(DATA / f"tags/worldgen/structure/tier{tier + 1}.json",
                   {"values": ["tacticalmobs:" + s["id"] for s in group]})
    (ROOT.parent.parent.parent / "STRUCTURES.md").write_text("\n".join(doc), "utf-8")

if __name__ == "__main__":
    main()
