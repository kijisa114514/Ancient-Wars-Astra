"""Upgrade original build5 templates in place. Run once on the two-layer fishery pack. Requires nbtlib."""
import nbtlib as n
import pathlib,sys
src=pathlib.Path(sys.argv[1])
ids='field paddy trellis melons berries fungi stalks special fishery'.split()
def upgrade(k):
 t=n.load(src/(k+'.nbt'))
 b={tuple(map(int,e['pos'])):e for e in t['blocks']}
 a=next(p for p,e in b.items() if 'PlotOffset' in e.get('nbt',{}))
 r=list(map(int,b[a]['nbt']['PlotOffset']))
 if k=='fishery' and r[1]==-5:return
 pal=t['palette']
 def put(x,y,z,name,**props):
  name=name if ':' in name else 'minecraft:'+name
  state=n.Compound(Name=n.String(name))
  if props:state['Properties']=n.Compound({s:n.String(str(v)) for s,v in props.items()})
  if state not in pal:pal.append(state)
  b[x,y,z]=n.Compound(state=n.Int(pal.index(state)))
 def shift(h):
  nonlocal b,a
  b={(x,y+h,z):e for (x,y,z),e in b.items()}
  a=(a[0],a[1]+h,a[2]);t['size'][1]=n.Int(int(t['size'][1])+h)
 if k=='fishery':
  shift(4)
  r[1]=-5
  for x in range(17):
   for z in range(13):
    pond=1<=x<=15 and 1<=z<=11
    if pond:put(x,0,z,'dirt')
    for y in range(1,6):
     if pond:put(x,y,z,'water',level=0)
     elif (x,y,z) not in b:put(x,y,z,'dirt')
 else:
  if k in ('field','trellis','melons','stalks','special'):shift(1)
  lo,hi=(4,12) if k=='fungi' else (2,14)
  top,end=(3,9) if k=='fungi' else (2,10)
  h=a[1]
  for x in range(lo,hi+1):
   for z in range(top,end+1):
    wet=z==6 and x in (4,12)
    for y in range(h):
     b.pop((x,y,z),None)
    if k in ('trellis','special','stalks'):
     for y in range(h,int(t['size'][1])):b.pop((x,y,z),None)
    def base(name,**kw):put(x,h-1,z,name,**kw)
    def water():
     put(x,h-2,z,'dirt')
     base('water',level=0)
    if k=='paddy':water()
    if k in ('field','trellis','melons'):
     if wet:water()
     elif k=='melons' and (z in (3,5,7,9) or z==6 and x not in (2,5,7,9,13)):base('dirt')
     else:base('farmland',moisture=7)
     if k=='trellis':
      if not wet:
       for dy in (1,2):put(x,h+dy,z,'farmersdelight:rope')
      put(x,h+3,z,'glass')
    if k=='berries':base('dirt')
    if k=='fungi':base('farmersdelight:rich_soil')
    if k=='stalks':
     if x in (3,6):water()
     elif x in (2,4,5,7) or x in (11,12,13,14) and (x+z)%2==1:base('sand')
     elif x in (8,9) or x==10 and z%2==1:base('dirt')
     else:base('dirt_path')
    if k=='special':
     if x<=6:base('sand')
     elif x>=10:
      put(x,h-3,z,'dirt')
      for y in (h-2,h-1):put(x,y,z,'water',level=0)
     else:
      base('dirt')
      if x==8 and z in (3,6,9):
       for y in range(h,h+3):put(x,y,z,'oak_log',axis='y')
  if k=='special':
   for x in range(9,16):
    for z in range(1,12):
     if 10<=x<=14 and 2<=z<=10:continue
     for y in (h-2,h-1):
      if (x,y,z) not in b:put(x,y,z,'dirt')
  if k=='stalks':
   # One block of horizontal clearance between the cactus beds and both walls.
   for x in range(10,16):
    b.pop((x,h,1),None)
   for z in range(1,11):b.pop((15,h,z),None)
   for x,z in ([(x,0) for x in range(10,17)]+[(10,1)]+[(16,z) for z in range(1,12)]):
    put(x,h-1,z,'stone_bricks')
    put(x,h,z,'stone_brick_wall')
   for x in (3,6):
    for z in (1,11):put(x,h-1,z,'stone_bricks')
  if k=='berries':
   for x in (11,14):
    for z,dz in [(2,1),(10,11)]:
     for dy in range(3):
      b.pop((x,h+dy,z),None)
      put(x,h+dy,dz,'cobblestone')
     put(x,h+3,dz,'cobblestone')
   r[4]=3
  if k in ('field','trellis','berries','melons'):
   for x in (8,):
    for y in (h,h+1):b.pop((x,y,11),None)
   put(8,h-1,11,'stone_bricks')
 b[a]['nbt']['PlotOffset']=n.IntArray(r)
 for p,e in b.items():
  assert all(0<=u<int(s) for u,s in zip(p,t['size'])),(k,p)
  e['pos']=n.List[n.Int](p)
 t['blocks']=n.List[n.Compound]([b[p] for p in sorted(b,key=lambda p:(p[1],p[2],p[0]))])
 t.save()
for k in ids:upgrade(k)
