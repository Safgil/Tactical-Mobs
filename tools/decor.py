"""Отделка построек: цоколь, ставни, навесы у входа, освещение, ковры и мебель.

Работает поверх готовой формы и ничего не заменяет в наполнении: ставит блоки
только в пустые клетки и не трогает сундуки, спавнеры, ловушки и проходы.
"""
import math, random, zlib

DIRS = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}
OPP = {"north": "south", "south": "north", "west": "east", "east": "west"}

# блок крыши -> (ступени, плита); чего нет в списке, остаётся полным блоком
ROOF = {
    "dark_oak_planks": "dark_oak", "oak_planks": "oak", "spruce_planks": "spruce", "jungle_planks": "jungle",
    "mud_bricks": "mud_brick", "pink_terracotta": "cherry", "orange_terracotta": "red_sandstone",
    "terracotta": "brick", "deepslate_tiles": "deepslate_tile", "nether_bricks": "nether_brick",
    "red_nether_bricks": "red_nether_brick", "blackstone": "blackstone", "dark_prismarine": "dark_prismarine",
    "waxed_oxidized_cut_copper": "waxed_oxidized_cut_copper", "purpur_block": "purpur",
    "prismarine_bricks": "prismarine_brick", "moss_block": "mossy_cobblestone",
}

def stairs(roof):
    k = ROOF.get(roof)
    return k and k + "_stairs"

def slab(roof):
    k = ROOF.get(roof)
    return k and k + "_slab"

# материал -> цоколь, навес, ковёр, листва у стен, мебель
def style(base, trim, carpet, leaf=None, furn=()):
    return dict(base=base, trim=trim, carpet=carpet, leaf=leaf, furn=list(furn))

HOME = ("bookshelf", "barrel", "crafting_table", "potted_fern", "composter", "smoker", "candle", "loom")
HALL = ("bookshelf", "bookshelf", "barrel", "lectern", "candle", "potted_red_tulip", "cauldron")
WORK = ("barrel", "anvil", "blast_furnace", "smithing_table", "grindstone", "cauldron", "candle")
TOMB = ("decorated_pot", "decorated_pot", "candle", "bone_block", "cauldron", "cobweb")
DARK = ("bookshelf", "candle", "cauldron", "skeleton_skull", "cobweb", "barrel")

STYLE = dict(
    oak=style("cobblestone", "spruce", "red_carpet", "oak_leaves", HOME),
    spruce=style("cobblestone", "spruce", "green_carpet", "spruce_leaves", HOME),
    birch=style("cobblestone", "oak", "yellow_carpet", "birch_leaves", HOME),
    jungle=style("mossy_cobblestone", "jungle", "lime_carpet", "jungle_leaves", HOME),
    acacia=style("cobblestone", "acacia", "orange_carpet", "acacia_leaves", HOME),
    mangrove=style("mossy_cobblestone", "mangrove", "brown_carpet", "mangrove_leaves", HOME),
    cherry=style("stone_brick", "cherry", "pink_carpet", "cherry_leaves", HALL),
    pale=style("cobbled_deepslate", "dark_oak", "light_gray_carpet", None, DARK),
    dark=style("cobbled_deepslate", "dark_oak", "red_carpet", None, DARK),
    stone=style("cobblestone", "spruce", "red_carpet", "oak_leaves", HALL),
    mossy=style("mossy_cobblestone", "spruce", "green_carpet", "azalea_leaves", HALL),
    sand=style("sandstone", "sandstone", "orange_carpet", None, TOMB),
    redsand=style("red_sandstone", "red_sandstone", "yellow_carpet", None, TOMB),
    brick=style("stone_brick", "brick", "red_carpet", "oak_leaves", HALL),
    mud=style("mud_brick", "mud_brick", "brown_carpet", None, DARK),
    ice=style("stone_brick", "spruce", "light_blue_carpet", None, HOME),
    prism=style("prismarine", "dark_prismarine", "cyan_carpet", None, ()),
    wreck=style("cobblestone", "spruce", "brown_carpet", None, ("barrel", "barrel", "cauldron", "candle")),
    deep=style("cobbled_deepslate", "deepslate_brick", "gray_carpet", None, TOMB),
    tuff=style("tuff_brick", "dark_oak", "red_carpet", "spruce_leaves", WORK),
    copper=style("tuff_brick", "waxed_cut_copper", "orange_carpet", "oak_leaves", WORK),
    quartz=style("stone_brick", "smooth_quartz", "blue_carpet", "oak_leaves", HALL),
    nether=style("nether_brick", "red_nether_brick", "red_carpet", None, DARK),
    black=style("polished_blackstone_brick", "blackstone", "purple_carpet", None, DARK),
    basalt=style("blackstone", "blackstone", "gray_carpet", None, DARK),
    end=style("end_stone_brick", "purpur", "purple_carpet", None, HALL),
    obsid=style("end_stone_brick", "purpur", "magenta_carpet", None, HALL),
)

