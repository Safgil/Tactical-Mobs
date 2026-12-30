#!/usr/bin/env python3
"""Крафты и торги жителей. Запуск из корня проекта: python3 tools/gen_content.py"""
import json
from pathlib import Path

RES = Path(__file__).resolve().parent.parent / "src/main/resources"
DATA = RES / "data/tacticalmobs"
MC = "minecraft:"

def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, ensure_ascii=False, indent=2) + "\n", "utf-8")

def stack(spec):
    item, _, n = spec.partition("*")
    return item, int(n or 1)

crafts = []  # (id,)

def craft(cid, item, name, text, ings, count=1, components=None):
    parts = [stack(s) for s in ings.split()]
    assert sum(n for _, n in parts) <= 9, cid
    result = {"id": MC + item, "count": count}
    if components:
        result["components"] = components
    write(DATA / "recipe" / f"{cid}.json", {
        "type": MC + "crafting_shapeless", "category": "misc",
        "ingredients": [MC + i for i, n in parts for _ in range(n)], "result": result})
    crafts.append((cid,))

def look(cid, name, text):
    return {MC + "custom_data": {"tm_unique": cid},
            MC + "custom_name": {"text": name, "italic": False, "color": "aqua"},
            MC + "lore": [{"text": text, "italic": False, "color": "gray"}]}

def gear(cid, item, name, text, ench, ings):
    c = look(cid, name, text)
    c[MC + "enchantments"] = {MC + k: v for k, v in ench.items()}
    craft(cid, item, name, text, ings, components=c)

def drink(cid, name, text, effects, ings):
    c = look(cid, name, text)
    c[MC + "potion_contents"] = {"custom_effects": [
        {"id": MC + e, "duration": sec * 20, "amplifier": amp} for e, sec, amp in effects]}
    craft(cid, "potion", name, text, ings, components=c)

