"""Verify fresh runs of flow74 against a specific mod JAR."""
from pathlib import Path
import hashlib,json,sys,struct
jar=Path(sys.argv[1])
def digest(f):
    return hashlib.sha256(f.read_bytes()).hexdigest()
print("SHA256",digest(jar))
def verify(d):
    def ok(cond,label):
        if not cond: raise AssertionError(f"{d.name} {label}")
        print("PASS", d.name, label)
    def load(name):
        return json.loads((d/(name+".json")).read_text())
    log=d.with_suffix(".log").read_text(errors="replace")
    ok(digest(d/"mods"/jar.name)==digest(jar),"exact JAR")
    ok("CG_TEST FAIL" not in log and "CG_TEST PASS BUTTON" in log and "CG_TEST [stop]" in log,"viewer and shutdown")
    for marker in ["star74","inventory74 minecraft:chest","active74 minecraft:piston","active74 minecraft:chest","favorite74 minecraft:iron_ingot","sync74 7"]:
        ok("CG_TEST PASS "+marker in log,marker)
    first,restored=load("tree"),load("restored")
    ok(len(first["cards"])==7 and first["need"]["minecraft:iron_ingot"]==1,"one piston")
    ok(restored["need"]["minecraft:iron_ingot"]==4 and restored["need"]["minecraft:cobblestone"]==16,"four pistons")
    ok(restored["tabs"]==["minecraft:piston","minecraft:chest"],"session and tab order")
    ok(len(load("hudclosed")["areas"])<len(load("hudopen")["areas"]),"HUD fold and expand")
    if (d/"extra74").exists():
        detail,cam=load("detail74"),load("camera74")
        ok(detail["zoom"]>=150 and detail["selection"]=="minecraft:iron_ingot","detail threshold and selection")
        ok(abs(cam["zoom"]*100-detail["zoom"])<=0.51 and cam["root"]=="minecraft:piston","HUD to tree camera")
    ok(digest(d/"moving.png")!=digest(d/"aligned.png"),"animated frames differ")
    for shot in ["settings","estimate","inventory","synced","aligned","jump","restored"]:
        ok(struct.unpack(">II",(d/(shot+".png")).read_bytes()[16:24])==(1800,1024),shot+" screenshot")
for d in sys.argv[2:]:
    verify(Path(d))
