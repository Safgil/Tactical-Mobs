#!/usr/bin/env python3
"""Тематические рецепты и подсказки для /crafts. Главный источник ингредиентов:
gen_content.py и gen_crafts100_stage4.py в конце запускают этот скрипт.
Запуск из корня проекта: python3 tools/rework_crafts.py"""
import json
from collections import Counter
from pathlib import Path

RES = Path(__file__).resolve().parent.parent / "src/main/resources"
DATA = RES / "data/tacticalmobs"
SHARDS = {"lunar_shard", "ember_ruby", "storm_crystal", "frost_sapphire", "void_core", "life_amber"}

def ing(spec):
    out = []
    for part in spec.split():
        name, _, n = part.partition("*")
        ns = "tacticalmobs:" if name in SHARDS else "minecraft:"
        out += [ns + name] * int(n or 1)
    return out

R = {}
def table(text):
    for line in text.strip().splitlines():
        cid, spec = line.split(":", 1)
        assert cid.strip() not in R, cid
        R[cid.strip()] = spec.strip()

# --- кирки, топоры, оружие (этапы 1–3)
table("""
crystal_pickaxe: diamond_pickaxe lunar_shard*2 amethyst_block*2 spyglass
abyss_pickaxe: diamond_pickaxe void_core lunar_shard crying_obsidian*2 sculk_catalyst
golden_luck_pickaxe: golden_pickaxe life_amber*2 storm_crystal rabbit_foot raw_gold_block
emerald_pickaxe: diamond_pickaxe emerald_block*2 life_amber*2 moss_block
storm_pickaxe: diamond_pickaxe storm_crystal*3 lightning_rod copper_block
ice_pickaxe: diamond_pickaxe frost_sapphire*2 blue_ice*3 powder_snow_bucket
destroyer_pickaxe: diamond_pickaxe ember_ruby*2 void_core tnt*3 piston
rune_pickaxe: iron_pickaxe lunar_shard*2 life_amber lapis_block*2 book
lumber_axe: diamond_axe life_amber*2 stripped_oak_log*2 honeycomb*2 shears
earthquake_shovel: diamond_shovel storm_crystal*2 ember_ruby dripstone_block*3 tnt
inferno_blade: diamond_sword ember_ruby*3 blaze_rod*2 magma_block fire_charge
frost_blade: diamond_sword frost_sapphire*3 packed_ice*2 snowball*2
void_sword: diamond_sword void_core lunar_shard*2 obsidian*2 ender_eye
storm_katana: iron_sword storm_crystal*3 breeze_rod lightning_rod string
blood_blade: diamond_sword ember_ruby*2 void_core redstone_block nether_wart*2 fermented_spider_eye
emerald_sword: diamond_sword emerald_block*2 life_amber*2 flint*2
colossus_sword: netherite_sword ember_ruby*2 storm_crystal*2 anvil polished_deepslate*2
soul_reaver: diamond_sword void_core*2 soul_lantern soul_soil*2 wither_skeleton_skull
shadow_daggers: iron_sword*2 void_core lunar_shard phantom_membrane*2 black_dye
dragon_blade: netherite_sword ember_ruby*3 void_core dragon_breath*2 blaze_rod
titan_hammer: mace storm_crystal*2 ember_ruby*2 anvil iron_block*2 stick
berserker_axe: iron_axe ember_ruby*3 goat_horn porkchop*2
thunder_hammer: mace storm_crystal*3 lightning_rod*2 copper_block stick
reaper_scythe: iron_hoe void_core life_amber*2 bone_block*2 wither_rose
hunter_spear: trident life_amber*2 lunar_shard*2 lead feather
wanderer_boomerang: life_amber*2 bamboo_block*3 leather string
destroyer_crossbow: crossbow ember_ruby*2 storm_crystal*2 piston tripwire_hook iron_block
ghost_bow: bow lunar_shard*3 phantom_membrane*2 echo_shard
poison_dagger: iron_sword life_amber pufferfish spider_eye*2 slime_ball
wind_staff: lunar_shard*2 breeze_rod*2 feather*2 phantom_membrane
""")

