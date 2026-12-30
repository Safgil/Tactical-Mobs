#!/usr/bin/env python3
"""Объёмные модели тотемов, амулетов и магии №41–60. Нужен Pillow. Запуск: python3 tools/gen_trinkets3d.py"""
from items3d import *

# Здесь всё задаётся в обычных координатах сетки: x вправо, y вверх, 0..32.
def P(x, y): return ((x + y) / S2, (y - x) / S2)
def pg(*pts): return lambda x, y: inside(x, y, pts)
def box_(x1, y1, x2, y2): return lambda x, y: x1 <= x <= x2 and y1 <= y <= y2
def ell(cx, cy, rx, ry=None):
    ry = rx if ry is None else ry
    return lambda x, y: ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2 <= 1
def path(pts, w0, w1=None): return stroke([P(*p) for p in pts], w0, w1)
def both_sides(f): return lambda x, y: f(x, y) or f(32 - x, y)
def spark(a, x, y, ramp, big=False): a.spark(int(x), 31 - int(y), ramp, big)
def gem(a, x, y, r, ramp, depth, frame=None): a.gem(*P(x, y), r, ramp, depth, frame=frame)

def ball(a, cx, cy, r, ramp, scale=1.0, glow=False, outline=True):
    """Настоящий шар: толщина растёт к центру, свет сверху слева."""
    a.add(ell(cx, cy, r), ramp, 1, "bevel", glow=glow, outline=outline)
    part = a.part
    for (c, row), p in a.px.items():
        if p["part"] != part:
            continue
        nx, ny = (c + 0.5 - cx) / r, (32 - row - 0.5 - cy) / r
        nz = max(0.0, 1 - nx * nx - ny * ny) ** 0.5
        light = -0.45 * nx + 0.6 * ny + 0.66 * nz
        p["t"] = 4 if light > 0.95 else 3 if light > 0.7 else 2 if light > 0.33 else 1
        p["depth"] = max(1.0, round(nz * r * scale))

def band(a, shape, ramp):
    """Кольцо поверх шара: чуть выступает над тем, что под ним, а не торчит плитой."""
    under = {k: p["depth"] for k, p in a.px.items()}
    a.add(shape, ramp, 2, glow=True)
    for k, p in a.px.items():
        if p["part"] == a.part and k in under:
            p["depth"] = under[k] + 1.5

def chain(a, ramp, bottom=23):
    """Цепочка амулета: два ряда звеньев к подвеске."""
    for side in (-1, 1):
        for i, (x, y) in enumerate(curve((16 + side * 2, bottom), (16 + side * 11, bottom + 3), (16 + side * 7, 31.5), 6)):
            a.add(ell(x, y, 1.45), ramp, 1.5 if i % 2 else 0.75)
    a.add(minus(ell(16, bottom, 2.6), ell(16, bottom, 1)), ramp, 2)

# ================================================================ тотемы

def totem(a, ramp, trim, eyes, arms=True):
    """Тело тотема: голова с лицом, туловище, руки, пояс."""
    if arms:
        a.add(both_sides(pg((12, 17), (7, 16), (4, 13), (5, 9), (8, 10), (9, 13), (12, 13))), ramp, 3, bevel=True)
    a.add(pg((11, 17), (21, 17), (20, 7), (18, 2), (14, 2), (12, 7)), ramp, 4.5, bevel=True)
    a.add(pg((10, 27), (12, 29), (20, 29), (22, 27), (22, 19), (20, 16), (12, 16), (10, 19)), ramp, 6, bevel=True)
    a.add(box_(11, 24, 21, 26), trim, 6.8)                      # брови
    a.add(box_(15, 19, 17, 25), trim, 7.8)                      # нос
    for x in (12, 18):
        a.add(box_(x, 22, x + 2, 24), eyes, 7, "glow", glow=True, outline=False)
    a.dots(box_(13, 17, 19, 18), ramp, 0)                       # рот
    a.add(box_(11, 14, 21, 16), trim, 5.2)                      # ожерелье
    a.add(box_(12, 6, 20, 8), trim, 5.2)                        # пояс

