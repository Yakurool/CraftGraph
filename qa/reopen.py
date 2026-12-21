from pathlib import Path
import json,sys,hashlib
from PIL import Image
def sha(f):return hashlib.sha256(f.read_bytes()).hexdigest()
jar=next(Path(__file__).resolve().parents[1].joinpath('build/libs').glob('*.jar'))
for k,old in [('jei','emi'),('emi','jei')]:
 d=Path('resume40_'+k);former=Path('pro40_'+old)
 def plan(f,name):return json.load(open(f/(name+'.json')))
 assert sha(d/'mods'/jar.name)==sha(jar)
 assert 'CG_TEST FAIL' not in d.with_suffix('.log').read_text()
 assert 'CG_TEST PASS BUTTON' in d.with_suffix('.log').read_text()
 assert sha(d/'config/craftgraph.json')==sha(Path('pro40_'+k)/'before.json')
 for key in ['runs','raw','leftover','need','pending','locked','goals','offsets']:
  assert plan(Path('pro40_'+k),'restored')[key]==plan(d,'prior')[key],key
  assert plan(former,'imported')[key]==plan(d,'transferred')[key],key
  assert plan(former,'increased')[key]==plan(d,'duplicate')[key],key
 print('PASS',old,'->',k, 'reopen saved project, transfer JSON, same order as two identical tabs')
 assert len(list((d/'config/craftgraph/projects').glob('*.json')))==2
 collapsed=plan(d,'afterexport')
 assert not collapsed['expanded'] and len(collapsed['cards'])==3
 im=Image.open(next((d/'screenshots/craftgraph').glob('*.png')))
 assert im.width>3200 and im.height>1500
 im.verify()
 print('PASS',k,'copy, export all from folded view',im.size,'then restore 3 collapsed goals')
 cycle=plan(d,'cycle')
 after=plan(d,'recovered')
 assert cycle['cycles']==[{'from':1,'path':['minecraft:piston','minecraft:iron_ingot','minecraft:iron_block','minecraft:iron_ingot']}]
 assert cycle['runs'][cycle['selected']['minecraft:ladder']['id']]==1
 assert cycle['runs'][cycle['selected']['minecraft:oak_button']['id']]==1
 assert not after['cycles'] and after['runs']==plan(d,'duplicate')['runs']
 print('PASS',k,'cycle with intact parallel goals and undo')
