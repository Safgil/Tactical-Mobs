#!/usr/bin/env python3
"""Превью без игры: рисует модели так же, как инвентарь, и примеряет вещи на персонажа. Нужны Pillow и numpy.

python3 tools/preview3d.py items  out.png 61-80
python3 tools/preview3d.py player out.png jumper_boots hunter_mask ...
Это приближение: освещение и позы посчитаны здесь, а не взяты из игры.
"""
import json, math, sys
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFont

RES = Path(__file__).resolve().parent.parent / "src/main/resources"
ASSETS, DATA = RES / "assets/tacticalmobs", RES / "data/tacticalmobs"
BG, FRAME = (139, 139, 139, 255), (42, 41, 51, 255)

def load(p): return json.loads(p.read_text("utf-8"))

def rot(axis, deg):
    c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg))
    return np.array({"x": [[1, 0, 0], [0, c, -s], [0, s, c]], "y": [[c, 0, s], [0, 1, 0], [-s, 0, c]],
                     "z": [[c, -s, 0], [s, c, 0], [0, 0, 1]]}[axis], float)

def texture(ref):
    ns, path = ref.split(":")
    return np.array(Image.open(ASSETS / "textures" / f"{path}.png").convert("RGBA"))

# ---------------------------------------------------------------- модели предметов

# Углы грани (верх-лево, верх-право, низ-лево): 0 — from, 1 — to
CORNERS = {"south": ("011", "111", "001"), "north": ("110", "010", "100"), "east": ("111", "110", "101"),
           "west": ("010", "011", "000"), "up": ("010", "110", "011"), "down": ("001", "101", "000")}

def model_faces(mid):
    """Грани модели в её координатах: (TL, TR, BL), uv, текстура, светится."""
    m = load(ASSETS / "models" / f"{mid.split(':')[1]}.json")
    tex = texture(m["textures"]["t"])
    out = []
    for e in m["elements"]:
        for name, f in e["faces"].items():
            pts = [np.array([e["to" if b == "1" else "from"][i] for i, b in enumerate(c)], float) for c in CORNERS[name]]
            r = e.get("rotation")
            if r:
                o, mat = np.array(r["origin"], float), rot(r["axis"], r["angle"])
                pts = [mat @ (p - o) + o for p in pts]
            out.append((pts, f["uv"], tex, bool(e.get("light_emission"))))
    return out, m.get("display", {})

def display(d):
    """Преобразование предмета: (m-8) → масштаб → поворот XYZ → сдвиг."""
    d = d or {}
    r = d.get("rotation", [0, 0, 0])
    mat = rot("x", r[0]) @ rot("y", r[1]) @ rot("z", r[2]) @ np.diag(d.get("scale", [1, 1, 1]))
    return mat, np.array(d.get("translation", [0, 0, 0]), float)

def variant(cid, context):
    """Какую модель игра возьмёт в этом положении (для select по display_context)."""
    node = load(ASSETS / "items" / f"{cid}.json")["model"]
    while node["type"] != "minecraft:model":
        if node["type"] == "minecraft:select" and node["property"] == "minecraft:display_context":
            node = next((c["model"] for c in node["cases"] if context in c["when"]), node["fallback"])
        else:
            node = node.get("on_false") or node["fallback"]
    return node["model"]

# ---------------------------------------------------------------- растеризация

class Canvas:
    def __init__(self, w, h):
        self.col = np.zeros((h, w, 4), np.uint8)
        self.col[:] = BG
        self.z = np.full((h, w), -1e9)

    def face(self, pts, uv, tex, glow, scale, center):
        """Ортографическая проекция параллелограмма: x вправо, y вверх, z к зрителю."""
        tl, tr, bl = pts
        n = np.cross(bl - tl, tr - tl)
        ln = np.linalg.norm(n)
        if ln < 1e-9:
            return
        n /= ln
        if n[2] <= 1e-6:
            return
        light = np.array([-0.35, 0.65, 0.68])
        shade = 1.0 if glow else min(1.0, 0.42 + 0.66 * max(0.0, float(n @ light / np.linalg.norm(light))))
        to = lambda p: np.array([center[0] + p[0] * scale, center[1] - p[1] * scale])
        a, b, c = to(tl), to(tr), to(bl)
        e1, e2 = b - a, c - a
        det = e1[0] * e2[1] - e1[1] * e2[0]
        if abs(det) < 1e-9:
            return
        quad = np.array([a, b, c, b + c - a])
        h, w = self.z.shape
        x0, y0 = np.maximum(np.floor(quad.min(0)).astype(int), 0)
        x1, y1 = np.minimum(np.ceil(quad.max(0)).astype(int) + 1, [w, h])
        if x0 >= x1 or y0 >= y1:
            return
        gx, gy = np.meshgrid(np.arange(x0, x1) + 0.5 - a[0], np.arange(y0, y1) + 0.5 - a[1])
        s = (gx * e2[1] - gy * e2[0]) / det
        t = (gy * e1[0] - gx * e1[1]) / det
        z = tl[2] + s * (tr[2] - tl[2]) + t * (bl[2] - tl[2])
        th, tw = tex.shape[:2]
        u = uv[0] + np.clip(s, 0, 0.9999) * (uv[2] - uv[0])
        v = uv[1] + np.clip(t, 0, 0.9999) * (uv[3] - uv[1])
        px = tex[np.clip((v / 16 * th).astype(int), 0, th - 1), np.clip((u / 16 * tw).astype(int), 0, tw - 1)]
        ok = (s >= -1e-4) & (s <= 1.0001) & (t >= -1e-4) & (t <= 1.0001) & (px[..., 3] > 25) & (z > self.z[y0:y1, x0:x1])
        col = px.astype(float)
        col[..., :3] *= shade
        self.col[y0:y1, x0:x1][ok] = col.astype(np.uint8)[ok]
        self.z[y0:y1, x0:x1][ok] = z[ok]

    def image(self): return Image.fromarray(self.col)

