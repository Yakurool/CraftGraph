from pathlib import Path
import json,sys,hashlib
from PIL import Image,ImageChops
def sha(f):return hashlib.sha256(f.read_bytes()).hexdigest()
jar=next(Path(__file__).resolve().parents[1].joinpath('build/libs').glob('*.jar'))
print('SHA256',sha(jar))
for d in map(Path,sys.argv[1:]):
 def plan(k):return json.load(open(d/(k+'.json')))
 p=plan('piston')
 assert sha(d/'mods'/jar.name)==sha(jar)
 assert 'CG_TEST PASS BUTTON' in d.with_suffix('.log').read_text()
 assert p['root']=='minecraft:piston' and p['need']['minecraft:oak_planks']==3 and p['leftover']=={'minecraft:oak_planks':1},p['leftover']
 assert not p['locked'] and not p['pending'] and not p['cycles'] and not p['incomplete']
 assert p['selected']['minecraft:piston']['grid'] and len(p['selected']['minecraft:piston']['inputs'])==9
 assert p['selected']['minecraft:iron_ingot']['id'].split('#')[0]=='minecraft:iron_ingot_from_smelting_raw_iron'
 assert len(p['cards'])==7
 print('PASS',d,'viewer button, piston, 7 cards, one oak plank left')
 trace=Image.open(d/'trace.png').convert('RGB')
 counts={k:n for n,k in trace.getcolors(100000)}
 for col in [(255,255,255),(255,89,89),(98,233,149)]:assert counts.get(col,0)>150,(d,col)
 out=d/'screenshots/craftgraph'
 im=Image.open(sorted(out.glob('*.png'))[0])
 assert im.width>1800 and im.height>1024
 im.verify()
 assert 'Остаток;"Дубовые доски";"minecraft:oak_planks";1;' in sorted(out.glob('*.csv'))[0].read_text()
 print('PASS',d,'three highlights, PNG', im.size,'and CSV')
 a,b,c=plan('ladder'),plan('undo'),plan('redo')
 assert a['root']==b['root']==c['root']=='minecraft:ladder'
 assert a['leftover']['minecraft:ladder']==2
 assert a['runs']==c['runs'] and b['runs']!=a['runs']
 assert 'minecraft:stick' in b['pending']
 assert ImageChops.difference(Image.open(d/'expanded.png').convert('RGB'),Image.open(d/'collapsed.png').convert('RGB')).getbbox()
 print('PASS',d,'tabs, ladder, recipe picker, undo/redo and folding')
 assert 'CG_TEST FAIL' not in d.with_suffix('.log').read_text()
 assert plan('two')['need']['minecraft:oak_planks']==6 and plan('two')['leftover']=={'minecraft:oak_planks':2}
 print('PASS',d,'amount change, two pistons leave two oak planks')