# --- снаряжение (24)
gear("undead_bane", "iron_sword", "Гроза нежити", "Сильна против мертвецов", {"smite": 4, "unbreaking": 2}, "iron_sword bone*4 gold_ingot*2")
gear("spider_cutter", "iron_sword", "Паукорез", "Против пауков", {"bane_of_arthropods": 4, "looting": 2}, "iron_sword string*4 fermented_spider_eye")
gear("flame_saber", "golden_sword", "Огненная сабля", "Поджигает врагов", {"fire_aspect": 2, "sharpness": 4, "unbreaking": 3}, "golden_sword blaze_rod*3 magma_cream*2")
gear("hunter_blade", "diamond_sword", "Клинок добытчика", "Больше добычи", {"looting": 3, "sharpness": 3}, "diamond_sword emerald*4 rabbit_foot")
gear("sweeper", "iron_sword", "Коса толпы", "Широкий удар", {"sweeping_edge": 3, "knockback": 2}, "iron_sword feather*3 iron_ingot*3")
gear("butcher_axe", "iron_axe", "Тесак мясника", "Тяжёлый удар", {"sharpness": 4, "looting": 2}, "iron_axe leather*4 flint*2")
gear("miner_pick", "iron_pickaxe", "Кирка шахтёра", "Быстрая и прочная", {"efficiency": 4, "unbreaking": 3}, "iron_pickaxe redstone_block*2 iron_ingot*2")
gear("lucky_pick", "diamond_pickaxe", "Кирка удачи", "Больше руды", {"fortune": 3, "unbreaking": 2}, "diamond_pickaxe lapis_block*4 emerald*2")
gear("gentle_pick", "golden_pickaxe", "Бережная кирка", "Шёлковое касание", {"silk_touch": 1, "unbreaking": 3}, "golden_pickaxe slime_ball*4 string*2")
gear("digger_shovel", "iron_shovel", "Лопата землекопа", "Копает мгновенно", {"efficiency": 5, "unbreaking": 3}, "iron_shovel sugar*4 redstone_block")
gear("ranger_bow", "bow", "Лук следопыта", "Мощный выстрел", {"power": 4, "punch": 1}, "bow string*4 flint*3")
gear("ember_bow", "bow", "Тлеющий лук", "Горящие стрелы", {"flame": 1, "power": 2, "unbreaking": 2}, "bow blaze_powder*4")
gear("volley_crossbow", "crossbow", "Залповый арбалет", "Три болта сразу", {"multishot": 1, "quick_charge": 2}, "crossbow iron_ingot*4 redstone_block")
gear("piercer", "crossbow", "Пробойник", "Болты пробивают строй", {"piercing": 4, "quick_charge": 3}, "crossbow iron_block copper_ingot*3")
gear("sea_spear", "trident", "Копьё прилива", "Возвращается в руку", {"loyalty": 3, "impaling": 3}, "trident prismarine_crystals*4")
gear("meteor_mace", "mace", "Метеорный молот", "Подбрасывает после удара", {"wind_burst": 2, "density": 3}, "mace breeze_rod*4")
gear("bulwark", "shield", "Несокрушимый щит", "Очень прочный", {"unbreaking": 3, "mending": 1}, "shield obsidian*2 iron_block*2")
gear("guard_helm", "iron_helmet", "Шлем караульного", "Защита от стрел", {"projectile_protection": 4, "unbreaking": 2}, "iron_helmet iron_ingot*4 flint*2")
gear("blast_vest", "iron_chestplate", "Сапёрный жилет", "Против взрывов криперов", {"blast_protection": 4, "unbreaking": 2}, "iron_chestplate obsidian*2 slime_ball*2")
gear("thorn_mail", "iron_chestplate", "Колючая кираса", "Ранит нападающих", {"thorns": 3, "protection": 2}, "iron_chestplate prismarine_shard*4 bone*2")
gear("fire_legs", "iron_leggings", "Огнеупорные поножи", "Против огня и лавы", {"fire_protection": 4, "unbreaking": 2}, "iron_leggings magma_cream*4")
gear("shadow_legs", "diamond_leggings", "Поножи тени", "Быстрый шаг вприсядку", {"swift_sneak": 3, "protection": 3}, "diamond_leggings echo_shard white_wool*4")
gear("soft_boots", "leather_boots", "Мягкие сапоги", "Гасят падение", {"feather_falling": 4, "soul_speed": 2}, "leather_boots feather*4 soul_sand*2")
gear("diver_helm", "turtle_helmet", "Панцирь ныряльщика", "Долго дышит под водой", {"respiration": 3, "aqua_affinity": 1}, "turtle_helmet glow_ink_sac*2 pufferfish")

# --- напитки (12): имя, эффекты (эффект, секунды, усиление)
drink("tonic_speed", "Настой гонца", "Скорость II на 3 минуты", [("speed", 180, 1)], "glass_bottle sugar*3 honey_bottle")
drink("tonic_miner", "Шахтёрский чай", "Спешка II на 5 минут", [("haste", 300, 1)], "glass_bottle cocoa_beans*3 glowstone_dust")
drink("tonic_stone", "Каменный отвар", "Сопротивление на 2 минуты", [("resistance", 120, 0)], "glass_bottle clay_ball*3 iron_nugget*3")
drink("tonic_owl", "Совиный эликсир", "Ночное зрение на 10 минут", [("night_vision", 600, 0)], "glass_bottle carrot*3 glow_berries*2")
drink("tonic_life", "Живая вода", "Регенерация II на 30 секунд", [("regeneration", 30, 1)], "glass_bottle ghast_tear sweet_berries*3")
drink("tonic_heart", "Бычье сердце", "Поглощение II на 3 минуты", [("absorption", 180, 1)], "glass_bottle cooked_beef*2 gold_ingot*2")
drink("tonic_fire", "Саламандровый чай", "Огнестойкость на 5 минут", [("fire_resistance", 300, 0)], "glass_bottle magma_cream blaze_powder")
drink("tonic_sea", "Морская соль", "Подводное дыхание на 8 минут", [("water_breathing", 480, 0)], "glass_bottle kelp*4 pufferfish")
drink("tonic_leap", "Лягушачий взвар", "Прыгучесть II на 3 минуты", [("jump_boost", 180, 1)], "glass_bottle slime_ball*2 rabbit_foot")
drink("tonic_ghost", "Призрачная настойка", "Невидимость на 2 минуты", [("invisibility", 120, 0)], "glass_bottle phantom_membrane*2")
drink("tonic_war", "Боевой взвар", "Сила на 3 минуты", [("strength", 180, 0)], "glass_bottle nether_wart*3 spider_eye")
drink("tonic_luck", "Глоток удачи", "Удача на 10 минут", [("luck", 600, 0)], "glass_bottle emerald*2 golden_carrot")

