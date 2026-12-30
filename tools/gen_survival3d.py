#!/usr/bin/env python3
"""Объёмные модели расходников и предметов выживания №61–80 и их вид на персонаже. Нужен Pillow.

Запуск: python3 tools/gen_survival3d.py
(после gen_crafts100_stage4.py, если запускался он: тот пишет плоские модели №76–80 заново)
"""
from gen_trinkets3d import *

FIRST = 61
BOTTLE = R("12324c 3f7398 86b9d8 c8e6f5 ffffff")
STONE = R("17181d 33363f 555a66 858b98 bcc2cc")
CLAY = R("2a0d04 62230a a2431a d46a20 f8a24c")
SMOKE = R("565c6c 8e95a6 bfc4d0 e2e5ec ffffff")
PARCH = R("4f3a18 94743c c9a766 ecd398 fff0c4")

def cork(a, x1, y1, x2, y2, band_ramp=GOLD, depth=5):
    a.add(box_(x1, y1, x2, y2), WOOD, depth, "grain", bevel=True)
    a.add(box_(x1 - 1, y1 - 1, x2 + 1, y1 + 1), band_ramp, depth + 1.2, bevel=True)

def neck(a, x1, y1, x2, y2, depth=4):
    a.add(box_(x1, y1, x2, y2), BOTTLE, depth, bevel=True)
    a.dots(box_(x1 + 1, y1, x1 + 2, y2), BOTTLE, 4)

# ================================================================ зелья

def giant_potion(a):
    a.add(both_sides(path([(12, 25), (6, 24.5), (3.5, 19), (6, 14)], 2.8)), COPPER, 4)     # ручки
    ball(a, 16, 13, 12, BOTTLE, 0.85)
    liquid = both(ell(16, 13, 10.2), lambda x, y: y <= 20 + 0.8 * math.sin(x * 0.7))
    for (c, r), p in a.px.items():
        x, y = c + 0.5, 32 - r - 0.5
        if liquid(x, y):
            p["ramp"], p["outline"] = VIOLET, False
    a.dots(both(liquid, lambda x, y: y > 18.6 + 0.8 * math.sin(x * 0.7)), MAGENTA, 4, glow=True)
    for x, y in ((9, 7), (21, 8), (11, 11), (23, 14)):                                       # пузырьки
        a.dots(box_(x, y, x + 1.5, y + 1.5), MAGENTA, 3, glow=True)
    a.dots(both(ell(16, 13, 10.2), path([(7, 17), (10, 22), (14, 23.5)], 1.6)), BOTTLE, 4)   # блик
    a.add(both(ell(16, 13, 12.4), lambda x, y: 0 <= y - (9 + (x - 16) ** 2 / 45) <= 2.6), COPPER, 13, bevel=True)
    a.add(pg((16, 19), (18, 13), (24, 11), (18, 9), (16, 3), (14, 9), (8, 11), (14, 13)), GOLD, 14, bevel=True)
    a.add(pg((16, 15), (17.3, 11.8), (20, 11), (17.3, 10), (16, 7), (14.7, 10), (12, 11), (14.7, 11.8)), BOLT, 15,
          "glow", glow=True, outline=False)
    neck(a, 13, 23, 19, 28, 5)
    a.add(box_(11, 23, 21, 25.5), GOLD, 7, bevel=True)
    cork(a, 12, 28, 20, 31.5)
    spark(a, 28, 28, BOLT, True); spark(a, 3, 5, MAGENTA, True); spark(a, 28, 3, VIOLET)

def lightning_speed_potion(a):
    a.add(pg((3, 31), (10, 31), (8, 26), (13, 26), (3, 16), (5, 23), (1, 23)), BOLT, 3, "facet", glow=True)
    a.add(path([(8, 8), (21, 21)], 10), BOTTLE, 6, bevel=True)
    a.add(path([(8, 8), (17, 17)], 6.4), SAPPHIRE, 7.5, "gem", glow=True, outline=False)
    a.dots(path([(7, 10), (14, 17)], 1.4), ICE, 4, glow=True)
    a.dots(path([(16, 20), (19.5, 23.5)], 1.2), BOTTLE, 4)
    for x, y in ((11, 9), (14, 14)):
        a.dots(box_(x, y, x + 1.5, y + 1.5), ICE, 4, glow=True)
    a.add(path([(19.5, 23.5), (23, 20)], 3), STEEL, 7.5)                                    # горловина
    a.add(path([(19, 24), (24, 19)], 2.6), SILVER, 8, bevel=True)
    a.add(path([(23.5, 23.5), (27, 27)], 5.5), WOOD, 5, "grain", bevel=True)
    a.add(pg((22, 18), (30, 18), (25, 12), (31, 12), (16, 0.5), (19.5, 9), (14.5, 9)), BOLT, 8, "facet", bevel=True,
          glow=True)
    a.dots(path([(25, 16.5), (21.5, 11), (25, 11), (20, 6)], 1.1), BOLT, 4, glow=True)
    for x, y, s in ((3.5, 10, 1.8), (4, 3.5, 2.2), (11, 1.8, 1.6)):                          # капли скорости
        a.add(diamond(*P(x, y), s), SOUL, 2, "gem", glow=True)

def vampirism_potion(a):
    a.add(both_sides(pg((11, 21), (1, 28), (2.5, 21), (0.5, 15), (5, 17), (4.5, 9), (8, 14), (11, 11))), SHADOW, 2.5,
          bevel=True)
    a.add(both_sides(path([(10, 19), (2, 27)], 1.6, 0.9)), CRIMSON, 3.2)
    a.add(both_sides(path([(8, 18), (2, 16.5)], 1.2)), CRIMSON, 3.2)
    heart = union(ell(11, 16, 7), ell(21, 16, 7), pg((4.4, 13.8), (27.6, 13.8), (16, 0.5)))
    a.add(heart, SILVER, 7, bevel=True)
    blood = union(ell(11.4, 15.6, 5.2), ell(20.6, 15.6, 5.2), pg((6.8, 13.4), (25.2, 13.4), (16, 3.2)))
    a.add(blood, RUBY, 8.5, "bevel", bevel=True, glow=True)
    a.dots(both(blood, lambda x, y: y > 17.6), BONE, 3)
    a.dots(both(blood, lambda x, y: 16.4 < y <= 17.6), RUBY, 3)
    a.dots(path([(9, 14), (12, 10)], 1.8), FLAME, 4)
    for x, y in ((20, 11), (15, 7)):
        a.dots(box_(x, y, x + 1.5, y + 1.5), FLAME, 3)
    neck(a, 12.5, 21, 19.5, 26, 5)
    a.add(box_(10.5, 21.5, 21.5, 24), BONE, 9, bevel=True)
    for x in (11.5, 18.5):
        a.add(pg((x, 22), (x + 2, 22), (x + 1, 18)), BONE, 10, outline=False)              # клыки
    a.add(box_(12, 26, 20, 29), DARKIRON, 7, bevel=True)
    gem(a, 16, 29.5, 2.2, RUBY, 7, SILVER)
    a.add(union(ell(27.5, 4.5, 2.4), pg((25.4, 5.5), (27.5, 10.5), (29.6, 5.5))), RUBY, 3, "gem", glow=True)
    spark(a, 4, 5, FLAME, True)

