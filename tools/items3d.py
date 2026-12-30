"""Движок объёмных предметов: части на сетке 32×32 с цветом и толщиной → PNG и модель из кубоидов."""
import json, math, random, zlib
from pathlib import Path
from PIL import Image

RES = Path(__file__).resolve().parent.parent / "src/main/resources"
ASSETS = RES / "assets/tacticalmobs"
MOD = "tacticalmobs:"
N, S2 = 32, 2 ** 0.5

# Палитры: контур, тень, основной, свет, блик
def R(s): return [tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) + (255,) for h in s.split()]

GOLD = R("4a2308 8f5311 d99a22 f8d24e fff6b8")
SILVER = R("262b3a 56617a 97a5bd d3dded ffffff")
STEEL = R("1d222c 3d4756 6b788a a7b4c4 e6eef7")
DARKIRON = R("0f0f14 26262f 42414f 6a6879 a9a6bb")
LUNAR = R("1f2466 4350ad 7f97ee bcd2ff f4f8ff")
VIOLET = R("1c0a3d 451b85 7a3cd1 b57bff efdcff")
VOID = R("06020c 150a28 2c164e 4a287c 8a5cc0")
MAGENTA = R("3d0650 7d12a0 c52fe0 f27bff ffe0ff")
RUBY = R("3a0410 86101f d4232c ff6a4a ffd2b0")
CRIMSON = R("1c0206 4b0610 8a0f1c c41e2a ff6a60")
FLAME = R("5a1204 c23a07 ff7a12 ffc02e fff6a8")
ICE = R("123a63 2b76ae 62bfe6 b5ecff ffffff")
SAPPHIRE = R("08184f 14389e 2a6ee0 6fb6ff dff3ff")
STORM = R("101a45 23408f 3f78d6 86c8ff eefcff")
BOLT = R("6b4a00 c99500 ffd21f fff06a ffffe0")
EMERALD = R("042a17 0b6134 17a456 52e08a d6ffe2")
AMBER = R("4a1f00 98480a e08a16 ffc247 fff0b0")
WOOD = R("241207 47260f 6e3f1c 99612f c4904f")
LEATHER = R("1e0f0c 3d201a 643628 8d5039 b9765a")
BONE = R("4a4030 8a7c60 c3b48f e9ddbd fffaea")
COPPER = R("3c1407 7c3217 c05a2e ee8e56 ffd0a6")
OXIDE = R("0d332f 1d6a60 38a28e 74d4bb d0fff0")
SOUL = R("063a44 0f7d86 1fc7c6 7ff5ea ecfffd")
POISON = R("0e2a06 2c6210 56a51c a4e63c eeffb0")
GHOST = R("1d2b52 4a6b9e 7fb6d8 bff2ee ffffff")
SHADOW = R("050409 121019 231f33 3b3554 6a6190")

# ---------------------------------------------------------------- фигуры
# u — вдоль диагонали (снизу слева → вверх вправо), v — поперёк (плюс: вверх влево).

def xy(u, v): return ((u - v) / S2, (u + v) / S2)

def inside(px, py, pts):
    hit, j = False, len(pts) - 1
    for i in range(len(pts)):
        (xi, yi), (xj, yj) = pts[i], pts[j]
        if (yi > py) != (yj > py) and px < (xj - xi) * (py - yi) / (yj - yi) + xi:
            hit = not hit
        j = i
    return hit

def poly(*pts):
    q = [xy(u, v) for u, v in pts]
    return lambda x, y: inside(x, y, q)

def sym(*pts):
    """Фигура, симметричная оси: точки верхней стороны от рукояти к острию."""
    return poly(*pts, *[(u, -v) for u, v in reversed(pts)])

def disc(u, v, r):
    cx, cy = xy(u, v)
    return lambda x, y: (x - cx) ** 2 + (y - cy) ** 2 <= r * r

def diamond(u, v, r):
    cx, cy = xy(u, v)
    return lambda x, y: abs(x - cx) + abs(y - cy) <= r

def stroke(pts, w0, w1=None):
    """Ломаная с плавно меняющейся толщиной."""
    w1 = w0 if w1 is None else w1
    q = [xy(u, v) for u, v in pts]
    lens = [math.dist(q[i], q[i + 1]) for i in range(len(q) - 1)]
    total = sum(lens) or 1

    def f(x, y):
        done = 0
        for i, ln in enumerate(lens):
            (ax, ay), (bx, by) = q[i], q[i + 1]
            t = 0 if ln == 0 else max(0, min(1, ((x - ax) * (bx - ax) + (y - ay) * (by - ay)) / (ln * ln)))
            w = w0 + (w1 - w0) * (done + t * ln) / total
            if math.hypot(x - ax - (bx - ax) * t, y - ay - (by - ay) * t) <= w / 2:
                return True
            done += ln
        return False
    return f