def font(size):
    for p in ("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", "DejaVuSans.ttf", "arial.ttf"):
        try:
            return ImageFont.truetype(p, size)
        except OSError:
            pass
    return ImageFont.load_default()

def sheet(tiles, out, cols=5, label_h=34):
    """Плитки с подписями в один лист."""
    w, h = tiles[0][0].size
    rows = (len(tiles) + cols - 1) // cols
    img = Image.new("RGBA", (cols * (w + 11) + 1, rows * (h + label_h + 7) + 9), FRAME)
    d = ImageDraw.Draw(img)
    for i, (tile, text) in enumerate(tiles):
        x, y = 6 + i % cols * (w + 11), 8 + i // cols * (h + label_h + 7)
        d.rounded_rectangle((x, y, x + w - 1, y + h + label_h - 1), 10, fill=BG)
        img.alpha_composite(tile, (x, y))
        d.text((x + w / 2, y + h + label_h / 2 - 2), text, font=font(15), fill="white", anchor="mm",
               stroke_width=1, stroke_fill="black", align="center")
    img.save(out)

def icon(mid, size=240, context="gui"):
    faces, disp = model_faces(mid)
    mat, tr = display(disp.get(context))
    cv = Canvas(size * 2, size * 2)
    for pts, uv, tex, glow in faces:
        cv.face([mat @ (p - 8) + tr for p in pts], uv, tex, glow, size * 2 / 17.5, (size, size))
    return cv.image().resize((size, size), Image.LANCZOS)

def title(cid):
    path = DATA / "recipe" / f"{cid}.json"
    if path.exists():
        return load(path)["result"]["components"]["minecraft:custom_name"]["text"]
    return cid

# ---------------------------------------------------------------- персонаж
# Координаты модели игрока: пиксели, y вниз, лицо к -z, левая рука на +x.

PARTS = {  # опорная точка, начало куба, размер, цвет
    "head": ((0, 0, 0), (-4, -8, -4), (8, 8, 8), (196, 150, 118)),
    "body": ((0, 0, 0), (-4, 0, -2), (8, 12, 4), (78, 112, 140)),
    "right_arm": ((-5, 2, 0), (-3, -2, -2), (4, 12, 4), (186, 140, 110)),
    "left_arm": ((5, 2, 0), (-1, -2, -2), (4, 12, 4), (186, 140, 110)),
    "right_leg": ((-1.9, 12, 0), (-2, 0, -2), (4, 12, 4), (60, 62, 88)),
    "left_leg": ((1.9, 12, 0), (-2, 0, -2), (4, 12, 4), (60, 62, 88))}
UP = np.diag([1.0, -1.0, -1.0])  # модель игрока → вид спереди

def cuboid(lo, hi):
    """Грани куба в координатах модели игрока: имя → (TL, TR, BL), если смотреть снаружи."""
    (x1, y1, z1), (x2, y2, z2) = lo, hi
    f = {"front": ((x1, y1, z1), (x2, y1, z1), (x1, y2, z1)), "back": ((x2, y1, z2), (x1, y1, z2), (x2, y2, z2)),
         "rside": ((x1, y1, z2), (x1, y1, z1), (x1, y2, z2)), "lside": ((x2, y1, z1), (x2, y1, z2), (x2, y2, z1)),
         "top": ((x1, y1, z2), (x2, y1, z2), (x1, y1, z1)), "bottom": ((x1, y2, z2), (x2, y2, z2), (x1, y2, z1))}
    return {k: [np.array(p, float) for p in v] for k, v in f.items()}

def flat(color):
    return np.array([[list(color) + [255]]], np.uint8)

