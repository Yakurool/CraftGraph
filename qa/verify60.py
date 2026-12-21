"""Recheck the measurements in the extracted CraftGraph 0.6.0 checks archive."""
import json
from pathlib import Path
import subprocess
import sys
from PIL import Image

root = Path(sys.argv[1]).resolve()
qa = Path(__file__).resolve().parent
if not __debug__:
    raise SystemExit("Run without -O")

def load(profile, key):
    return json.loads((root / profile / (key + ".json")).read_text(encoding="utf-8"))

def run(script, *profiles):
    subprocess.run([sys.executable, str(qa / (script + ".py")), *profiles], cwd=root, check=True)

run("stock", "final60_jei", "release60_emi", "release60_both")
run("adapters", "mod60_jei", "modsync60_jei", "pack_sync60")

queue = "release60_jei"
planks = lambda n: {"minecraft:oak_planks": n}
piston = {"minecraft:piston": 1}
assert load(queue, "second")["queue"] == [[piston, planks(3)], [planks(1), {}]]
assert load(queue, "reordered")["queue"] == [[planks(1), planks(1)], [piston, planks(2)]]
assert load(queue, "custom")["panel"] == [19, 90, 222, 145]
print("PASS queue and HUD")

pack = "pack_sync60"
for key in ("Casing", "relock"):
    plan = load(pack, key)
    assert len(plan["locked"]) == 1 and not plan["steps"] and not plan["raw"], key
plan = load(pack, "unlock")
assert not plan["locked"] and len(plan["steps"]) == 2
project = load(pack, "project")
restored = load(pack, "restored")
assert project["goals"] == {"ae2:item_storage_cell_64k": 1, "tfmg:electric_motor": 1,
                            "continuum2:reality_casing": 1}
for field in ("goals", "steps", "need", "raw", "pending", "locked", "runs", "leftover", "links"):
    assert project[field] == restored[field], field
print("PASS locks and saved project")

shots = sorted(root.glob("*/*.png"))
for path in shots:
    with Image.open(path) as im:
        if path.parent.name != "examples":
            assert im.size == (1800, 1024), path
        im.verify()
print("PASS", len(shots), "PNGs")

assert project == restored == load(pack, "imported")
assert load(pack, "worldHUD")["goals"] == project["goals"]
assert load(pack, "unlock")["leftover"] == {"continuum2:reality_casing": 3, "dysoncubeproject:beam": 6}
goals = ["minecraft:oak_planks", "minecraft:piston", "ae2:item_storage_cell_64k", "tfmg:electric_motor"]
promoted = [goals[3], *goals[:3]]
for key, order in [("pin1", goals[:1]), ("pin4", goals), ("pin5", goals), ("pinup", promoted),
                   ("pin3", [promoted[0], *promoted[2:]])]:
    state = load(pack, key)
    assert state["pins"] == len(order), key
    assert [row[0] for row in state["queue"]] == [{item: 1} for item in order], key
print("PASS imported plan, four pins, limit, priority and removal")