# --- предметы со способностями (29), код в Relics.java
def relic(cid, item, name, text, ings):
    c = look(cid, name, text)
    c[MC + "custom_name"]["color"] = "light_purple"
    c[MC + "enchantment_glint_override"] = True
    if item not in ("fishing_rod", "iron_sword", "diamond_sword", "diamond_axe", "stone_sword", "iron_hoe",
                    "bow", "crossbow", "leather_boots", "golden_helmet", "iron_helmet"):
        c[MC + "max_stack_size"] = 1
    craft(cid, item, name, text, ings, components=c)

relic("grapple", "fishing_rod", "Крюк-кошка", "ПКМ: притягивает к блоку (до 32)", "fishing_rod iron_ingot*3 string*3")
relic("vampire_blade", "iron_sword", "Клинок вампира", "Убийство лечит 2 сердца", "iron_sword ghast_tear redstone_block*2")
relic("freeze_staff", "breeze_rod", "Посох заморозки", "ПКМ: замораживает мобов вокруг, 30 с", "breeze_rod blue_ice*4 diamond")
relic("golem_horn", "bone", "Рог стража", "ПКМ: железный голем на минуту, 3 мин", "bone iron_block*3 gold_block")
relic("magnet", "iron_nugget", "Магнит", "В руке: притягивает вещи. Присядь, чтобы выключить", "iron_ingot*4 redstone_block*2")
relic("blink_fang", "amethyst_shard", "Клык пустоты", "ПКМ: рывок вперёд на 12 блоков, 8 с", "amethyst_shard*2 ender_pearl*4")
relic("flame_staff", "blaze_rod", "Посох пламени", "ПКМ: огненная волна перед собой, 10 с", "blaze_rod*3 magma_cream*4")
relic("storm_rod", "prismarine_shard", "Жезл грозы", "ПКМ: молния по врагу под прицелом, 20 с", "prismarine_shard copper_block*3 lightning_rod")
relic("healer_censer", "honeycomb", "Кадило лекаря", "ПКМ: лечит всех игроков рядом, 45 с", "honeycomb*3 glistering_melon_slice*3 gold_ingot*2")
relic("gravity_orb", "heart_of_the_sea", "Гравитационная сфера", "ПКМ: стягивает врагов в точку, 20 с", "heart_of_the_sea obsidian*4")
relic("war_drum", "leather", "Боевой барабан", "ПКМ: сила и скорость отряду, 90 с", "leather*4 stick*2 gold_block")
relic("shadow_cloak", "phantom_membrane", "Плащ тени", "ПКМ: невидимость, мобы теряют цель, 60 с", "phantom_membrane*4 echo_shard")
relic("ore_rod", "stick", "Лоза рудоискателя", "ПКМ: находит руду в 12 блоках, 20 с", "stick*2 emerald*2 copper_ingot*3 redstone_block")
relic("phoenix_feather", "feather", "Перо феникса", "ПКМ: взлёт и плавное падение, 15 с", "feather*4 blaze_powder*4")
relic("death_compass", "clock", "Компас смерти", "ПКМ: к месту гибели (Верхний мир), 10 мин", "clock echo_shard ender_pearl*2")
relic("endless_loaf", "bread", "Бездонный каравай", "ПКМ: насыщает и не кончается, 30 с", "bread*4 golden_carrot*3 honey_bottle")
relic("chain_blade", "diamond_sword", "Клинок цепи", "Удар перескакивает на двух соседей", "diamond_sword iron_ingot*4 lapis_block")
relic("titan_axe", "diamond_axe", "Топор великана", "Удар подбрасывает врага", "diamond_axe iron_block*2 breeze_rod*2")
relic("venom_fang", "stone_sword", "Жало змеи", "Яд и слабость", "stone_sword fermented_spider_eye*3 spider_eye*3")
relic("soul_scythe", "iron_hoe", "Коса душ", "Убийство даёт щит и силу", "iron_hoe soul_sand*4 bone*4")
relic("swap_bow", "bow", "Лук перемещения", "Попадание меняет местами с целью, 6 с", "bow ender_pearl*3 amethyst_shard*2")
relic("burst_crossbow", "crossbow", "Разрывной арбалет", "Болт ранит всех вокруг цели", "crossbow gunpowder*5 blaze_powder*2")
relic("snare_bow", "bow", "Лук пут", "Стрела сковывает и подсвечивает", "bow cobweb*3 glow_ink_sac*2")
relic("frog_boots", "leather_boots", "Лягушачьи сапоги", "Высокий прыжок", "leather_boots slime_ball*4 rabbit_foot")
relic("miner_helm", "iron_helmet", "Каска проходчика", "Спешка II", "iron_helmet redstone_block*2 gold_ingot*3")
relic("storm_crown", "golden_helmet", "Венец бури", "При уроне отбрасывает врагов, 8 с", "golden_helmet breeze_rod*3 copper_block*2")
relic("sea_amulet", "nautilus_shell", "Амулет моря", "В руке: дыхание под водой", "nautilus_shell*3 prismarine_crystals*4")
relic("lava_charm", "magma_cream", "Оберег от лавы", "В руке: огнестойкость", "magma_cream*4 obsidian*3 gold_block")
relic("lucky_coin", "gold_nugget", "Монета удачи", "В руке: иногда изумруд за убийство", "gold_block*2 emerald*4")