def second_chance_totem(a):
    totem(a, GOLD, AMBER, EMERALD)
    for dx, h in ((-4, 2), (0, 3), (4, 2)):  # венец
        a.add(pg((15 + dx, 29), (16 + dx, 29 + h), (17 + dx, 29)), AMBER, 3, "facet")
    a.add(union(ell(14.6, 12, 1.9), ell(17.4, 12, 1.9), pg((12.8, 11.6), (19.2, 11.6), (16, 8))), RUBY, 6.4,
          "gem", glow=True)                                      # сердце
    spark(a, 4, 24, AMBER, True); spark(a, 27, 27, BOLT, True); spark(a, 26, 4, AMBER)

def speed_totem(a):
    for i, (y, x) in enumerate(((27, 1), (22, 2), (17, 4))):   # крылья
        a.add(both_sides(pg((11, y - 3), (x, y + 2), (x + 2, y - 2), (11, y - 6))), ICE, 2 - i * 0.4, "facet",
              glow=i == 0)
    totem(a, SAPPHIRE, SILVER, BOLT, arms=False)
    a.add(pg((17.5, 14), (13.5, 9), (15.8, 9), (14, 3), (19, 10), (16.6, 10)), BOLT, 7, "glow", glow=True)
    a.add(pg((12, 29), (15, 32), (16, 29), (19, 32), (20, 29)), BOLT, 2.5, "facet", glow=True)
    spark(a, 28, 6, BOLT, True); spark(a, 4, 5, ICE, True)

def vampire_totem(a):
    a.add(both_sides(pg((12, 19), (7, 26), (0, 28), (2, 22), (1, 16), (4, 18), (6, 13), (8, 16), (11, 10))),
          SHADOW, 1.5, bevel=True)                               # крылья нетопыря
    for tip in ((0.5, 27.5), (1.5, 17), (6, 13.5)):
        a.add(both_sides(path([(11, 17), (6.5, 22), tip], 1.3, 0.8)), CRIMSON, 2)
    totem(a, CRIMSON, SHADOW, BOLT, arms=False)
    a.add(both_sides(pg((10, 27), (8, 32), (13, 29))), SHADOW, 4)  # уши
    for x in (13, 18):
        a.add(pg((x, 17.5), (x + 1.2, 17.5), (x + 0.6, 14.4)), BONE, 7.4, outline=False)  # клыки
    gem(a, 16, 11, 2.2, RUBY, 6.6, SILVER)
    for x, y in ((25, 6), (7, 4)):
        a.add(union(ell(x, y, 1.4), pg((x - 1.2, y + .5), (x, y + 3.5), (x + 1.2, y + .5))), RUBY, 1.5, "gem", glow=True)

def thunder_totem(a):
    totem(a, COPPER, OXIDE, STORM)
    a.add(both_sides(path([(11, 28), (7, 30), (8, 32)], 2)), COPPER, 3)          # рога-громоотводы
    a.add(path([(16, 29), (16, 31)], 1.8), COPPER, 2.5)
    for x, y in ((8, 31.5), (24, 31.5), (16, 31)):
        a.add(ell(x, y, 1.4), STORM, 3, "glow", glow=True, outline=False)
    a.add(pg((18, 13.5), (13.5, 8.5), (16, 8.5), (14.5, 3.5), (19, 10), (16.5, 10)), BOLT, 6.8, "glow", glow=True)
    a.add(both_sides(path([(5, 9), (2, 7), (4, 5), (1, 2)], 1.2)), BOLT, 0.75, glow=True, outline=False)
    spark(a, 3, 23, STORM, True); spark(a, 28, 22, BOLT, True)

def immortal_totem(a):
    a.add(both_sides(pg((12, 15), (3, 19), (3, 8), (7, 3), (12, 7))), SILVER, 1.5, bevel=True)  # щиты за спиной
    a.add(both_sides(minus(pg((10, 14), (4.5, 16.5), (4.5, 9), (7.5, 5.5), (10, 8)), box_(0, 11, 32, 12.2))), ICE, 2.2,
          "facet")
    totem(a, ICE, GOLD, SAPPHIRE, arms=False)
    for x1, y1, x2, y2 in ((11, 31, 21, 32), (8, 30, 11, 31), (21, 30, 24, 31), (11, 29, 21, 30)):  # нимб
        a.add(box_(x1, y1, x2, y2), BOLT, 1, "3", glow=True, outline=False)
    gem(a, 16, 11.5, 2.6, SAPPHIRE, 6.6, GOLD)
    spark(a, 27, 28, ICE, True); spark(a, 4, 25, ICE, True); spark(a, 25, 3, GOLD)