def stone_skin_potion(a):
    a.add(both_sides(pg((1, 7), (3, 5), (6, 6), (6, 18), (2, 17), (1, 13))), STONE, 6, bevel=True)   # наросты
    a.add(pg((7, 1.5), (25, 1.5), (28.5, 5), (28.5, 19), (24, 23), (8, 23), (3.5, 19), (3.5, 5)), STONE, 10, bevel=True)
    a.add(box_(8, 4, 24, 19), DARKIRON, 11.2, "1")
    a.add(box_(10, 5.5, 22, 17.5), STEEL, 11.8, "2", bevel=True)
    for pts in (((11, 16.5), (15, 14), (14.5, 10), (10.5, 8)), ((15, 14), (21, 15)), ((14.5, 10), (19, 9), (19, 6)),
                ((19, 9), (21.5, 11))):
        a.add(path(pts, 1.4), BOLT, 12.4, "2", glow=True, outline=False)
    for x, y in ((6, 20), (26, 8), (6, 8), (25.5, 17), (13, 2.5), (20, 21), (10, 21)):
        a.dots(box_(x, y, x + 1.5, y + 1.5), STONE, 1)
    a.add(box_(11.5, 22, 20.5, 25.5), SILVER, 7, "2", bevel=True)
    a.add(box_(9, 25, 23, 29), STONE, 8, bevel=True)
    a.add(box_(11.5, 29, 20.5, 31.5), STONE, 6, "1", bevel=True)
    for x in (12.5, 16, 19.5):
        a.dots(box_(x - .5, 26, x + .5, 28), STONE, 1)
    spark(a, 3, 26, BOLT, True); spark(a, 28, 28, ICE)

def night_hunter_potion(a):
    moon = minus(ell(14, 14, 13), ell(21, 19, 9.5))
    a.add(moon, VOID, 7, bevel=True)
    a.add(minus(ell(14, 14, 11.2), ell(21, 19, 11)), SOUL, 8.5, "bevel", bevel=True, glow=True)
    a.dots(path([(5, 17), (5.5, 10), (9, 6.5)], 1.8), SOUL, 4, glow=True)
    for x, y in ((13, 5), (19, 6), (7, 19)):
        a.dots(box_(x, y, x + 1.5, y + 1.5), SOUL, 4, glow=True)
    a.add(box_(8.5, 23.5, 15.5, 26.5), GOLD, 8, bevel=True)
    cork(a, 9.5, 27.5, 14.5, 31, VIOLET, 5)
    a.add(pg((17, 19), (20, 23), (25, 24.5), (29, 22.5), (31.5, 19), (28, 15.5), (23, 14.5), (19, 16)), GOLD, 4, bevel=True)
    a.add(ell(24, 19.3, 5.2, 3.6), AMBER, 5.5, "gem", glow=True, outline=False)        # глаз зверя
    a.add(ell(24, 19.3, 1.1, 3.6), SHADOW, 6.5, "0", outline=False)
    a.dots(box_(21, 20.5, 22.5, 22), BOLT, 4, glow=True)
    spark(a, 3, 30, GHOST, True); spark(a, 28, 5, LUNAR, True); spark(a, 29, 30, SOUL)

# ================================================================ гранаты и бомбы

def freeze_grenade(a):
    a.add(both_sides(pg((9, 18), (0.5, 21), (4, 15.5), (9, 13))), STEEL, 3, "facet")
    a.add(both_sides(pg((8, 12), (0.5, 4), (6, 6), (11, 6))), SAPPHIRE, 4, "facet")
    a.add(both_sides(pg((10, 6), (8, 0.5), (14, 4))), ICE, 4, "facet", glow=True)
    a.add(pg((16, 24), (26, 19), (26, 8), (16, 2), (6, 8), (6, 19)), SAPPHIRE, 9, "facet", bevel=True)
    a.add(pg((16, 21), (23, 17.5), (23, 9.5), (16, 5), (9, 9.5), (9, 17.5)), ICE, 11, "facet", bevel=True, glow=True)
    cx, cy = 16, 13
    for dx, dy in ((0, 7), (6, 3.5), (6, -3.5)):                                        # снежинка
        a.add(path([(cx - dx, cy - dy), (cx + dx, cy + dy)], 1.5), BOTTLE, 12, "4", glow=True, outline=False)
    a.add(ell(cx, cy, 2), SILVER, 12.5, "gem", glow=True, outline=False)
    a.add(box_(11.5, 22.5, 20.5, 25.5), STEEL, 8, bevel=True)
    a.add(box_(13, 25.5, 19, 28.5), DARKIRON, 6, bevel=True)
    a.add(path([(17, 28.5), (21, 31)], 1.6), WOOD, 3)
    a.add(minus(ell(23.5, 27.5, 4.2, 3.8), ell(23.5, 27.5, 2, 1.7)), WOOD, 3, bevel=True)   # чека
    spark(a, 4, 29, ICE, True); spark(a, 29, 4, LUNAR)

