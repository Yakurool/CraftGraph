import json,sys
from pathlib import Path
from PIL import Image
a,b=map(Path,sys.argv[1:])
def load(p):
    return json.loads(p.read_text())
choice=load(a/'config/craftgraph.json')['choices']['global']['minecraft:iron_ingot']
restored=load(b/'restoredhud.json')
moved=load(b/'moved.json')
assert restored['plan']['runs'][choice]==2 and restored['plan']['taken']['minecraft:iron_ingot']==2
assert restored['panels']==load(a/'resized.json')['panels']
assert all(i['x']>j['x'] and i['y']<j['y'] for i,j in zip(restored['panels'],moved['panels']))
print('PASS JEI to EMI restart, smelting selection, marked ingots, HUD dimensions and moving panels')
for feature,count in [('checkonly',0),('green',6),('stripe',2)]:
    image=Image.open(b/(feature+'.png')).convert('RGB')
    pixels=[image.getpixel((700,y)) for y in range(873,879)]
    assert pixels.count((80,239,128))==count,pixels
    assert pixels.count((156,156,156))==6-count
    print('PASS',feature,count,'green pixels of 6')