# --- комплекты брони: общая основа комплекта + своя деталь на каждую часть
SLOTS = ("helmet", "chestplate", "leggings", "boots")
SETS = {
    "dragon": ("diamond", "ember_ruby*2", ("fire_charge*2", "magma_block*3", "blaze_rod*2", "magma_cream*2")),
    "ice": ("diamond", "frost_sapphire*2", ("blue_ice", "powder_snow_bucket", "packed_ice*3", "snow_block*2 leather")),
    "berserker": ("iron", "ember_ruby*2", ("goat_horn", "porkchop*3", "redstone_block*2", "blaze_powder*3")),
    "shadow": ("chainmail", "void_core", ("phantom_membrane*2 ink_sac", "black_wool*3", "echo_shard", "white_wool*2 black_dye")),
    "guardian": ("iron", "frost_sapphire storm_crystal", ("lantern obsidian", "shield obsidian", "obsidian*2 iron_block", "anvil")),
    "hunter": ("leather", "life_amber", ("spider_eye*2 feather", "arrow*4 string*2", "lead bone*2", "rabbit_hide*3")),
    "mage": ("golden", "lunar_shard*2", ("amethyst_shard*3", "enchanted_book", "glowstone*2", "ender_pearl*2")),
    "void": ("diamond", "void_core*2", ("ender_eye", "crying_obsidian*3", "netherite_scrap", "chorus_fruit*3")),
    "explorer": ("leather", "lunar_shard life_amber", ("spyglass", "bundle", "map compass", "rabbit_foot sugar*2")),
    "phoenix": ("netherite", "ember_ruby*3 void_core", ("golden_carrot*2 feather", "totem_of_undying", "ghast_tear*2", "blaze_rod*3")),
}
for name, (mat, core, extra) in SETS.items():
    for slot, x in zip(SLOTS, extra):
        R[f"{name}_armor_{slot}"] = f"{mat}_{slot} {core} {x}"

# --- тотемы, амулеты, реликвии, зелья, гранаты
table("""
second_chance_totem: totem_of_undying life_amber*2 golden_apple rabbit_foot
speed_totem: storm_crystal*2 lunar_shard sugar*2 rabbit_foot gold_ingot breeze_rod
vampire_totem: ember_ruby*2 lunar_shard fermented_spider_eye ghast_tear redstone_block
thunder_totem: storm_crystal*3 lunar_shard lightning_rod copper_block gold_ingot
immortal_totem: frost_sapphire life_amber turtle_scute*2 golden_apple obsidian
luck_amulet: life_amber*2 rabbit_foot emerald*3 gold_nugget iron_chain
miner_amulet: lunar_shard*2 glow_ink_sac golden_carrot raw_iron_block iron_chain
traveler_amulet: lunar_shard frost_sapphire phantom_membrane*2 slime_ball iron_chain
hunter_amulet: life_amber storm_crystal spyglass glow_berries*2 iron_chain
reflection_amulet: frost_sapphire*2 amethyst_block glass*2 iron_chain shield
time_stop_watch: frost_sapphire*3 void_core clock cobweb*3
teleport_crystal: lunar_shard*2 ender_pearl*2 amethyst_shard*3 popped_chorus_fruit
gravity_sphere: void_core*2 heart_of_the_sea iron_block*2 ender_eye
repulsion_sphere: storm_crystal*2 frost_sapphire slime_block*2 piston*2 breeze_rod
hourglass: lunar_shard*2 void_core clock sand*2 glass*2
deception_mirror: lunar_shard*2 void_core glass_pane*3 armor_stand ink_sac
soul_lantern: soul_lantern void_core frost_sapphire soul_sand*2 bone*2
instability_cube: ember_ruby storm_crystal frost_sapphire tnt redstone_block note_block
rebirth_crystal: life_amber*2 lunar_shard amethyst_block experience_bottle*3
invisibility_rune: void_core lunar_shard fermented_spider_eye glass phantom_membrane deepslate
giant_potion: glass_bottle ember_ruby life_amber red_mushroom_block*2 cooked_beef*2
lightning_speed_potion: glass_bottle storm_crystal sugar*3 breeze_rod
vampirism_potion: glass_bottle ember_ruby fermented_spider_eye beef redstone*2
stone_skin_potion: glass_bottle frost_sapphire turtle_scute cobbled_deepslate*3
night_hunter_potion: glass_bottle lunar_shard golden_carrot spider_eye glow_berries
freeze_grenade: frost_sapphire snow_block*2 gunpowder string
chaos_grenade: void_core gunpowder*2 slime_ball glowstone_dust redstone
smoke_bomb: lunar_shard gunpowder charcoal*3 cobweb paper
fire_bomb: ember_ruby gunpowder*2 blaze_powder glass_bottle coal
return_scroll: paper*3 lunar_shard ender_pearl ink_sac feather
hunter_compass: compass storm_crystal rotten_flesh*2 spider_eye bone
treasure_compass: compass life_amber*2 map gold_block
traveler_backpack: chest leather*4 life_amber*2 string*2
endless_flask: glass_bottle water_bucket frost_sapphire*2 nautilus_shell prismarine_crystals*2
""")

