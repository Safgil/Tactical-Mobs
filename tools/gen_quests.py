#!/usr/bin/env python3
"""Долгие контракты (по 100) и квесты жителей (80). Запуск из корня: python3 tools/gen_quests.py"""
import random
from pathlib import Path

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/tacticalmobs"
Z = "minecraft:zombie,minecraft:husk,minecraft:drowned,minecraft:zombie_villager"
S = "minecraft:skeleton,minecraft:stray,minecraft:bogged"
P = "minecraft:spider,minecraft:cave_spider"
C, E, W = "minecraft:creeper", "minecraft:enderman", "minecraft:witch"

def g(kind, target, count, title):
    return (kind, target, count, title)

# (тип, цель, за 3 дня, за 7 дней, подпись)
POOL = [
    ("KILL", Z, 45, 150, "Убить зомби"), ("KILL", S, 30, 90, "Убить скелетов"),
    ("KILL", P, 25, 80, "Убить пауков"), ("KILL", C, 15, 40, "Убить криперов"),
    ("KILL", E, 6, 20, "Убить эндерменов"), ("KILL", "any", 70, 220, "Убить враждебных мобов"),
    ("BOW", "any", 30, 100, "Убить из лука или арбалета"), ("BOW", S, 20, 60, "Застрелить скелетов"),
    ("WALK", "-", 2500, 8000, "Пройти пешком, блоков"), ("NIGHT", "any", 2, 4, "Пережить ночей"),
    ("DELIVER", "minecraft:rotten_flesh", 32, 96, "Сдать гнилую плоть"), ("DELIVER", "minecraft:bone", 24, 72, "Сдать кости"),
    ("DELIVER", "minecraft:string", 20, 64, "Сдать нити"), ("DELIVER", "minecraft:gunpowder", 12, 40, "Сдать порох"),
    ("DELIVER", "minecraft:spider_eye", 8, 24, "Сдать паучьи глаза"), ("DELIVER", "minecraft:arrow", 32, 128, "Сдать стрелы"),
    ("DELIVER", "minecraft:iron_ingot", 16, 48, "Сдать железные слитки"), ("DELIVER", "minecraft:coal", 32, 128, "Сдать уголь"),
    ("DELIVER", "minecraft:bread", 16, 48, "Сдать хлеб"), ("DELIVER", "minecraft:cobblestone", 192, 640, "Сдать булыжник"),
]
FIRST = {3: ["Чистка", "Облава", "Дозор", "Поставка", "Вылазка", "Заказ", "Оборона", "Разведка", "Расплата", "Поход"],
         7: ["Кампания", "Неделя охоты", "Великая стража", "Экспедиция", "Долгая осада", "Большой заказ",
             "Клятва", "Крестовый поход", "Испытание", "Легенда"]}
PLACE = ["у старого моста", "на болотах", "в тёмном лесу", "у мельницы", "в предгорьях", "на солончаках",
         "у заброшенной шахты", "за рекой", "у погоста", "на дальнем тракте"]

def long_deals():
    rows = []
    r = random.Random(216)
    for days, size in ((3, 2), (7, 3)):
        seen = set()
        for i in range(100):
            while True:
                picks = r.sample(range(len(POOL)), size)
                # хотя бы одна боевая цель
                if tuple(sorted(picks)) not in seen and any(POOL[x][0] in ("KILL", "BOW") for x in picks):
                    break
            seen.add(tuple(sorted(picks)))
            goals = []
            for x in picks:
                kind, target, short, long, title = POOL[x]
                n = short if days == 3 else long
                n = max(1, round(n * r.choice((0.8, 1.0, 1.0, 1.2))))
                goals.append(f"{kind}|{target}|{n}|{title}")
            name = f"{FIRST[days][i // 10]} {PLACE[i % 10]}"
            rows.append(f"{'s' if days == 3 else 'w'}{i:03d}\t{days}\t{name}\t" + ";".join(goals))
    # походы в постройки: добавлены в конец, чтобы прежние контракты не изменились
    for days, sizes in ((3, (1,) * 5), (7, (2, 3) * 5)):
        for i, n in enumerate(sizes):
            goals = [f"ROLE|lord|{n}|Убить хозяев построек",
                     "WALK|-|%d|Пройти пешком, блоков" % (2000 if days == 3 else 6000)]
            if days == 7 and i % 2:
                goals.append("ROLE|overlord|1|Убить владыку легендарной постройки")
            rows.append(f"{'s' if days == 3 else 'w'}{100 + i:03d}\t{days}\tПоход за короной {PLACE[i % 10]}\t" + ";".join(goals))
    return rows

