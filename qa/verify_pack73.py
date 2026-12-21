"""Read-only input checks against local FTB Continuum 2 1.0.4 files.
These check declared ingredients and outputs before KubeJS and JEI/EMI transformation.
"""
from pathlib import Path
import json,sys,zipfile
base=Path(sys.argv[1])
def recipe(prefix, name):
 files=list((base/'mods').glob(prefix+'*.jar'))
 assert len(files)==1,files
 ns, rid=name.split(':')
 with zipfile.ZipFile(files[0]) as z:
  return json.loads(z.read('data/'+ns+'/recipe/'+rid+'.json'))
def check(ok, text):
 if not ok: raise AssertionError(text)
 print('PASS',text)
p=recipe('Mekanism-1.','mekanism:sawing/planks')
check(p['input']=={'count':1,'tag':'minecraft:planks'} and p['main_output']=={'id':'minecraft:stick','count':6} and p['secondary_output']['id']=='mekanism:sawdust' and p['secondary_chance']==.25,'Mekanism saw • 1 plank -> 6 sticks and 25% sawdust')
a=recipe('appliedenergistics2-','ae2:inscriber/logic_processor_print')
b=recipe('appliedenergistics2-','ae2:inscriber/logic_processor')
check(a['mode']=='inscribe' and a['ingredients']['top']['item']=='ae2:logic_processor_press' and a['ingredients']['middle']['tag']=='c:ingots/gold','AE2 print • top press and middle gold')
check(b['mode']=='press' and b['ingredients']['top']['item']==a['result']['id'] and b['ingredients']['middle']['item']=='minecraft:redstone' and b['ingredients']['bottom']['item']=='ae2:printed_silicon','AE2 processor • printed circuit / redstone / printed silicon')
m=recipe('tfmg-','tfmg:sequenced_assembly/motor')
weights=[v['chance'] for v in m['results']]
check(m['loops']==3 and [s['type'] for s in m['sequence']]==['tfmg:winding']+['create:deploying']*3 and m['ingredient']['item']=='create:shaft','TFMG motor • 3 passes and 4 operations, initial shaft used once')
check([w/sum(weights) for w in weights]==[.9375,.03125,.03125],'TFMG output weights • 93.75% / 3.125% / 3.125%')
a=recipe('Modern-Industrialization-','modern_industrialization:trash_can_assembler')
check(a['type']=='modern_industrialization:assembler' and a['fluid_inputs']=={'fluid':'minecraft:lava','amount':1000} and a['item_inputs']=={'tag':'c:plates/steel','amount':8} and a['eu']*a['duration']==1600,'MI assembler • 8 plates, 1000 mB lava and 1600 EU')
d=recipe('industrialforegoing-','industrialforegoing:dissolution_chamber/range_addon_tier_11')
check(len(d['input'])==8 and d['inputFluid']=={'amount':1000,'fluid':'industrialforegoing:latex'} and d['processingTime']==200,'Industrial Foregoing • 8 slots plus 1000 mB latex, 200 ticks')
k=(base/'kubejs/server_scripts/recipes/endgame.js').read_text(encoding='utf-8')
r=k.split(".id('ftb:efab/mk3/reality_casing')")[0].rsplit('R.efab_mk3(',1)[1]
check("const HALF = 'ftb_team_dyson_50'" in k and all(x in r for x in ["16384, 600)",".itemIn('2x ' + T.casing('sv'))",".itemIn('4x ' + T.plate('sv'))",".itemIn('2x ' + D + 'beam')",".itemOut('4x ' + c2 + 'reality_casing')","'miei:stage': { stage: HALF }"]),'FTB KubeJS • four Reality Casings per batch, 50% stage')
with zipfile.ZipFile(base/'datapacks'/'ftb.zip') as archive:
 gravel=json.loads(archive.read('data/minecraft/loot_table/blocks/gravel.json'))['pools'][0]['entries'][0]['children'][1]['children'][0]
 check(gravel['name']=='ftb:flint_shard' and gravel['conditions'][0]['chances'][0]==.12 and gravel['functions'][0]=={'function':'minecraft:set_count','count':2}, 'FTB gravel • 12% for two shards without Fortune')
