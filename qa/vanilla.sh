set -eu
d=$1
python3 ctrl $d start 'move 466 48' 'copy first' expand 'shot pending' dump choices 'pref planks minecraft:oak_planks' 'pref minecraft:oak_planks minecraft:oak_planks' 'pref minecraft:cobblestone raw' 'pref minecraft:redstone raw' 'pref minecraft:iron_ingot minecraft:iron_ingot_from_smelting_raw_iron' 'pref minecraft:oak_log raw' 'pref minecraft:raw_iron raw' expand dump
cp $d/plan.json $d/piston.json
python3 ctrl $d 'tab minecraft:hopper' 'click 145 13' 'shot piston' 'click 885 69' dump 'shot two'
cp $d/plan.json $d/two.json
python3 ctrl $d 'click 810 69' 'click 842 480' 'csv' 'hover minecraft:iron_ingot' 'shot trace' 'find слиток' 'shot found' 'tab minecraft:ladder' expand 'pick minecraft:stick' 'shot selector' 'click 322 54' expand dump 'shot ladder'
cp $d/plan.json $d/ladder.json
python3 ctrl $d 'history undo' dump
cp $d/plan.json $d/undo.json
python3 ctrl $d 'history redo' dump 'right 16 110' 'shot collapsed' 'click 16 110' 'shot expanded'
