from pathlib import Path
import hashlib,sys,json
from PIL import Image,ImageChops
def sha(f):return hashlib.sha256(f.read_bytes()).hexdigest()
jar=next(Path(__file__).resolve().parents[1].joinpath('build/libs').glob('*.jar'))
print('SHA256',sha(jar))
for d in map(Path,sys.argv[1:]):
 def plan(k):return json.load(open(d/(k+'.json')))
 log=d.with_suffix('.log').read_text(errors='replace')
 assert 'CG_TEST PASS BUTTON' in log and 'CG_TEST FAIL' not in log
 assert sha(d/'mods'/jar.name)==sha(jar)
 p=plan('project')
 assert p['combined'] and p['goals']=={'minecraft:piston':1,'minecraft:ladder':1,'minecraft:oak_button':1}
 assert not p['locked'] and not p['pending'] and not p['cycles'] and not p['incomplete']
 k='minecraft:oak_planks'
 id=p['selected'][k]['id']
 assert p['runs'][id]==2 and p['need'][k]==8
 assert len(set(l['target'] for l in p['links'] if l['source']==id))==3
 assert p['leftover']=={'minecraft:ladder':2,'minecraft:stick':1}
 assert sha(d/'before.json')==sha(d/'config/craftgraph.json')
 print('PASS',d,'three goals, 8 planks, one producer, three consumers, two batches, isolated preferences')
 restored=plan('restored')
 assert restored['offsets'] and restored['cards']==plan('moved')['cards']
 assert restored['overrides']==p['overrides']
 assert json.load(open(next((d/'config/craftgraph/projects').glob('*.json'))))['favorite']
 print('PASS',d,'save, favorite, restore, layout')
 for key in ['need','raw','runs','goals','leftover','expanded','cards']:
  assert restored[key]==plan('imported')[key],key
 inc=plan('increased')
 assert inc['goals']['minecraft:piston']==2 and inc['need'][k]==11 and inc['leftover'][k]==1
 print('PASS',d,'JSON import, increase goal, 11 planks, one left')
 out=d/'screenshots/craftgraph'
 assert 'Цели' in next(out.glob('*.txt')).read_text()
 assert any('Цели;"Лестница"' in file.read_text() for file in out.glob('*.csv'))
 imgs=sorted(out.glob('*.png'))
 assert len(imgs)>=3
 im=Image.open(imgs[-1]).convert('RGBA')
 assert im.getpixel((1,1))[3]==0 and im.getchannel('A').getextrema()==(0,255)
 print('PASS',d,'TXT, CSV, PNG and transparent PNG',im.size)