def chaos_grenade(a):
    for pts, ramp in ((((8, 17), (0.5, 16), (7, 11)), MAGENTA), (((8, 8), (2.5, 1.5), (13, 4)), POISON),
                      (((23, 6), (31.5, 3.5), (26, 11)), SOUL), (((25, 18), (31.5, 21.5), (24, 22)), FLAME)):
        a.add(pg(*pts), ramp, 4, "facet", glow=True)
    ball(a, 16, 13, 11, VIOLET, 0.95)
    for (c, r), p in a.px.items():
        if p["ramp"] is VIOLET and p["t"] < 3:
            p["ramp"] = VOID
            p["t"] += 1
    body = ell(16, 13, 10.2)
    for pts, ramp in ((((8, 16), (11, 21), (18, 21.5), (23, 17)), MAGENTA), (((9, 8), (14, 4), (21, 6)), POISON),
                      (((8, 13), (11, 18), (18, 18)), SOUL), (((21, 9), (23, 13), (21, 16)), MAGENTA)):
        a.dots(both(body, path(pts, 1.6)), ramp, 3, glow=True)
    ball(a, 16, 12, 4.4, DARKIRON, 2.2)
    ball(a, 16, 12, 2.2, BOLT, 4.2, glow=True, outline=False)
    a.add(box_(12, 22, 20, 25.5), DARKIRON, 7, bevel=True)
    a.add(path([(16, 25), (17, 28.5), (21, 29), (24.5, 30)], 2), WOOD, 3, "wrap")
    a.add(ell(26.5, 29.5, 2.6, 2.2), FLAME, 4, "gem", glow=True)
    spark(a, 4, 27, MAGENTA, True); spark(a, 29, 25, BOLT, True); spark(a, 30, 12, GHOST)

def smoke_bomb(a):
    for x, y, r in ((5, 25, 3.2), (9.5, 28.5, 2.4), (28.5, 22, 2.8), (29.5, 26, 1.8)):
        ball(a, x, y, r, SMOKE, 1.4)
    ball(a, 18, 15, 10.5, DARKIRON, 0.95)
    band(a, both(ell(18, 15, 10.8), lambda x, y: -0.3 <= y - (12.4 + (x - 18) ** 2 / 40) <= 3), CRIMSON)
    a.add(box_(14.5, 24, 21.5, 27.5), STEEL, 8, bevel=True)
    a.add(box_(16, 27.5, 20, 29), DARKIRON, 6)
    a.add(path([(19, 29), (20, 30.5)], 1.6), WOOD, 3)
    a.add(ell(20.8, 31, 1.7, 1.4), FLAME, 4, "gem", glow=True)
    for x, y, r, d in ((6, 7.5, 5, 1.6), (12, 4, 4.2, 2.2), (4.5, 13, 3, 1.6), (18.5, 3, 3.2, 2.6),
                       (23.5, 3.5, 2.2, 2), (9, 11, 2.4, 3)):
        ball(a, x, y, r, SMOKE, d)
    spark(a, 26, 31, BOLT, True)

def fire_bomb(a):
    a.add(both_sides(path([(8, 17), (3, 16), (2.5, 10), (7, 8)], 2.6)), CLAY, 4, "1")          # ручки
    a.add(pg((11, 0.5), (21, 0.5), (26.5, 6), (27.5, 12), (23, 18), (9, 18), (4.5, 12), (5.5, 6)), CLAY, 10, bevel=True)
    for pts in (((8, 14), (12, 11), (11, 7), (14, 4)), ((12, 11), (17, 12), (20, 9), (19, 4)), ((20, 9), (25, 11)),
                ((17, 12), (18, 17)), ((11, 7), (7, 7))):
        a.add(path(pts, 1.5), FLAME, 10.6, "3", glow=True, outline=False)
    a.add(box_(7.5, 17, 24.5, 20), DARKIRON, 11, bevel=True)
    a.add(box_(10.5, 20, 21.5, 22.5), CLAY, 8, "1", bevel=True)
    a.add(pg((11, 22.5), (8.5, 27), (12, 26), (12, 30.5), (15, 28), (16.5, 32), (19, 27.5), (23.5, 30), (21.5, 25.5),
             (24, 25), (21, 22.5)), FLAME, 5, "1", glow=True)
    a.add(pg((12.5, 22.5), (11.5, 25), (14, 25), (14.5, 28), (16.5, 26), (18, 29), (19.5, 25), (21, 26), (19.5, 22.5)),
          FLAME, 6, "3", glow=True, outline=False)
    a.add(ell(16, 24, 2.6, 2.2), FLAME, 7, "4", glow=True, outline=False)
    spark(a, 4, 25, BOLT, True); spark(a, 28, 3, BOLT, True); spark(a, 28, 29, FLAME)

# ================================================================ снаряжение

def return_scroll(a):
    a.add(box_(7, 5, 25, 27), PARCH, 2.5, "2", bevel=True)
    for x in (8.5, 23):
        a.dots(box_(x, 6, x + 1, 26), PARCH, 1)
    for y in (9, 22):
        a.dots(box_(11, y, 13.5, y + 1), PARCH, 1)
        a.dots(box_(19, y, 21.5, y + 1), PARCH, 1)
    a.add(minus(ell(16, 16.5, 7.4), ell(16, 16.5, 5.4)), VIOLET, 3.4, "3", glow=True, outline=False)
    a.add(pg((16, 21), (11.8, 13.4), (20.2, 13.4)), MAGENTA, 3.8, "2", glow=True, outline=False)
    ball(a, 16, 15.8, 2, SOUL, 2.6, glow=True)
    for y1 in (25.5, 2):
        a.add(box_(4, y1, 28, y1 + 4.5), PARCH, 6, bevel=True)
        a.dots(box_(5, y1 + 2.5, 27, y1 + 3.5), PARCH, 4)
        for x in (1.5, 27.5):
            a.add(box_(x, y1 - .5, x + 3, y1 + 5), COPPER, 7, bevel=True)
            a.add(box_(x + .5, y1 + 1.5, x + 2.5, y1 + 3), GOLD, 7.8)
    a.add(pg((21, 8), (19.5, 1), (22, 3), (23, 0.5), (24.5, 7)), CRIMSON, 7.5, "2")         # ленты
    a.add(pg((24, 7), (26, 0.5), (27, 3), (29.5, 1.5), (27.5, 8)), CRIMSON, 7.5, "1")
    ball(a, 24.5, 9.5, 4.4, CRIMSON, 2.0)
    a.add(ell(24.5, 9.5, 2), RUBY, 10, "gem", outline=False)
    spark(a, 3, 15, MAGENTA, True); spark(a, 29.5, 17, SOUL, True); spark(a, 4, 22, LUNAR)

