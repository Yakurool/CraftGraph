set -eu
d=$1
python3 ctrl $d start 'copy Casing' 'move 450 46' 'shot lock' 'stage add' 'pause 3.1' dump 'shot unlock'
cp $d/plan.json $d/unlock.json
python3 ctrl $d 'stage remove' 'pause 3.4' dump 'shot relock'
cp $d/plan.json $d/relock.json
python3 ctrl $d 'open modern_industrialization:assembler ftb:ae2_me/ae2_item_storage_cell_64k' 'copy Cell' 'move 450 46' 'click 647 15' 'tab tfmg:electric_motor' 'pref tfmg:electric_motor tfmg:sequenced_assembly/motor' 'shot motor' 'pause 0.3' 'shot motor2' 'tab continuum2:reality_casing' 'click 647 15' 'shot packboard' dump expand dump 'shot packall' csv png 'pause 4'
cp $d/plan.json $d/project.json
python3 ctrl $d 'click 695 14' 'title Орбита' 'click 265 135' 'click 585 135' 'shot packmenu' 'click 635 188' 'click 635 188' dump 'shot packrestore'
cp $d/plan.json $d/restored.json
