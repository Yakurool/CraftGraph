"""Check actual Minecraft profiles after the scenarios listed in README72.md."""
import json,sys,hashlib,statistics,collections,itertools
from pathlib import Path
from PIL import Image,ImageChops
def data(d,k):
 return json.loads((d/(k+'.json')).read_text())
def ok(cond,msg):
 if not cond: raise AssertionError(msg)
 print('PASS',msg)
def shot(d,k):
 with Image.open(d/(k+'.png')) as im:
  assert im.size==((2700,1536) if d.name=='final72_both' else (1800,1024))
  return im.convert('RGB')
def profile(d):
 log=d.with_suffix('.log').read_text(errors='replace')
 ok('CG_TEST PASS BUTTON' in log and 'CG_TEST FAIL' not in log and 'CraftGraph recipe preview ' not in log and 'CraftGraph calculation' not in log and 'CraftGraph skipped unavailable goal' not in log and 'CG_TEST [stop]' in log, str(d)+' viewer button, commands, shutdown')
 assert shot(d,'initial')
 return hashlib.sha256(next((d/'mods').glob('CraftGraph-*.jar')).read_bytes()).hexdigest()
b=Path('final72_both');j=Path('final72_jei');e=Path('final72_emi')
hashes={profile(x) for x in (b,j,e)}
read=lambda n:data(b,n)
ok('deepslate_iron_ore' in data(j,'config/craftgraph')['choices']['global']['minecraft:iron_ingot'],'JEI selected recipe persisted')
ok(data(e,'plan')['opts']['perf']==2,'EMI settings screen applied speed preset')
for i in range(4):
 p=read('direction'+str(i));assert p['dir']==i and len(p['cards'])==7
 for a,c in itertools.combinations(p['cards'].values(),2):
  assert any(u['x']+u['w']<=v['x'] or u['y']+u['h']<=v['y'] for u,v in ((a,c),(c,a)))
 for l in p['links']:
  a,c=p['cards'][l['source']],p['cards'][l['target']]
  assert (a['x']<c['x'],a['x']>c['x'],a['y']<c['y'],a['y']>c['y'])[i]
 ok(True,'layout '+str(i)+' orientation, no overlapping cards')
ok(read('minimum')['zoom']==.1 and read('compact')['zoom']<.4,'compact zoom')
ok(ImageChops.difference(shot(b,'half'),shot(b,'expanded')).getbbox() and ImageChops.difference(shot(b,'half'),shot(b,'closed')).getbbox(),'transition frames differ')
g=read('group');h=read('dragged')
def shift(id):return tuple(h['cards'][id][k]-g['cards'][id][k] for k in ('x','y'))
ok(len(g['group'])==2 and len({shift(i) for i in g['group']})==1 and all((shift(i)!=(0,0))==(i in g['group']) for i in g['cards']),'rectangle + Ctrl, rigid translation')
def iron(p):return next(a for a in p['cards'].values() if a['key']=='minecraft:iron_ingot')
ok(all(iron(h)[k]%8==0 for k in ('x','y')),'8 unit snap')
for a,c in [('group','undone'),('dragged','redone'),('pinned','repin'),('folded','refold'),('pinned','less'),('larger','again'),('again','unmark'),('mark','remark'),('beforeSwap','backSwap'),('backSwap','undoReset'),('saved','restored'),('restored','unfold')]:
 x,y=read(a),read(c)
 for k in ('count','need','raw','runs','taken','cards','pins','offsets','dx','dy','zoom'):
  assert x[k]==y[k],(a,c,k)
 ok(True,a+' = '+c+' including camera')
ok(not read('unpin')['pins'] and len(read('pinned')['pins'])==1 and iron(read('larger'))==iron(read('pinned')),'pin remains fixed')
ok(read('larger')['need']['minecraft:iron_ingot']==4 and read('larger')['raw']['minecraft:iron_ore']==4 and read('mark')['taken']['minecraft:iron_ingot']==2 and read('mark')['raw']['minecraft:iron_ore']==2,'4 pistons need 4 iron, 2 marked -> 2 ore')
def center(p):
 a=iron(p);return [p['d'+k]+(a[k]+a[n]*.5)*p['zoom'] for k,n in [('x','w'),('y','h')]]
ok(center(read('swap'))==center(read('beforeSwap')) and read('swap')['raw']['minecraft:deepslate_iron_ore']==4,'new recipe anchored to original center')
ok(not read('reset')['pins'] and not read('reset')['offsets'] and len(read('folded')['cards'])==1,'full reset and fold')
rows=collections.defaultdict(list)
for s in (e/'bench72.csv').read_text().splitlines()[1:]:
 n,r,*t=map(int,s.split(','))
 if r:rows[n].append(t)
for n in [100,500,1000,3000]:
 assert len(rows[n])==5
 print('MEDIAN',n,'solve, layout, GUI (ms)',*[statistics.median(c)/1000 for c in zip(*rows[n])])
if 'upgrade' in sys.argv:
 o,q,r=map(Path,['previous72_jei','migration_final72_emi','restart_final72_emi'])
 assert profile(o) not in hashes
 hashes.update([profile(q),profile(r)])
 a=data(o,'plan');c=data(q,'migrated')
 ok(c['opts']['wheel']==19 and c['opts']['theme']==3 and c['count']==a['count']==4,'0.7.1.2 JEI -> 0.7.2 EMI project, custom wheel, palette and quantity')
 ok(c['runs']==a['runs'] and c['raw']==a['raw'] and c['overrides']==a['overrides'],'same production and raw materials across viewers')
 ok(len({hashlib.sha256(shot(q,'theme'+str(i)).tobytes()).digest() for i in range(8)})==8,'8 distinct palette frames')
 ok([data(q,k)['opts']['perf'] for k in ('quality','balanced','speed')]==[0,1,2],'three performance presets')
 ok(all(data(q,'zoomed')[k]==data(r,'plan')[k] for k in ['zoom','dx','dy']),'saved project camera after restart')
if 'pack' in sys.argv:
 d=Path('pack_final72')
 hashes.add(profile(d))
 ok(data(d,'Casing')['locked'] and not data(d,'unlock')['locked'] and data(d,'relock')['locked'],'FTB stage locked, unlocked, locked again')
 for label,totals in [('Casing',(0,0)),('unlock',(2,4)),('relock',(0,0)),('Cell',(11,14)),('motor',(3,8))]:
  p=data(d,label)
  ok((len(p['steps']),len(p['pending']))==totals and not p['incomplete'],f'{label} steps and pending = {totals}')
 ok(data(d,'Cell')['root']=='ae2:item_storage_cell_64k','FTB AE2 item cell 64k')
 ok(any('sequenced_assembly/motor' in r for r in data(d,'motor')['runs']),'FTB TFMG sequenced assembly')
 ok(ImageChops.difference(shot(d,'assembly71'),shot(d,'assemblyNEXT71')).crop((300,200,1500,850)).getbbox(),'assembly frames differ inside preview')
ok(len(hashes)==1,'identical 0.7.2 JAR '+next(iter(hashes)))
