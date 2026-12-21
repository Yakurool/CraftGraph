from pathlib import Path
import sys,subprocess,shutil,json
d=Path(sys.argv[1])
def send(*args):
 subprocess.run([sys.executable,'ctrl72',str(d),*args],check=True)
def snap(name,*args):
 send(*args,'move 450 27','dump','shot '+name)
 shutil.copy(d/'plan.json',d/(name+'.json'))
 return json.load(open(d/'plan.json'))
def point(p,k,h=False):
 a=next(a for a in p['cards'].values() if a['key']==k)
 return round(p['dx']+(a['x']+a['w']/2)*p['zoom']),round(p['dy']+(a['y']+(7 if h else a['h']/2))*p['zoom'])
for i in [1,2,3,0]:snap('direction'+str(i),f'opts72 direction {i} curve {i%3}')
snap('compact','scroll70 350 235 -10')
snap('minimum','scroll70 350 235 -25')
send('opts72 curve 2 slide 500 speed 20','fold','pause 3','shot closed','expand','shot opening','shot half','pause 3','shot expanded')
p=snap('normal','opts72 curve 1 slide 260 speed 100')
iron='minecraft:iron_ingot'
x,y=point(p,iron);u,v=point(p,'minecraft:piston')
snap('group',f'box72 {x-9} {y-9} {x+9} {y+9}',f'ctrl72 {u} {v}')
snap('dragged',f'pull {x} {y} {x+32} {y-30}')
snap('undone','undo72')
p=snap('redone','redo72')
x,y=point(p,iron,True)
send(f'right {x} {y}','shot menu',f'tap {x+32} {y+32} 0')
snap('pinned');snap('unpin','undo72');snap('repin','redo72');send('hover minecraft:iron_ingot','pause 0.6','shot highlighted','move 450 27');snap('larger','amount 4');snap('less','undo72');snap('again','redo72')
snap('mark','mark72 minecraft:iron_ingot 2');snap('unmark','undo72');snap('remark','redo72')
snap('beforeSwap','undo72');snap('swap','pref minecraft:iron_ingot minecraft:iron_ingot_from_blasting_deepslate_iron_ore')
snap('backSwap','undo72');snap('reset','reset72');snap('undoReset','undo72')
snap('saved','scroll70 355 254 1','save72');snap('restored','load72');snap('folded','fold');snap('unfold','undo72');snap('refold','redo72');snap('reopen','undo72')
send('opts72 curve 2 direction 0','shot curves','move 450 27','pin70','pause 1','frame70 hud')