# ================================================================ амулеты

def luck_amulet(a):
    chain(a, GOLD)
    a.add(ell(16, 12, 11.8), GOLD, 2, bevel=True)
    a.add(ell(16, 12, 10), SHADOW, 1.5, "1", outline=False)
    for dx, dy in ((-1, 1), (1, 1), (1, -1), (-1, -1)):          # четыре листа-сердца по диагоналям
        px, py = 16 + dx * 4.3, 12 + dy * 4.3
        a.add(union(ell(px + dx * 1.6, py - dy * .6, 2.6), ell(px - dx * .6, py + dy * 1.6, 2.6),
                    pg((16 + dx * .8, 12 + dy * .8), (px + dx * 3, py - dy * 1.6), (px - dx * 1.6, py + dy * 3))),
              EMERALD, 4, "gem")
        a.dots(path([(16, 12), (px + dx, py + dy)], .9), POISON, 3)
    gem(a, 16, 12, 2.2, BOLT, 5.5, GOLD)
    spark(a, 4, 22, BOLT, True); spark(a, 27, 3, EMERALD, True)

def miner_amulet(a):
    chain(a, STEEL)
    a.add(pg((10, 22), (22, 22), (28, 14), (24, 4), (16, 0), (8, 4), (4, 14)), DARKIRON, 2.5, bevel=True)
    a.add(pg((11, 19.5), (21, 19.5), (25, 13.5), (22, 6), (16, 3), (10, 6), (7, 13.5)), STEEL, 3.2, bevel=True)
    a.add(path([(9, 6), (21, 18)], 2), WOOD, 4)                  # кирки крест-накрест
    a.add(path([(23, 6), (11, 18)], 2), WOOD, 4)
    a.add(path([(16.5, 19.5), (21, 19), (23.5, 15)], 2.4, 1.4), SILVER, 4.6)
    a.add(path([(15.5, 19.5), (11, 19), (8.5, 15)], 2.4, 1.4), SILVER, 4.6)
    ball(a, 16, 11, 4.2, LUNAR, 1.5, glow=True)
    spark(a, 3, 24, LUNAR, True); spark(a, 28, 4, BOLT, True)

def traveler_amulet(a):
    chain(a, SILVER)
    a.add(minus(ell(16, 12, 11), ell(16, 12, 8)), SILVER, 3, bevel=True)
    a.add(ell(16, 12, 8), SAPPHIRE, 1.5, outline=False)
    for pts in (((16, 23), (18, 14), (14, 14)), ((16, 1), (18, 10), (14, 10)),
                ((5, 12), (14, 14), (14, 10)), ((27, 12), (18, 14), (18, 10))):  # роза ветров
        a.add(pg(*pts), LUNAR, 4, "facet", glow=True)
    gem(a, 16, 12, 2.4, ICE, 5.4, SILVER)
    a.add(path([(19, 15), (25, 19), (30, 27)], 4.5, 1), BONE, 2, "bevel", bevel=True)  # перо
    a.dots(path([(19, 15), (25, 19), (30, 27)], 0.9), BONE, 1)
    spark(a, 3, 23, ICE, True); spark(a, 29, 6, LUNAR)