def curve(p0, p1, p2, n=14):
    return [tuple((1 - t) ** 2 * p0[i] + 2 * (1 - t) * t * p1[i] + t * t * p2[i] for i in range(2))
            for t in (k / n for k in range(n + 1))]

def union(*fs): return lambda x, y: any(f(x, y) for f in fs)
def minus(a, b): return lambda x, y: a(x, y) and not b(x, y)
def both(a, b): return lambda x, y: a(x, y) and b(x, y)

# ---------------------------------------------------------------- холст

class Art:
    def __init__(self, name):
        self.name, self.px, self.part = name, {}, 0
        self.rnd = random.Random(zlib.crc32(name.encode()))

    def add(self, shape, ramp, depth, style="bevel", glow=False, bevel=False, outline=True):
        cells = []
        for r in range(N):
            for c in range(N):
                x, y = c + 0.5, N - r - 0.5
                if shape(x, y):
                    cells.append((c, r, x, y))
        inside = {(c, r) for c, r, _, _ in cells}
        self.part += 1
        for c, r, x, y in cells:
            u, v = (x + y) / S2, (y - x) / S2
            lit = (c - 1, r) not in inside or (c, r - 1) not in inside
            shade = (c + 1, r) not in inside or (c, r + 1) not in inside
            edge = lit or shade
            if style == "bevel":
                t = 3 if lit and not shade else 1 if shade and not lit else 2
                if t == 2 and self.rnd.random() < 0.12:
                    t = 3 if v > 0 else 1
            elif style == "blade":
                t = 3 if v > 0.75 else 4 if v > -0.75 else 2
                if int(u) % 9 == 4 and t < 4:
                    t += 1
            elif style == "facet":
                h = (int(x * 2 + y) // 5 * 7 + int(x - y + 40) // 4 * 3) % 5
                t = (1, 2, 3, 2, 3)[h]
                if lit and not shade and h == 2:
                    t = 4
            elif style == "wrap":
                t = (1, 3, 2)[int(u * 1.0) % 3]
            elif style == "grain":
                t = 2 if (int(v * 2 + 40) + int(u / 5)) % 3 else 1
                if lit and not shade:
                    t = 3
            elif style == "gem":
                t = 3 if v > 0 else 2
                if lit and not shade:
                    t = 4
                elif shade:
                    t = 1
            elif style == "glow":
                t = 4 if not edge else 3
            elif style == "scale":
                sx, sy = int(u + (int(v + 40) // 3 % 2) * 2) % 4, int(v + 40) % 3
                t = 1 if sx == 0 else 3 if sy == 2 and sx == 2 else 2
            else:
                t = int(style)
            d = depth * 0.55 if bevel and edge else depth
            self.px[c, r] = dict(ramp=ramp, t=t, depth=round(d * 4) / 4, glow=glow, outline=outline, part=self.part)

    def gem(self, u, v, r, ramp, depth, frame=None, glow=True):
        if frame:
            self.add(diamond(u, v, r + 1.3), frame, depth - 0.6)
        self.add(diamond(u, v, r), ramp, depth, "gem", glow=glow, outline=False)
        cx, cy = xy(u, v)
        key = (int(cx - 0.5), N - 1 - int(cy + 0.5))
        if key in self.px:
            self.px[key]["t"] = 4

    def dots(self, shape, ramp, t=3, depth=None, glow=False):
        """Узор поверх уже нарисованного: меняет цвет, толщину берёт у основы."""
        for (c, r), p in list(self.px.items()):
            if shape(c + 0.5, N - r - 0.5):
                self.px[c, r] = dict(p, ramp=ramp, t=t, glow=glow or p["glow"], outline=False,
                                     depth=depth if depth is not None else p["depth"] + 0.25)

    def spark(self, c, r, ramp, big=False):
        arms = [(0, 0, 4)] + ([(1, 0, 3), (-1, 0, 3), (0, 1, 3), (0, -1, 3)] if big else [])
        for dx, dy, t in arms:
            key = (c + dx, r + dy)
            if 0 <= key[0] < N and 0 <= key[1] < N and key not in self.px:
                self.px[key] = dict(ramp=ramp, t=t, depth=0.5, glow=True, outline=False, part=-1)

    def image(self):
        img = Image.new("RGBA", (N, N))
        for (c, r), p in self.px.items():
            t = p["t"]
            if p["outline"]:
                empty = lambda dc, dr: (c + dc, r + dr) not in self.px
                if empty(1, 0) or empty(0, 1):
                    t = 0
                elif empty(-1, 0) or empty(0, -1):
                    t = 1
            img.putpixel((c, r), p["ramp"][t])
        return img

# ---------------------------------------------------------------- модель

def elements(art):
    """Жадно объединяет точки одной толщины в кубоиды; боковые грани только там, где есть уступ."""
    left = dict(art.px)
    key = lambda p: (p["depth"], p["glow"])
    out = []
    for r in range(N):
        for c in range(N):
            if (c, r) not in left:
                continue
            k = key(left[c, r])
            free = lambda cc, rr: (cc, rr) in left and key(left[cc, rr]) == k
            c2 = c
            while free(c2, r):
                c2 += 1
            r2 = r + 1
            while all(free(cc, r2) for cc in range(c, c2)):
                r2 += 1
            for cc in range(c, c2):
                for rr in range(r, r2):
                    del left[cc, rr]
            out.append(box(art, c, r, c2, r2, *k))
    return out

def box(art, c, r, c2, r2, depth, glow):
    lower = lambda cells: any(art.px.get(p, {"depth": 0})["depth"] < depth for p in cells)
    a, b, p, q = c / 2, r / 2, c2 / 2, r2 / 2  # uv: 32 точки = 16 единиц
    faces = {"south": [a, b, p, q], "north": [p, b, a, q]}
    if lower((c2, y) for y in range(r, r2)):
        faces["east"] = [p - 0.5, b, p, q]
    if lower((c - 1, y) for y in range(r, r2)):
        faces["west"] = [a, b, a + 0.5, q]
    if lower((x, r - 1) for x in range(c, c2)):
        faces["up"] = [a, b, p, b + 0.5]
    if lower((x, r2) for x in range(c, c2)):
        faces["down"] = [a, q - 0.5, p, q]
    e = {"from": [a, 16 - q, 8 - depth / 2], "to": [p, 16 - b, 8 + depth / 2],
         "faces": {f: {"uv": uv, "texture": "#t"} for f, uv in faces.items()}}
    if glow:
        e["light_emission"] = 15
    return e

def t(rot, tr, sc): return {"rotation": rot, "translation": tr, "scale": [sc] * 3}

def pair(third, first, third_left=None, first_left=None):
    return {"thirdperson_righthand": third, "thirdperson_lefthand": third_left or mirror(third),
            "firstperson_righthand": first, "firstperson_lefthand": first_left or mirror(first)}

def mirror(d):
    x, y, z = d["rotation"]
    return dict(d, rotation=[x, -y, -z])

COMMON = {"gui": t([8, -18, 0], [0, 0, 0], 1.0), "ground": t([0, 0, 0], [0, 2, 0], 0.5),
          "fixed": t([0, 180, 0], [0, 0, 0], 1.0), "head": t([0, 180, 0], [0, 13, 7], 1.0)}
# Положения в руке повторяют ванильные handheld, bow и crossbow
HANDHELD = pair(t([0, -90, 55], [0, 4, 0.5], 0.85), t([0, -90, 25], [1.13, 3.2, 1.13], 0.68))
BOW = pair(t([-80, 260, -40], [-1, -2, 2.5], 0.9), t([0, -90, 25], [1.13, 3.2, 1.13], 0.68),
           t([-80, -280, 40], [-1, -2, 2.5], 0.9), t([0, 90, -25], [1.13, 3.2, 1.13], 0.68))
CROSSBOW = pair(t([-90, 0, -60], [2, 0.1, -3], 0.9), t([-90, 0, -55], [1.13, 3.2, 1.13], 0.68),
                t([-90, 0, 30], [2, 0.1, -3], 0.9), t([-90, 0, 35], [1.13, 3.2, 1.13], 0.68))
GENERATED = pair(t([0, 0, 0], [0, 3, 1], 0.55), t([0, -90, 25], [1.13, 3.2, 1.13], 0.68))
THROWING = pair(t([0, -90, -125], [0, 4, 0.5], 0.85), t([0, -90, 25], [1.13, 3.2, 1.13], 0.68),
                t([0, 90, 125], [0, 4, 0.5], 0.85))

def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, ensure_ascii=False, separators=(",", ":")) + "\n", "utf-8")

def model(cid, art, hand=HANDHELD):
    tex = ASSETS / "textures/item" / f"{cid}.png"
    tex.parent.mkdir(parents=True, exist_ok=True)
    art.image().save(tex)
    ref = f"{MOD}item/{cid}"
    write(ASSETS / "models/item" / f"{cid}.json", {
        "gui_light": "front", "textures": {"t": ref, "particle": ref},
        "elements": elements(art), "display": {**COMMON, **hand}})

def ref(cid): return {"type": "minecraft:model", "model": f"{MOD}item/{cid}"}

def item(cid, definition):
    write(ASSETS / "items" / f"{cid}.json", {"model": definition})
