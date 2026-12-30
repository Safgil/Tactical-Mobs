#!/usr/bin/env python3
"""Объёмные модели инструментов и оружия №1–30. Нужен Pillow. Запуск: python3 tools/gen_weapons3d.py"""
from items3d import *

def P(x, y):
    """Точка сетки (x вправо, y вверх) в координаты u,v."""
    return ((x + y) / S2, (y - x) / S2)

def line(a, pts, ramp, depth, w0, w1=None, style="bevel", **kw):
    a.add(stroke(pts, w0, w1), ramp, depth, style, **kw)

def shaft(a, u1, wood=WOOD, metal=GOLD, grip=LEATHER, knob=None, u0=3):
    """Древко с обмоткой, кольцами и навершием."""
    line(a, [(u0, 0), (u1, 0)], wood, 1.5, 2.7, style="grain")
    line(a, [(u0 + 3, 0), (u0 + 11, 0)], grip, 2, 3.1, style="wrap")
    for u in (u0 + 2.4, u0 + 11.8):
        line(a, [(u, -1.7), (u, 1.7)], metal, 2.5, 1.5)
    if knob:
        a.gem(u0 + 0.5, 0, 2.3, knob, 2.8, frame=metal)
    else:
        a.add(disc(u0 + 0.3, 0, 2), metal, 2.5)

def hilt(a, grip, metal, guard, u0=4.5, u1=13.5, gem=None, gemr=2.1, knob=None):
    """Рукоять меча: обмотка, крестовина заданной формы, камни."""
    line(a, [(u0, 0), (u1, 0)], grip, 1.8, 3, style="wrap")
    if knob:
        a.gem(u0 - 0.8, 0, 2, knob, 2.8, frame=metal)
    else:
        a.add(disc(u0 - 0.5, 0, 2.2), metal, 2.6)
    a.add(guard, metal, 2.6)
    if gem:
        a.gem(u1 + 1, 0, gemr, gem, 3.6)

def pick(a, ramp, depth=2.2, style="bevel", top=36.5, wc=6.4, wt=1.6, k=0.037, vmax=17):
    """Изогнутая голова кирки или косы."""
    vs = [-vmax + i for i in range(2 * vmax + 1)]
    w = lambda v: wc + (wt - wc) * abs(v) / vmax
    a.add(poly(*[(top - k * v * v + w(v) / 2, v) for v in vs],
               *[(top - k * v * v - w(v) / 2, v) for v in reversed(vs)]), ramp, depth, style, bevel=True)
    return lambda v: top - k * v * v  # средняя линия головы

def seam(a, mid, ramp, vmax=13, step=1, w=0.9, glow=True):
    a.dots(stroke([(mid(v), v) for v in range(-vmax, vmax + 1, step)], w), ramp, 3, glow=glow)

# ================================================================ кирки и инструменты

def crystal_pickaxe(a):
    shaft(a, 33, SILVER, SILVER, VIOLET)
    mid = pick(a, LUNAR, style="facet")
    for v, h in ((-10, 4.5), (-4, 6.5), (5, 6), (11, 4)):  # кристаллы на спинке
        a.add(sym_at(mid(v) + 1, v, 2.2, h), LUNAR, 1.6, "facet", glow=True)
    seam(a, mid, ICE, 11)
    a.gem(36, 0, 2.6, VIOLET, 3.8, frame=SILVER)
    a.spark(4, 9, LUNAR, True); a.spark(24, 14, ICE)

def sym_at(u, v, w, h):
    """Шип-кристалл, растущий вверх по u из точки (u, v)."""
    return poly((u, v - w / 2 - 0.5), (u + h * 0.65, v - w / 2), (u + h, v + (1 if v > 0 else -1) * 0.6),
                (u + h * 0.6, v + w / 2), (u, v + w / 2 + 0.5))

def abyss_pickaxe(a):
    shaft(a, 33, SHADOW, VIOLET, VOID, knob=MAGENTA)
    mid = pick(a, VOID, 2.6, wc=7, wt=2)
    for v in (-12, -6, 6, 12):
        a.add(sym_at(mid(v) + 1.5, v, 2.4, 4.5), VOID, 1.4)
    for pts in ([(33, -13), (34, -10), (32.6, -7), (35, -4)], [(35, 4), (33, 7), (34.5, 10), (31.5, 13)]):
        a.dots(stroke(pts, 1.1), MAGENTA, 3, glow=True)
    a.gem(36, 0, 3.2, MAGENTA, 4.2, frame=SHADOW)
    a.dots(stroke([(34.5, 0), (37.5, 0)], 0.9), VOID, 0)  # зрачок
    a.spark(5, 8, MAGENTA, True); a.spark(28, 17, MAGENTA)

