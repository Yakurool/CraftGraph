set -eu
d=$1
python3 ctrl $d 'click 695 14' 'click 611 394' 'click 412 231' 'click 412 231' 'click 319 256' 'click 472 208' 'shot exportmenu' 'click 312 302' 'pause 1' 'click 695 14' 'click 611 394' 'click 560 302' 'click 695 14' 'click 515 163' 'shot importmenu' 'click 635 188' 'click 635 188' dump 'shot imported'
cp $d/plan.json $d/imported.json
python3 ctrl $d 'click 150 14' 'click 884 69' 'click 647 15' expand dump 'shot increased'
cp $d/plan.json $d/increased.json