# --- активные артефакты и именное оружие
table("""
grapple: fishing_rod tripwire_hook storm_crystal iron_chain*2 lead
moon_blade: diamond_sword amethyst_block*2 ghast_tear clock glowstone*2
thunder_bow: bow lightning_rod*2 copper_block*2 breeze_rod
vein_pick: diamond_pickaxe netherite_scrap*2 redstone_block*2 tnt spyglass
wind_boots: diamond_boots breeze_rod*3 phantom_membrane*2 wind_charge*2
guard_totem: echo_shard totem_of_undying gold_block*2 shield iron_block*2
hunter_beacon: compass glowstone*2 ender_eye bell copper_ingot*2
heart_kit: brick*2 iron_block*2 golden_apple diamond honeycomb*2
executioner: iron_axe diamond*2 bone_block*2 anvil wither_rose
wither_sting: iron_sword wither_rose wither_skeleton_skull coal_block*2 fermented_spider_eye
giant_hammer: mace netherite_scrap*2 iron_block*3 polished_blackstone*2
guard_cuirass: diamond_chestplate netherite_scrap*2 obsidian*2 shield armadillo_scute*2
night_helmet: iron_helmet lunar_shard*2 golden_carrot*2 glow_ink_sac*2 tinted_glass
runner_leggings: iron_leggings storm_crystal*2 sugar*3 rabbit_hide*2
salamander: golden_chestplate ember_ruby*2 magma_block*2 blaze_rod netherrack*2
frost_bomb: prismarine_shard packed_ice*2 powder_snow_bucket gunpowder*2 snowball*2
medkit: paper*2 golden_apple glistering_melon_slice*2 honey_bottle white_wool
berserk: nether_wart*2 blaze_powder*2 sugar redstone beef
vampire_blade: iron_sword ghast_tear*2 redstone_block spider_eye*2 fermented_spider_eye
freeze_staff: breeze_rod blue_ice*3 diamond powder_snow_bucket
golem_horn: goat_horn iron_block*3 carved_pumpkin gold_block poppy
magnet: iron_block iron_ingot*2 redstone_block*2 compass*2
blink_fang: amethyst_shard*2 ender_pearl*3 ender_eye
flame_staff: blaze_rod*3 magma_block*2 fire_charge*2 gold_ingot
storm_rod: lightning_rod copper_block*3 prismarine_crystals*2 breeze_rod
healer_censer: honeycomb*2 glistering_melon_slice*2 gold_ingot*2 lantern flowering_azalea ghast_tear
gravity_orb: heart_of_the_sea obsidian*4 ender_pearl*2
war_drum: leather*4 stick*2 gold_block goat_horn note_block
shadow_cloak: phantom_membrane*4 echo_shard black_wool*3
ore_rod: stick*2 emerald*2 copper_block amethyst_shard*2 redstone_block
phoenix_feather: feather*3 blaze_powder*3 ghast_tear golden_carrot
death_compass: recovery_compass ender_pearl*2 soul_lantern
endless_loaf: hay_block*2 golden_carrot*3 honey_bottle cake
chain_blade: diamond_sword iron_chain*4 lapis_block copper_block
titan_axe: diamond_axe iron_block*2 breeze_rod*2 anvil
venom_fang: stone_sword fermented_spider_eye*3 pufferfish*2 moss_block
soul_scythe: iron_hoe soul_soil*3 bone_block*2 soul_lantern
swap_bow: bow ender_pearl*3 amethyst_block popped_chorus_fruit*2
burst_crossbow: crossbow tnt*2 blaze_powder*2 firework_rocket*3
snare_bow: bow cobweb*3 glow_ink_sac*2 vine*2
frog_boots: leather_boots slime_block*2 rabbit_foot lily_pad*3
miner_helm: iron_helmet redstone_block*2 gold_ingot*2 lantern cocoa_beans*2
storm_crown: golden_helmet breeze_rod*3 copper_block*2 lightning_rod
sea_amulet: nautilus_shell*2 prismarine_crystals*3 kelp*2 iron_chain
lava_charm: magma_cream*3 obsidian gold_block netherrack iron_chain
lucky_coin: gold_block*2 emerald*3 rabbit_foot
""")