def golden_luck_pickaxe(a):
    shaft(a, 33, WOOD, GOLD, EMERALD, knob=AMBER)
    mid = pick(a, GOLD, 2.4, wc=6.8, wt=2)
    seam(a, mid, AMBER, 14, w=1.1, glow=False)
    for v in (-10, 10):
        a.gem(mid(v), v, 1.8, AMBER, 3.4)
    for du, dv in ((1.9, 0), (-1.9, 0), (0, 1.9), (0, -1.9)):  # четырёхлистник
        a.add(disc(36 + du, dv, 1.9), EMERALD, 3.6, "gem")
    a.gem(36, 0, 1.2, BOLT, 4.2)
    a.spark(5, 10, GOLD, True); a.spark(26, 15, BOLT, True); a.spark(16, 4, BOLT)

def emerald_pickaxe(a):
    shaft(a, 33, WOOD, GOLD, LEATHER, knob=EMERALD)
    line(a, curve((10, -3), (17, 5), (22, -1)), POISON, 2.6, 1.4)  # лоза
    for u, v in ((14, 3.4), (21, -3), (27, 2.6)):
        a.add(diamond(u, v, 1.9), POISON, 1.2, "gem")
    mid = pick(a, EMERALD, style="facet", wc=6.6)
    for v in (-14, 14):
        line(a, [(mid(v) - 1.6, v), (mid(v) + 1.8, v)], GOLD, 3, 1.8)
    a.add(diamond(36, 0, 5.2), GOLD, 3)
    a.gem(36, 0, 3.6, EMERALD, 4.2)
    a.spark(25, 15, EMERALD, True)

def storm_pickaxe(a):
    shaft(a, 33, STEEL, SILVER, STORM, knob=BOLT)
    mid = pick(a, STORM, 2.4, wc=6.6, wt=2)
    for s in (1, -1):
        a.dots(stroke([(mid(s * 2), s * 2), (mid(s * 5) + 1.8, s * 5), (mid(s * 8) - 1.4, s * 8),
                       (mid(s * 11) + 0.8, s * 11), (mid(s * 15), s * 15)], 1.2), BOLT, 3, glow=True)
    a.add(sym((37, 2), (40, 2.6), (44.5, 0)), STORM, 1.8, "facet", glow=True)
    a.gem(36, 0, 2.8, BOLT, 4, frame=STEEL)
    a.spark(3, 11, BOLT, True); a.spark(12, 3, STORM); a.spark(27, 16, BOLT, True)

def ice_pickaxe(a):
    shaft(a, 33, SILVER, SILVER, SAPPHIRE, knob=SAPPHIRE)
    mid = pick(a, ICE, style="facet", wc=6.2, wt=1.4)
    for v, h in ((-13, 4), (-8, 6), (-4, 4), (5, 4.5), (9, 6.5), (13, 3.5)):  # сосульки
        u = mid(v) - 0.5
        a.add(poly((u, v - 1.5), (u - h - 1, v), (u, v + 1.5)), ICE, 1.2, "blade", glow=True)
    for v, h in ((-7, 3.5), (7, 3.5)):
        a.add(sym_at(mid(v) + 2, v, 2.4, h), ICE, 1.6, "facet")
    a.gem(36, 0, 2.6, SAPPHIRE, 4, frame=SILVER)
    for d in ((3.8, 0), (0, 3.8), (-3.8, 0), (0, -3.8)):
        a.dots(diamond(36 + d[0], d[1], 1), ICE, 4, glow=True)
    a.spark(4, 8, ICE, True); a.spark(22, 17, ICE)

def destroyer_pickaxe(a):
    shaft(a, 32, SHADOW, DARKIRON, CRIMSON, knob=RUBY)
    mid = pick(a, DARKIRON, 3.6, top=35.5, wc=9, wt=3, k=0.033)
    for v in (-13, -7, 7, 13):
        a.add(sym_at(mid(v) + 2.5, v, 3, 4.5), RUBY, 2, "facet", glow=True)
    seam(a, mid, FLAME, 14, step=2, w=1)
    for v in (-15, 15):
        line(a, [(mid(v) - 2.4, v), (mid(v) + 2.4, v)], STEEL, 4.2, 2)
    a.add(sym((30, 3), (33, 6), (38, 5), (44, 1.5)), DARKIRON, 4.6)
    a.gem(36, 0, 3.2, RUBY, 5.6, frame=STEEL)
    a.spark(27, 16, FLAME, True)