def hunter_compass(a):
    for p0, p1 in (((3, 2), (29, 30)), ((29, 2), (3, 30))):                                   # стрелы за корпусом
        a.add(path([p0, p1], 2), BONE, 1.6, "1")
    for x, sx in ((3, 1), (29, -1)):
        a.add(pg((x - sx * 2, 32), (x + sx * 4, 30), (x, 26)), STEEL, 2.4, "facet")
        a.add(pg((x, 7), (x + sx * 1.5, 2.5), (x + sx * 6, 1), (x + sx * 3.5, 4.5)), LEATHER, 2.4)
    a.add(ell(16, 25, 9, 6.6), BONE, 3.5, bevel=True)                                         # крышка
    a.add(ell(16, 25, 6.8, 4.8), LEATHER, 4, "0", outline=False)
    a.add(minus(ell(16, 25, 3.8, 3.3), ell(16, 25, 2.7, 2.2)), GOLD, 4.6, "3", glow=True, outline=False)
    for x1, y1, x2, y2 in ((15.4, 27, 16.6, 30), (15.4, 20, 16.6, 23), (10, 24.4, 13, 25.6), (19, 24.4, 22, 25.6),
                           (15.4, 24.4, 16.6, 25.6)):
        a.add(box_(x1, y1, x2, y2), GOLD, 5, "4", glow=True, outline=False)
    a.add(box_(13.5, 18, 18.5, 20.5), DARKIRON, 6, bevel=True)
    a.add(ell(16, 9.5, 9.8), DARKIRON, 6, bevel=True)
    a.add(ell(16, 9.5, 8.4), LEATHER, 6.8, "2", bevel=True)
    a.add(ell(16, 9.5, 6.8), BONE, 6, "3", outline=False)
    for x, y in ((16, 14.8), (16, 4.2), (10.7, 9.5), (21.3, 9.5)):
        a.dots(box_(x - .6, y - .6, x + .6, y + .6), DARKIRON, 1)
    a.add(pg((14.8, 9), (21.5, 15), (17.4, 8.4)), RUBY, 7.4, "3", glow=True, outline=False)
    a.add(pg((17.2, 10), (11, 4), (14.6, 10.6)), DARKIRON, 7, "2", outline=False)
    ball(a, 16, 9.5, 2, GOLD, 4, outline=False)
    spark(a, 28, 18, FLAME, True); spark(a, 2, 15, BOLT, True)

def treasure_compass(a):
    for k in range(8):                                                                        # ручки штурвала
        ang = k * math.tau / 8 + math.pi / 2
        c, s = math.cos(ang), math.sin(ang)
        a.add(path([(16 + 10 * c, 16 + 10 * s), (16 + 14 * c, 16 + 14 * s)], 2.4), COPPER, 3.5)
        a.add(ell(16 + 14.4 * c, 16 + 14.4 * s, 1.8), GOLD, 4.5, "gem")
    a.add(minus(ell(16, 16, 12), ell(16, 16, 8)), GOLD, 6, bevel=True)
    a.add(minus(ell(16, 16, 10.4), ell(16, 16, 9.2)), COPPER, 7, "1", outline=False)
    a.add(ell(16, 16, 8.4), SAPPHIRE, 4.5, "1", outline=False)
    a.add(pg((11, 20), (15, 22.5), (17, 20), (21, 20.5), (22, 17), (19, 16), (20, 12), (17, 10), (15, 13), (11, 15)),
          EMERALD, 5.4, "2", outline=False)
    a.dots(path([(10, 11), (13, 10), (15, 12)], 1.1), BONE, 3)
    for p0, p1 in (((18.5, 9.5), (22, 13)), ((22, 9.5), (18.5, 13))):                          # крест на карте
        a.add(path([p0, p1], 1.3), RUBY, 6.4, "3", glow=True, outline=False)
    a.add(pg((14.5, 14.5), (21, 22), (17.5, 14)), SILVER, 7.5, "4", outline=False)
    gem(a, 16, 16, 2.4, RUBY, 8.5, GOLD)
    spark(a, 4, 28, BOLT, True); spark(a, 28, 4, BOLT, True)

def traveler_backpack(a):
    a.add(box_(24.5, 7, 30.5, 18), SOUL, 7, "1", bevel=True)                                  # фляга сбоку
    a.add(box_(25, 17.5, 30, 20.5), STEEL, 8, bevel=True)
    a.add(box_(24.5, 10.5, 30.5, 12.5), DARKIRON, 7.6)
    a.add(pg((5, 1), (23, 1), (26, 3.5), (26, 19), (22, 23), (6, 23), (2.5, 19), (2.5, 3.5)), LEATHER, 10, bevel=True)
    a.add(box_(5, 14, 23.5, 23), WOOD, 11.4, "2", bevel=True)                                 # клапан
    a.dots(box_(5, 14, 23.5, 15.2), WOOD, 1)
    a.add(box_(3, 23, 27, 30), EMERALD, 9, "1", bevel=True)                                   # спальник
    a.dots(box_(4, 27.5, 26, 28.5), EMERALD, 3)
    for x in (1.5, 26.5):
        a.add(box_(x, 23, x + 3, 30), EMERALD, 8, "2", bevel=True)
        a.add(box_(x + 1, 25.5, x + 2, 27.5), EMERALD, 9, "0", outline=False)
    for x in (7.5, 19.5):
        a.add(box_(x, 12, x + 2.5, 31), LEATHER, 12.4, "1", bevel=True)
        a.add(box_(x - .5, 13, x + 3, 15.5), GOLD, 13, bevel=True)
    a.add(box_(6.5, 2.5, 21.5, 10.5), LEATHER, 13, "3", bevel=True)                           # карман
    a.add(box_(6.5, 8.5, 21.5, 10.5), LEATHER, 13.6, "1")
    gem(a, 14, 7, 2.4, AMBER, 14, GOLD)
    for x in range(8, 21, 3):
        a.dots(box_(x, 3.5, x + 1.2, 4.5), BONE, 2)

