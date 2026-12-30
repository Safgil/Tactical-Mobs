#!/usr/bin/env python3
"""100 крафтов, этап 4 (№76–100). Запуск: python3 tools/gen_crafts100_stage4.py [папка_с_текстурами]"""
import json, shutil, sys
from pathlib import Path

RES = Path(__file__).resolve().parent.parent / "src/main/resources"
DATA, ASSETS, MOD = RES / "data/tacticalmobs", RES / "assets/tacticalmobs", "tacticalmobs:"

def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, ensure_ascii=False, indent=2) + "\n", "utf-8")

MINE = {"lunar_shard", "ember_ruby", "storm_crystal", "frost_sapphire", "void_core", "life_amber"}

# номер, id, основа, название, описание, ингредиенты
ITEMS = """
76|jumper_boots|iron_boots|Сапоги прыгуна|Высокий прыжок|iron_boots slime_block life_amber*2
77|thunderstep_boots|golden_boots|Сапоги громохода|Волна при приземлении|golden_boots storm_crystal*3
78|hunter_mask|leather_helmet|Маска охотника|Показывает здоровье мобов, на которых смотришь|skeleton_skull ember_ruby lunar_shard
79|underwater_rebreather|turtle_helmet|Дыхательный аппарат|Дыхание под водой|turtle_helmet frost_sapphire*3
80|wanderer_cloak|popped_chorus_fruit|Плащ странника|В левой руке: вдвое меньше урона от падения|leather string lunar_shard life_amber
81|potato_cannon|popped_chorus_fruit|Картофельная пушка|Стреляет картошкой из инвентаря|dispenser potato ember_ruby
82|chicken_staff|popped_chorus_fruit|Посох курицы|Зовёт курицу-помощника на 30 секунд|stick egg feather life_amber*2
83|apocalypse_horn|popped_chorus_fruit|Рог апокалипсиса|Сзывает мобов со всей округи|goat_horn void_core ember_ruby*2
84|bad_luck_hat|leather_helmet|Шапка невезения|Проклятия и удача|leather_helmet void_core life_amber
85|creeper_remote|popped_chorus_fruit|Пульт криперов|Криперы идут за тобой|redstone gunpowder storm_crystal*2
86|magnetic_boot|iron_boots|Магнитный ботинок|Притягивает предметы (присядь, чтобы выключить)|iron_boots compass storm_crystal*2 frost_sapphire
87|chaos_fishing_rod|fishing_rod|Удочка хаоса|Странный улов|fishing_rod void_core frost_sapphire*2
88|cursed_bell|popped_chorus_fruit|Проклятый колокольчик|Волна мобов за добычу|bell void_core*2 ember_ruby
89|villager_mask|leather_helmet|Маска жителя|Скидки, дальние мобы не замечают|emerald leather_helmet life_amber*3
90|surprise_bag|popped_chorus_fruit|Мешок сюрпризов|Случайный предмет|bundle lunar_shard storm_crystal life_amber
91|excalibur|netherite_sword|Экскалибур|ПКМ: световая волна|netherite_sword gold_block lunar_shard*4 void_core*2
92|dragon_heart|popped_chorus_fruit|Сердце дракона|В левой руке: +5 сердец|dragon_head ember_ruby*4 void_core*2
93|eternity_shield|shield|Щит вечности|Полностью гасит сильный удар|shield frost_sapphire*4 void_core*2
94|overlord_crown|golden_helmet|Корона повелителя|Усиливает питомцев|golden_helmet storm_crystal*3 life_amber*3 void_core
95|time_sphere|popped_chorus_fruit|Сфера времени|Откат здоровья и голода на 10 секунд|clock nether_star lunar_shard*3 void_core*2
96|phoenix_wings|elytra|Крылья феникса|Надетые: присядь на земле, чтобы взлететь|elytra ember_ruby*4 life_amber*2
97|cataclysm_staff|popped_chorus_fruit|Посох катастрофы|Случайная стихия|blaze_rod nether_star ember_ruby*2 storm_crystal*2 frost_sapphire*2
98|dimension_blade|netherite_sword|Клинок измерений|ПКМ: разлом|netherite_sword ender_eye void_core*3 lunar_shard*2
99|cosmos_shard|popped_chorus_fruit|Осколок мироздания|Погода; вприсядку время суток|nether_star lunar_shard ember_ruby storm_crystal frost_sapphire void_core life_amber
100|absolute_totem|popped_chorus_fruit|Абсолютный тотем|В левой руке: все защиты сразу|totem_of_undying nether_star void_core*3 life_amber*3 frost_sapphire
"""
HANDHELD = {"chicken_staff", "chaos_fishing_rod", "excalibur", "cataclysm_staff", "dimension_blade"}
STACKS = {"surprise_bag": 16}

ids = []
for line in ITEMS.strip().splitlines():
    num, cid, base, name, text, ings = line.split("|")
    parts = []
    for spec in ings.split():
        item, _, n = spec.partition("*")
        parts += [(MOD if item in MINE else "minecraft:") + item] * int(n or 1)
    assert len(parts) <= 9, cid
    comp = {"minecraft:custom_data": {"tm_unique": cid},
            "minecraft:custom_name": {"text": name, "italic": False, "color": "light_purple"},
            "minecraft:lore": [{"text": text, "italic": False, "color": "gray"}],
            "minecraft:item_model": MOD + cid}
    if base == "popped_chorus_fruit":
        comp["minecraft:max_stack_size"] = STACKS.get(cid, 1)
    write(DATA / "recipe" / f"{cid}.json", {"type": "minecraft:crafting_shapeless", "category": "misc",
          "ingredients": parts, "result": {"id": "minecraft:" + base, "count": 1, "components": comp}})
    write(ASSETS / "items" / f"{cid}.json", {"model": {"type": "minecraft:model", "model": f"{MOD}item/{cid}"}})
    write(ASSETS / "models/item" / f"{cid}.json", {
        "parent": "minecraft:item/" + ("handheld" if cid in HANDHELD else "generated"),
        "textures": {"layer0": f"{MOD}item/{cid}"}})
    if len(sys.argv) > 1:
        shutil.copy(Path(sys.argv[1]) / f"{int(num):03d}_{cid}.png", ASSETS / "textures/item" / f"{cid}.png")
    ids.append(cid)

assert len(ids) == 25
listing = RES / "tacticalmobs/craftlist.txt"
have = listing.read_text("utf-8").split()
listing.write_text("\n".join(have + [i for i in ids if i not in have]) + "\n", "utf-8")
adv = DATA / "advancement/unlock_crafts.json"
obj = json.loads(adv.read_text("utf-8"))
rec = obj["rewards"]["recipes"]
rec += [MOD + i for i in ids if MOD + i not in rec]
write(adv, obj)

# тематические рецепты и подсказки поверх сгенерированных
import runpy
runpy.run_path(str(Path(__file__).with_name("rework_crafts.py")))