def rune_pickaxe(a):
    shaft(a, 33, WOOD, STEEL, LEATHER)
    mid = pick(a, STEEL, 2.8, wc=7.4, wt=2.4)
    for v in (-12, -8, -4.5, 4.5, 8, 12):  # руны
        u = mid(v)
        a.dots(union(stroke([(u - 1.4, v), (u + 1.4, v)], 0.9), disc(u + (0.9 if int(v) % 2 else -0.9), v + 1.1, 0.7)),
               SOUL, 3, glow=True)
    line(a, [(30, -3.5), (33, 3.5)], LEATHER, 3.8, 1.8, style="wrap")
    line(a, [(30, 3.5), (33, -3.5)], LEATHER, 3.8, 1.8, style="wrap")
    a.gem(37, 0, 2.5, AMBER, 4.2, frame=STEEL)
    a.spark(4, 9, SOUL, True); a.spark(25, 16, SOUL)

def lumber_axe(a):
    shaft(a, 37, WOOD, GOLD, LEATHER, knob=AMBER)
    a.add(poly((23, 1), (20, 7), (17, 13), (21, 17.5), (28, 16), (34, 11), (37, 5), (33, 1)), SILVER, 2.2, bevel=True)
    a.dots(stroke([(18.5, 13), (21.5, 16), (28, 14.6), (33.5, 10), (35.5, 5.5)], 1.4), SILVER, 4)
    a.add(poly((25, -1), (26, -5), (32, -6), (34, -1)), STEEL, 2.6)
    line(a, [(23.5, 0), (33.5, 0)], GOLD, 3.4, 4)
    a.gem(28.5, 0, 2.4, AMBER, 4.6)
    a.dots(stroke([(24, 6), (27, 10), (27, 13)], 1), AMBER, 2)
    for u, v in ((15, -4), (19, -5.5), (37, -2.5)):
        a.add(diamond(u, v, 2), POISON, 1, "gem")
    a.spark(3, 6, AMBER, True)

def earthquake_shovel(a):
    shaft(a, 30, WOOD, COPPER, LEATHER, knob=BOLT)
    a.add(sym((28, 2), (30, 7.5), (38, 7), (42, 4), (44.8, 0)), DARKIRON, 2.2, bevel=True)
    a.dots(stroke([(30, 6.6), (38, 6), (44, 0.4), (38, -6), (30, -6.6)], 1.2), STEEL, 3)
    a.dots(union(stroke([(30, 0), (34, 0.8), (37, -1.2), (40, 0.6), (43, 0)], 1.3),
                 stroke([(34, 0.8), (36, 4)], 0.9), stroke([(37, -1.2), (39, -4)], 0.9)), FLAME, 3, glow=True)
    line(a, [(28, -4), (28, 4)], COPPER, 3.4, 2.6)
    a.gem(28.5, 0, 2.2, RUBY, 4.4)
    for x, y in ((14, 27), (29, 14), (19, 30)):  # летящие камни
        u, v = P(x, y)
        a.add(diamond(u, v, 1.8), COPPER, 2, "gem")
    a.spark(24, 30, BOLT)

# ================================================================ мечи

def inferno_blade(a):
    edge = [(14, 2.6), (18, 4.6), (22, 2.8), (26, 4.8), (30, 2.8), (34, 4.4), (38, 2.4), (41, 2.8), (45, 0)]
    a.add(sym(*edge), FLAME, 1.4, "blade", glow=True, bevel=True)
    a.dots(stroke([(15, 0), (19, 1), (24, -1), (29, 1), (34, -0.8), (40, 0)], 1.3), RUBY, 2)
    hilt(a, LEATHER, GOLD, sym((11, 2), (10.5, 7.5), (13, 8.5), (19, 6.5), (15.5, 5), (16, 2.5)), gem=RUBY, knob=RUBY)
    for x, y in ((17, 27), (27, 17), (21, 30), (30, 23)):
        a.spark(x, 31 - y, FLAME, x > 20 and y > 25)

def ice_blade(a):
    a.add(sym((14, 3.6), (22, 3.2), (24, 5.8), (27, 3.4), (34, 3.6), (38, 3), (45, 0)), ICE, 1.6, "blade", bevel=True)
    a.add(poly((17, 2), (20, 7.5), (24, 2)), ICE, 1, "facet", glow=True)
    a.add(poly((27, -2), (32, -6.5), (33, -2)), ICE, 1, "facet", glow=True)
    a.dots(stroke([(15, 0), (38, 0)], 1), SAPPHIRE, 3, glow=True)
    hilt(a, SAPPHIRE, SILVER, union(stroke([(13.5, -7.5), (13.5, 7.5)], 2.4),
                                    stroke([(10, -5), (17, 5)], 1.6), stroke([(10, 5), (17, -5)], 1.6)),
         gem=SAPPHIRE, gemr=2.4, knob=ICE)
    for x, y in ((11, 24), (25, 13), (30, 26)):
        a.spark(x, 31 - y, ICE, True)