def hunter_amulet(a):
    chain(a, LEATHER)
    a.add(both_sides(pg((9, 18), (3, 15), (4, 8), (10, 1), (8, 9), (10, 13))), BONE, 3, bevel=True)  # клыки
    a.add(ell(16, 13, 9), GOLD, 3, bevel=True)
    a.add(ell(16, 13, 7), SHADOW, 2.4, outline=False)
    a.add(ell(16, 13, 6, 4.2), AMBER, 3.6, "gem", glow=True)     # глаз зверя
    a.add(ell(16, 13, 1.2, 4), SHADOW, 4.4, "0", outline=False)
    a.dots(box_(12.6, 14, 14, 15.4), BOLT, 4)
    for x1, y1, x2, y2 in ((15, 22, 17, 25), (15, 1, 17, 4), (25, 12, 28, 14), (4, 12, 7, 14)):  # прицел
        a.add(box_(x1, y1, x2, y2), GOLD, 3.6)
    a.add(pg((13, 6), (19, 6), (16, 0)), EMERALD, 2.5, "facet")
    spark(a, 27, 23, AMBER, True); spark(a, 4, 3, AMBER)

def reflection_amulet(a):
    chain(a, SILVER)
    a.add(pg((16, 24), (27, 18), (25, 7), (16, 0), (7, 7), (5, 18)), SILVER, 3, bevel=True)
    a.add(pg((16, 21), (24, 16.5), (22.5, 8.5), (16, 3.5), (9.5, 8.5), (8, 16.5)), SAPPHIRE, 4, "facet")
    a.add(pg((16, 18), (21, 12), (16, 6), (11, 12)), ICE, 5.5, "facet", glow=True)
    a.dots(path([(10, 14), (15, 20)], 1.4), ICE, 4, glow=True)
    a.dots(path([(18, 6), (22, 11)], 1), ICE, 4)
    for x, y in ((16, 24), (27, 18), (5, 18), (16, 0.8)):
        a.add(ell(x, y, 1.6), LUNAR, 4.5, "gem")
    spark(a, 2, 25, ICE, True); spark(a, 29, 25, LUNAR); spark(a, 28, 4, ICE, True)

# ================================================================ магия

def time_stop_watch(a):
    a.add(box_(14, 26, 18, 30), GOLD, 3)                          # заводная головка
    a.add(minus(ell(16, 29.5, 3.5, 2.6), ell(16, 29.5, 1.8, 1)), GOLD, 2)
    a.add(both_sides(pg((8, 23), (5, 26), (7, 28), (11, 25))), GOLD, 3)
    a.add(ell(16, 14, 13), GOLD, 4, bevel=True)
    a.add(ell(16, 14, 10.6), DARKIRON, 4.6, outline=False)
    a.add(ell(16, 14, 9.4), BONE, 3.6, "3", outline=False)
    for x, y in ((16, 22), (16, 6), (8, 14), (24, 14)):
        a.add(ell(x, y, 1.3), SAPPHIRE, 4.8, "gem", glow=True, outline=False)
    for x, y in ((20, 21), (23, 18), (23, 10), (20, 7), (12, 7), (9, 10), (9, 18), (12, 21)):
        a.dots(box_(x - .5, y - .5, x + .5, y + .5), DARKIRON, 1)
    a.add(path([(16, 14), (16, 20.5)], 1.3), SHADOW, 5, outline=False)
    a.add(path([(16, 14), (21, 11)], 1.6), SHADOW, 5, outline=False)
    gem(a, 16, 14, 1.8, ICE, 6, GOLD)
    spark(a, 3, 28, ICE, True); spark(a, 29, 27, BOLT, True); spark(a, 28, 2, ICE)

def teleport_crystal(a):
    a.add(pg((16, 32), (23, 22), (21, 8), (16, 1), (11, 8), (9, 22)), OXIDE, 4, "facet", bevel=True)
    a.add(pg((16, 28), (20, 21), (18.5, 10), (16, 6), (13.5, 10), (12, 21)), SOUL, 6, "facet", glow=True, bevel=True)
    ball(a, 16, 17, 4.5, EMERALD, 1.8, glow=True)                 # жемчуг Края
    a.dots(ell(16, 17, 1.2, 3), SHADOW, 1)
    for x, y, s in ((5, 24, 2.6), (27, 11, 3), (6, 7, 2), (26, 27, 1.8)):  # осколки на орбите
        a.add(pg((x, y + s * 1.5), (x + s, y), (x, y - s * 1.5), (x - s, y)), LUNAR, 2.5, "facet", glow=True)
    a.add(path([(3, 16), (8, 11), (16, 10), (25, 16), (29, 20)], 0.9), MAGENTA, 0.75, glow=True, outline=False)
    spark(a, 4, 16, MAGENTA, True); spark(a, 28, 3, SOUL, True)

