#!/usr/bin/env python3
"""10 метеоритов от 2 до 8 блоков. Запуск из корня: python3 tools/gen_meteorites.py"""
import random, sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
from gen_structures import B, to_nbt, DATA, MC, num, entry, chance, write_json

SIZES = [2, 3, 3, 4, 4, 5, 6, 6, 7, 8]
SHELL = ["blackstone"] * 6 + ["basalt"] * 3 + ["cobbled_deepslate"] * 3 + ["magma_block"] * 2 + ["tuff"]
MIDDLE = ["deepslate", "deepslate", "blackstone", "smooth_basalt", "magma_block", "obsidian"]
CORES = ["raw_iron_block", "raw_copper_block", "raw_gold_block", "crying_obsidian", "amethyst_block"]
# руды: (блок, вес у мелких 1-3, у средних 4-7, у крупных 8-10)
ORES = [("coal", 30, 16, 8), ("iron", 30, 24, 18), ("copper", 20, 14, 8), ("gold", 10, 16, 18), ("redstone", 6, 12, 12),
        ("lapis", 3, 8, 10), ("emerald", 0.5, 4, 10), ("diamond", 0.5, 6, 16)]

def tier(number):
    return 0 if number <= 3 else 1 if number <= 7 else 2

def add_ores(b, number, n, rnd):
    """Жилы в камне и тайник (бочка) в ядре."""
    barrel = (0, 0, 0) if n == 2 else (n // 2, n // 2, n // 2)
    stones = [p for p, v in sorted(b.g.items()) if p != barrel and v[0] in set(SHELL + MIDDLE) - {"magma_block", "obsidian"}
              or (n == 2 and p != barrel and p[1] == 0)]
    rnd.shuffle(stones)
    names, weights = [o[0] for o in ORES], [o[1 + tier(number)] for o in ORES]
    for p in stones[:max(2, round(len(stones) * (0.22, 0.26, 0.3)[tier(number)]))]:
        b.set(*p, "deepslate_" + rnd.choices(names, weights)[0] + "_ore")
    used = max(2, round(len(stones) * (0.22, 0.26, 0.3)[tier(number)]))
    for p in stones[used:used + max(0, number - 6)]:  # древние обломки: № 7 - 1, № 10 - 4
        b.set(*p, "ancient_debris")
    table = ("small", "medium", "large")[tier(number)]
    b.set(*barrel, "barrel", nbt={"id": MC + "barrel", "LootTable": "tacticalmobs:chests/meteorite/" + table},
          facing="up", open="false")

def loot_tables():
    def pool(rolls, rows, p=None):
        out = {"rolls": rolls, "entries": [entry(*r) for r in rows]}
        if p: out["conditions"] = chance(p)
        return out
    book = {"type": MC + "item", "name": MC + "book", "functions": [
        {"function": MC + "enchant_with_levels", "levels": 30, "options": "#minecraft:on_random_loot"}]}
    tables = {
        "small": [pool(num(3, 5), [("raw_iron", 2, 6, 10), ("raw_gold", 1, 4, 6), ("raw_copper", 3, 9, 8), ("coal", 3, 8, 8),
                                   ("gunpowder", 2, 5, 6), ("amethyst_shard", 2, 6, 4), ("diamond", 1, 1, 1)])],
        "medium": [pool(num(4, 7), [("iron_ingot", 3, 8, 10), ("gold_ingot", 2, 7, 8), ("diamond", 1, 3, 6), ("emerald", 2, 6, 5),
                                    ("experience_bottle", 4, 10, 6), ("obsidian", 2, 6, 4), ("netherite_scrap", 1, 1, 2),
                                    ("golden_apple", 1, 2, 3)]),
                   {"rolls": 1, "conditions": chance(0.4), "entries": [book]}],
        "large": [pool(num(6, 9), [("diamond", 3, 7, 10), ("gold_ingot", 6, 14, 6), ("emerald", 4, 10, 6),
                                   ("netherite_scrap", 1, 3, 5), ("experience_bottle", 12, 24, 6), ("golden_apple", 2, 4, 5),
                                   ("diamond_block", 1, 2, 2)]),
                  {"rolls": num(1, 2), "entries": [book]},
                  pool(1, [("netherite_ingot", 1, 2, 4), ("enchanted_golden_apple", 1, 1, 2), ("totem_of_undying", 1, 1, 3),
                           ("nether_star", 1, 1, 1)], 0.5)],
    }
    for name, pools in tables.items():
        write_json(DATA / f"loot_table/chests/meteorite/{name}.json", {"type": MC + "chest", "pools": pools})

def meteorite(number, n):
    rnd = random.Random(9000 + number)
    b, c, r = B(), (n - 1) / 2, n / 2
    core = CORES[number % len(CORES)]
    for x in range(n):
        for y in range(n):
            for z in range(n):
                d = ((x - c) ** 2 + (y - c) ** 2 + (z - c) ** 2) ** .5
                # середины граней не выгрызаем, чтобы размер остался ровно n
                middle = sum(abs(v - c) <= .5 for v in (x, y, z)) >= 2
                if d > r + .05 or (n >= 5 and d > r - .45 and not middle and rnd.random() < .22):
                    continue
                if n >= 3 and d <= max(.8, r * .4):
                    name = core if rnd.random() < .6 else "magma_block"
                    if n >= 7 and rnd.random() < .06:
                        name = "ancient_debris"
                elif d <= r * .72:
                    name = rnd.choice(MIDDLE)
                else:
                    name = rnd.choice(SHELL)
                b.set(x, y, z, name)
    if n == 2:  # из восьми кубиков круглое не сложить: верх из ступеней
        for x in (0, 1):
            for z in (0, 1):
                b.set(x, 1, z, "blackstone_stairs", facing="south" if z == 0 else "north", half="bottom",
                      shape=("outer_left" if x == z else "outer_right"), waterlogged="false")
    add_ores(b, number, n, rnd)
    return b

if __name__ == "__main__":
    out = DATA / "structure/meteorite"
    out.mkdir(parents=True, exist_ok=True)
    loot_tables()
    for i, n in enumerate(SIZES, 1):
        raw, size = to_nbt(meteorite(i, n))
        assert size == [n, n, n], (i, n, size)
        (out / f"meteorite_{i}.nbt").write_bytes(raw)
        print(i, size)
    # те же блоки списком: по нему метеорит кладётся на дно кратера (номер x y z блок сторона форма)
    rows = []
    for i, n in enumerate(SIZES, 1):
        for (x, y, z), (name, props, _) in sorted(meteorite(i, n).g.items()):
            rows.append(f"{i} {x} {y} {z} {name} {props.get('facing', '-')} {props.get('shape', '-')}")
    (DATA.parent.parent / "tacticalmobs/meteorites.tsv").write_text("\n".join(rows) + "\n", "utf-8")
