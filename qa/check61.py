"""Recheck the extracted archive of game observations. Does not launch Minecraft."""
import json, sys, subprocess
from pathlib import Path
from PIL import Image

if not __debug__:
    raise SystemExit("Disable Python optimization")
qa = Path(__file__).resolve().parent
root = Path(sys.argv[1]).resolve()

def read(folder, label):
    return json.loads((root / folder / (label + ".json")).read_text(encoding="utf-8"))

def stock(folder, label, active, red=0, gold=0, planks=0, water=0, diamonds=0):
    d = read(folder, label)
    assert d['valid'] and d['supported'] and not d['partial'], (folder,label)
    counts = dict(redstone=red, gold_ingot=gold, oak_planks=planks, diamond=diamonds)
    assert d["active"] == active, (label, d['sources'])
    assert d["stacks"] == {"minecraft:"+k: n for k,n in counts.items() if n}, (label, d['stacks'])
    assert d["fluids"] == ({"minecraft:water": water} if water else {}), (label, d['fluids'])

def drawers(folder):
    stock(folder, "drawer", 1, gold=320, planks=9)
    stock(folder, "liquid", 2, gold=320, planks=9, water=5250)
    for k in ("combined", "bus", "local", "seen", "powered"):
        stock(folder, k, 3, gold=320, planks=246, water=17250)
    stock(folder, "hidden", 1, gold=320, planks=246, water=12000)
    stock(folder, "nobattery", 2, gold=320, planks=9, water=5250)
    assert read(folder, "hidden")["sources"][1]["reason"] == "overlap"
    assert read(folder, "bus")["sources"][0]["network"]
    assert not read(folder, "local")["sources"][0]["network"]
    print("PASS",folder,"drawers / bus / priority / offline / recovered")

def ars(folder):
    d=read(folder,"eight")
    assert d["goals"] == {"ars_nouveau:air_essence": 8}
    r=next(v for k,v in d["steps"].items() if k.startswith("ars_nouveau:imbuement_air_essence#"))
    assert d["runs"][r["id"]] == 8
    assert d["costs"][r["id"]][0]["value"] == 2000
    assert d["need"]["ars_nouveau:source_gem"] == 8
    assert len(r["inputs"]) == 4
    for i in r["inputs"]:
        key=i["key"]
        assert i["tool"] == (key!="ars_nouveau:source_gem")
        if i["tool"]: assert d["need"][key] == 1
    belt=read(folder,"belt")
    assert belt["need"]["minecraft:gold_ingot"] == 4
    assert belt["need"]["ars_nouveau:mundane_belt"] == 1
    gem=read(folder,"gem")
    assert gem["costs"][next(iter(gem["runs"]))][0]["value"] == 500
    print("PASS",folder,"source / 8 essences / reusable pedestals / belt")
    return r["id"]

def pack(folder):
    for k in ["Casing","relock"]:
        d=read(folder,k)
        assert len(d["locked"])==1 and not d["steps"] and not d["raw"]
    assert len(read(folder,"unlock")["steps"])==2 and not read(folder,"unlock")["locked"]
    plan=read(folder,"project")
    assert plan == read(folder,"restored") and len(plan['goals'])==3
    stock(folder,"soph",1,red=19)
    for k in ["tank","unbag","offline"]:
        stock(folder,k,2,red=19,water=4250)
    for k in ["bag","carried"]:
        stock(folder,k,3,red=19,water=4250,diamonds=7)
    for k in ["me","after","repeat","direct","gridagain","online","reopened"]:
        stock(folder,k,3,red=19,planks=237,water=16250)
    print("PASS FTB locks / saved project / AE2 / Sophisticated Storage / backpack")

if __name__=="__main__":
    profiles = ["modfinal61_jei","modfinal61_emi"]
    for folder in profiles:drawers(folder)
    assert ars(profiles[0]) == ars(profiles[1])
    print("PASS JEI and EMI use the same recipe signature")
    subprocess.run([sys.executable,str(qa/"stock.py"),"pair61_both"],cwd=root,check=True)
    pack("pack_final61")
    count=0
    for folder in profiles+["pair61_both","pack_final61"]:
        for path in (root/folder).glob("*.png"):
            with Image.open(path) as im:
                assert im.size==(1800,1024)
                im.verify()
                count+=1
    print("PASS",count,"complete frames")