def gravity_sphere(a):
    ball(a, 16, 16, 10.5, VOID, 0.95)
    for i in range(3):                                            # воронка
        pts = []
        for k in range(14):
            ang = i * math.tau / 3 + k * 0.23
            r = 9.6 - k * 0.6
            pts.append((16 + r * math.cos(ang), 16 + r * math.sin(ang)))
        a.dots(path(pts, 1.6, 0.6), MAGENTA if i else VIOLET, 3, glow=True)
    ball(a, 16, 16, 3, SHADOW, 4.5, outline=False)
    ring = lambda x, y: ell(0, 0, 15.5, 5)((x - 16) * .9 + (y - 16) * .44, (y - 16) * .9 - (x - 16) * .44) and \
        not ell(0, 0, 13, 3)((x - 16) * .9 + (y - 16) * .44, (y - 16) * .9 - (x - 16) * .44)
    band(a, lambda x, y: ring(x, y) and (not ell(16, 16, 10.5)(x, y) or y - 16 < (x - 16) * .49), VIOLET)
    for x, y in ((4, 27), (28, 5), (26, 28), (5, 4)):
        a.add(ell(x, y, 1.5), DARKIRON, 3)
    spark(a, 9, 29, MAGENTA, True); spark(a, 23, 2, VIOLET)

def repulsion_sphere(a):
    for k in range(8):                                            # шипы наружу
        ang = k * math.tau / 8
        c, s = math.cos(ang), math.sin(ang)
        tip = 15.8 if k % 2 == 0 else 13.5
        a.add(pg((16 + 8 * c - 2.6 * s, 16 + 8 * s + 2.6 * c), (16 + tip * c, 16 + tip * s),
                 (16 + 8 * c + 2.6 * s, 16 + 8 * s - 2.6 * c)), ICE, 3, "facet", glow=True)
    ball(a, 16, 16, 9, SAPPHIRE, 1.1)
    band(a, minus(ell(16, 16, 11, 3.4), ell(16, 17.2, 9, 2.2)), SILVER)     # обруч
    ball(a, 16, 16, 4, ICE, 2.9, glow=True)
    spark(a, 7, 29, ICE, True); spark(a, 27, 4, ICE, True)

def hourglass(a):
    a.add(pg((8, 27), (24, 27), (24, 25), (18, 17), (18, 15), (24, 7), (24, 5), (8, 5), (8, 7), (14, 15), (14, 17),
             (8, 25)), ICE, 4, bevel=True)
    a.add(pg((10.5, 23), (21.5, 23), (16.6, 17), (15.4, 17)), LUNAR, 5, "facet", glow=True)
    a.add(pg((9.5, 7), (22.5, 7), (16, 12)), LUNAR, 5, "facet", glow=True)
    a.add(box_(15.4, 11, 16.6, 17), LUNAR, 3, "glow", glow=True, outline=False)
    a.dots(path([(10, 25), (13.5, 20)], 1), ICE, 4)
    for y in (27, 1):
        a.add(box_(4, y, 28, y + 4), GOLD, 8, bevel=True)
        a.add(box_(6, y + 1.5, 26, y + 2.5), AMBER, 8.6)
        gem(a, 16, y + 2, 2.2, VIOLET, 10, GOLD)
    for x in (5, 25):
        a.add(box_(x, 5, x + 2, 27), GOLD, 3.5, bevel=True)
        a.add(ell(x + 1, 16, 2), GOLD, 4.5, "gem")
    spark(a, 2, 16, LUNAR, True); spark(a, 30, 22, VIOLET, True)

