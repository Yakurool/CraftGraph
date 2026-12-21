import sys,json,subprocess
from pathlib import Path
d=Path(sys.argv[1])
def send(*args):subprocess.run([sys.executable,'ctrl72',str(d),*args],check=True)
def frame(name):
 send('pause 0.8','frame70 '+name)
 return json.load(open(d/(name+'.json')))
for _ in range(4):
 if json.load(open(d/'plan.json'))['root']=='minecraft:piston':break
 send('tap 155 14 0','move 98 50','pause 0.6','dump')
send("pin70","pause 0.8","hotkey")
p=frame("pinned")
def click(box,button):
 s=p['scale'];send(f"tap {round((box['x']+box['w']/2)*s)} {round((box['y']+min(9,box['h']/2))*s)} {button}")
if not p['areas'] or p['panels'][0]['h']<=24:
 click(p['panels'][0],0)
 p=frame('hud')
box=next(b for b in p['areas'] if b['key']=='minecraft:piston')
click(box,1)
send('shot hudmenu','menu73 Свернуть','pause 0.4')
p=frame('hudclosed')
click(next(b for b in p['areas'] if b['key']=='minecraft:piston'),1)
send('shot hudoptions','menu73 Раскрыть_всё')
p=frame('hudopen')