for old in (DATA / "recipe").glob("c_*.json"):
    old.unlink()
assert len(crafts) == 65, len(crafts)
assert len({c[0] for c in crafts}) == 65

# порядок в /crafts: сначала предметы из Artifacts, потом способности, потом снаряжение и напитки
ORIGINAL = """moon_blade thunder_bow vein_pick wind_boots guard_totem hunter_beacon heart_kit executioner frost_blade
wither_sting giant_hammer guard_cuirass night_helmet runner_leggings salamander lumber_axe return_scroll frost_bomb
medkit berserk""".split()
order = ORIGINAL + [c[0] for c in crafts[36:]] + [c[0] for c in crafts[:36]]
# простые рецепты без особых свойств
write(DATA / "recipe/gunpowder.json", {
    "type": MC + "crafting_shapeless", "category": "misc",
    "ingredients": [MC + "flint", MC + "charcoal", MC + "bone_meal"],
    "result": {"id": MC + "gunpowder", "count": 2}})
order += ["gunpowder", "decoy_snowballs"]
(RES / "tacticalmobs/craftlist.txt").write_text("\n".join(order) + "\n", "utf-8")
# открывает все рецепты в книге рецептов
write(DATA / "advancement/unlock_crafts.json", {
    "criteria": {"tick": {"trigger": MC + "tick"}},
    "rewards": {"recipes": [f"tacticalmobs:{c}" for c in order]}})

# --- торги
XP = [2, 5, 10, 15, 30]
tags = {}

def trade(tag, tid, want, give, uses=12, xp=2, extra=None, components=None):
    wi, wn = stack(want)
    gi, gn = stack(give)
    assert wn <= 64 and gn <= 64, tid
    obj = {"wants": {"id": MC + wi, "count": wn}, "gives": {"id": MC + gi, "count": gn},
           "max_uses": uses, "reputation_discount": 0.05, "xp": xp}
    if extra:
        ei, en = stack(extra)
        obj["additional_wants"] = {"id": MC + ei, "count": en}
    if components:
        obj["gives"]["components"] = components
    write(DATA / "villager_trade" / f"{tid}.json", obj)
    tags.setdefault(tag, []).append("tacticalmobs:" + tid)

def em(n):
    return f"emerald*{n}"

