set -eu
d=$1
python3 ctrl $d 'pref minecraft:iron_ingot minecraft:iron_ingot_from_iron_block' expand dump 'shot cycle' 'click 60 504' 'shot path'
cp $d/plan.json $d/cycle.json
python3 ctrl $d 'history undo' expand dump 'shot recovered'
cp $d/plan.json $d/recovered.json