def void_sword(a):
    a.add(sym((14, 3), (18, 5), (30, 4.2), (35, 5.4), (39, 3), (45, 0)), VOID, 2, "blade", bevel=True)
    for key in list(a.px):
        x, y = key[0] + 0.5, N - key[1] - 0.5
        if 20 < (x + y) / S2 < 34 and abs(y - x) / S2 < 1.2:
            del a.px[key]  # сквозной разлом в клинке
    a.gem(24.5, 0, 1.1, MAGENTA, 1.6); a.gem(30, 0, 1.1, MAGENTA, 1.6)
    a.dots(stroke([(17, 4.3), (30, 3.6), (35, 4.6), (44, 0.4)], 1), MAGENTA, 3, glow=True)
    hilt(a, VOID, VIOLET, sym((12, 2), (11, 6), (14, 9), (20, 8), (16, 6.5), (15.5, 2.5)), gem=MAGENTA, knob=MAGENTA)
    a.spark(10, 9, MAGENTA, True); a.spark(27, 17, MAGENTA)

def storm_katana(a):
    spine = curve((13, -0.5), (30, -2.5), (44, 3.5))
    line(a, spine, SILVER, 1.2, 4.6, 2.2, style="blade", bevel=True)
    a.dots(stroke([(u, v + 1.3) for u, v in spine], 0.9, 0.6), STORM, 3, glow=True)
    line(a, [(3, -0.5), (13, -0.5)], STORM, 1.9, 3.2, style="wrap")
    for u in (6, 9):
        a.dots(diamond(u, -0.5, 1), SILVER, 4)
    a.add(disc(3.2, -0.5, 2), GOLD, 2.6)
    a.add(disc(14, -0.5, 4.2), GOLD, 2.6)
    a.gem(14, -0.5, 1.8, STORM, 3.4)
    for x, y, big in ((13, 22, True), (15, 25, False), (23, 31, False), (26, 19, True), (24, 17, False)):
        a.spark(x, 31 - y, BOLT, big)

def blood_blade(a):
    a.add(sym((14, 3.8), (19, 3.4), (20, 5.6), (23, 3.6), (25, 5.8), (28, 3.8), (30, 5.8), (33, 4), (37, 5), (45, 0)),
          CRIMSON, 1.6, "blade", bevel=True)
    a.dots(stroke([(16, 0), (37, 0)], 1.2), RUBY, 3, glow=True)
    hilt(a, SHADOW, BONE, sym((12, 2), (9, 6), (11, 8), (16, 7), (19, 9), (17, 5), (15.5, 2.5)), gem=RUBY, gemr=2.4)
    for x, y in ((24, 17), (20, 12)):  # капли
        u, v = P(x, y)
        a.add(union(disc(u, v, 1.3), stroke([(u, v), P(x, y + 3)], 0.9)), RUBY, 1.2, "gem", glow=True)

def emerald_sword(a):
    a.add(sym((14, 2.2), (20, 2.6), (28, 4.8), (35, 4.4), (45, 0)), EMERALD, 1.6, "blade", bevel=True)
    a.dots(stroke([(16, 0), (40, 0)], 0.9), GOLD, 3)
    a.dots(diamond(29, 0, 1.6), EMERALD, 4, glow=True)
    hilt(a, LEATHER, GOLD, sym((12, 2), (11, 7.5), (14, 9), (17, 7), (15, 4), (18, 2)), gem=EMERALD, gemr=2.6,
         knob=EMERALD)
    a.spark(20, 6, EMERALD, True); a.spark(29, 12, EMERALD)

def colossus_sword(a):
    a.add(sym((15, 5.6), (19, 6), (37, 6), (40, 4.6), (45, 0)), STEEL, 2.6, "blade", bevel=True)
    a.dots(stroke([(17, 0), (38, 0)], 3), DARKIRON, 2)
    for u in (21, 27, 33):
        a.gem(u, 0, 1.4, RUBY if u != 27 else STORM, 3.4)
    a.dots(union(disc(18, 3.8, .8), disc(18, -3.8, .8), disc(36, 3.8, .8), disc(36, -3.8, .8)), GOLD, 4)
    hilt(a, LEATHER, DARKIRON, sym((11, 2), (11, 9), (14, 10.5), (17, 9), (16, 3)), u0=4, gem=BOLT, knob=RUBY)
    a.dots(stroke([(13.5, -8.5), (13.5, 8.5)], 1.2), GOLD, 3)

