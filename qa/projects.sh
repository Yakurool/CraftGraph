set -eu
d=$1
bash vanilla.sh $d
cp $d/plan.json $d/redo.json
cp $d/config/craftgraph.json $d/before.json
python3 ctrl $d 'click 374 16' 'tab minecraft:oak_button' 'click 647 15' 'shot foldedproject' expand 'pref minecraft:stick minecraft:stick' expand dump 'shot project' csv png
cp $d/plan.json $d/project.json
python3 ctrl $d 'hover minecraft:oak_planks' 'shot common' 'move 450 46' 'offset minecraft:piston' dump 'shot moved'
cp $d/plan.json $d/moved.json
python3 ctrl $d 'click 695 14' 'title Мастерская' 'click 268 135' 'click 234 188' 'click 574 135' 'shot menu' 'click 635 188' 'click 635 188' dump 'shot restored'
cp $d/plan.json $d/restored.json
bash export.sh $d
