#!/usr/bin/env python3
"""Журнал находок: достижения за постройки. Запуск из корня: python3 tools/gen_journal.py
Названия и уровни берутся из STRUCTURES.md (его пишет gen_structures.py)."""
import json, re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/data/tacticalmobs/advancement/found"
TIERS = [("Обычные места", "oak_log", 50), ("Необычные места", "iron_ingot", 100), ("Редкие места", "gold_ingot", 200),
         ("Эпические места", "diamond", 400), ("Легендарные места", "nether_star", 1000)]

def write(name, data):
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / (name + ".json")).write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", "utf-8")

def inside(structures):
    return {"trigger": "minecraft:location", "conditions": {"player": [{
        "condition": "minecraft:entity_properties", "entity": "this",
        "predicate": {"minecraft:location": {"structures": structures}}}]}}

def adv(parent, icon, title, text, criteria, frame="task", xp=0, announce=False, requirements=None):
    d = {"parent": parent, "display": {"icon": {"id": "minecraft:" + icon}, "title": {"translate": title}, "description": {"translate": text},
         "frame": frame, "show_toast": True, "announce_to_chat": announce}, "criteria": criteria}
    if requirements: d["requirements"] = requirements
    if xp: d["rewards"] = {"experience": xp}
    return d

tiers, tier = [[] for _ in TIERS], -1
for line in (ROOT / "STRUCTURES.md").read_text("utf-8").splitlines():
    if line.startswith("## Уровень"):
        tier += 1
    m = re.match(r"\| `(\w+)` \| ([^|]+?) \|", line)
    if m:
        tiers[tier].append(m.groups())
assert [len(t) for t in tiers] == [10] * 5

write("any", adv("tacticalmobs:root", "filled_map", "Первая находка", "Найти любую постройку мода",
                 {"in": inside([f"tacticalmobs:{i}" for t in tiers for i, _ in t])}))
for n, ((title, icon, xp), group) in enumerate(zip(TIERS, tiers), 1):
    write(f"tier{n}", adv("tacticalmobs:found/any", icon, title, "Побывать во всех десяти постройках уровня " + str(n),
                          {i: inside("tacticalmobs:" + i) for i, _ in group}, "challenge", xp, True))
    for i, name in group:
        write(i, adv(f"tacticalmobs:found/tier{n}", "map", name, "Найти: " + name, {"in": inside("tacticalmobs:" + i)}))
print("достижений", len(list(OUT.glob("*.json"))))