# на уровень: (что хочет, что даёт); уровни 1..5 по две сделки
T = {
 "armorer": [("coal*12", "emerald"), (em(3), "chainmail_helmet"), ("copper_ingot*8", "emerald"), (em(8), "chainmail_chestplate"),
             (em(6), "shield"), ("iron_nugget*24", "emerald"), (em(14), "diamond_boots"), ("obsidian*4", "emerald*2"),
             (em(32), "diamond_chestplate"), (em(20), "turtle_helmet")],
 "butcher": [("egg*16", "emerald"), (em(1), "cooked_cod*6"), ("mutton*12", "emerald"), (em(2), "cooked_salmon*6"),
             ("cod*14", "emerald"), (em(2), "rabbit_stew"), ("rotten_flesh*24", "emerald"), (em(3), "cooked_beef*10"),
             (em(6), "golden_carrot*8"), (em(10), "cake*1")],
 "cartographer": [("compass", "emerald*2"), (em(2), "map*3"), ("clock", "emerald*3"), (em(5), "compass"),
             (em(4), "item_frame*4"), ("ink_sac*8", "emerald"), (em(8), "spyglass"), (em(3), "painting*3"),
             (em(16), "ender_pearl*6"), (em(20), "recovery_compass")],
 "cleric": [("bone*16", "emerald"), (em(1), "candle*4"), ("spider_eye*10", "emerald"), (em(3), "glass_bottle*12"),
             ("ghast_tear", "emerald*3"), (em(4), "blaze_powder*4"), (em(6), "golden_apple"), ("phantom_membrane*4", "emerald*2"),
             (em(24), "totem_of_undying"), (em(12), "experience_bottle*8")],
 "farmer": [("sweet_berries*20", "emerald"), (em(1), "bone_meal*8"), ("cocoa_beans*16", "emerald"), (em(3), "iron_hoe"),
             ("sugar_cane*20", "emerald"), (em(2), "honey_bottle*4"), (em(4), "hay_block*4"), ("honeycomb*8", "emerald*2"),
             (em(12), "golden_apple*2"), (em(8), "torchflower_seeds*2")],
 "fisherman": [("ink_sac*10", "emerald"), (em(2), "water_bucket"), ("kelp*24", "emerald"), (em(3), "lantern*4"),
             ("tropical_fish*6", "emerald*2"), (em(5), "name_tag"), (em(6), "nautilus_shell"), ("prismarine_crystals*8", "emerald*2"),
             (em(28), "heart_of_the_sea"), (em(36), "trident")],
 "fletcher": [("feather*24", "emerald"), (em(1), "torch*16"), ("bone*12", "emerald"), (em(2), "spectral_arrow*10"),
             ("string*20", "emerald"), (em(5), "crossbow"), ("gunpowder*10", "emerald*2"), (em(3), "firework_rocket*8"),
             (em(8), "spectral_arrow*32"), (em(4), "target*2")],
 "leatherworker": [("string*16", "emerald"), (em(2), "leather*4"), ("rotten_flesh*20", "emerald"), (em(4), "bundle"),
             (em(3), "item_frame*4"), ("white_wool*12", "emerald"), (em(8), "saddle"), ("rabbit_foot*2", "emerald*3"),
             (em(10), "lead*4"), (em(18), "iron_horse_armor")],
 "librarian": [("feather*20", "emerald"), (em(2), "lantern*2"), ("ink_sac*8", "emerald"), (em(3), "writable_book"),
             ("amethyst_shard*12", "emerald*2"), (em(4), "glowstone*4"), (em(8), "experience_bottle*6"), ("enchanted_book", "emerald*5"),
             (em(16), "name_tag*2"), (em(24), "experience_bottle*24")],
 "mason": [("cobblestone*32", "emerald"), (em(1), "bricks*12"), ("andesite*24", "emerald"), (em(1), "stone_bricks*16"),
             ("deepslate*24", "emerald"), (em(2), "deepslate_tiles*16"), (em(3), "tuff_bricks*16"), (em(4), "sea_lantern*4"),
             (em(6), "obsidian*4"), (em(10), "lodestone")],
 "shepherd": [("string*14", "emerald"), (em(1), "white_wool*4"), ("wheat*20", "emerald"), (em(2), "lead*2"),
             (em(2), "white_banner*3"), ("mutton*10", "emerald"), (em(3), "white_bed"), (em(2), "painting*4"),
             (em(6), "saddle"), (em(12), "golden_horse_armor")],
 "toolsmith": [("stick*48", "emerald"), (em(2), "shears"), ("copper_ingot*8", "emerald"), (em(3), "flint_and_steel"),
             (em(3), "bucket"), ("redstone*20", "emerald"), (em(5), "brush"), ("amethyst_shard*8", "emerald"),
             (em(20), "diamond_shovel"), (em(12), "anvil")],
 "weaponsmith": [("charcoal*14", "emerald"), (em(2), "stone_sword"), ("gold_ingot*4", "emerald*2"), (em(4), "iron_sword"),
             ("flint*20", "emerald"), (em(6), "crossbow"), (em(7), "iron_axe"), ("netherite_scrap", "emerald*12"),
             (em(22), "diamond_sword"), (em(48), "mace")],
}
for prof, rows in T.items():
    assert len(rows) == 10, prof
    for i, (want, give) in enumerate(rows):
        level = i // 2 + 1
        sells = want.startswith("emerald")
        trade(f"{prof}/level_{level}", f"{prof}/{level}_{i % 2 + 1}", want, give,
              uses=(3 if level == 5 else 12) if sells else 16, xp=XP[level - 1])

