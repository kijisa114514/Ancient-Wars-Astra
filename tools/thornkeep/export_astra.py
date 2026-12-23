import numpy as np,json,nbtlib as n,sys
from pathlib import Path
here=Path(__file__).parent
root=Path(sys.argv[1])
f=np.load(here/'artifacts/design.npz')
keys=json.loads(str(f['keys']))
src={(int(x),int(y)-64,int(z)):keys[i] for (x,y,z),i in zip(f['pos'],f['sid'])}
config=json.loads((here/'defence.json').read_text())
meta={}
for x,y,z,role,r in config['posts']:
 if role=='leader':x=-1
 assert src.get((x,y,z),'minecraft:air')=='minecraft:air'
 src[x,y,z]='awr:unit_station'
 held={'archer':'bow','siege_engineer':'iron_axe','knight':'iron_sword','leader':'diamond_sword','priest':'iron_sword'}.get(role,'iron_sword')
 meta[x,y,z]=n.Compound(id=n.String('awr:unit_station'),faction=n.String('empire'),role=n.String(role),mainhand=n.String('minecraft:'+held),once=n.Byte(1),player_range=n.Int(r),spawn_delay=n.Int(4))
for x,y,z,pool in config['chests']:
 assert src[x,y,z].startswith('minecraft:chest')
 meta[x,y,z]=n.Compound(id=n.String('minecraft:chest'),LootTable=n.String('awr:chests/thornkeep/'+pool))
palette=[];blocks=[];index={}
for pos,state in src.items():
 x,y,z=pos
 if state=='minecraft:air' and y>0:continue
 if state not in index:
  index[state]=len(palette)
  name,_,pr=state.partition('[')
  tag=n.Compound(Name=n.String(name))
  if pr:tag['Properties']=n.Compound({k:n.String(v) for k,v in (a.split('=') for a in pr[:-1].split(','))})
  palette.append(tag)
 b=n.Compound(pos=n.List[n.Int]([x+48,y+5,z+48]),state=n.Int(index[state]))
 if pos in meta:b['nbt']=meta[pos]
 blocks.append(b)
shape=[97,34,97]
file=root/'structure/astra/thornkeep.nbt'
file.parent.mkdir(exist_ok=True)
n.File(dict(size=n.List[n.Int](shape),palette=n.List[n.Compound](palette),blocks=n.List[n.Compound](blocks),entities=n.List[n.Compound](),DataVersion=n.Int(3955)),gzipped=True).save(file)
def write(p,o):p.write_text(json.dumps(o,indent=1,ensure_ascii=False)+'\n','utf8')
slot=root/'worldgen/vehicle_slots.json'
v=json.loads(slot.read_text())
v['astra/thornkeep']=dict(size=shape,faction='empire',slots=[[name,2,x+48.5,y+5,z+48.5,180-yaw,180-yaw] for x,y,z,name,yaw in config['guns']])
write(slot,v)
p=root/'worldgen/structures.json'
a=[i for i in json.loads(p.read_text()) if i['id']!='astra/thornkeep']
a.append(dict(id='astra/thornkeep',type='ground',territory='empire',faction='empire',worldGen=False,biomes=['minecraft:plains','minecraft:meadow'],biomeWhiteList=True,dimensionList=[0],dimensionWhiteList=True,size=shape,offset=[48,6,48],selectionWeight=1,minDuplicateDistance=2048,clusterValue=25,border=0,preserveBlocks=True,preventNaturalHostileSpawns=True))
p.write_text(json.dumps(a,separators=(',',':'),ensure_ascii=False)+'\n','utf8')
def pool(lo,hi,entries):
 def rng(a,b):return dict(type='minecraft:uniform',min=a,max=b) if a!=b else a
 return dict(rolls=rng(lo,hi),entries=[dict(type='minecraft:item',name='minecraft:'+name,weight=w,functions=[dict(function='minecraft:set_count',count=rng(l,h))]) for name,w,l,h in entries])
def table(name,*pools):
 dest=root/('loot_table/chests/thornkeep/'+name+'.json')
 dest.parent.mkdir(exist_ok=True,parents=True)
 write(dest,dict(type='minecraft:chest',pools=pools))
table('arsenal',pool(3,5,[('arrow',8,8,24),('iron_ingot',6,2,5),('gunpowder',4,2,6),('flint',4,3,6)]),pool(1,1,[('crossbow',4,1,1),('iron_sword',3,1,1),('shield',4,1,1),('iron_chestplate',2,1,1)]))
table('quarters',pool(4,6,[('bread',8,2,5),('cooked_beef',4,2,4),('apple',5,2,5),('leather',3,1,3),('torch',4,4,12),('gold_nugget',2,2,6)]))
table('chapel',pool(3,5,[('book',6,1,3),('paper',6,2,6),('candle',5,2,6),('gold_ingot',3,1,3),('experience_bottle',2,1,4)]),pool(1,1,[('golden_apple',1,1,1),('emerald',4,1,4)]))
table('treasury',pool(3,5,[('gold_ingot',7,2,5),('iron_ingot',6,3,8),('emerald',6,2,6),('lapis_lazuli',5,3,8)]),pool(1,1,[('diamond',2,1,3),('golden_apple',4,1,2),('diamond_horse_armor',1,1,1),('experience_bottle',5,4,10)]))
print(len(blocks),len(meta),len(palette))