EMPTY = ("air", None)

def props(name, rnd, face):
    """Блок мебели и его свойства; face - куда смотрит лицевая сторона."""
    if name == "candle": return name, {"candles": str(rnd.randint(2, 4)), "lit": "true", "waterlogged": "false"}
    if name in ("lectern", "smoker", "blast_furnace", "loom", "anvil", "decorated_pot"): return name, {"facing": face}
    if name == "barrel": return name, {"facing": "up"}
    if name == "grindstone": return name, {"face": "floor", "facing": face}
    if name == "skeleton_skull": return name, {"rotation": str({"south": 0, "west": 4, "north": 8, "east": 12}[face])}
    if name.endswith("_leaves"): return name, {"persistent": "true", "distance": "1"}
    return name, {}

def decorate(b, s, pillar):
    st = STYLE[s["mat"]]
    rnd = random.Random(zlib.crc32(("decor:" + s["id"]).encode()))
    water = s["mode"] == "ocean"
    under = s["mode"] in ("shallow", "deep")
    ents = {tuple(e["blockPos"]) for e in b.ent}
    special = [p for p, v in b.g.items() if v[0] in ("ladder", "chest", "spawner", "dispenser") or v[0].endswith("_pressure_plate")]
    spawners = [p for p, v in b.g.items() if v[0] == "spawner"]
    passages = b.doors + special

    def get(p):
        return b.g.get(p, (None,))[0]

    def solid(p):
        n = get(p)
        return n is not None and n not in ("air", "water", "ladder", "cobweb", "rail", "campfire") \
            and not n.endswith(("_carpet", "_trapdoor", "lantern", "_pane", "_fence", "_bars", "candle"))

    def near(p, pts, d):
        return any(abs(p[0] - q[0]) + abs(p[2] - q[2]) <= d and abs(p[1] - q[1]) <= 1 for q in pts)

    def add(p, name, **kw):
        b.g[p] = (name, kw, None)

    def shift(p, d, k=1):
        dx, dz = DIRS[d]
        return (p[0] + dx * k, p[1], p[2] + dz * k)

    ys = [p[1] for p in b.g]
    lo = (min(p[0] for p in b.g), min(p[2] for p in b.g))
    hi = (max(p[0] for p in b.g), max(p[2] for p in b.g))

    def fits(p):  # шаблон не должен вырасти больше 48 блоков
        return max(hi[0], p[0]) - min(lo[0], p[0]) < 48 and max(hi[1], p[2]) - min(lo[1], p[2]) < 48

    # ---- снаружи
    if not water and not under:
        columns = [p for p, v in b.g.items() if p[1] == 1 and v[0] == pillar
                   and all(get((p[0], y, p[2])) == pillar for y in (2, 3, 4))]
        for p in columns:  # выступающие опоры дают стенам объём
            for d in DIRS:
                q = shift(p, d)
                if q in b.g or not fits(q) or near(q, passages, 2): continue
                y = 1
                while get((p[0], y, p[2])) == pillar and (q[0], y, q[2]) not in b.g:
                    b.g[(q[0], y, q[2])] = b.g[(p[0], y, p[2])]; y += 1
                cap = (q[0], y, q[2])
                if cap not in b.g:
                    add(cap, st["base"] + "_slab", type="bottom", waterlogged="false")
        walls = [p for p in b.g if p[1] == 1 and solid(p)]
        for p in walls:  # цоколь из ступеней и кусты вдоль стен
            for d in DIRS:
                q = shift(p, d)
                if q in b.g or not fits(q) or near(q, passages, 2) or not solid((p[0], 2, p[2])):
                    continue
                if st["leaf"] and rnd.random() < .18:
                    add(q, st["leaf"], persistent="true", distance="1")
                    if rnd.random() < .3: add((q[0], 2, q[2]), st["leaf"], persistent="true", distance="1")
                else:
                    add(q, st["base"] + "_stairs", facing=OPP[d], half="bottom", shape="straight", waterlogged="false")
        for p, v in list(b.g.items()):  # ставни у окон
            if v[0] != "glass_pane": continue
            for d in DIRS:
                out = shift(p, d)
                if out in b.g: continue
                side = ("north", "south") if d in ("east", "west") else ("east", "west")
                for sd in side:
                    q = shift(out, sd)
                    if q not in b.g and fits(q) and solid(shift(p, sd)):
                        add(q, st["trim"] + "_trapdoor" if st["trim"] in ("oak", "spruce", "jungle", "acacia", "mangrove", "cherry", "dark_oak") else "spruce_trapdoor",
                            facing=d, half="bottom", open="true", powered="false", waterlogged="false")
        for x, y, z in list(b.doors):  # навес и фонари у входа
            for d in DIRS:
                out = shift((x, y, z), d)
                if out in b.g or shift((x, y, z), OPP[d]) not in b.g or y != 1: continue
                top = (out[0], y + 2, out[2])
                if top not in b.g and fits(top):
                    add(top, st["base"] + "_slab", type="bottom", waterlogged="false")

    if water:
        return

    # ---- внутри
    air = sorted(p for p, v in b.g.items() if v[0] == "air")
    floor = [p for p in air if solid((p[0], p[1] - 1, p[2])) and p not in ents]

    def ceiling(p):
        for h in range(1, 12):
            q = (p[0], p[1] + h, p[2])
            if get(q) != "air": return h if solid(q) else 0
        return 0

    lights = []
    soul = s["mat"] in ("ice", "dark", "deep", "nether", "black", "basalt", "pale", "mud")
    lamp = "soul_lantern" if soul else "lantern"
    for p in floor:  # люстры на цепях
        h = ceiling(p)
        if h < 3 or p[0] % 4 != 2 or p[2] % 4 != 2 or near(p, lights, 4): continue
        # обычный фонарь рядом со спавнером мешал бы ему работать
        if lamp == "lantern" and any(sum(abs(a - c) for a, c in zip(p, q)) < 10 for q in spawners): continue
        y_lamp = p[1] + min(h - 1, 3)
        if y_lamp - p[1] < 2 or p[1] + 1 == y_lamp and p in special: continue
        add((p[0], y_lamp, p[2]), lamp, hanging="true", waterlogged="false")
        for y in range(y_lamp + 1, p[1] + h):
            add((p[0], y, p[2]), "iron_chain", axis="y", waterlogged="false")
        lights.append(p)

    taken = []
    for p in floor:  # мебель вдоль стен
        if get(p) != "air" or near(p, passages, 1) or near(p, taken, 1) or rnd.random() > .45:
            continue
        for d in DIRS:
            back = shift(p, d)
            if not (solid(back) and solid((back[0], back[1] + 1, back[2]))): continue
            # перед мебелью и по диагоналям должно остаться место для прохода
            front = shift(p, OPP[d])
            side = ("north", "south") if d in ("east", "west") else ("east", "west")
            need = [front] + [shift(front, sd) for sd in side]
            if any(get(q) not in ("air",) for q in need) or not st["furn"]: continue
            name = rnd.choice(st["furn"])
            if name == "candle" and any(sum(abs(a - c) for a, c in zip(p, q)) < 5 for q in spawners): name = "barrel"
            if name == "cobweb": p = (p[0], p[1] + 1, p[2]) if get((p[0], p[1] + 1, p[2])) == "air" else p
            n, kw = props(name, rnd, OPP[d])
            add(p, n, **kw)
            taken.append(p)
            break

    for x, y, z in list(b.doors):  # ковровая дорожка от входа
        for d in DIRS:
            if get(shift((x, y, z), d)) != "air" or get(shift((x, y, z), OPP[d])) == "air": continue
            for k in range(1, 9):
                q = shift((x, y, z), d, k)
                if get(q) != "air" or not solid((q[0], q[1] - 1, q[2])) or q in ents: break
                add(q, st["carpet"])