# --- зачарованное снаряжение
table("""
undead_bane: iron_sword bone_block*2 gold_ingot*2 glowstone
spider_cutter: iron_sword string*3 fermented_spider_eye shears
flame_saber: golden_sword blaze_rod*2 magma_cream*2 flint_and_steel
hunter_blade: diamond_sword emerald*3 rabbit_foot lead
sweeper: iron_sword feather*3 iron_ingot*2 iron_hoe
butcher_axe: iron_axe leather*3 flint*2 smoker
miner_pick: iron_pickaxe redstone_block*2 iron_ingot*2 lantern
lucky_pick: diamond_pickaxe lapis_block*3 emerald*2 rabbit_foot
gentle_pick: golden_pickaxe slime_ball*3 honeycomb*2 white_wool
digger_shovel: iron_shovel sugar*3 redstone_block flint
ranger_bow: bow string*3 flint*2 spyglass
ember_bow: bow blaze_powder*3 magma_cream fire_charge
volley_crossbow: crossbow iron_ingot*3 redstone_block tripwire_hook*2
piercer: crossbow iron_block copper_ingot*3 pointed_dripstone*3
sea_spear: trident prismarine_crystals*4 prismarine_shard*2 nautilus_shell
meteor_mace: mace breeze_rod*3 magma_block*2 raw_iron_block
bulwark: shield obsidian*2 iron_block*2 turtle_scute
guard_helm: iron_helmet iron_ingot*3 flint*2 bell
blast_vest: iron_chestplate obsidian*2 slime_ball*2 sand*2 gunpowder
thorn_mail: iron_chestplate prismarine_shard*4 cactus*3
fire_legs: iron_leggings magma_cream*3 nether_brick*3
shadow_legs: diamond_leggings echo_shard white_wool*3 ink_sac*2
soft_boots: leather_boots feather*3 soul_sand*2 hay_block
diver_helm: turtle_helmet glow_ink_sac*2 pufferfish prismarine_crystals*2
jumper_boots: iron_boots slime_block*2 life_amber*2 rabbit_foot
thunderstep_boots: golden_boots storm_crystal*3 copper_block*2 wind_charge
hunter_mask: leather_helmet skeleton_skull ember_ruby lunar_shard spyglass
underwater_rebreather: turtle_helmet frost_sapphire*2 heart_of_the_sea kelp*3
""")

# --- напитки
table("""
tonic_speed: glass_bottle sugar*3 honey_bottle cocoa_beans
tonic_miner: glass_bottle cocoa_beans*2 glowstone_dust raw_copper*2 sweet_berries
tonic_stone: glass_bottle clay_ball*3 cobbled_deepslate*2 iron_nugget*2
tonic_owl: glass_bottle carrot*3 glow_berries*2 spider_eye
tonic_life: glass_bottle ghast_tear sweet_berries*3 glistering_melon_slice
tonic_heart: glass_bottle cooked_beef*2 golden_apple
tonic_fire: glass_bottle magma_cream blaze_powder crimson_fungus*2
tonic_sea: glass_bottle kelp*3 pufferfish prismarine_crystals
tonic_leap: glass_bottle slime_ball*2 rabbit_foot brown_mushroom
tonic_ghost: glass_bottle phantom_membrane*2 fermented_spider_eye
tonic_war: glass_bottle nether_wart*2 blaze_powder porkchop spider_eye
tonic_luck: glass_bottle emerald*2 golden_carrot lily_of_the_valley*2
""")