def endless_flask(a):
    a.add(minus(ell(23.5, 25, 4.2), ell(23.5, 25, 2.2)), DARKIRON, 2.5, bevel=True)
    for x in (4.5, 27.5):
        a.add(box_(x - 2, 9, x + 2, 16), STEEL, 4, "1", bevel=True)
    a.add(ell(16, 14, 12.6), STEEL, 8, bevel=True)
    a.add(ell(16, 14, 10.6), LEATHER, 9, "2", bevel=True)
    a.add(ell(16, 14, 9.2), SAPPHIRE, 10, "1", glow=True, outline=False)
    a.dots(both(ell(16, 14, 9.2), lambda x, y: y > 17 - (x - 16) * 0.3), SAPPHIRE, 2)
    sign = ("..XXXX....XXXX..",                                                    # знак бесконечности
            ".XX..XX..XX..XX.",
            "XX....XXXX....XX",
            "XX.....XX.....XX",
            "XX....XXXX....XX",
            ".XX..XX..XX..XX.",
            "..XXXX....XXXX..")
    mark = lambda x, y: 8 <= x < 24 and 10.5 < y < 17.5 and sign[int(17.5 - y)][int(x - 8)] == "X"
    a.add(mark, GHOST, 11, "4", glow=True, outline=False)
    a.add(box_(12.5, 25.5, 19.5, 28), STEEL, 6, bevel=True)
    a.add(box_(11.5, 28, 20.5, 31.5), SAPPHIRE, 7, "1", bevel=True)
    a.dots(box_(12.5, 30, 19.5, 31), SAPPHIRE, 3)
    for x, y, r in ((3.5, 3.5, 2.2), (28.5, 2.8, 1.8), (30, 7.5, 1.1)):
        a.add(union(ell(x, y, r), pg((x - r, y + .3), (x, y + r * 2.4), (x + r, y + .3))), SAPPHIRE, 2.5, "gem", glow=True)
    spark(a, 3, 27, ICE, True); spark(a, 29, 30, LUNAR)

def grapple(a):
    a.add(path([(2.5, 7), (9, 2.5)], 2.6), BONE, 2.6, "grain")                                # упор
    a.add(path([(5, 5), (13, 13)], 3.8), LEATHER, 3, "wrap")
    a.add(path([(12, 12), (23, 23)], 2.4), STEEL, 2.4)
    a.add(path([(13.5, 16.5), (16.5, 13.5)], 2.6), GOLD, 4, bevel=True)
    a.add(path([(16, 16), (19.5, 19.5)], 3.6), GOLD, 3.6, "wrap")
    gem(a, 19.5, 19.5, 2.4, SAPPHIRE, 4.8, GOLD)
    for c1, tip in (((14, 33), (8, 23)), ((33, 14), (23, 8))):                                # два крюка
        pts = curve((24, 24), c1, tip)
        a.add(stroke([P(*p) for p in pts], 4.2, 1.4), SILVER, 3, bevel=True)
        a.dots(stroke([P(*p) for p in pts[3:-2]], 1), ICE, 3, glow=True)
    a.add(pg((21.5, 25), (31, 31), (25, 21.5)), SILVER, 3.4, "facet", glow=True)              # остриё
    a.add(ell(23.5, 23.5, 2.6), STEEL, 4.2, "gem")
    spark(a, 5, 18, ICE, True); spark(a, 29, 3, LUNAR)

# ================================================================ надеваемое

def spring(a, x1, x2, y1, y2):
    """Витки пружины: светлые широкие, тёмные узкие."""
    for k, y in enumerate(range(int(y1), int(y2))):
        light = k % 2 == 0
        a.add(box_(x1 + (0 if light else 1), y, x2 - (0 if light else 1), y + 1), SILVER if light else DARKIRON,
              7 if light else 4, "3" if light else "2", outline=False)

def jumper_boots(a):
    for dx, dy, depth in ((13, 7, 6), (0, 1, 10)):                      # дальний и ближний сапог
        spring(a, 3 + dx, 9 + dx, dy, dy + 6)
        spring(a, 10 + dx, 16 + dx, dy, dy + 6)
        a.add(union(pg((4 + dx, 8 + dy), (3 + dx, 11 + dy), (7 + dx, 13.5 + dy), (7 + dx, 21 + dy), (15 + dx, 21 + dy),
                       (15 + dx, 8 + dy)), ell(5.5 + dx, 10 + dy, 3.6, 2.8)), OXIDE, depth, bevel=True)
        a.add(box_(6 + dx, 20 + dy, 16 + dx, 23 + dy), EMERALD, depth + 1.5, bevel=True)
        a.add(box_(2 + dx, 6 + dy, 15.5 + dx, 8.5 + dy), EMERALD, depth + 1, "3", bevel=True)
        a.dots(box_(8 + dx, 16 + dy, 14 + dx, 17 + dy), OXIDE, 4)
    gem(a, 7, 12, 2, AMBER, 12, GOLD)
    a.add(pg((12, 13), (17.5, 20), (16.5, 15.5), (19, 15), (15, 11.5)), BONE, 11, "3")     # крылышко
    spark(a, 3, 28, POISON, True); spark(a, 30, 3, SOUL)

def thunderstep_boots(a):
    for x, y in ((5, 1.5), (16, 2.2), (27, 1.5)):                                             # волна под ногами
        a.add(union(ell(x, y, 4, 1.3), ell(x + 1.5, y + .8, 1.8, 1.2)), STORM, 3, "gem", glow=True)
    a.add(both_sides(pg((7, 27), (0.5, 30), (3, 23), (0.5, 21), (4, 19), (1, 13), (8, 18))), BOLT, 3, "facet", glow=True)
    for x1 in (6, 18):
        a.add(box_(x1, 10, x1 + 8, 27), AMBER, 8, bevel=True)
        a.add(box_(x1 - 1, 26, x1 + 9, 30), COPPER, 9, bevel=True)
    for x1, x2 in ((3, 14.5), (17.5, 29)):
        a.add(pg((x1, 6.5), (x1, 10), (x1 + 3, 12.5), (x2 - 3, 12.5), (x2, 10), (x2, 6.5)), AMBER, 10, bevel=True)
        a.add(box_(x1 - .5, 4, x2 + .5, 6.5), DARKIRON, 10.6, "2", bevel=True)
    for x in (10, 22):
        a.add(pg((x + 1, 24), (x - 3, 18), (x - .5, 18), (x - 2, 14), (x + 3, 20.5), (x + .5, 20.5)), ICE, 9, "3",
              glow=True, outline=False)
        gem(a, x, 9.5, 2.2, SAPPHIRE, 11.5, SILVER)
    spark(a, 16, 30, ICE, True); spark(a, 16, 16, BOLT)

