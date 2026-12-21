"""Additional 1800x1024 JEI smoke test on FTB Continuum 2."""
from pathlib import Path
from PIL import Image,ImageChops
from hashlib import sha256
import json
d=Path("pack_quartz712")
def plan(name):
    return json.loads((d/(name+".json")).read_text(encoding="utf-8"))
log=d.with_suffix(".log").read_text(errors="replace")
assert "CG_TEST PASS BUTTON" in log
assert all(v not in log for v in ("CG_TEST FAIL","CraftGraph recipe preview ","CraftGraph skipped unavailable goal"))
def fingerprint(folder):
    return sha256(next((folder/"mods").glob('CraftGraph-*.jar')).read_bytes()).hexdigest()
assert fingerprint(d)==fingerprint(Path("quartz712_jei"))
print("PASS FTB JEI button",fingerprint(d))
assert plan("Casing")["locked"] and plan("relock")["locked"] and not plan("unlock")["locked"]
print("PASS FTB stage locked -> unlocked -> locked")
cell=plan("Cell")
assert cell["root"]=="ae2:item_storage_cell_64k"
motor=plan("motor")
assert any("sequenced_assembly/motor" in r for r in motor["runs"])
for p in (cell,motor):
    print("PASS",p["root"],"steps",len(p["steps"]),"pending",len(p["pending"]))
def frame(n):
    with Image.open(d/(n+".png")) as im:
        assert im.size==(1800,1024)
        return im.convert("RGB")
box=ImageChops.difference(frame("assembly71"),frame("assemblyNEXT71")).crop((300,200,1500,850)).getbbox()
assert box
print("PASS FTB motor frame changes in center",box)