# --- забавные и эпические (этап 4)
table("""
wanderer_cloak: lunar_shard life_amber phantom_membrane*2 leather*2 white_wool
potato_cannon: dispenser potato*3 ember_ruby iron_block flint_and_steel
chicken_staff: life_amber*2 stick egg*2 feather wheat_seeds*3
apocalypse_horn: goat_horn void_core ember_ruby*2 wither_skeleton_skull rotten_flesh*3
bad_luck_hat: leather_helmet void_core life_amber rabbit_foot fermented_spider_eye
creeper_remote: storm_crystal*2 creeper_head redstone_block repeater*2
magnetic_boot: iron_boots storm_crystal*2 frost_sapphire compass redstone_block*2
chaos_fishing_rod: fishing_rod void_core frost_sapphire*2 nautilus_shell pufferfish
cursed_bell: bell void_core*2 ember_ruby soul_soil*3 rotten_flesh*2
villager_mask: leather_helmet life_amber*3 emerald_block paper*2
surprise_bag: bundle lunar_shard storm_crystal life_amber cake firework_rocket*2
excalibur: netherite_sword lunar_shard*3 void_core*2 gold_block*2 nether_star
dragon_heart: dragon_head ember_ruby*4 void_core*2 golden_apple*2
eternity_shield: shield frost_sapphire*4 void_core*2 heavy_core crying_obsidian
overlord_crown: golden_helmet storm_crystal*2 life_amber*3 void_core bone_block lead
time_sphere: clock nether_star lunar_shard*3 void_core*2 recovery_compass
phoenix_wings: elytra ember_ruby*4 life_amber*2 totem_of_undying feather
cataclysm_staff: breeze_rod nether_star ember_ruby*2 storm_crystal*2 frost_sapphire*2 end_rod
dimension_blade: netherite_sword void_core*3 lunar_shard*2 ender_eye*2 crying_obsidian
cosmos_shard: nether_star lunar_shard ember_ruby storm_crystal frost_sapphire void_core life_amber spyglass
absolute_totem: totem_of_undying nether_star void_core*3 life_amber*3 frost_sapphire
""")

# --- подсказки: новые бафы (реализованы в GearPerks и JSON напитков)
def armor(name, part, full):
    return {f"{name}_armor_{s}": [part, "Комплект 4/4: " + full] for s in SLOTS}

LORE = {}
LORE.update(armor("dragon", "-15% урона от огня", "присядь — огненное кольцо (15 с)"))
LORE.update(armor("ice", "Замедляет атакующих", "при малом здоровье замораживает всех вокруг (60 с)"))
LORE.update(armor("berserker", "+10% урона ниже половины здоровья", "убийства копят ярость до +30% урона и лечат"))
LORE.update(armor("shadow", "С 2 частями: невидимость после убийства", "удар из невидимости или приседа ×1,5 (8 с)"))
LORE.update(armor("guardian", "-12% урона от взрывов", "присядь — защита тебе и союзникам рядом"))
LORE.update(armor("hunter", "+5% урона; с 2 частями скорость", "удар помечает врага: свечение и +15% урона"))
LORE.update(armor("mage", "-8% перезарядки", "удар выпускает искру в соседнего врага (2 с)"))
LORE.update(armor("void", "Меньше отбрасывания", "вытаскивает из пустоты (5 мин); удар подбрасывает (6 с)"))
LORE.update(armor("explorer", "С 2 частями: скорость и ночное зрение", "спешка, высокий прыжок, быстрое плавание"))
LORE.update(armor("phoenix", "-10% урона от огня", "спасает от смерти (10 мин), поджигает атакующих"))

