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
p=json.load(open(d/'tree.json'))
root='minecraft:piston'
x,y=point(p,root,True)
def menu(x,y,idx,name):
 send(f'right {x} {y}','shot '+name,f'tap {x+32} {min(y,331)+14+19*idx} 0','pause 0.6')
menu(x,y,4,'menu')
p=snap('raw')
p=snap('undo','undo72')
p=snap('small','fold','pause 1')
x,y=point(p,root,True)
menu(x,y,3,'menu2')
p=snap('reveal')
send('preview71 minecraft:iron_ingot','shot picker','scroll70 455 250 -1','shot page2','back')
p=snap('before','amount 4','scroll70 355 254 1','pause 0.6')
p=snap('esc','save73','esc73','resume73','pause 1')
p=snap('second','tab minecraft:chest','amount 7')
p=snap('exit','save73','tap 884 14 0','resume73','pause 1')
send('save73','esc73','resume73')
p=snap("closeTab","tap 385 14 0","pause 0.6")
p=snap("afterClose","save73","esc73","resume73","pause 0.6")
p=snap('capacity','amount 1','mark72 minecraft:iron_ore 4','mark72 minecraft:redstone 4','mark72 minecraft:cobblestone 16','mark72 minecraft:oak_log 3','tap 865 45 0','pause 0.5')
p=snap('extra','mark72 minecraft:piston 2','tap 865 45 0','pause 0.5')
send('mark72 minecraft:piston 0','mark72 minecraft:iron_ore 0','mark72 minecraft:redstone 0','mark72 minecraft:cobblestone 0','mark72 minecraft:oak_log 0','amount 4','expand','hover minecraft:iron_ingot','pause 0.6','shot highlighted','move 80 50')
for i in [1,2,3,0]:snap('direction'+str(i),f'opts72 direction {i} curve {i%3}','pause 0.5')
send('tab minecraft:chest','amount 7','save73','esc73','resume73')
