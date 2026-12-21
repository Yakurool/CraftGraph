"""Read the actual NeoForge test snapshots. Pass the built JAR, then client profile paths."""
import json, hashlib, sys, struct
from pathlib import Path
jar=Path(sys.argv[1])
digest=lambda p: hashlib.sha256(p.read_bytes()).hexdigest()
print('SHA256',digest(jar))
def profile(d):
 def check(ok,msg):
  if not ok: raise AssertionError(d.name+' '+msg)
  print('PASS',d.name,msg)
 def data(name): return json.loads((d/(name+'.json')).read_text())
 log=d.with_suffix('.log').read_text(errors='replace')
 check(digest(d/'mods'/jar.name)==digest(jar),'client JAR matches build')
 check('CG_TEST PASS BUTTON' in log and 'CG_TEST [stop]' in log and not any(x in log for x in ('CG_TEST FAIL','CraftGraph recipe preview ','CraftGraph calculation','CraftGraph session restore','CraftGraph session save','CraftGraph capacity','CraftGraph: recipe category unavailable')), 'viewer button, no CraftGraph test errors, shutdown')
 shots=list(d.glob('*.png'))
 check(shots and all(struct.unpack('>II',p.read_bytes()[16:24])==(1800,1024) for p in shots),str(len(shots))+' game screenshots 1800x1024')
 if d.name=='c73_emi':
  p=data('fixed')
  check(bool(data('cycle')['cycles']) and not p['cycles'] and p['raw']=={'minecraft:clay':2} and p['leftover']=={'minecraft:clay_ball':3} and p['count']==5,'clay cycle, explicit raw block, 2 runs for 5 balls and 3 left')
  return
 if d.name.startswith('r73'):
  p=data('restart');check(p['tabs'][:2]==['minecraft:piston','minecraft:chest'] and p['count']==4 and len(p['cards'])==7 and p['need']['minecraft:iron_ingot']==4,'reopened piston, tabs and choices across clients')
  return
 if d.name.startswith('pack'):
  check(data('Casing')['locked'] and not data('unlock')['locked'] and data('relock')['locked'],'Reality Casing, stage locked, unlocked, relocked')
  check(data('Cell')['root']=='ae2:item_storage_cell_64k','64k item storage cell via MI assembler')
  check(any('sequenced_assembly/motor' in k for k in data('motor')['steps']),'TFMG motor')
 else:
  p=data('tree')
  check(len(p['cards'])==7 and p['need']['minecraft:iron_ingot']==1 and p['need']['minecraft:cobblestone']==4,'piston bill and 7 cards')
  if d.name.endswith('_both'):
   check(data('raw_iron')['tabs'][0]=='minecraft:piston','piston restored before adding ore tab')
  else:
   check(data('raw')['raw']=={'minecraft:piston':1} and not data('raw')['links'] and data('undo')['steps']==p['steps'],'raw root via context menu and undo')
   check(len(data('small')['cards'])==1 and len(data('reveal')['cards'])==7,'expand all via context menu')
   for a,b in [('before','esc'),('second','exit')]:
    check(set(data(a)['expanded'])==set(data(b)['expanded']) and all(data(a)[key]==data(b)[key] for key in ['root','count','cards','tabs','zoom','dx','dy','steps','dir','offsets','pins']),'session '+b)
   check(data('exit')['tabs']==['minecraft:piston','minecraft:chest'] and all(data(k)['tabs']==['minecraft:piston'] for k in ['closeTab','afterClose']),'only selected tab closed and stays closed')
   check(data('capacity')['count']==4 and data('extra')['count']==6,'four additional pistons with zero or two ready')
   check(all(data('direction'+str(i))['dir']==i for i in range(4)),'four directions')
   check(any('light_gray_dye_from_' in k for k in data('dyechosen')['steps']) and digest(d/'dye1.png')!=digest(d/'dye2.png'),'dye recipe selected on second page')
   if d.name=='f73_emi':
    check(len(data('hudopen')['areas'])>len(data('hudclosed')['areas']),'mini tree fold and expand all')
 if (d/'direct.json').exists():
  check(data('direct')['root']=='minecraft:raw_iron' and any('block_drop/minecraft:iron_ore/' in k for k in data('direct')['steps']),'direct JEI Block Drops button')
 for name,src,chance in [('raw_iron','iron_ore',1),('flint','gravel',.1),('clay_ball','clay',1),('oak_sapling','oak_leaves',-1)]:
  if name in ('oak_sapling','clay_ball') and not list((d/'mods').glob('AdvancedLootInfo*')):continue
  p=data(name)
  if name=='flint' and d.name.startswith('pack'):
   check(not any('block_drop/minecraft:gravel/' in k for k in p['steps']), 'gravel does not give vanilla flint in this pack')
   q=data('shard')['selected']['ftb:flint_shard']
   check('block_drop/minecraft:gravel/' in q['id'] and q['outputs'][0]['chance']==.12 and q['outputs'][0]['count']==2 and 'ftb:flint_shard' in data('shard')['random'], '12% for two flint shards in FTB')
   continue
  sel=p['selected'].get('minecraft:'+name,{})
  check(('block_drop/minecraft:'+src+'/') in sel.get('id','') and sel['outputs'][0]['chance']==chance and (name!='clay_ball' or sel['outputs'][0]['count']==4),name+' via '+src+' chance '+str(chance))
for d in sys.argv[2:]:profile(Path(d))