def deception_mirror(a):
    a.add(path([(16, 1), (16, 10)], 3.4), GOLD, 3.5, "wrap")
    a.add(ell(16, 2.5, 3), GOLD, 4, bevel=True)
    a.add(ell(16, 20, 11, 11.8), GOLD, 4, bevel=True)
    a.add(ell(16, 20, 8.2, 9.2), LUNAR, 3, "facet", outline=False)
    a.dots(both(ell(16, 20, 8.2, 9.2), path([(9, 18), (17, 29)], 2.4)), ICE, 4)
    a.dots(both(ell(16, 20, 8.2, 9.2), path([(15, 12), (23, 22)], 1.2)), ICE, 3)
    a.add(union(ell(18, 20.5, 3.4, 4), pg((14, 12), (16, 16.5), (20.5, 16.5), (23, 13))), VIOLET, 3.5, "2",
          outline=False)                                           # чужое отражение
    for x in (17, 20):
        a.add(box_(x - .5, 20.5, x + .5, 21.6), MAGENTA, 4.4, "glow", glow=True, outline=False)
    a.add(both_sides(pg((7, 27), (2, 31), (4, 24), (2, 20), (6, 20))), GOLD, 2.5, "facet")
    gem(a, 16, 31, 2.2, MAGENTA, 6, GOLD); gem(a, 16, 8.8, 2, EMERALD, 5.6, GOLD)
    spark(a, 27, 5, MAGENTA, True); spark(a, 4, 6, ICE, True)

def soul_lantern(a):
    a.add(minus(ell(16, 28.5, 4.5, 3.5), ell(16, 28.5, 2.5, 1.8)), DARKIRON, 2)
    a.add(pg((7, 22), (13, 27), (19, 27), (25, 22)), DARKIRON, 8, bevel=True)
    a.add(box_(9, 7, 23, 22), SOUL, 6, "1", glow=True, outline=False)      # стекло
    a.add(pg((12, 8), (10.5, 13), (13, 17), (12.5, 20), (15.5, 17.5), (17, 22), (18, 17), (21.5, 18.5), (20.5, 14),
             (22, 11), (19, 8)), SOUL, 7, "2", glow=True, outline=False)    # пламя в три слоя
    a.add(pg((13, 8), (12.5, 12.5), (15, 15), (16.5, 19), (17.5, 14), (20, 13), (19, 8)), SOUL, 7.6, "3",
          glow=True, outline=False)
    a.add(ell(16, 10.5, 2.6, 3), SOUL, 8.2, "4", glow=True, outline=False)
    for x in (14, 17):
        a.add(box_(x, 11, x + 1, 13), DARKIRON, 8.6, "0", outline=False)
    for x in (7, 23):
        a.add(box_(x, 6, x + 2, 23), DARKIRON, 9, bevel=True)
    a.add(box_(6, 3, 26, 7), DARKIRON, 10, bevel=True)
    a.add(box_(8, 1, 12, 3), DARKIRON, 6); a.add(box_(20, 1, 24, 3), DARKIRON, 6)
    gem(a, 16, 5, 2, SOUL, 11.2, STEEL); gem(a, 16, 24, 2, VIOLET, 9.4, STEEL)
    spark(a, 3, 17, SOUL, True); spark(a, 29, 12, SOUL, True); spark(a, 27, 29, SOUL)

def instability_cube(a):
    top = pg((16, 30), (28, 23), (16, 16), (4, 23))
    left = pg((4, 23), (16, 16), (16, 2), (4, 9))
    right = pg((16, 16), (28, 23), (28, 9), (16, 2))
    a.add(top, VIOLET, 9, "facet"); a.add(left, VOID, 9, "facet"); a.add(right, SHADOW, 9, "facet")
    for pts in (((4, 23), (16, 16), (28, 23), (16, 30), (4, 23), (4, 9), (16, 2), (28, 9), (28, 23)), ((16, 16), (16, 2))):
        a.add(path(pts, 1.5), STEEL, 10)
    a.add(pg((16, 27), (21, 23), (16, 19.5), (11, 23)), MAGENTA, 10, "facet", glow=True)
    a.add(union(path([(7, 17), (10, 13), (8.5, 11)], 1.5), path([(10, 13), (13.5, 12), (13, 8)], 1.5)), SOUL, 9.8,
          glow=True, outline=False)
    a.add(union(path([(25, 18), (20, 13), (23, 11)], 1.5), path([(20, 13), (19, 8)], 1.5)), FLAME, 9.8,
          glow=True, outline=False)
    for x, y in ((4, 23), (28, 23), (16, 30), (16, 2), (4, 9), (28, 9), (16, 16)):
        a.add(ell(x, y, 1.6), GOLD, 11, "gem")
    for x, y, r in ((2, 30, MAGENTA), (30, 30, SOUL), (30, 2, FLAME), (2, 2, EMERALD)):
        a.add(box_(x - 1.5, y - 1.5, x + 1.5, y + 1.5), r, 3, "gem", glow=True)