perk = {
 "guard_totem": "Спасения мода: не чаще раза в 5 минут",
 "absolute_totem": "Спасения мода: не чаще раза в 5 минут",
 "undead_bane": "Убийство нежити лечит сердце",
 "spider_cutter": "Яд тебя не берёт; пауки вязнут",
 "flame_saber": "Горящий враг при смерти поджигает соседей",
 "hunter_blade": "Убийство немного насыщает",
 "sweeper": "Убийство даёт рывок скорости",
 "butcher_axe": "Иногда с добычи падает стейк",
 "miner_pick": "Камень иногда даёт спешку",
 "lucky_pick": "Руда иногда дарит изумруд",
 "gentle_pick": "Иногда восстанавливает прочность",
 "digger_shovel": "Находит клады в земле и песке",
 "ranger_bow": "Чем дальше цель, тем больнее (до +30%)",
 "ember_bow": "Попадание поджигает врагов рядом",
 "volley_crossbow": "Попадание ускоряет стрелка",
 "piercer": "Ослабляет и подсвечивает цель",
 "sea_spear": "+40% урона в воде и под дождём",
 "meteor_mace": "Убийство даёт сопротивление",
 "bulwark": "Присядь со щитом в руке: сопротивление",
 "guard_helm": "Присядь: враги вокруг подсвечиваются",
 "blast_vest": "Пережив взрыв, восстанавливаешься",
 "thorn_mail": "Нападающий слабеет",
 "fire_legs": "В огне и лаве ты быстрее",
 "shadow_legs": "Присядь: 3 с невидимости (20 с)",
 "soft_boots": "Шаги и падения почти не слышны мобам",
 "diver_helm": "Под водой: зрение и скорость плавания",
 "speed_totem": "Скорость II и прыжок; после удара по тебе III на 3 с",
 "vampire_totem": "Вампиризм; при полном здоровье даёт щит",
 "vampirism_potion": "Удары лечат тебя и союзников рядом, 90 с",
 "frog_boots": "Высокий прыжок и быстрое плавание",
 "immortal_totem": "Сопротивление; при малом здоровье III (60 с)",
 "miner_amulet": "Под землёй: зрение и спешка",
 "hunter_amulet": "Подсветка мобов и +15% урона по ним",
 "traveler_amulet": "Нет урона от падения, быстрое плавание",
 "luck_amulet": "Удача и редкий дроп",
 "giant_potion": "Великан: сила, +сопротивление",
 "lightning_speed_potion": "Скорость III и спешка",
 "stone_skin_potion": "Сопротивление II и огнестойкость",
 "night_hunter_potion": "Зрение, скорость и сила",
}

# напитки: (эффект, секунды, усиление) и подпись
TONICS = {
 "tonic_speed": ([("speed", 180, 1), ("jump_boost", 180, 0)], "Скорость II и прыжок, 3 мин"),
 "tonic_miner": ([("haste", 300, 1), ("night_vision", 300, 0)], "Спешка II и ночное зрение, 5 мин"),
 "tonic_stone": ([("resistance", 120, 0), ("absorption", 120, 0)], "Сопротивление и поглощение, 2 мин"),
 "tonic_owl": ([("night_vision", 600, 0), ("slow_falling", 600, 0)], "Ночное зрение и мягкое падение, 10 мин"),
 "tonic_life": ([("regeneration", 30, 1), ("instant_health", 1, 0)], "Лечит сразу и регенерация II, 30 с"),
 "tonic_heart": ([("absorption", 180, 1), ("health_boost", 180, 1)], "Поглощение и +4 сердца, 3 мин"),
 "tonic_fire": ([("fire_resistance", 300, 0), ("strength", 60, 0)], "Огнестойкость 5 мин, сила 1 мин"),
 "tonic_sea": ([("water_breathing", 480, 0), ("dolphins_grace", 480, 0)], "Дыхание и быстрое плавание, 8 мин"),
 "tonic_leap": ([("jump_boost", 180, 1), ("slow_falling", 180, 0)], "Высокий прыжок без разбитых ног, 3 мин"),
 "tonic_ghost": ([("invisibility", 120, 0), ("speed", 120, 0)], "Невидимость и скорость, 2 мин"),
 "tonic_war": ([("strength", 180, 0), ("speed", 180, 0), ("resistance", 30, 0)], "Сила и скорость 3 мин, щит 30 с"),
 "tonic_luck": ([("luck", 600, 0), ("hero_of_the_village", 600, 0)], "Удача и скидки у жителей, 10 мин"),
}
for k, (_, text) in TONICS.items():
    perk[k] = text

