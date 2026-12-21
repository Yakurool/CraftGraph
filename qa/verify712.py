"""Run from the parent of the three quartz712_* Minecraft profiles."""
import hashlib
import json
from pathlib import Path
from PIL import Image

def read(f):
    return json.loads(f.read_text(encoding="utf-8"))

def verify():
    hashes=set()
    for profile in ("jei","emi","both"):
        d=Path("quartz712_"+profile)
        log=d.with_suffix(".log").read_text(errors="replace")
        assert "CG_TEST PASS BUTTON" in log
        assert "CG_TEST FAIL" not in log and "CraftGraph recipe preview " not in log
        digest=hashlib.sha256(next((d/"mods").glob('CraftGraph-*.jar')).read_bytes()).hexdigest()
        hashes.add(digest)
        print("PASS open",profile,digest)
        conf=read(d/"config/craftgraph.json")
        assert conf["options"]["theme"]==3 and conf["options"]["paletteRev"]==1
        if profile=="jei":
            saved=conf["choices"]["global"]["minecraft:iron_ingot"]
            assert saved.startswith("minecraft:iron_ingot_from_blasting_deepslate_iron_ore#")
            assert conf["recipeStars"]==[saved]
        if profile=="emi":
            assert "CG_TEST PINS=1 ACTIVE=Поршень" in log
            p=read(d/"restored.json")["plan"]
            assert p["goals"]=={"minecraft:piston":1}
            assert p["selected"]["minecraft:iron_ingot"]["id"]==saved
            assert conf["recipeStars"]==[saved]
            print("PASS JEI -> EMI: theme, pin, preferred recipe and star")
    assert len(hashes)==1
    old=conf["presets"]
    assert old["Custom"]["theme"]==6 and old["Custom"]["accent"]==0xDED354
    for name in ("Old","Preview"):
        assert old[name]["theme"]==3 and old[name]["accent"]==0x164aac
    assert all(v["paletteRev"]==1 for v in old.values())
    print("PASS three legacy palette profiles")
    for f,expected in zip(["migrated"]+["theme"+str(i) for i in range(8)],
                          "bdcbd9 080f20 959595 1b1410 bdcbd9 100b1f 08151b 090e13 110e21".split()):
        with Image.open(d/(f+".png")) as im:
            assert im.size==(2700,1536)
            assert bytes(im.getpixel((6,1185))[:3]).hex()==expected
            print("PASS",f,expected)
    for names,box in [(["Quartz","theme3","four","balance"],(812,927,891,1020)),
                      (["furnace","favorite"],(1020,479,1110,589))]:
        frames=set()
        for name in names:
            with Image.open(d/(name+".png")) as im:
                pixels=im.crop(box).convert("RGB")
                assert (255,246,178) in {color for _,color in pixels.getcolors(10000)}
                frames.add(pixels.tobytes())
        print("PASS warm flame in",names,"distinct samples",len(frames))
    iron="minecraft:iron_ingot"
    for file,n,stock in [("piston",1,0),("four",4,0),("half",4,2),("plan",4,2)]:
        p=read(d/(file+".json"))
        assert not p["incomplete"] and not p["pending"] and not p["cycles"]
        assert p["goals"]=={"minecraft:piston":n}
        assert p["need"][iron]==n and p["taken"].get(iron,0)==stock
        assert p["raw"]["minecraft:iron_ore"]==n-stock
        assert p["raw"]["minecraft:cobblestone"]==4*n and p["raw"]["minecraft:redstone"]==n
        assert p["need"]["minecraft:oak_planks"]==3*n
        assert p["leftover"]==({"minecraft:oak_planks":1} if n==1 else {})
        assert sum(v for k,v in p["runs"].items() if "ingot_from_blasting_iron_ore#" in k)==n-stock
        assert sum(v for k,v in p["runs"].items() if "minecraft:oak_planks#" in k)==(3*n+3)//4
        recipe=p["selected"]["minecraft:piston"]
        assert recipe["grid"]
        cells=sorted(recipe["inputs"],key=lambda x:x["cell"])
        assert [x["cell"] for x in cells]==list(range(9))
        assert [x["key"].split(":")[1] for x in cells]=="oak_planks oak_planks oak_planks cobblestone iron_ingot cobblestone cobblestone redstone cobblestone".split()
        print("PASS",file,"grid 3x3; pistons",n,"iron stock",stock,"smelt",n-stock)
if __name__=="__main__":
    verify()
