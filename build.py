"""Rebuild from the installed Minecraft / NeoForge client and local viewer jars."""
from pathlib import Path
import argparse, subprocess, os, json, shutil, tempfile
p=argparse.ArgumentParser()
p.add_argument('minecraft',type=Path,help='Minecraft installation containing libraries and versions')
p.add_argument('jei',type=Path)
p.add_argument('emi',type=Path)
p.add_argument('mods',type=Path)
args=p.parse_args()
root=Path(__file__).resolve().parent
mc=args.minecraft.resolve()
lib=mc/'libraries'
ver='neoforge-21.1.268'
def load(key):
 return json.loads((mc/'versions'/key/(key+'.json')).read_text(encoding='utf-8'))
files=sorted((lib/'net/neoforged/neoforge/21.1.268').glob('neoforge-21.1.268-*.jar'))
files=[x for x in files if x.name.endswith(('-client.jar','-universal.jar'))]
files.append(lib/'net/minecraft/client/1.21.1-20240808.144430/client-1.21.1-20240808.144430-srg.jar')
if len(files)!=3:raise SystemExit('Install NeoForge 21.1.268 client first')
seen=set()
for entry in load(ver)['libraries']+load('1.21.1')['libraries']:
 key=entry['name'].split(':')
 pair=tuple(key[:2]+key[3:])
 path=lib/entry['downloads']['artifact']['path']
 if path.is_file() and pair not in seen:
  seen.add(pair)
  files.append(path)
files+=[args.jei.resolve(),args.emi.resolve()]
for prefix in ['appliedenergistics2-','sophisticatedcore-','sophisticatedbackpacks-','titanium-']:
 matches=list(args.mods.glob(prefix+'*.jar'))
 if not matches:raise SystemExit('Missing '+prefix+'*.jar')
 files.append(matches[0].resolve())
for path in files:
 if not path.is_file():raise SystemExit('Missing '+str(path))
dest=root/'build/libs'
dest.mkdir(exist_ok=True,parents=True)
with tempfile.TemporaryDirectory(dir=root/'build') as temp:
 classes=Path(temp)/'main'
 tests=Path(temp)/'test'
 for group,folder,cp in [('main',classes,files),('test',tests,[classes])]:
  subprocess.run(['javac','--release','21','-encoding','UTF-8','-proc:none','-d',str(folder),'-cp',os.pathsep.join(map(str,cp)),*map(str,sorted((root/'src'/group/'java').rglob('*.java')))],check=True)
 subprocess.run(['java','-cp',os.pathsep.join(map(str,[classes,tests])),'dev.craftgraph.PlannerTest'],check=True)
 subprocess.run(['java','-cp',os.pathsep.join(map(str,[classes,tests])),'dev.craftgraph.ProgressTest'],check=True)
 subprocess.run(['java','-cp',os.pathsep.join(map(str,[classes,tests])),'dev.craftgraph.Unit71'],check=True)
 subprocess.run(['java','-cp',os.pathsep.join(map(str,[classes,tests])),'dev.craftgraph.Unit72'],check=True)
 subprocess.run(['java','-cp',os.pathsep.join(map(str,[classes,tests])),'dev.craftgraph.CapacityTest73'],check=True)
 subprocess.run(['java','-cp',os.pathsep.join(map(str,[classes,tests])),'dev.craftgraph.PathsTest73'],check=True)
 subprocess.run(['java','-cp',os.pathsep.join(map(str,[classes,tests])),'dev.craftgraph.Unit74'],check=True)
 subprocess.run(['java','-cp',os.pathsep.join(map(str,[classes,tests])),'dev.craftgraph.Unit75'],check=True)
 subprocess.run(['java','-cp',os.pathsep.join(map(str,[classes,tests])),'dev.craftgraph.ViewerTest75'],check=True)
 subprocess.run(['javac','--release','21','-cp',str(classes),'-d',str(tests),str(root/'qa/BalanceChecks.java')],check=True)
 subprocess.run(['java','-cp',os.pathsep.join(map(str,[classes,tests])),'dev.craftgraph.BalanceChecks'],check=True)
 shutil.copytree(root/'src/main/resources',classes,dirs_exist_ok=True)
 subprocess.run(['jar','--create','--file',str(dest/'CraftGraph-0.7.5.1-mc1.21.1-neoforge.jar'),'--date=2026-12-27T00:00:00Z','-C',str(classes),'.'],check=True)