def hunter_mask(a):
    a.add(both_sides(path([(8, 22), (3.5, 23), (2.5, 27), (0.8, 29.5)], 2.8, 1.6)), LEATHER, 4, bevel=True)   # рога
    a.add(both_sides(path([(4, 23.5), (1, 22)], 1.6)), LEATHER, 3.5)
    a.add(both_sides(path([(7, 17), (3, 14), (3.5, 8), (2, 5.5)], 2.2, 1.6)), CRIMSON, 3, bevel=True)          # ленты
    a.add(pg((9, 28), (23, 28), (26.5, 23), (26.5, 14), (23, 11), (23, 3), (9, 3), (9, 11), (5.5, 14), (5.5, 23)), BONE,
          8, bevel=True)
    a.add(box_(11, 27, 21, 30.5), BONE, 7, "1", bevel=True)
    for x in (11, 21):
        a.add(ell(x, 17.5, 3.6, 3.2), SHADOW, 8.6, "1", outline=False)
        a.add(box_(x - 1.6, 16.2, x + 1.6, 19), FLAME, 9.4, "2", glow=True, outline=False)
        a.dots(box_(x - 1.6, 18, x - .4, 19), FLAME, 4, glow=True)
    a.add(pg((16, 14.5), (13.8, 11), (18.2, 11)), SHADOW, 8.8, "1", outline=False)
    a.add(box_(10.5, 3.5, 21.5, 8.5), SHADOW, 8.4, "1", outline=False)
    for x in (11, 13.8, 16.6, 19.4):
        a.add(box_(x, 4, x + 1.6, 8), BONE, 9.2, "3", outline=False)
    a.add(both_sides(path([(6.5, 21), (11, 23), (13, 26)], 1.7)), RUBY, 8.8, "2", outline=False)     # раскраска
    a.add(both_sides(path([(6.5, 14.5), (10, 12.5)], 1.6)), RUBY, 8.8, "2", outline=False)
    gem(a, 16, 23.5, 2.8, AMBER, 10, GOLD)

def underwater_rebreather(a):
    for x1 in (1, 25):
        a.add(box_(x1, 2, x1 + 6, 17), STEEL, 7, bevel=True)                                  # баллоны
        a.add(box_(x1 - .5, 10.5, x1 + 6.5, 13), COPPER, 8, bevel=True)
        a.add(box_(x1 + 1.5, 17, x1 + 4.5, 19.5), DARKIRON, 5)
        a.dots(box_(x1 + 1.5, 3, x1 + 2.5, 9), SILVER, 3)
    a.add(both_sides(path([(4, 2.5), (8, 1.5), (13, 6)], 2.2)), DARKIRON, 5, "wrap")                 # шланги
    a.add(box_(2, 20, 30, 23), LEATHER, 4, "2", bevel=True)                                   # ремень
    for x in (10, 22):
        a.add(ell(x, 21, 7.4), COPPER, 8, bevel=True)
        ball(a, x, 21, 5, SOUL, 1.1, glow=True)
        a.dots(path([(x - 3, 21.5), (x - .5, 24)], 1.4), SOUL, 4, glow=True)
    a.add(box_(14.5, 20, 17.5, 23), GOLD, 9, bevel=True)
    a.add(pg((11, 14), (21, 14), (22, 8), (19, 3.5), (13, 3.5), (10, 8)), OXIDE, 10, bevel=True)     # загубник
    a.add(box_(13, 5.5, 19, 11), STEEL, 11, "2", bevel=True)
    for y in (6.5, 8.5):
        a.dots(box_(13.5, y, 18.5, y + 1), DARKIRON, 1)
    for x in (4, 28):
        a.add(ell(x, 29, 2.2), SAPPHIRE, 4, "gem", glow=True)
        a.add(path([(x, 27), (x + (3 if x < 16 else -3), 24)], 1.4), DARKIRON, 3)
    spark(a, 16, 29, ICE, True)

def wanderer_cloak(a):
    a.add(pg((10, 24), (5, 16), (1.5, 4), (6, 1), (9.5, 5.5), (13, 1), (16, 5.5), (19, 1), (22.5, 5.5), (26, 1),
             (30.5, 4), (27, 16), (22, 24)), VIOLET, 6, "2", bevel=True)
    for x0, x1 in ((10, 6), (13, 11), (19, 21), (22, 26)):                                     # складки
        a.add(path([(x0, 16), (x1, 4)], 1.6), VIOLET, 7.5, "1", outline=False)
        a.add(path([(x0 + 1.4, 16), (x1 + 1.4, 4)], 1), VIOLET, 7, "3", outline=False)
    a.add(pg((7.5, 20), (8.5, 27), (12, 30.5), (16, 32), (20, 30.5), (23.5, 27), (24.5, 20), (20, 15), (12, 15)), VIOLET, 9,
          bevel=True)                                                                           # капюшон
    a.add(ell(16, 22, 5.6, 6.4), SHADOW, 9.6, "0", outline=False)
    for x in (12.6, 17.4):
        a.add(box_(x, 21.5, x + 2, 23), SOUL, 10.4, "3", glow=True, outline=False)
    a.dots(path([(2, 4.6), (6, 2), (9.5, 6), (13, 2), (16, 6), (19, 2), (22.5, 6), (26, 2), (30, 4.6)], 1.6),
           GOLD, 3, depth=6.5)                                                                  # кайма
    gem(a, 16, 13, 3, AMBER, 11, GOLD)
    spark(a, 3, 27, GHOST, True); spark(a, 29, 27, LUNAR, True)

def cloak_back(a):
    """Плащ на спине: то, что видят другие игроки."""
    a.add(pg((6, 31), (26, 31), (28, 24), (30.5, 2), (25, 3.5), (22, 1), (19, 3.5), (16, 1), (13, 3.5), (10, 1), (7, 3.5),
             (1.5, 2), (4, 24)), VIOLET, 1.5, "2")
    for x0, x1 in ((8, 5), (12, 10.5), (20, 21.5), (24, 27)):                                   # складки
        a.add(path([(x0, 24), (x1, 4)], 2), VIOLET, 3, "1", outline=False)
        a.add(path([(x0 + 1.8, 24), (x1 + 1.8, 4)], 1.2), VIOLET, 2.2, "3", outline=False)
    a.add(pg((7, 31.5), (25, 31.5), (24, 24), (19, 19), (16, 15.5), (13, 19), (8, 24)), VIOLET, 3.6, "3", bevel=True)
    a.add(path([(9, 29), (12, 23), (16, 19), (20, 23), (23, 29)], 1.6), VIOLET, 4.2, "1", outline=False)
    for x in (7.5, 24.5):
        gem(a, x, 29.5, 2.2, AMBER, 4.2, GOLD)
    a.add(path([(7.5, 30), (24.5, 30)], 1.2), GOLD, 3.8, "3", outline=False)
    a.add(path([(2, 3.5), (7, 5), (10, 2.5), (13, 5), (16, 2.5), (19, 5), (22, 2.5), (25, 5), (30, 3.5)], 1.7), GOLD, 3.4,
          "3", outline=False)
    a.add(minus(ell(16, 10.5, 3.6), ell(16, 10.5, 2.2)), SOUL, 3.6, "3", glow=True, outline=False)   # знак странника
    a.add(pg((16, 16), (17.2, 11.7), (16, 5), (14.8, 11.7)), SOUL, 4, "4", glow=True, outline=False)