# у этих новая подсказка заменяет старую, у остальных добавляется второй строкой
REPLACE = {"speed_totem", "immortal_totem", "miner_amulet", "hunter_amulet", "traveler_amulet", "luck_amulet",
           "giant_potion", "lightning_speed_potion", "stone_skin_potion", "night_hunter_potion", "vampire_totem", "vampirism_potion", "frog_boots"}

def line(text, color):
    return {"text": text, "italic": False, "color": color}

def patch(node):
    """Обновляет подсказки и эффекты везде, где лежит копия предмета (рецепты, торги, добыча)."""
    changed = False
    if isinstance(node, dict):
        cid = (node.get("minecraft:custom_data") or {})
        cid = cid.get("tm_unique") if isinstance(cid, dict) else None
        if cid and "minecraft:lore" in node:
            old = node["minecraft:lore"]
            new = old
            if cid in LORE:
                new = [line(LORE[cid][0], "gray"), line(LORE[cid][1], "gold")]
            elif cid in TONICS:
                new = [line(TONICS[cid][1], "gray")]
                node["minecraft:potion_contents"] = {"custom_effects": [
                    {"id": "minecraft:" + e, "duration": s * 20, "amplifier": a} for e, s, a in TONICS[cid][0]]}
                changed = True
            elif cid in REPLACE:
                new = [line(perk[cid], "gray")]
            elif cid in perk:
                new = [old[0], line(perk[cid], "gold")]
            if new != old:
                node["minecraft:lore"] = new
                changed = True
        for v in node.values():
            changed |= patch(v)
    elif isinstance(node, list):
        for v in node:
            changed |= patch(v)
    return changed

def write(path, obj):
    path.write_text(json.dumps(obj, ensure_ascii=False, indent=2) + "\n", "utf-8")

