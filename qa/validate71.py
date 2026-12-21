"""Read-only checks on the client test profiles. Run after clients finish."""
from pathlib import Path
from PIL import Image, ImageChops
from hashlib import sha256
import json
import sys

def load(d, name):
    return json.loads((d/(name+".json")).read_text(encoding="utf-8"))

def image(d, name):
    with Image.open(d/(name+".png")) as src:
        assert src.size==(1800,1024), (name,src.size)
        return src.convert("RGB")

def changed(d, first, second, box):
    delta=ImageChops.difference(image(d,first),image(d,second))
    assert delta.crop(box).getbbox(), (d,first,second)

def launch(d):
    log=d.with_suffix(".log").read_text(errors="replace")
    assert "CG_TEST PASS BUTTON" in log
    assert "CG_TEST FAIL" not in log
    assert "CraftGraph skipped unavailable goal" not in log
    assert "CraftGraph recipe preview " not in log
    image(d,"initial")
    image(d,"viewer")
    sha=sha256(next((d/"mods").glob("CraftGraph-*.jar")).read_bytes()).hexdigest()
    print("PASS",d,"opened through viewer",sha)
    return sha

both, jei, emi=map(Path,sys.argv[1:4])
assert len({launch(d) for d in (both,jei,emi)})==1
iron="minecraft:iron_ingot"
for d in both,jei:
    cfg=load(d,"config/craftgraph")
    choice=cfg["choices"]["global"][iron]
    assert choice.startswith("minecraft:iron_ingot_from_blasting_"),choice
    assert choice in cfg["recipeStars"]
    assert load(d,"plan")["runs"][choice]==2
    changed(d,"iron71","other71",(300,145,1500,870))
    changed(d,"other71","star71",(1490,120,1545,167))
    print("PASS",d,"station, favorite, selection, two runs")
cfg=load(jei,"config/craftgraph")
assert cfg["options"]["theme"]==3
choice=cfg["choices"]["global"][iron]
hud=load(emi,"restoredhud")
assert hud["plan"]["goals"]=={"minecraft:piston":4}
assert hud["plan"]["runs"][choice]==2
assert hud["panels"]==load(jei,"a71")["panels"]
assert load(emi,"config/craftgraph")["recipeStars"]==cfg["recipeStars"]
print("PASS JEI to EMI with restored HUD and favorite",choice)
for name in "scale3 scale4 grid71".split():
    image(both,name)
assert len({image(both,"tree-"+str(i)).getpixel((4,790)) for i in range(5)})==5
print("PASS five different backgrounds and three GUI scale captures")
if len(sys.argv)>4:
    pack=Path(sys.argv[4])
    assert launch(pack)==sha256(next((jei/"mods").glob("CraftGraph-*.jar")).read_bytes()).hexdigest()
    assert load(pack,"Casing")["locked"] and load(pack,"relock")["locked"]
    assert not load(pack,"unlock")["locked"]
    assert load(pack,"Cell")["root"]=="ae2:item_storage_cell_64k"
    assert any("sequenced_assembly/motor" in r for r in load(pack,"motor")["runs"])
    changed(pack,"assembly71","assemblyNEXT71",(300,200,1500,850))
    print("PASS FTB gate, cell, motor and animation frames")