# ---------------------------------------------------------------- квесты жителей
# строка: тип цель количество | название | слова жителя
ALIAS = {"Z": Z, "S": S, "P": P, "C": C, "E": E, "W": W, "A": "any"}
LINES = {
"main": """
K Z 10|Первая кровь|Мертвецы ходят под окнами. Убавь их.
D bread 8|Хлеб для дозорных|Дозорные не ели со вчерашнего дня.
K S 8|Свист стрел|Лучники костяные пристрелялись к воротам.
D cobblestone 64|Камень для стены|Начнём чинить стену.
W - 800|Обход|Пройди вокруг, посмотри, откуда лезут.
N any 1|Первая ночь|Переживи ночь, и мы поговорим всерьёз.
K P 10|Паутина на колодце|Пауки свили гнёзда у воды.
K A 40|Глава I: Стража деревни|Покажи, что ты нам защитник.
D iron_ingot 16|Железо для кузни|Без железа копий не будет.
K C 8|Тихая смерть|Криперы подбираются к домам.
D arrow 48|Колчаны|Дозору нечем стрелять.
B A 20|Выстрел с крыши|Бей их издалека.
D coal 48|Огни на стенах|Факелы гаснут, нужен уголь.
N any 2|Две ночи|Выстой две ночи.
W - 2000|Дальние тропы|Найди, откуда идёт беда.
R commander 1|Глава II: Голова отряда|У них появился вожак. Убери его.
K Z 60|Мёртвая волна|Идёт целая орда.
D gunpowder 16|Подрывной запас|Сделаем заряды против них.
K E 6|Чужие глаза|Кто-то следит из темноты.
N special 1|Дурное небо|Переживи особую ночь.
D golden_apple 2|Лекарство для раненых|Без яблок они не встанут.
R shaman 1|Голос во тьме|Шаман поднимает мёртвых. Заставь его молчать.
K A 120|Долгая оборона|Держись, защитник.
B S 30|Глава III: Дуэль стрелков|Перестреляй их лучших лучников.
D diamond 8|Печать кузнеца|Для оберега нужны алмазы.
K W 4|Чёрное варево|Ведьмы отравили поля.
W - 4000|Паломничество|Обойди святые места.
R shield 3|Стена щитов|Их щитоносцы идут строем.
N special 2|Сердце тьмы|Две особые ночи. Выдержишь?
K A 250|Глава IV: Спаситель деревни|Последняя орда. Покончи с ней.
R lord 1|Глава V: Хозяева руин|В старых постройках кто-то командует. Найди и убей.
W - 5000|Дальняя экспедиция|Такие места стоят далеко. Собирайся в путь.
R lord 3|Три короны|Сними ещё три головы.
R overlord 1|Владыка владык|Самые сильные сидят в легендарных местах.
""",
"elder": """
D wheat 32|Амбар пуст|Зерно на исходе.
K Z 20|Покой на кладбище|Предки беспокоятся.
D emerald 8|Дань соседям|Нужно откупиться от купцов.
W - 1500|Гонец|Отнеси вести по округе.
D oak_log 48|Новые дома|Людям нужна крыша.
N any 2|Спокойный сон|Пусть деревня выспится.
K C 12|Площадь под угрозой|Они взрывают наши дома.
D gold_ingot 12|Колокол|Отольём новый колокол.
R commander 2|Без вожаков|Обезглавь их отряды.
N special 2|Завет старосты|Переживи то, что не пережил мой дед.
""",
"smith": """
D coal 32|Растопить горн|Горн холодный.
D iron_ingot 12|Заготовки|Нужен металл.
K S 20|Костяная мука|Для закалки нужны кости. Добудь сам.
D copper_ingot 32|Медные скобы|Двери разваливаются.
D lava_bucket 1|Жар недр|Принеси настоящий жар.
K Z 50|Проверка клинка|Испытай мой меч в деле.
D redstone 48|Хитрый механизм|Задумал я ловушку.
D obsidian 8|Наковальня предков|Нужно основание покрепче.
R shield 2|Чужая сталь|Посмотри, чем они закрываются.
D netherite_scrap 2|Шедевр мастера|Последняя работа моей жизни.
""",
"healer": """
D sweet_berries 24|Ягоды для отвара|Дети кашляют.
D spider_eye 8|Яд против яда|Нужны паучьи глаза.
K P 25|Укусы|Слишком много укушенных.
D honey_bottle 6|Сладкое лекарство|Мёд лечит горло.
D glow_berries 16|Ночной настой|Чтобы видеть в темноте.
K W 2|Соперницы|Ведьмы портят мои травы.
D nether_wart 16|Адская основа|Без неё зелья пусты.
K Z 60|Зараза|Мертвецы разносят хворь.
D ghast_tear 2|Слёзы небес|Редкий ингредиент.
D golden_carrot 24|Великий эликсир|Свари со мной главное лекарство.
""",
"hunter": """
B A 10|Твёрдая рука|Покажи, как стреляешь.
D feather 24|Оперение|Мне нужны перья.
K P 20|Ловчие сети|Очисти тропу от пауков.
B S 15|Лучник на лучника|Отплати им той же стрелой.
W - 3000|Следы|Выследи, где их лагерь.
D leather 16|Новый колчан|Нужна кожа.
B C 8|Не подпускай|Снимай криперов издали.
K E 10|Ночной зверь|Эндермены распугали дичь.
B A 80|Сотня промахов|А теперь без промахов.
R commander 3|Королевская добыча|Три вожака. Достойный трофей.
""",
"chronicler": """
D paper 24|Чистые страницы|Мне не на чем писать.
D ink_sac 8|Чернила|Перо сохнет.
W - 2500|Карта земель|Обойди округу для карты.
N any 3|Три записи|Опиши три ночи.
D book 6|Переплёты|Летопись растёт.
K E 8|Шёпот пустоты|Узнай, чего хотят высокие тени.
D amethyst_shard 16|Линзы|Чтобы читать старые руны.
N special 1|Знамение|Увидь особое небо своими глазами.
R shaman 2|Запретные слова|Шаманы знают то, что не должны.
D echo_shard 2|Последняя глава|Эхо прошлого замкнёт летопись.
""",
}
# награда-предмет за номером шага (конец главы или ветки)
PRIZE = {("main", 7): "magnet", ("main", 15): "grapple", ("main", 23): "freeze_staff", ("main", 29): "storm_rod",
         ("elder", 9): "war_drum", ("smith", 9): "titan_axe", ("healer", 9): "healer_censer",
         ("hunter", 9): "swap_bow", ("chronicler", 9): "death_compass", ("main", 33): "hunter_beacon"}
KIND = {"K": "KILL", "B": "BOW", "R": "ROLE", "D": "DELIVER", "W": "WALK", "N": "NIGHT"}

def quests():
    rows = []
    for branch, text in LINES.items():
        lines = text.strip().split("\n")
        assert len(lines) == (34 if branch == "main" else 10), (branch, len(lines))
        for i, line in enumerate(lines):
            goal, title, words = line.split("|")
            k, target, count = goal.split()
            kind = KIND[k]
            if kind in ("KILL", "BOW"):
                target = ALIAS[target]
            elif kind == "DELIVER":
                target = "minecraft:" + target
            hard = 1 + min(2, i // (min(len(lines), 30) // 3))
            rows.append("\t".join([branch, kind, target, count, str(hard), title, words, PRIZE.get((branch, i), "-")]))
    return rows

OUT.joinpath("long_contracts.tsv").write_text("\n".join(long_deals()) + "\n", "utf-8")
OUT.joinpath("quests.tsv").write_text("\n".join(quests()) + "\n", "utf-8")
print("долгих", len(long_deals()), "квестов", len(quests()))