# ---------------------------------------------------------------- сапоги на ногах (слой 128×64)

def boot_layer(upper, cuff, sole, trim, extra):
    img = Image.new("RGBA", (128, 64))
    rnd = random.Random(zlib.crc32(extra.encode()))

    def fill(x1, y1, x2, y2, ramp, tone=2):
        for y in range(y1, y2):
            for x in range(x1, x2):
                t_ = tone + (1 if rnd.random() < 0.1 else -1 if rnd.random() < 0.1 else 0)
                img.putpixel((x, y), ramp[max(0, min(4, t_))])

    fill(16, 32, 24, 40, sole, 1)                 # подошва снизу
    for x0 in (0, 8, 16, 24):                     # четыре боковые стороны по 8×24
        fill(x0, 52, x0 + 8, 62, upper)
        fill(x0, 52, x0 + 1, 62, upper, 3)
        fill(x0 + 7, 52, x0 + 8, 62, upper, 1)
        fill(x0, 50, x0 + 8, 52, cuff, 3)
        fill(x0, 52, x0 + 8, 53, cuff, 1)
        fill(x0, 62, x0 + 8, 64, sole, 2)
        if extra == "spring":                     # пружины под подошвой
            for x in range(x0, x0 + 8):
                img.putpixel((x, 60), STEEL[4 if x % 4 < 2 else 3])
                img.putpixel((x, 61), DARKIRON[1])
                img.putpixel((x, 62), STEEL[3 if x % 4 >= 2 else 2])
                img.putpixel((x, 63), sole[1])
        else:
            fill(x0, 61, x0 + 8, 62, trim, 3)
    if extra == "spring":
        fill(8, 55, 16, 57, LEATHER, 2)          # ремешок с янтарной пряжкой спереди
        for x in (11, 12):
            for y in (55, 56):
                img.putpixel((x, y), trim[4 if (x, y) == (11, 55) else 3])
        for x, y in ((2, 58), (3, 57), (4, 56), (5, 55), (3, 58), (4, 57), (5, 56)):   # перо сбоку
            img.putpixel((x, y), BONE[3])
    else:
        for x, y in ((12, 54), (13, 54), (11, 55), (12, 55), (10, 56), (11, 56), (12, 56), (13, 56), (12, 57), (11, 57),
                     (11, 58), (10, 59)):        # молния спереди
            img.putpixel((x, y), ICE[4 if y < 57 else 3])
        for x0 in (0, 16):                        # молнии по бокам
            for x, y in ((5, 53), (4, 54), (3, 55), (2, 56), (3, 56), (4, 56), (5, 56), (4, 57), (3, 58), (2, 59),
                         (5, 54), (4, 55)):
                img.putpixel((x0 + x, y), BOLT[3 if y < 56 else 2])
    return img

BOOTS = {"jumper_boots": ((OXIDE, EMERALD, EMERALD, AMBER, "spring"), "iron"),
         "thunderstep_boots": ((AMBER, COPPER, DARKIRON, BOLT, "bolt"), "gold")}

# ---------------------------------------------------------------- маска и аппарат на голове
# Голова занимает куб 4..12, лицо смотрит на север (меньшие z). 1 единица = 1 пиксель головы.
MATS = {"bone": BONE, "red": RUBY, "black": SHADOW, "fire": FLAME, "gold": GOLD, "horn": LEATHER, "copper": COPPER,
        "lens": SOUL, "teal": OXIDE, "steel": STEEL, "iron": DARKIRON, "blue": SAPPHIRE}
GLOWING = {"fire", "lens", "blue"}

def tile_of(mat):
    i = list(MATS).index(mat)
    return i % 4 * 4, i // 4 * 4                  # клетка 4×4 единицы uv

def palette_texture():
    img = Image.new("RGBA", (64, 64))
    for name, ramp in MATS.items():
        u, v = tile_of(name)
        rnd = random.Random(zlib.crc32(name.encode()))
        for y in range(16):
            for x in range(16):
                t_ = 3 if x == 0 or y == 0 else 2
                roll = rnd.random()
                t_ += 1 if roll < 0.08 else -1 if roll < 0.2 else 0
                img.putpixel((u * 4 + x, v * 4 + y), ramp[t_])
    return img

def cube(x1, y1, z1, x2, y2, z2, mat, rot=None):
    u, v = tile_of(mat)
    size = {"north": (x2 - x1, y2 - y1), "south": (x2 - x1, y2 - y1), "east": (z2 - z1, y2 - y1),
            "west": (z2 - z1, y2 - y1), "up": (x2 - x1, z2 - z1), "down": (x2 - x1, z2 - z1)}
    faces = {f: {"uv": [u, v, u + round(min(4, max(0.5, w * 0.5)), 2), v + round(min(4, max(0.5, h * 0.5)), 2)],
                 "texture": "#t"} for f, (w, h) in size.items()}
    e = {"from": [x1, y1, z1], "to": [x2, y2, z2], "faces": faces}
    if rot:
        axis, angle, origin = rot
        e["rotation"] = {"axis": axis, "angle": angle, "origin": origin}
    if mat in GLOWING:
        e["light_emission"] = 15
    return e

def twin(x1, y1, z1, x2, y2, z2, mat, rot=None):
    """Деталь и её зеркальная копия относительно x=8."""
    other = None
    if rot:
        axis, angle, (ox, oy, oz) = rot
        other = (axis, angle if axis == "x" else -angle, [16 - ox, oy, oz])
    return [cube(x1, y1, z1, x2, y2, z2, mat, rot), cube(16 - x2, y1, z1, 16 - x1, y2, z2, mat, other)]

