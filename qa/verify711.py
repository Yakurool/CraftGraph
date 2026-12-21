"""Run from the folder containing the three view711_* game profiles."""
import hashlib
import json
from pathlib import Path
from PIL import Image

def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()

digests=set()
for profile in ("jei","emi","both"):
    d=Path("view711_"+profile)
    log=d.with_suffix(".log").read_text(errors="replace")
    assert "CG_TEST PASS BUTTON" in log
    assert "CG_TEST FAIL" not in log and "CraftGraph recipe preview " not in log
    digest=sha(next((d/"mods").glob('CraftGraph-*.jar')))
    digests.add(digest)
    print("PASS open",profile,digest)
assert len(digests)==1
assert json.loads(Path("view711_jei/config/craftgraph.json").read_text())["options"]["theme"]==7
print("PASS theme selected and saved in Settings")
for file,stock in (("half",2),("plan",0)):
    p=json.loads((d/(file+".json")).read_text())
    iron="minecraft:iron_ingot"
    assert p["goals"]=={"minecraft:piston":4}
    assert p["need"][iron]==4
    assert p["taken"].get(iron,0)==stock
    assert p["raw"]["minecraft:iron_ore"]==4-stock
    assert sum(v for k,v in p["runs"].items() if "ingot_from_blasting_iron_ore#" in k)==4-stock
    print("PASS 4 pistons, 4 ingots, credited",stock,"remaining",4-stock)
flames=set()
for theme in "567":
    for view in ["me","focus","fire","furnace"]:
        with Image.open(d/(view+theme+".png")) as im:
            assert im.size==(1800,1024)
            im=im.convert("RGB")
            if view=="me":
                fire=im.crop((582,767,620,809))
                assert (255,246,178) in {color for count,color in fire.getcolors(10000)}
            if view in ["fire","furnace"]:
                fire=im.crop((690,333,735,387))
                assert (255,246,178) in {color for count,color in fire.getcolors(10000)}
                flames.add(fire.tobytes())
    print("PASS fire in main tree and recipe chooser, palette",theme)
assert len(flames)>1
print("PASS different flame frames observed:",len(flames))