def soul_reaver(a):
    a.add(sym((15, 3), (18, 4), (32, 3.4), (36, 6), (38, 3), (45, 0)), STEEL, 1.6, "blade", bevel=True)
    for u in (20, 24.5, 29, 33.5):  # руны
        a.dots(union(stroke([(u, -1.2), (u + 1.6, 1.2)], 0.9), disc(u + 1.8, -1, .6)), SOUL, 3, glow=True)
    hilt(a, SHADOW, DARKIRON, sym((12, 2), (10, 8), (12, 9), (16, 6)), knob=SOUL)
    a.add(disc(15, 0, 3.4), BONE, 3.6)  # череп
    for v in (1.4, -1.4):
        a.dots(disc(15.4, v, 0.9), SOUL, 3, glow=True)
    a.dots(disc(12.9, 0, 0.7), DARKIRON, 0)
    for x, y in ((12, 24), (26, 14), (19, 29)):  # души
        u, v = P(x, y)
        a.add(union(disc(u, v, 1.4), stroke([(u, v), P(x - 3, y - 2)], 1)), SOUL, 1, "glow", glow=True, outline=False)

def shadow_daggers(a):
    for flip in (False, True):
        d = Art(f"dagger{flip}")
        d.add(sym((17, 2.6), (24, 4.4), (31, 3), (40, 0)), VOID, 1.6, "blade", bevel=True)
        d.dots(stroke([(18, 0), (35, 0)], 0.9), MAGENTA, 3, glow=True)
        line(d, [(7, 0), (15, 0)], SHADOW, 1.8, 2.8, style="wrap")
        d.add(sym((14.5, 1.5), (13, 6), (16, 5), (18, 2.5)), VIOLET, 2.6)
        d.gem(16, 0, 1.5, MAGENTA, 3.4)
        d.add(disc(6.5, 0, 1.9), VIOLET, 2.4)
        for (c, r), p in d.px.items():  # второй кинжал отражён и лежит чуть глубже
            a.px[(N - 1 - c, r) if flip else (c, r)] = dict(p, depth=p["depth"] - (0.25 if not flip else 0))
    a.spark(15, 3, MAGENTA, True); a.spark(16, 29, MAGENTA)

def dragon_blade(a):
    a.add(poly((14, 3), (20, 4), (27, 5.5), (33, 7.5), (37, 5), (45, 1.5), (40, -2.5), (35, -3), (33, -6), (30, -3.5),
               (27, -5.5), (24, -3.5), (20, -5.5), (18, -3), (14, -3)), CRIMSON, 2, "scale", bevel=True)
    a.dots(stroke([(16, 3.2), (27, 4.6), (33, 6.4), (37, 4.2), (44, 1.4)], 1.3), GOLD, 3)
    a.dots(stroke([(16, 0), (30, 0.6), (40, 1)], 1.2), FLAME, 3, glow=True)
    hilt(a, SHADOW, GOLD, sym((12, 2), (8, 6), (7, 11), (11, 9.5), (13, 11), (15, 8), (18, 9), (17, 4), (16, 2)),
         u0=4, knob=RUBY)
    a.gem(14.5, 0, 2.6, BOLT, 4)
    a.dots(stroke([(12.8, 0), (16.2, 0)], 0.8), SHADOW, 0)  # змеиный зрачок
    a.spark(24, 3, FLAME, True); a.spark(30, 12, FLAME)

# ================================================================ прочее оружие

def titan_hammer(a):
    shaft(a, 26, WOOD, GOLD, LEATHER, knob=BOLT)
    a.add(poly((22, -10), (24.5, -12.5), (34, -11.5), (36.5, -8), (36.5, 8), (34, 11.5), (24.5, 12.5), (22, 10)),
          STEEL, 6.5, bevel=True)
    for v in (-8, 8):
        a.dots(stroke([(22.5, v), (36, v)], 2.6), GOLD, 3, depth=7)
        a.dots(union(disc(24.5, v, .7), disc(34, v, .7)), GOLD, 1, depth=7.4)
    a.add(diamond(29.5, 0, 5), GOLD, 7.4)
    a.gem(29.5, 0, 3.2, STORM, 8.4)
    a.gem(29.5, -11, 1.5, RUBY, 7.2); a.gem(29.5, 11, 1.5, RUBY, 7.2)
    line(a, [(37, 0), (40.5, 0)], GOLD, 3, 2)
    a.add(diamond(42, 0, 2), GOLD, 2.4)

def berserker_axe(a):
    shaft(a, 38, SHADOW, DARKIRON, CRIMSON, knob=RUBY)
    for s_ in (1, -1):
        blade = [(29, 2), (24, 6), (19, 11), (21, 15), (27, 14.5), (32.5, 11.5), (36, 7), (33, 2)]
        a.add(poly(*[(u, s_ * v) for u, v in blade]), DARKIRON, 2, bevel=True)
        a.dots(stroke([(u, s_ * v) for u, v in ((20, 11.5), (21.6, 14), (27, 13.4), (32, 10.8), (35, 7))], 1.7),
               RUBY, 3, glow=True)
        a.dots(stroke([(26, s_ * 5), (28, s_ * 9), (31, s_ * 8)], 1), CRIMSON, 3)
    a.add(sym((38, 2), (44.5, 0)), STEEL, 1.6)
    a.add(disc(30, 0, 3.8), BONE, 4)
    for v in (1.6, -1.6):
        a.dots(disc(30.6, v, 1), RUBY, 3, glow=True)
    a.dots(stroke([(27.5, -1.6), (27.5, 1.6)], 0.8), BONE, 0)