def mask_elements():
    return [
        cube(3.8, 5.6, 2.8, 12.2, 11.8, 3.8, "bone"),                  # лицевая пластина
        cube(5.4, 3.6, 2.8, 10.6, 5.6, 3.8, "bone"),                   # подбородок
        cube(5, 11.8, 2.8, 11, 12.9, 3.8, "bone"),
        *twin(4.7, 7.6, 2.5, 7.2, 9.6, 2.8, "black"),
        *twin(5.2, 8.0, 2.3, 6.8, 9.2, 2.5, "fire"),
        cube(7.3, 6.5, 2.5, 8.7, 7.6, 2.8, "black"),                   # нос
        cube(5.8, 3.9, 2.55, 10.2, 5.8, 2.8, "black"),                 # рот
        *[cube(x, 4.0, 2.35, x + 0.6, 5.7, 2.55, "bone") for x in (6.2, 7.3, 8.4, 9.4)],
        cube(7.2, 10.2, 2.2, 8.8, 11.8, 2.8, "gold"), cube(7.6, 10.6, 2.0, 8.4, 11.4, 2.2, "fire"),
        *twin(4.0, 10.0, 2.55, 6.4, 10.8, 2.8, "red", ("z", 22.5, [5.2, 10.4, 2.7])),
        *twin(4.0, 6.4, 2.55, 5.8, 7.0, 2.8, "red", ("z", -22.5, [4.9, 6.7, 2.7])),
        *twin(1.6, 10.4, 6.0, 3.8, 11.8, 7.4, "horn"),                 # рога
        *twin(0.6, 11.0, 6.1, 2.0, 14.4, 7.3, "horn", ("z", 22.5, [1.3, 11.0, 6.7])),
        *twin(-0.6, 13.6, 6.2, 0.6, 16.0, 7.2, "horn"),
        *twin(3.2, 9.0, 3.8, 3.8, 10.0, 12.4, "horn"), cube(3.2, 9.0, 12.2, 12.8, 10.0, 12.8, "horn"),  # ремешок
        *twin(2.6, 4.2, 6.2, 3.4, 9.0, 7.2, "red", ("x", -22.5, [3.0, 9.0, 6.7])),                        # ленты
    ]

def rebreather_elements():
    return [
        *twin(4.0, 7.4, 2.6, 7.6, 11.0, 3.8, "copper"),                # очки
        *twin(4.7, 8.1, 2.3, 6.9, 10.3, 2.6, "lens"),
        cube(7.6, 8.8, 2.8, 8.4, 9.6, 3.8, "gold"),
        cube(5.6, 4.0, 2.4, 10.4, 6.9, 3.8, "teal"),                   # загубник
        cube(6.6, 4.6, 2.0, 9.4, 6.2, 2.4, "steel"),
        cube(6.8, 5.2, 1.85, 9.2, 5.6, 2.0, "iron"),
        *twin(3.0, 3.6, 5.0, 4.0, 8.0, 7.6, "steel"),                  # баллончики на щеках
        *twin(2.8, 5.2, 4.8, 4.2, 6.2, 7.8, "copper"),
        *twin(3.2, 8.0, 5.8, 3.9, 8.8, 6.8, "blue"),
        *twin(3.6, 4.4, 3.2, 5.6, 5.4, 5.0, "iron"),                   # шланги
        *twin(3.5, 8.6, 3.6, 4.0, 9.6, 12.4, "horn"), cube(3.5, 8.6, 12.0, 12.5, 9.6, 12.6, "horn"),  # ремень
    ]

WORN = {"hunter_mask": (mask_elements, "leather"), "underwater_rebreather": (rebreather_elements, "turtle")}

# ---------------------------------------------------------------- сборка

def equippable(cid, comp):
    path = RES / "data/tacticalmobs/recipe" / f"{cid}.json"
    recipe = json.loads(path.read_text("utf-8"))
    recipe["result"]["components"]["minecraft:equippable"] = comp
    path.write_text(json.dumps(recipe, ensure_ascii=False, indent=2) + "\n", "utf-8")

def on_context(cid, contexts, other):
    """В перечисленных положениях своя модель, в остальных обычная."""
    return {"type": "minecraft:select", "property": "minecraft:display_context",
            "cases": [{"when": contexts, "model": ref(other)}], "fallback": ref(cid)}

def worn_boots():
    for cid, (look, sound) in BOOTS.items():
        path = ASSETS / "textures/entity/equipment/humanoid" / f"{cid}.png"
        path.parent.mkdir(parents=True, exist_ok=True)
        boot_layer(*look).save(path)
        write(ASSETS / "equipment" / f"{cid}.json", {"layers": {"humanoid": [{"texture": MOD + cid}]}})
        equippable(cid, {"slot": "feet", "asset_id": MOD + cid, "equip_sound": f"minecraft:item.armor.equip_{sound}"})

def worn_head():
    for cid, (elements_of, sound) in WORN.items():
        name = f"{cid}_worn"
        palette_texture().save(ASSETS / "textures/item" / f"{name}.png")
        write(ASSETS / "models/item" / f"{name}.json", {
            "textures": {"t": f"{MOD}item/{name}", "particle": f"{MOD}item/{name}"},
            "elements": elements_of(), "display": {"head": {"scale": [1.6, 1.6, 1.6]}}})
        item(cid, on_context(cid, ["head"], name))
        equippable(cid, {"slot": "head", "equip_sound": f"minecraft:item.armor.equip_{sound}"})  # без asset_id виден сам предмет

# Плащ держат в левой руке, поэтому на спину его переносит положение модели в этой руке.
# Значения посчитаны для руки с предметом (наклон −18°): верх у плеч, низ чуть отходит от спины.
CLOAK_DISPLAY = {"thirdperson_lefthand": {"rotation": [61, 0, 0], "translation": [-6, -8.04, 5.65],
                                          "scale": [0.9, 1.0, 0.7]}}

def worn_cloak():
    art = Art("wanderer_cloak_worn")
    cloak_back(art)
    model("wanderer_cloak_worn", art, CLOAK_DISPLAY)
    item("wanderer_cloak", on_context("wanderer_cloak", ["thirdperson_lefthand"], "wanderer_cloak_worn"))

ITEMS = [giant_potion, lightning_speed_potion, vampirism_potion, stone_skin_potion, night_hunter_potion,
         freeze_grenade, chaos_grenade, smoke_bomb, fire_bomb, return_scroll, hunter_compass, treasure_compass,
         traveler_backpack, endless_flask, grapple, jumper_boots, thunderstep_boots, hunter_mask,
         underwater_rebreather, wanderer_cloak]

def numbered():
    return [(FIRST + i, fn.__name__) for i, fn in enumerate(ITEMS)]

def main():
    for fn in ITEMS:
        art = Art(fn.__name__)
        fn(art)
        model(fn.__name__, art, HANDHELD if fn is grapple else GENERATED)
        item(fn.__name__, ref(fn.__name__))
    worn_boots()
    worn_head()
    worn_cloak()

if __name__ == "__main__":
    main()
