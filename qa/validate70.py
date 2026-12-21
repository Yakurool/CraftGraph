"""Check actual Minecraft 1.21.1 captures from smoke70 with Pillow."""
from pathlib import Path
import json,sys,hashlib
from PIL import Image
for d in map(Path,sys.argv[1:]):
 def data(k):
  return json.loads((d/(k+'.json')).read_text())
 def png(k):
  im=Image.open(d/(k+'.png'))
  assert im.size==(1800,1024),im.size
  im.load()
  return im.convert('RGB')
 log=d.with_suffix('.log').read_text(errors='replace')
 assert 'CG_TEST PASS BUTTON' in log and 'CG_TEST FAIL' not in log
 print('PASS',d,'viewer button',hashlib.sha256(next((d/'mods').glob('CraftGraph-*.jar')).read_bytes()).hexdigest())
 for name in 'viewer initial config expanded unselected selected popup quantity marked deposited detail folded bothfold treeonly resized highlighted focused'.split():png(name)
 iron='minecraft:iron_ingot'
 raw='minecraft:raw_iron'
 for name in ['unselected','selected','marked','deposited']:
  o=data(name)
  assert o['plan']['goals']=={'minecraft:piston':4}
  assert o['plan']['need'][iron]==4
  assert o['plan']['taken'][iron]==2 and o['plan']['raw'][raw]==2
  if name!='unselected':assert o['selection']==iron and o['rows']==[raw],o['rows']
 print('PASS',d,'branch / partial credit / inventory removal')
 assert data('scrolled')['scroll']==1
 for name,h in [('unselected',[106,96]),('folded',[17,96]),('bothfold',[17,17]),('treeonly',[106,17]),('resized',[141,96])]:
  assert [b['h'] for b in data(name)['panels']]==h
 assert data('resized')['panels'][0]['w']==234
 assert data('resized')['panels'][1]['w']==180
 print('PASS',d,'scroll / independent resizing / folding')
 im=png('highlighted')
 colors=[im.getpixel((x,382)) for x in (742,774)]
 assert colors[0][1]>colors[0][0]+15 and colors[1][1]==colors[1][0],colors
 print('PASS',d,'slot background',colors)
 if (d/'linked.json').exists():
  for f in ['linked','linkediron','plusone','invtoggle']:
   p=data(f)['plan']
   assert p['taken']['minecraft:oak_planks']==3
   assert p['taken'][iron]==(3 if f=='plusone' else 2),p['taken']
  print('PASS',d,'linked chest, deduplication, inventory switch')
 if (d/'done.json').exists():
  p=data('done')['plan']
  assert raw not in p['raw'] and p['taken'][iron]==4
  assert data('partialagain')['plan']['raw'][raw]==2
  print('PASS',d,'complete and return to partial')
 if (d/'panned.json').exists():
  p=data('panned')
  assert (p['panX'],p['panY'])==(11,21)
  assert data('beforepicker')['panX']==0
  print('PASS',d,'panning / reset')
  choice=json.loads((d/'config/craftgraph.json').read_text())['choices']['global'][iron]
  assert choice.startswith('minecraft:iron_ingot_from_blasting_raw_iron#')
  assert data('plan')['runs'][choice]==data('liveblasted')['plan']['runs'][choice]==2
  print('PASS',d,'picker / blasting / live HUD update')
