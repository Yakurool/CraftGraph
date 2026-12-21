"""Validate the recorded observations of a real 0.6.0 client. Run with Python 3 and Pillow."""
import json
import sys
from pathlib import Path
from PIL import Image


def data(label):
    return json.loads((folder / (label + '.json')).read_text(encoding="utf-8"))


def item(**kwargs):
    return {"minecraft:" + k: v for k, v in kwargs.items()}


def shot(name):
    with Image.open(folder / (name + '.png')) as im:
        assert im.size == (1800, 1024), im.size
        im.verify()


def validate():
    assert data('first')['supported'] and data('first')['mode'] == 0
    assert data('ready')['mode'] == 1 and not data('before')['stacks']
    for label in ('linked', 'reverse'):
        d = data(label)
        assert d['active'] == 2 and d['linked'] and d['stacks'] == item(oak_planks=3)
        assert d['taken'] == d['stacks'] and not d['partial']
    assert data('counted')['raw'] == item(cobblestone=4, redstone=1, raw_iron=1)
    assert data('barrel')['mode'] == 2 and data('barrel')['active'] == 3
    assert data('barrel')['stacks'] == item(oak_planks=3, cobblestone=4)
    for label in ('box', 'transferred', 'near'):
        d = data(label)
        assert d['active'] == 4 and d['raw'] == item(redstone=1)
        assert d['taken'] == item(oak_planks=3, cobblestone=4, iron_ingot=1)
        assert d['stacks']['minecraft:oak_planks'] == (3 if label == 'box' else 1)
    for n, kinds in enumerate([[], [1], [2], [3], [4,4,4], [3,1,2,4,4,4]]):
        v = data('preset' + str(n))['view']
        assert v['percent'] == 0 and [r['kind'] for r in v['lines']] == kinds
        shot('hud' + str(n))
    assert data('far')['active'] == 0 and data('far')['taken'] == item(oak_planks=2)
    assert data('broken')['active'] == 3 and data('broken')['raw'] == item(cobblestone=4, redstone=1)
    assert data('finished')['view']['percent'] == 100 and not data('finished')['runs']
    assert data('cleared')['active'] == 0 and not data('cleared')['sources']
    v = data('projected')['view']
    assert (v['percent'], v['ready'], v['goals']) == (50, 1, 2)
    assert data('projected')['goals'] == item(piston=1, ladder=1)
    for name in ('viewer', 'initial', 'options', 'manual', 'linked', 'counted', 'optionsfull', 'far', 'finished', 'project'):
        shot(name)


for arg in sys.argv[1:]:
    folder = Path(arg)
    if (folder / 'blocked.json').exists():
        d = data('blocked')
        assert d['supported'] and not d['allowed'] and not d['valid'] and not d['stacks'] and d['mode'] == 0
    elif (folder / 'rejoined.json').exists():
        assert data('deferred')['mode'] == 1 and not data('deferred')['stacks']
        assert data('rejoined')['linked'] and data('rejoined')['stacks'] == item(oak_planks=1)
        assert not data('removed')['stacks'] and not data('removed')['linked']
    else:
        validate()
    print('PASS', folder)