def rebirth_crystal(a):
    for bx, tx, ty, w, d, ramp in ((8, 3.5, 21, 2.4, 4, COPPER), (23.5, 29, 22, 2.4, 4, COPPER),
                                   (19, 22.5, 27, 2.6, 6, AMBER), (12.5, 12, 32, 4, 8, AMBER)):
        shoulder = ty - w * 1.4
        for side, t_ in ((-1, "3"), (1, "1")):                    # две грани призмы
            a.add(pg((bx, 8), (bx + side * w, 8), (tx + side * w, shoulder), (tx, ty)), ramp, d, t_)
        a.add(path([(bx, 9), (tx, ty - 1)], 1), BOLT, d + .8, "3", glow=True, outline=False)   # ребро
        a.add(pg((tx - w, shoulder), (tx, ty), (tx, shoulder - 1)), BOLT, d + .4, "4", glow=True)  # скол
    a.add(pg((2, 8), (30, 8), (26, 3), (18, 1), (8, 2)), WOOD, 10, "grain", bevel=True)
    a.add(path([(3, 6), (10, 8), (17, 6), (24, 8), (29, 6)], 1.8), EMERALD, 10.6)
    gem(a, 16, 4.5, 2.4, EMERALD, 12, GOLD)
    for x, y, r in ((4, 28, 2), (28, 30, 1.6), (30.5, 12, 1.3), (25, 31, 1)):  # сферы опыта
        ball(a, x, y, r, POISON, 1.5, glow=True)
    spark(a, 7, 31, BOLT, True)

def invisibility_rune(a):
    a.add(pg((9, 31), (22, 30), (28, 23), (27, 8), (21, 1), (10, 2), (4, 9), (5, 24)), DARKIRON, 5, bevel=True)
    a.add(pg((10.5, 28), (21, 27.5), (25, 22), (24.5, 9.5), (20, 4.5), (11.5, 5), (7.5, 10.5), (8, 22.5)), STEEL, 5.6,
          "bevel", bevel=True)
    a.add(minus(ell(16, 17, 8, 4.6), ell(16, 17, 6, 2.8)), VIOLET, 6.4, "4", glow=True, outline=False)  # глаз
    ball(a, 16, 17, 2.6, MAGENTA, 3, glow=True, outline=False)
    a.add(path([(9, 8), (23, 26)], 1.8), MAGENTA, 6.8, "3", glow=True, outline=False)           # перечёркнут
    for pts in (((12, 26), (16, 24), (20, 26)), ((12, 9), (16, 7)), ((17, 10), (20, 8), (20, 12))):
        a.add(path(pts, 1.2), SOUL, 6.2, "3", glow=True, outline=False)
    for x, y in ((3, 30), (29, 27), (29, 4), (2, 3)):
        a.add(ell(x, y, 1.6), VOID, 2.5, "gem")
    spark(a, 2, 17, MAGENTA, True); spark(a, 30, 16, VIOLET, True)

# ================================================================

ITEMS = [second_chance_totem, speed_totem, vampire_totem, thunder_totem, immortal_totem, luck_amulet, miner_amulet,
         traveler_amulet, hunter_amulet, reflection_amulet, time_stop_watch, teleport_crystal, gravity_sphere,
         repulsion_sphere, hourglass, deception_mirror, soul_lantern, instability_cube, rebirth_crystal,
         invisibility_rune]

def main():
    for fn in ITEMS:
        art = Art(fn.__name__)
        fn(art)
        model(fn.__name__, art, GENERATED)
        item(fn.__name__, ref(fn.__name__))

if __name__ == "__main__":
    main()