# дополнительные предложения: по две на уровень сверх основных
MORE = {
 "armorer": ["coal*20=emerald*2 em9=iron_boots", "iron_ingot*6=emerald*2 em12=iron_helmet", "gold_ingot*4=emerald*3 em18=iron_chestplate", "diamond=emerald*8 em22=diamond_helmet", "netherite_scrap=emerald*16 em30=diamond_leggings"],
 "butcher": ["chicken*14=emerald em2=cooked_chicken*8", "porkchop*10=emerald em3=cooked_porkchop*10", "rabbit*8=emerald em4=cooked_mutton*12", "leather*10=emerald*2 em5=pumpkin_pie*8", "bone*32=emerald*3 em14=golden_apple*2"],
 "cartographer": ["paper*24=emerald em3=compass", "glass_pane*16=emerald em6=clock", "map*4=emerald*2 em10=spyglass", "compass*2=emerald*5 em14=ender_eye*2", "ender_pearl*4=emerald*8 em40=elytra"],
 "cleric": ["rotten_flesh*20=emerald em2=redstone*12", "gold_ingot*3=emerald*2 em2=lapis_lazuli*12", "nether_wart*16=emerald*2 em5=glowstone_dust*12", "blaze_rod*3=emerald*4 em10=ender_pearl*4", "ender_pearl*3=emerald*6 em32=enchanted_golden_apple"],
 "farmer": ["wheat*18=emerald em2=bread*12", "carrot*20=emerald em3=apple*12", "potato*20=emerald em5=golden_carrot*10", "pumpkin*8=emerald*2 em6=cake", "melon*6=emerald*2 em20=golden_apple*5"],
 "fisherman": ["cod*10=emerald em2=fishing_rod", "salmon*10=emerald em3=cooked_salmon*10", "pufferfish*3=emerald*2 em6=turtle_scute*2", "prismarine_shard*10=emerald*3 em10=sponge*2", "nautilus_shell=emerald*6 em24=nautilus_shell*5"],
 "fletcher": ["stick*32=emerald em2=arrow*24", "flint*20=emerald em3=bow", "gravel*24=emerald em6=spectral_arrow*24", "spider_eye*10=emerald*2 em12=crossbow", "phantom_membrane*4=emerald*5 em20=firework_rocket*48"],
 "leatherworker": ["leather*8=emerald em3=leather_boots", "rabbit_hide*6=emerald em5=leather_chestplate", "white_wool*16=emerald*2 em6=bundle", "slime_ball*6=emerald*3 em12=saddle", "honeycomb*10=emerald*3 em24=diamond_horse_armor"],
 "librarian": ["paper*20=emerald em2=book*4", "book*6=emerald*2 em3=bookshelf*3", "lapis_lazuli*16=emerald*2 em6=name_tag", "diamond=emerald*9 em12=experience_bottle*16", "echo_shard=emerald*12 em40=totem_of_undying"],
 "mason": ["stone*32=emerald em1=clay*8", "granite*24=emerald em2=terracotta*16", "clay_ball*20=emerald em3=quartz_block*8", "quartz*16=emerald*3 em5=copper_block*4", "obsidian*3=emerald*4 em20=respawn_anchor"],
 "shepherd": ["white_wool*12=emerald em1=red_wool*4", "feather*20=emerald em3=string*16", "leather*8=emerald*2 em6=lead*4", "ink_sac*10=emerald*2 em8=name_tag", "gold_ingot*8=emerald*6 em16=diamond_horse_armor"],
 "toolsmith": ["coal*16=emerald*2 em4=iron_pickaxe", "iron_ingot*5=emerald*2 em5=iron_axe", "flint*24=emerald*2 em14=diamond_hoe", "diamond=emerald*9 em24=diamond_pickaxe", "netherite_scrap=emerald*16 em40=netherite_upgrade_smithing_template"],
 "weaponsmith": ["coal*18=emerald*2 em5=iron_axe", "iron_ingot*5=emerald*2 em8=shield", "string*24=emerald*2 em16=diamond_axe", "diamond=emerald*9 em26=diamond_sword", "blaze_rod*4=emerald*6 em48=trident"],
}