# ------------------------------------------------------------------ отдельные формы

CORALS = ("tube", "brain", "bubble", "fire", "horn")

def extras(b, s, mat):
    """Детали для форм, у которых почти нет стен и комнат: шахты, корабли, пирамиды, лагеря, круги, кладбище."""
    shape = s["shape"]
    if shape not in ("mine", "ship", "pyramid", "camp", "ring", "graveyard"):
        return
    rnd = random.Random(zlib.crc32(("extra:" + s["id"]).encode()))
    water = s["mode"] == "ocean"
    st = STYLE[s["mat"]]
    pillar = mat["pillar"]
    ents = {tuple(e["blockPos"]) for e in b.ent}
    keep = [p for p, v in b.g.items() if v[0] in ("ladder", "chest", "spawner", "dispenser") or v[0].endswith("_pressure_plate")]
    wet = "true" if water else "false"
    x1, x2 = min(p[0] for p in b.g), max(p[0] for p in b.g)
    z1, z2 = min(p[2] for p in b.g), max(p[2] for p in b.g)

    def get(p):
        return b.g.get(p, (None,))[0]

    def free(p):
        return get(p) in (None, "air", "water") and p not in ents \
            and not any(abs(p[0] - q[0]) + abs(p[2] - q[2]) <= 1 and abs(p[1] - q[1]) <= 1 for q in keep)

    def put(x, y, z, name, **kw):
        if free((x, y, z)):
            b.g[(x, y, z)] = (name, kw, None)
            return True
        return False

    def repaint(p, name):  # замена только пола и стен
        if get(p) in mat["wall"] + mat["floor"]:
            b.g[p] = (name, {}, None)

    def lantern(x, y, z, hanging=False):
        put(x, y, z, "soul_lantern" if s["mat"] in ("ice", "deep") else "lantern",
            hanging="true" if hanging else "false", waterlogged=wet)

    def post(x, z, h=3):
        for y in range(1, h + 1):
            put(x, y, z, pillar)
        put(x, h + 1, z, "sea_lantern" if water else "lantern", **({} if water else {"hanging": "false", "waterlogged": "false"}))

    if water:  # коралловый сад вокруг
        for x in range(x1 - 3, x2 + 4):
            for z in range(z1 - 3, z2 + 4):
                outside = x < x1 or x > x2 or z < z1 or z > z2 or (x, 0, z) not in b.g
                if not outside or (x, 0, z) in b.g or rnd.random() > .22:
                    continue
                c = rnd.choice(CORALS)
                put(x, 0, z, rnd.choice([c + "_coral_block", c + "_coral_block", "prismarine", "gravel"]) if rnd.random() < .7 else "sea_lantern")
                top = get((x, 0, z))
                if top and top.endswith("_coral_block"):
                    put(x, 1, z, c + rnd.choice(["_coral", "_coral_fan"]), waterlogged="true")
                elif top == "prismarine":
                    put(x, 1, z, "sea_pickle", pickles=str(rnd.randint(2, 4)), waterlogged="true")

    if shape == "mine":
        ores = ("iron_ore", "copper_ore", "coal_ore", "gold_ore") if s["mat"] != "deep" else \
               ("deepslate_iron_ore", "deepslate_gold_ore", "deepslate_diamond_ore", "deepslate_emerald_ore")
        stone = mat["wall"] if s["mat"] == "deep" else ["stone", "stone", "andesite", "stone_bricks", "cracked_stone_bricks"]
        tunnel = [p for p, v in b.g.items() if p[1] == 1 and get((p[0], 0, p[2])) is not None]
        cells = {(p[0], p[2]) for p in tunnel}
        ends = {x1, x2}, {z1, z2}
        for x, z in sorted(cells):
            for dx, dz in DIRS.values():
                q = (x + dx, z + dz)
                if q in cells or (x in ends[0] and dx) or (z in ends[1] and dz):
                    continue
                for y in (0, 1, 2, 3):
                    put(q[0], y, q[1], rnd.choice(ores) if y and rnd.random() < .14 else rnd.choice(stone))
            beam = (x % 4 == 1 and 10 <= z <= 14) or (z % 4 == 1 and 10 <= x <= 14)
            put(x, 4, z, pillar if beam else rnd.choice(stone))
        for x, z in sorted(cells):
            if (z == 12 and x % 4 == 1) or (x == 12 and z % 4 == 1):
                lantern(x, 3, z, True)

    if shape == "pyramid":
        size = x2 - x1 + 1
        band = "cut_red_sandstone" if s["mat"] == "redsand" else "chiseled_sandstone" if s["mat"] == "sand" else pillar
        accent = "blue_terracotta" if s["mat"] in ("sand", "redsand") else "chiseled_stone_bricks"
        size = s["kw"].get("size", 17)
        for i in range(size // 2):  # окантовка ярусов и цветной пояс
            a, z = i, size - 1 - i
            for k in range(a, z + 1):
                for p in ((k, i, a), (k, i, z), (a, i, k), (z, i, k)):
                    if k in (a, z) or i == 0:
                        repaint(p, band)
                    elif i == 2 and k % 2 == 0:
                        repaint(p, accent)
        c = size // 2
        for dx in (-2, 2):  # портал входа
            for y in range(1, 6):
                put(c + dx, y, size, pillar)
            lantern(c + dx, 6, size)
        for dx in range(-1, 2):
            put(c + dx, 4, size, band)
        put(c, 5, size, "gold_block")
        for x in (-3, size + 2):  # обелиски
            for z in (-3, size + 2):
                put(x, 0, z, band)
                for y in range(1, 7):
                    put(x, y, z, band if y in (1, 6) else pillar)
                put(x, 7, z, "gold_block")
        for x, z in ((5, c), (size - 6, c), (c - 2, 5), (c + 2, 5)):
            if put(x, 1, z, pillar):
                lantern(x, 2, z)

    if shape == "camp":
        for x in range(15):
            for z in range(15):
                if abs(x - 7) <= 1 or abs(z - 7) <= 1:
                    repaint((x, 0, z), rnd.choice(["gravel", "dirt_path", "coarse_dirt"]))
        log = "stripped_" + (st["trim"] if st["trim"] in ("oak", "birch", "spruce") else "acacia") + "_log"
        for x, z in ((6, 2), (6, 3), (8, 12), (8, 11)):  # поленницы
            put(x, 1, z, log, axis="x")
        put(8, 2, 12, log, axis="x")
        for x in (2, 3, 4):  # повозка
            put(x, 1, 6, "barrel", facing="up")
        put(1, 1, 6, "spruce_trapdoor", facing="west", half="bottom", open="true", powered="false", waterlogged="false")
        put(5, 1, 6, "spruce_trapdoor", facing="east", half="bottom", open="true", powered="false", waterlogged="false")
        put(3, 2, 6, "hay_block", axis="x")
        for x in (11, 12):  # стол с угощением
            put(x, 1, 8, "spruce_fence")
            put(x, 2, 8, "red_carpet")
        put(12, 1, 6, "cauldron"); put(11, 1, 6, "composter")
        for x in (5, 9):  # ворота лагеря
            post(x, 15, 3)
        for x in range(6, 9):
            put(x, 3, 15, st["trim"] + "_slab", type="top", waterlogged="false")
        for x, z in ((0, 0), (14, 0), (0, 14), (14, 14)):
            put(x + (1 if x == 0 else -1), 2, z, "red_wool")

    if shape == "ring":
        rad = s["kw"].get("rad", 6)
        c = rad + 1
        for x in range(2 * c + 1):
            for z in range(2 * c + 1):
                d = math.hypot(x - c, z - c)
                if abs(d - rad * .6) < .6 or ((x == c or z == c) and d > 2):
                    repaint((x, 0, z), "sea_lantern" if water and (x + z) % 3 == 0 else st["base"] + "s" if st["base"].endswith("brick") else st["base"])
        for x, z in ((c - 1, c - 1), (c + 1, c - 1), (c - 1, c + 1), (c + 1, c + 1)):
            if water:
                put(x, 2, z, "sea_pickle", pickles="4", waterlogged="true")
            else:
                put(x, 2, z, "candle", candles="3", lit="true", waterlogged="false")
        for dx, dz in ((-1, -1), (1, -1), (-1, 1), (1, 1)):  # внешние стелы
            x, z = c + dx * rad, c + dz * rad
            post(x, z, 4)
            put(x - dx, 4, z, st["base"] + "_slab", type="top", waterlogged=wet)
            put(x, 4, z - dz, st["base"] + "_slab", type="top", waterlogged=wet)
        if not water:
            for _ in range(rad * 6):
                x, z = rnd.randrange(2 * c + 1), rnd.randrange(2 * c + 1)
                if get((x, 0, z)) in mat["floor"] and math.hypot(x - c, z - c) > 3.5:
                    put(x, 1, z, rnd.choice(["potted_fern", "potted_poppy", "potted_red_tulip"]))

    if shape == "graveyard":
        n = s["kw"].get("n", 15)
        for z in range(n):
            for dx in (-1, 0, 1):
                repaint((n // 2 + dx, 0, z), rnd.choice(["gravel", "cobblestone", "coarse_dirt"]))
        for x, z in ((0, 0), (n - 1, 0), (0, n - 1), (n - 1, n - 1), (n // 2 - 2, n - 1), (n // 2 + 2, n - 1)):
            b.g.pop((x, 1, z), None)
            post(x, z, 3)
        for x, z in ((-3, 3), (n + 2, 9)):  # мёртвые деревья
            put(x, 0, z, "coarse_dirt")
            for y in range(1, 6):
                put(x, y, z, "stripped_dark_oak_log", axis="y")
            put(x + 1, 4, z, "stripped_dark_oak_log", axis="x")
            put(x - 1, 5, z, "stripped_dark_oak_log", axis="x")
            put(x + 2, 4, z, "cobweb")
        for _ in range(14):
            x, z = rnd.randrange(1, n - 1), rnd.randrange(1, n - 1)
            if get((x, 0, z)) in mat["floor"]:
                put(x, 1, z, rnd.choice(["cobweb", "potted_wither_rose", "skeleton_skull"]))

    if shape == "ship":
        l = s["kw"].get("l", 21)
        deck = [p for p, v in b.g.items() if p[1] == 4 and v[0] == mat["floor"][-1]]
        for x, y, z in sorted(deck):  # борта палубы
            half = max(1, min(4, z // 2 + 1, (l - z) // 2 + 1))
            if x in (4 - half, 4 + half):
                put(x, 5, z, "spruce_fence", waterlogged=wet)
        for z in (0, l - 1):
            post_y = 5
            put(4, post_y, z, "spruce_fence", waterlogged=wet)
            put(4, post_y + 1, z, "soul_lantern" if water else "lantern", hanging="false", waterlogged=wet)
        for y in range(3):  # якорь за кормой
            put(4, 1 + y, l, "iron_chain", axis="y", waterlogged=wet)
        for dx in (-1, 0, 1):
            put(4 + dx, 0, l, "iron_block")
        for z in (-1, -2, -3):  # бушприт
            put(4, 4, z, "stripped_spruce_log", axis="z")
        for x, z in ((-2, 4), (10, 8), (-1, 15), (9, 17)):  # груз и обломки
            if put(x, 0, z, "barrel", facing="up"):
                put(x + 1, 0, z, "stripped_spruce_log", axis="x")
        for dy in (0, 1):  # флаг на мачте
            for k in (1, 2, 3):
                put(4 + k, 14 - dy, 13, "black_wool" if water else "red_wool")
