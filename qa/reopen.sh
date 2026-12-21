set -eu
d=$1
python3 ctrl $d start 'move 450 46' 'click 694 14' 'shot reopen' 'click 627 189' 'click 627 189' dump 'shot prior'
cp $d/plan.json $d/prior.json
python3 ctrl $d 'click 694 14' 'click 541 164' 'click 627 189' 'click 627 189' dump 'shot transferred'
cp $d/plan.json $d/transferred.json
python3 ctrl $d 'tab minecraft:piston' 'click 647 15' expand dump 'shot duplicate'
cp $d/plan.json $d/duplicate.json
python3 ctrl $d 'click 695 14' 'title Дубль' 'click 426 137' 'shot copy' 'back' 'right 16 108' 'click 695 14' 'click 611 394' 'click 472 208' 'click 312 302' 'pause 2' dump 'shot collapsed'
cp $d/plan.json $d/afterexport.json