def side(spec):
    return "emerald*" + spec[2:] if spec.startswith("em") and spec[2:].isdigit() else spec

for prof, rows in MORE.items():
    for i, row in enumerate(rows):
        level = i + 1
        for k, deal in enumerate(row.split(" ")):
            want, give = (side(x) for x in deal.split("="))
            sells = want.startswith("emerald")
            trade(f"{prof}/level_{level}", f"{prof}/{level}_{k + 3}", want, give,
                  uses=(3 if level == 5 else 12) if sells else 16, xp=XP[level - 1])

def mod_item(recipe):
    res = json.loads((DATA / "recipe" / f"{recipe}.json").read_text("utf-8"))["result"]
    return res["id"][10:], res["components"]

# предметы мода у мастеров: берём готовый результат рецепта
for prof, level, recipe, price in [
        ("armorer", 3, "blast_vest", 36), ("armorer", 4, "miner_helm", 30), ("armorer", 5, "storm_crown", 48),
        ("butcher", 3, "tonic_heart", 8), ("butcher", 5, "endless_loaf", 40),
        ("cartographer", 4, "ore_rod", 32), ("cartographer", 5, "death_compass", 48),
        ("cleric", 3, "tonic_life", 10), ("cleric", 5, "healer_censer", 44), ("cleric", 5, "blink_fang", 40),
        ("farmer", 3, "tonic_speed", 6), ("farmer", 5, "lucky_coin", 36),
        ("fisherman", 4, "grapple", 28), ("fisherman", 5, "sea_amulet", 32),
        ("fletcher", 3, "ranger_bow", 24), ("fletcher", 4, "snare_bow", 30), ("fletcher", 5, "swap_bow", 44),
        ("leatherworker", 4, "frog_boots", 30), ("leatherworker", 5, "war_drum", 40),
        ("librarian", 3, "tonic_owl", 8), ("librarian", 5, "storm_rod", 56),
        ("mason", 4, "magnet", 28), ("mason", 5, "lava_charm", 40),
        ("shepherd", 4, "phoenix_feather", 30), ("shepherd", 5, "shadow_cloak", 48),
        ("toolsmith", 3, "miner_pick", 24), ("toolsmith", 5, "golem_horn", 56),
        ("weaponsmith", 3, "undead_bane", 22), ("weaponsmith", 4, "vampire_blade", 40),
        ("weaponsmith", 5, "chain_blade", 52)]:
    item, comp = mod_item(recipe)
    trade(f"{prof}/level_{level}", f"{prof}/{level}_{recipe}", em(price), item, uses=1 if price >= 40 else 2,
          xp=XP[level - 1], components=comp)

