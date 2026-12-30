"""Текстуры и модели турели и шипов. Запуск из корня проекта: python3 tools/gen_defense.py"""
import json, random
from PIL import Image, ImageDraw

A = "src/main/resources/assets/tacticalmobs"


def plate(name, base, light, dark, seed, rivets=True):
    rnd = random.Random(seed)
    im = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            n = rnd.randint(-7, 7)
            im.putpixel((x, y), tuple(max(0, min(255, c + n)) for c in base) + (255,))
    d = ImageDraw.Draw(im)
    d.line([(0, 0), (15, 0)], fill=light); d.line([(0, 0), (0, 15)], fill=light)
    d.line([(0, 15), (15, 15)], fill=dark); d.line([(15, 0), (15, 15)], fill=dark)
    d.line([(1, 8), (14, 8)], fill=dark); d.line([(1, 9), (14, 9)], fill=light)
    if rivets:
        for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):
            d.point((x, y), fill=light); d.point((x + 1, y + 1), fill=dark)
    im.save(f"{A}/textures/block/{name}.png")


plate("turret_metal", (112, 126, 104), (164, 178, 150), (62, 72, 58), 1)
plate("turret_dark", (54, 58, 66), (90, 96, 108), (28, 30, 36), 2)
plate("turret_accent", (196, 48, 40), (255, 122, 92), (112, 20, 22), 3, False)
plate("turret_barrel", (38, 40, 46), (86, 90, 100), (14, 14, 18), 4, False)
plate("spike_base", (70, 56, 46), (112, 92, 74), (38, 28, 24), 5)
plate("spike_metal", (172, 178, 186), (232, 238, 244), (100, 104, 116), 6, False)

OUT = (22, 22, 28, 255)


def icon(name, shapes):
    im = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(im)
    for kind, xy, color in shapes:
        getattr(d, kind)(xy, fill=color)
    # тёмный контур вокруг рисунка
    solid = {(x, y) for x in range(16) for y in range(16) if im.getpixel((x, y))[3]}
    for x in range(16):
        for y in range(16):
            if (x, y) not in solid and any(p in solid for p in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1))):
                im.putpixel((x, y), OUT)
    im.save(f"{A}/textures/item/{name}.png")


icon("turret", [
    ("rectangle", [3, 13, 12, 14], (54, 58, 66)),
    ("rectangle", [6, 9, 9, 12], (90, 96, 108)),
    ("rectangle", [5, 4, 13, 9], (112, 126, 104)),
    ("line", [5, 4, 13, 4], (164, 178, 150)),
    ("line", [1, 5, 4, 5], (86, 90, 100)),
    ("line", [1, 8, 4, 8], (38, 40, 46)),
    ("rectangle", [10, 6, 11, 7], (230, 60, 48)),
    ("line", [7, 2, 10, 2], (90, 96, 108)),
    ("line", [7, 3, 10, 3], (54, 58, 66)),
])
spikes = [("rectangle", [1, 12, 14, 14], (112, 92, 74)), ("line", [1, 14, 14, 14], (70, 56, 46))]
for x, top in ((3, 5), (8, 2), (12, 5)):
    spikes += [("polygon", [(x - 2, 11), (x, top), (x + 1, 11)], (172, 178, 186)),
               ("line", [(x, top), (x - 1, 11)], (232, 238, 244))]
icon("spikes", spikes)


def write(path, data):
    with open(f"{A}/{path}", "w", encoding="utf-8") as f:
        json.dump(data, f, indent=2)
        f.write("\n")


for name in ("turret", "spikes"):
    write(f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"tacticalmobs:item/{name}"}})
    write(f"models/item/{name}.json", {"parent": "minecraft:item/generated",
                                       "textures": {"layer0": f"tacticalmobs:item/{name}"}})

# перевод моделей на свои текстуры; uv обрезаны до 0..16, чтобы стволы не залезали на чужие спрайты
MAPS = {
    "block/turret": {"dark": "turret_dark", "iron": "turret_metal", "red": "turret_accent", "particle": "turret_dark"},
    "block/spikes": {"dark": "spike_base", "iron": "spike_metal", "particle": "spike_metal"},
    "item/turret_head": {"dark": "turret_dark", "iron": "turret_metal", "red": "turret_accent",
                         "black": "turret_barrel", "particle": "turret_metal"},
}
for model, textures in MAPS.items():
    with open(f"{A}/models/{model}.json", encoding="utf-8") as f:
        data = json.load(f)
    data["textures"] = {k: f"tacticalmobs:block/{v}" for k, v in textures.items()}
    for el in data["elements"]:
        size = [b - a for a, b in zip(el["from"], el["to"])]
        for face, value in el["faces"].items():
            w, h = {"north": (0, 1), "south": (0, 1), "east": (2, 1), "west": (2, 1),
                    "up": (0, 2), "down": (0, 2)}[face]
            value["uv"] = [0, 0, min(16, size[w]), min(16, size[h])]
    write(f"models/{model}.json", data)