# --- цепочки (unique:предмет) и трофеи редких мобов (unique:part_*): только /crafts.
# Верстак уникальные предметы не принимает, поэтому такие рецепты для него отключены.
CHAINS = {}
for text in """
excalibur: unique:hunter_blade unique:part_rider netherite_ingot nether_star lunar_shard*3 void_core*2 gold_block*2
wind_boots: unique:soft_boots diamond*4 breeze_rod*3 phantom_membrane*2 wind_charge*2
thunderstep_boots: unique:jumper_boots golden_boots storm_crystal*3 copper_block*2 wind_charge
giant_hammer: unique:meteor_mace netherite_scrap*2 iron_block*3 polished_blackstone*2
titan_axe: unique:butcher_axe diamond*3 iron_block*2 breeze_rod*2 anvil
titan_hammer: mace unique:part_rider storm_crystal*2 ember_ruby*2 anvil iron_block*2
vein_pick: unique:miner_pick diamond*3 netherite_scrap*2 redstone_block*2 tnt spyglass
destroyer_pickaxe: unique:lucky_pick ember_ruby*2 void_core tnt*3 piston
moon_blade: unique:undead_bane diamond*2 amethyst_block*2 ghast_tear clock glowstone*2
venom_fang: unique:spider_cutter fermented_spider_eye*3 pufferfish*2 moss_block
inferno_blade: unique:flame_saber diamond*2 ember_ruby*3 blaze_rod*2 magma_block fire_charge
ghost_bow: unique:ranger_bow lunar_shard*3 phantom_membrane*2 echo_shard
thunder_bow: unique:ember_bow lightning_rod*2 copper_block*2 breeze_rod
burst_crossbow: unique:volley_crossbow tnt*2 blaze_powder*2 firework_rocket*3
destroyer_crossbow: unique:piercer ember_ruby*2 storm_crystal*2 piston tripwire_hook iron_block
hunter_spear: unique:sea_spear life_amber*2 lunar_shard*2 lead feather
guard_cuirass: unique:thorn_mail diamond*4 netherite_scrap*2 obsidian*2 armadillo_scute*2
eternity_shield: unique:bulwark unique:part_guardian frost_sapphire*4 void_core*2 heavy_core
underwater_rebreather: unique:diver_helm frost_sapphire*2 heart_of_the_sea kelp*3
blood_blade: unique:vampire_blade diamond*2 ember_ruby*2 void_core redstone_block nether_wart*2
reaper_scythe: unique:soul_scythe void_core life_amber*2 bone_block*2 wither_rose
phoenix_wings: unique:phoenix_feather elytra ember_ruby*4 life_amber*2 totem_of_undying
absolute_totem: unique:guard_totem unique:part_necro totem_of_undying nether_star void_core*3 life_amber*3 frost_sapphire
apocalypse_horn: unique:part_bellringer goat_horn void_core ember_ruby*2 wither_skeleton_skull rotten_flesh*3
cursed_bell: unique:part_bellringer bell void_core*2 ember_ruby soul_soil*3 rotten_flesh*2
shadow_cloak: unique:part_thief phantom_membrane*4 echo_shard black_wool*3
surprise_bag: unique:part_thief bundle lunar_shard storm_crystal life_amber cake firework_rocket*2
deception_mirror: unique:part_double lunar_shard*2 void_core glass_pane*3 armor_stand ink_sac
time_sphere: unique:part_double clock nether_star lunar_shard*3 void_core*2 recovery_compass
creeper_remote: unique:part_bomber storm_crystal*2 creeper_head redstone_block repeater*2
cataclysm_staff: unique:part_bomber breeze_rod nether_star ember_ruby*2 storm_crystal*2 frost_sapphire*2 end_rod
overlord_crown: unique:part_necro golden_helmet storm_crystal*2 life_amber*3 void_core bone_block lead
shadow_daggers: unique:part_hunter iron_sword*2 void_core lunar_shard phantom_membrane*2 black_dye
snare_bow: unique:part_hunter bow cobweb*3 glow_ink_sac*2 vine*2
dimension_blade: unique:part_guardian netherite_sword void_core*3 lunar_shard*2 ender_eye*2 crying_obsidian
""".strip().splitlines():
    cid, spec = text.split(":", 1)
    CHAINS[cid] = spec.strip()
NEVER = [{"condition": "fabric:all_mods_loaded", "values": ["tacticalmobs_crafts_menu_only"]}]

for cid, spec in R.items():
    path = DATA / "recipe" / f"{cid}.json"
    recipe = json.loads(path.read_text("utf-8"))
    recipe.pop("fabric:load_conditions", None)
    if cid in CHAINS:
        recipe["fabric:load_conditions"] = NEVER
        items = []
        for part in CHAINS[cid].split():
            items += [part] if part.startswith("unique:") else ing(part)
    else:
        items = ing(spec)
        assert 1 <= len(items) <= 9, (cid, len(items))
    recipe["ingredients"] = items
    write(path, recipe)
assert set(CHAINS) <= set(R)

adv = DATA / "advancement/unlock_crafts.json"
obj = json.loads(adv.read_text("utf-8"))
obj["rewards"]["recipes"] = [r for r in obj["rewards"]["recipes"] if r.split(":")[1] not in CHAINS]
write(adv, obj)

for path in (RES / "data").rglob("*.json"):
    obj = json.loads(path.read_text("utf-8"))
    if patch(obj):
        write(path, obj)

# одинаковый набор ингредиентов сделал бы один из рецептов недоступным на верстаке
seen = {}
for path in (DATA / "recipe").glob("*.json"):
    j = json.loads(path.read_text("utf-8"))
    if "ingredients" in j:
        key = tuple(sorted(Counter(map(str, j["ingredients"])).items()))
        assert key not in seen, f"одинаковые рецепты: {path.stem} и {seen[key]}"
        seen[key] = path.stem

left = set((RES / "tacticalmobs/craftlist.txt").read_text("utf-8").split()) - set(R)
print("переписано", len(R), "без изменений", sorted(left))