def thunder_hammer(a):
    shaft(a, 26, DARKIRON, COPPER, STORM, knob=STORM)
    a.add(poly((23, -9.5), (25, -11.5), (34, -10.5), (36, -7.5), (36, 7.5), (34, 10.5), (25, 11.5), (23, 9.5)),
          COPPER, 5.5, bevel=True)
    for v in (-9, 9):
        a.dots(stroke([(23.5, v), (35.5, v)], 3.4), OXIDE, 3, depth=6.2)
    a.dots(stroke([(34, -7), (30, -2), (31, 1), (25, 6)], 2), BOLT, 3, depth=6, glow=True)
    a.gem(29.5, 0, 2.4, STORM, 7.2, frame=COPPER)
    for v in (-5, 0, 5):
        end = 41 if v else 43.5
        line(a, [(35.5, v), (end - 1.5, v)], COPPER, 1.5, 1.6)
        a.add(diamond(end - .5, v, 1.6), STORM, 2.2, "glow", glow=True, outline=False)
    for x, y, big in ((8, 24, True), (29, 12, True), (12, 27, False), (27, 9, False)):
        a.spark(x, 31 - y, BOLT, big)

def reaper_scythe(a):
    line(a, curve((3, -2), (20, 2.5), (35, -3)), SHADOW, 1.5, 2.8, style="grain")
    for u, v in ((10, -0.2), (19, 0)):
        line(a, [(u, v - 1.8), (u + 1, v + 1.8)], LEATHER, 2.2, 2, style="wrap")
    a.add(poly((37, -4), (41, 1), (37, 8), (31, 13.5), (19, 18), (23, 12), (27, 8), (29.5, 2), (31, -4)),
          VIOLET, 1.8, bevel=True)
    a.dots(stroke([(36, 0), (33, 7), (27.5, 12), (21, 16.5)], 2.4), VOID, 2)
    a.dots(stroke([(31, 1), (29, 7), (24.5, 12), (20.5, 16.8)], 1.1), MAGENTA, 3, glow=True)
    a.add(sym_at(35, -5, 3, 5.5), BONE, 1.6)
    a.add(disc(34, -1, 3.6), BONE, 3.6)
    a.gem(34, -1, 1.8, AMBER, 4.6)
    a.add(disc(3.5, -2, 1.8), BONE, 2.6)
    a.spark(12, 5, MAGENTA, True); a.spark(6, 12, SOUL)

def hunter_spear(a):
    line(a, [(2, 0), (32, 0)], WOOD, 1.4, 2.4, style="grain")
    for u in (12, 17):
        line(a, [(u, 0), (u + 3, 0)], LEATHER, 1.9, 2.8, style="wrap")
    a.add(sym((31, 2), (34, 5.5), (38, 4), (45, 0)), SILVER, 1.6, "blade", bevel=True)
    a.dots(stroke([(33, 0), (41, 0)], 1), LUNAR, 3, glow=True)
    a.add(sym((28, 1.5), (30, 4), (32.5, 4.5), (31.5, 2)), GOLD, 2.4)
    a.gem(30.5, 0, 1.9, AMBER, 3.4)
    for end, ramp in (((22, 9), RUBY), ((19, 7), BONE), ((21, -8), EMERALD)):  # перья
        line(a, curve((29, 0), (27, end[1] * 0.3), end), ramp, 0.8, 1.2, 3)
    a.add(diamond(2.5, 0, 2), SILVER, 2)

def wanderer_boomerang(a):
    pts = curve(P(5, 4), P(1, 33), P(29, 28), 24)
    line(a, pts, COPPER, 2, 7.4, style="grain", bevel=True)
    a.dots(stroke(pts[2:-2], 1.2), AMBER, 3)
    for i in (5, 8, 16, 19):
        u, v = pts[i]
        a.dots(disc(u, v, 2.6), WOOD, 1)
        a.dots(disc(u, v, 0.9), BOLT, 3)
    for i in (0, -1):
        u, v = pts[i]
        a.dots(disc(u, v, 2.6), GOLD, 3, depth=2.6)
    u, v = pts[12]
    a.gem(u, v, 2.6, SOUL, 4, frame=GOLD)
    a.spark(24, 22, AMBER, True); a.spark(19, 17, AMBER)

