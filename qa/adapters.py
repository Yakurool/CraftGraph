"""Verify observed state from the real modded clients."""
from pathlib import Path
import json,sys
def read(k):return json.loads((folder/(k+'.json')).read_text(encoding="utf-8"))
def expect(k,active,stacks,water):
 d=read(k)
 assert d['supported'] and d['valid'] and not d['partial'], k
 assert d['active']==active and d['stacks']=={'minecraft:'+i:n for i,n in stacks.items()}, (k,d['stacks'])
 assert d['fluids']==({'minecraft:water':water} if water else {}), (k,d['fluids'])
 print(k,active,d['stacks'],d['fluids'])
for path in sys.argv[1:]:
 folder=Path(path)
 expect('soph',1,dict(redstone=19),0)
 for k in ['tank','unbag','direct','offline']:expect(k,2,dict(redstone=19),4250)
 for k in ['bag','carried']:expect(k,3,dict(redstone=19,diamond=7),4250)
 for k in ['me','after','repeat','gridagain','reopened']:expect(k,1,dict(oak_planks=237),12000)
 assert read('me')['sources'][0]['network']
 assert all(x['excluded'] for x in read('me')['sources'][1:])
 expect("online",1,dict(oak_planks=237),12000)
 print('after power restored',read('online')['stacks'])
 print('PASS',folder)
