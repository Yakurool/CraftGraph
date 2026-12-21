from pathlib import Path
import sys,json
d=Path(sys.argv[1])/'config'
d.mkdir(exist_ok=True,parents=True)
def palette(idx,nums):
 return dict(theme=idx,**dict(zip('back card edge text muted accent header active gold'.split(),[int(x,16) for x in nums.split()])))
g=palette(3,'090e13 182127 62818d e1f8ff aac0ca 47d7ff 22343e 104e67 9be5ff')
q=palette(6,'bdcbd9 eff4fc 637b99 152947 344c6c 164aac d7e3f7 b7d2fa 854012')
with (d/'craftgraph.json').open('x') as out:
 json.dump(dict(local=[],choices={},options=dict(g,w0=21),presets=dict(Custom=dict(g,accent=0xDED354),Preview=q,Old=g)),out)
