"""Check the HUD round trip, 0.7.3 project migration and all four orientations."""
import hashlib
import json
import sys
from pathlib import Path

jar, swap, old, migrated = map(Path, sys.argv[1:])

def read(profile, name):
    return json.loads((profile / (name + ".json")).read_text())

def check(condition, name):
    if not condition:
        raise AssertionError(name)
    print("PASS", name)

def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()

for profile in (swap, migrated):
    check(digest(profile / "mods" / jar.name) == digest(jar), profile.name + " exact JAR")
    log = profile.with_suffix(".log").read_text(errors="replace")
    check("CG_TEST FAIL" not in log and "CG_TEST [stop]" in log, profile.name + " clean test shutdown")

log = swap.with_suffix(".log").read_text(errors="replace")
before, after, undo = [read(swap, s) for s in ("restart", "dragged", "undone")]
check(read(swap, "chestHud")["plan"]["root"] == "minecraft:chest" and
      read(swap, "pistonHud")["plan"]["root"] == "minecraft:piston", "Tab from HUD and back")
check(after["count"] == 6 and after["need"]["minecraft:iron_ingot"] == 6,
      "new quantity from HUD and updated iron demand")
pin, = after["pins"]
card = after["cards"][pin]
check(card["key"] == "minecraft:piston" and
      all(card[k] == after["pins"][pin][k] and card[k] != before["cards"][pin][k] for k in ("x", "y")),
      "pinned and dragged goal visible at the same position in full tree")
check(all(before[k] == undo[k] for k in ("count", "cards", "pins", "need", "offsets")),
      "three undos across views restore quantity, layout, pins and cost")
for mark in ("goal74", "collide74", "four74"):
    check("CG_TEST PASS " + mark in log, mark)

check(digest(old / "mods/CraftGraph-0.7.3-mc1.21.1-neoforge.jar") ==
      "711bfdfa67d8edeb6fc26707ce663b34a69bfc5f8a13d84eed445198acdf9a96", "original 0.7.3 backup")
origin, loaded = read(old, "plan"), read(migrated, "migrated")
check(all(origin[k] == loaded[k] for k in ("root", "need", "count", "raw", "runs", "pins"))
      and loaded["opts"]["wheel"] == 19, "old project and wheel setting")
check(len({digest(migrated / f"theme{i}.png") for i in range(8)}) == 8, "eight theme captures")
for i in range(4):
    p = read(migrated, f"direction{i}")
    check(p["dir"] == i and p["opts"]["travel"] == 3 and
          digest(migrated / f"dir{i}.png") != digest(migrated / f"moving{i}.png"),
          f"combined movement frames, direction {i}")