def body_faces(arm_x):
    out = []
    for name, (pivot, start, size, color) in PARTS.items():
        lo = np.array(start, float)
        mat = rot("x", arm_x) if name == "left_arm" else np.eye(3)
        for pts in cuboid(lo, lo + size).values():
            out.append(([mat @ p + pivot for p in pts], [0, 0, 16, 16], flat(color), False))
        if name == "head":  # глаза, чтобы было видно, где лицо
            for x in (-3, 1):
                pts = cuboid((x, -4, -4.05), (x + 2, -3, -4))["front"]
                out.append((pts, [0, 0, 16, 16], flat((40, 40, 60)), False))
    return out

def boot_faces(asset):
    """Слой сапог из equipment: обе ноги, правая текстура, левая зеркальная."""
    tex = np.array(Image.open(ASSETS / "textures/entity/equipment/humanoid" / f"{asset}.png").convert("RGBA"))
    areas = {"top": (4, 16, 8, 20), "bottom": (8, 16, 12, 20), "rside": (0, 20, 4, 32), "front": (4, 20, 8, 32),
             "lside": (8, 20, 12, 32), "back": (12, 20, 16, 32)}
    out = []
    for leg, mirror in (("right_leg", False), ("left_leg", True)):
        pivot, start, size, _ = PARTS[leg]
        lo = np.array(start, float) - 0.9
        for name, pts in cuboid(lo, lo + np.array(size) + 1.8).items():
            src = {"rside": "lside", "lside": "rside"}.get(name, name) if mirror else name
            x1, y1, x2, y2 = areas[src]
            uv = [x1 / 4, y1 / 2, x2 / 4, y2 / 2]  # лист 64×32 в долях 16
            if mirror:
                uv = [uv[2], uv[1], uv[0], uv[3]]
            out.append(([p + pivot for p in pts], uv, tex, False))
    return out

def head_faces(cid):
    """CustomHeadLayer: центр головы, поворот на 180°, масштаб 0.625."""
    faces, disp = model_faces(variant(cid, "head"))
    mat, tr = display(disp.get("head"))
    head = np.diag([-0.625, -0.625, 0.625])
    return [([head @ (mat @ (p - 8) + tr) + (0, -4, 0) for p in pts], uv, tex, glow) for pts, uv, tex, glow in faces]

def offhand_faces(cid, arm_x):
    """ItemInHandLayer для левой руки."""
    faces, disp = model_faces(variant(cid, "thirdperson_lefthand"))
    d = dict(disp.get("thirdperson_lefthand", {}))
    r, t = d.get("rotation", [0, 0, 0]), d.get("translation", [0, 0, 0])
    d["rotation"], d["translation"] = [r[0], -r[1], -r[2]], [-t[0], t[1], t[2]]
    mat, tr = display(d)
    hand = rot("x", -90) @ rot("y", 180)
    arm = rot("x", arm_x)
    place = lambda p: arm @ (hand @ (np.array([-1, 2, -10]) + tr + mat @ (p - 8))) + PARTS["left_arm"][0]
    return [([place(p) for p in pts], uv, tex, glow) for pts, uv, tex, glow in faces]

def player(cid, yaw, arm_x=-18.0, size=(230, 330)):
    """Персонаж в одной вещи. yaw: 0 — спереди, 180 — со спины, 90 — сбоку."""
    slot = load(DATA / "recipe" / f"{cid}.json")["result"]["components"].get("minecraft:equippable", {})
    offhand = not slot
    faces = body_faces(arm_x if offhand else 0)
    if offhand:
        faces += offhand_faces(cid, arm_x)
    elif slot["slot"] == "head":
        faces += head_faces(cid)
    elif slot["slot"] == "feet":
        faces += boot_faces(slot["asset_id"].split(":")[1])
    view = rot("x", 8) @ rot("y", yaw) @ UP
    w, h = size
    cv = Canvas(w * 2, h * 2)
    for pts, uv, tex, glow in faces:
        cv.face([view @ (p - (0, 7, 0)) for p in pts], uv, tex, glow, h * 2 / 41, (w, h))
    return cv.image().resize(size, Image.LANCZOS)

def main():
    mode, out, *args = sys.argv[1:]
    if mode == "items":
        sys.path.insert(0, str(Path(__file__).parent))
        import gen_survival3d
        lo, hi = map(int, args[0].split("-"))
        sheet([(icon(variant(cid, "gui")), f"№{n} {title(cid)}") for n, cid in gen_survival3d.numbered()
               if lo <= n <= hi], out)
    else:
        tiles = []
        for cid in args:
            for yaw, name in ((25, "спереди"), (90, "сбоку"), (205, "со спины")):
                tiles.append((player(cid, yaw), f"{title(cid)}\n{name}"))
        sheet(tiles, out, cols=6, label_h=44)

if __name__ == "__main__":
    main()