# странствующий торговец
for i, (want, give) in enumerate([(em(2), "glow_berries*8"), (em(3), "honey_bottle*4"), (em(4), "lantern*6"), (em(5), "lead*3"),
                                  (em(4), "spectral_arrow*16"), (em(3), "cobweb*4"), (em(6), "experience_bottle*4"), (em(2), "torch*32")]):
    trade("wandering_trader/common", f"wandering_trader/common_{i + 1}", want, give, uses=6)
for i, (want, give) in enumerate([(em(12), "name_tag*2"), (em(16), "saddle"), (em(20), "golden_apple*3"), (em(24), "echo_shard"),
                                  (em(30), "totem_of_undying"), (em(10), "ender_pearl*4")]):
    trade("wandering_trader/uncommon", f"wandering_trader/uncommon_{i + 1}", want, give, uses=2)
for i, (want, give) in enumerate([("rotten_flesh*32", "emerald*2"), ("bone*24", "emerald*2"),
                                  ("gunpowder*8", "emerald*2"), ("spider_eye*12", "emerald*2")]):
    trade("wandering_trader/buying", f"wandering_trader/buying_{i + 1}", want, give, uses=4)

for i, (want, give) in enumerate([(em(5), "cherry_sapling*2"), (em(6), "mangrove_propagule*4"), (em(4), "sea_pickle*4"),
                                  (em(8), "experience_bottle*10"), (em(6), "golden_carrot*10"), (em(3), "arrow*32")]):
    trade("wandering_trader/common", f"wandering_trader/common_{i + 9}", want, give, uses=6)
for i, (want, give) in enumerate([(em(48), "enchanted_golden_apple"), (em(16), "netherite_scrap"), (em(64), "elytra"),
                                  (em(24), "shulker_shell*2"), (em(40), "trident"), (em(20), "diamond*4")]):
    trade("wandering_trader/uncommon", f"wandering_trader/uncommon_{i + 7}", want, give, uses=1)
for i, (recipe, price) in enumerate([("grapple", 32), ("magnet", 34), ("phoenix_feather", 36), ("freeze_staff", 52),
                                     ("flame_staff", 46), ("gravity_orb", 54), ("titan_axe", 50), ("venom_fang", 26),
                                     ("soul_scythe", 30), ("burst_crossbow", 44)]):
    item, comp = mod_item(recipe)
    trade("wandering_trader/uncommon", f"wandering_trader/relic_{i + 1}", em(price), item, uses=1, components=comp)
for i, (want, give) in enumerate([("string*24", "emerald*3"), ("ender_pearl*2", "emerald*6"), ("phantom_membrane*3", "emerald*5"),
                                  ("iron_ingot*8", "emerald*4"), ("blaze_rod*2", "emerald*5")]):
    trade("wandering_trader/buying", f"wandering_trader/buying_{i + 5}", want, give, uses=6)

# свои торги заменяют ванильные; у библиотекаря и картографа дополняют, чтобы не пропали книги и карты
for tag, values in tags.items():
    keep = tag.startswith(("librarian/", "cartographer/"))
    obj = {"values": values} if keep else {"replace": True, "values": values}
    write(RES / "data/minecraft/tags/villager_trade" / f"{tag}.json", obj)

for name, amount in [("common", 8), ("uncommon", 4), ("buying", 4)]:
    key = f"wandering_trader/{name}"
    write(RES / "data/minecraft/trade_set" / f"{key}.json",
          {"trades": f"#minecraft:{key}", "amount": amount, "random_sequence": f"minecraft:trade_set/{key}"})

for prof in T:
    for level in range(1, 6):
        key = f"{prof}/level_{level}"
        write(RES / "data/minecraft/trade_set" / f"{key}.json",
              {"trades": f"#minecraft:{key}", "amount": 4, "random_sequence": f"minecraft:trade_set/{key}"})
print("крафтов", len(crafts), "сделок", sum(map(len, tags.values())))

# тематические рецепты и подсказки поверх сгенерированных
import runpy
runpy.run_path(str(Path(__file__).with_name("rework_crafts.py")))