def K(a_, b):
    """Арбалет смотрит вверх влево: a — вдоль ложа, b — поперёк."""
    return (22.63 + b, a_ - 22.63)

def destroyer_crossbow(a, pull=0, charged=False):
    line(a, [K(3, 0), K(33, 0)], WOOD, 2.6, 4.2, style="grain")
    line(a, [K(3, 0), K(10, -3.5)], WOOD, 2.6, 3.4, style="grain")
    line(a, [K(8, 0), K(14, 0)], LEATHER, 3.2, 4.6, style="wrap")
    line(a, [K(15, -2.5), K(12, -5), K(17, -5)], DARKIRON, 1.6, 1.4)  # спуск
    tip = 25 - pull * 0.35
    nock = 25 - pull
    for s in (1, -1):
        string = [K(tip, s * 15), K(nock, 0)]
        line(a, string, BONE, 0.6, 1.1, outline=False)
        line(a, curve(K(32, 0), K(35 - pull * 0.2, s * 11), K(tip, s * 15.5)), DARKIRON, 2.2, 4.2, 2.2)
        a.dots(stroke(curve(K(32.6, s * 2), K(35.6 - pull * 0.2, s * 10), K(tip + 1.5, s * 14.5)), 1), FLAME, 3)
        a.add(diamond(*K(tip, s * 15.5), 1.9), RUBY, 2.8, "gem", glow=True)
    if charged:
        line(a, [K(nock, 0), K(39, 0)], STEEL, 3.6, 1.8)
        a.add(poly(K(37, -3), K(44, 0), K(37, 3)), RUBY, 3.6, "facet", glow=True)
        for s in (1, -1):
            a.add(poly(K(nock, 0), K(nock - 2, s * 3), K(nock + 3, 0)), STORM, 2.4)
    a.gem(*K(30, 0), 2.4, BOLT, 4.4, frame=STEEL)
    a.add(disc(*K(3, 0), 1.8), GOLD, 3)

def ghost_bow(a, pull=0):
    top = 24 - pull * 0.5
    limbs = curve((6 + pull * 0.3, -4), (22.5, top), (39 - pull * 0.3, -4), 24)
    nock = (22.5, -4 - pull)
    for end in (limbs[0], limbs[-1]):
        line(a, [end, nock], SOUL, 0.5, 1, outline=False, glow=True)
    line(a, limbs, GHOST, 1.8, 3.4, bevel=True)
    a.dots(stroke(limbs[2:-2], 0.9), LUNAR, 2, glow=True)
    for i in (0, -1):
        u, v = limbs[i]
        a.add(diamond(u, v, 2.2), LUNAR, 2.4, "gem", glow=True)
    for i, s in ((6, -1), (18, 1)):  # призрачные крылышки
        u, v = limbs[i]
        a.add(poly((u - 3, v), (u + s * 3, v + 8), (u + s * 0.5, v + 4), (u + 3, v + 1)), SOUL, 1, "facet", glow=True)
    grip = limbs[12]
    line(a, [(grip[0] - 3.5, grip[1]), (grip[0] + 3.5, grip[1])], VIOLET, 3, 3.6, style="wrap")
    a.gem(grip[0], grip[1], 1.8, SOUL, 4)
    if pull:
        line(a, [nock, (22.5, nock[1] + 24)], GOLD, 4.2, 1.5, outline=False)
        a.add(poly((19.5, nock[1] + 22), (22.5, nock[1] + 29), (25.5, nock[1] + 22)), SOUL, 4.2, "facet", glow=True)
        for s in (1, -1):
            a.add(poly((22.5, nock[1] + 1), (22.5 + s * 3, nock[1] - 1.5), (22.5, nock[1] + 5)), GHOST, 1, "gem")
    else:
        a.spark(5, 7, SOUL, True); a.spark(22, 20, LUNAR)

def poison_dagger(a):
    a.add(poly((17, 3), (25, 5.5), (32, 4.5), (38, 1.5), (42, -5), (35, -1.5), (28, -2), (26, -4), (24, -2), (17, -3)),
          POISON, 1.6, "blade", bevel=True)
    a.dots(stroke([(19, 0), (27, 1.6), (34, 1.2), (40, -2.4)], 1), EMERALD, 1, glow=True)
    hilt(a, SHADOW, DARKIRON, sym((15, 2), (12, 7), (14, 7.5), (18, 4), (19, 2)), u0=7, u1=15)
    a.gem(16.5, 0, 2.4, RUBY, 3.8)  # паучий глаз
    for u, v in ((16.5, 4), (16.5, -4), (13.5, 3.5), (13.5, -3.5)):
        a.dots(disc(u, v, 0.7), RUBY, 3, glow=True)
    for x, y in ((27, 19), (23, 16), (28, 14)):
        u, v = P(x, y)
        a.add(disc(u, v, 1.2 if y > 15 else 0.8), POISON, 1, "gem", glow=True)

def wind_staff(a):
    line(a, [(3, 0), (29, 0)], BONE, 1.6, 2.6, style="grain")
    line(a, curve((8, -1.6), (15, 3), (19, -1)), SILVER, 2.2, 1.2)
    line(a, [(12, 0), (17, 0)], SOUL, 2.1, 3, style="wrap")
    a.add(diamond(3, 0, 2.3), SILVER, 2.4)
    for s in (1, -1):  # вихревые дуги вокруг сферы
        line(a, curve((27, 0), (30, s * 12), (40, s * 7)), SILVER, 2.2, 3.4, 1.4)
        line(a, curve((40, s * 7), (44.5, s * 3.5), (41, s * 1)), SOUL, 1.4, 1.6, 0.9, glow=True)
    for r, d in ((4.6, 2.2), (3.6, 3.8), (2.2, 5)):  # шар ступеньками
        a.add(disc(35, 0, r), SOUL, d, "gem", glow=True, outline=r > 4)
    a.dots(stroke(curve((33, 1), (36, 4), (37.5, -0.5)), 0.9), SOUL, 4)
    a.gem(29, 0, 1.7, LUNAR, 3.4)
    for end, ramp in (((19, 8), ICE), ((22, -8), BONE)):
        line(a, curve((28, 0), (26, end[1] * 0.3), end), ramp, 0.8, 1.2, 3)
    for x, y in ((14, 27), (27, 13), (30, 29)):
        a.spark(x, 31 - y, ICE, True)

# ================================================================

SIMPLE = [crystal_pickaxe, abyss_pickaxe, golden_luck_pickaxe, emerald_pickaxe, storm_pickaxe, ice_pickaxe,
          destroyer_pickaxe, rune_pickaxe, lumber_axe, earthquake_shovel, inferno_blade, ice_blade, void_sword,
          storm_katana, blood_blade, emerald_sword, colossus_sword, soul_reaver, shadow_daggers, dragon_blade,
          titan_hammer, berserker_axe, thunder_hammer, reaper_scythe, hunter_spear, wanderer_boomerang,
          destroyer_crossbow, ghost_bow, poison_dagger, wind_staff]
IDS = {"ice_blade": "frost_blade"}  # в моде клинок называется иначе

def build(cid, fn, hand=HANDHELD, **kw):
    art = Art(cid)
    fn(art, **kw)
    model(cid, art, hand)

def using(idle, pulling):
    return {"type": "minecraft:condition", "property": "minecraft:using_item", "on_false": idle, "on_true": pulling}

def stages(cid, prop, thresholds, **extra):
    return {"type": "minecraft:range_dispatch", "property": prop, **extra, "fallback": ref(f"{cid}_pulling_0"),
            "entries": [{"threshold": v, "model": ref(f"{cid}_pulling_{i}")} for i, v in enumerate(thresholds, 1)]}

def main():
    for fn in SIMPLE:
        cid = IDS.get(fn.__name__, fn.__name__)
        hand = BOW if fn is ghost_bow else CROSSBOW if fn is destroyer_crossbow else HANDHELD
        build(cid, fn, hand)
        item(cid, ref(cid))
    # лук: три стадии натяжения
    for i, pull in enumerate((3, 6, 9)):
        build(f"ghost_bow_pulling_{i}", ghost_bow, BOW, pull=pull)
    item("ghost_bow", using(ref("ghost_bow"), stages("ghost_bow", "minecraft:use_duration", (0.65, 0.9), scale=0.05)))
    # арбалет: натяжение и заряженное состояние
    for i, pull in enumerate((4, 8, 12)):
        build(f"destroyer_crossbow_pulling_{i}", destroyer_crossbow, CROSSBOW, pull=pull)
    build("destroyer_crossbow_charged", destroyer_crossbow, CROSSBOW, pull=13, charged=True)
    loaded = ref("destroyer_crossbow_charged")
    item("destroyer_crossbow", {
        "type": "minecraft:select", "property": "minecraft:charge_type",
        "cases": [{"when": "arrow", "model": loaded}, {"when": "rocket", "model": loaded}],
        "fallback": using(ref("destroyer_crossbow"),
                          stages("destroyer_crossbow", "minecraft:crossbow/pull", (0.58, 1.0)))})
    # копьё: при замахе для броска разворачивается остриём вперёд
    build("hunter_spear_throwing", hunter_spear, THROWING)
    item("hunter_spear", using(ref("hunter_spear"), ref("hunter_spear_throwing")))

if __name__ == "__main__":
    main()
