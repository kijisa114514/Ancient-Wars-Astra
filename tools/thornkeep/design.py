from mcbuild import Build,AIR,get_project
import random,json
P=get_project();B=Build(P.site(),P.name); F=B.frame((0,64,0))
R=random.Random(453)
PAL=dict(stone='stone_bricks',trim='polished_andesite',dark='deepslate_bricks',lip='polished_deepslate',timber='stripped_dark_oak_log',floor='spruce_planks',red='red_nether_bricks',roof='deepslate_tiles',lamp='lantern',gold='yellow_wool',flag='red_wool')
S,T,D,L,W,O,RD,K,A,Y,C=PAL.values()
p=F.put
def box(x,y,z,u,v,w,b):F.fill((x,y,z),(u,v,w),b)
def col(x,z,y,h,b):box(x,y,z,x,h,z,b)
def lit(x,y,z):p(x,y,z,A)
def stone():return R.choices([S,'mossy_stone_bricks','cracked_stone_bricks','andesite'],[86,4,7,3])[0]
def stair(f,mat='stone_brick'):return mat+'_stairs[facing='+f+']'
def flag(x,y,z):
 col(x,z,y,y+6,'dark_oak_fence')
 for i,h in enumerate([4,4,4,4,3,3,1]):
  for j in range(h):p(x+1+i,y+6-j,z,Y if j==1 or i==1 else C)
def lamp(x,y,z):
 p(x,y,z,D);col(x,z,y+1,y+2,'dark_oak_fence');lit(x,y+3,z)
posts=[];guns=[];chests=[]
def station(x,y,z,role='archer',radius=54):posts.append([x,y,z,role,radius])
def loot(x,y,z,pool,face='south'):
 p(x,y,z,'chest[facing='+face+']');chests.append([x,y,z,pool])
B.cur='01 • 荆棘与断崖'
for x in range(-48,49):
 for z in range(-48,49):
  r=max(abs(x),abs(z));bridge=abs(x)<=2 and z>0
  if 36<=r<=41:
   p(x,-5,z,R.choice(['gravel','cobblestone','coarse_dirt']))
   box(x,-4,z,x,0,z,AIR)
   if bridge:
    p(x,0,z,'dark_oak_planks')
    if abs(x)==2:
     p(x,1,z,'dark_oak_fence')
     if z in [36,41]:col(x,z,-4,1,W);lit(x,2,z)
   elif (x+z)%9==0:p(x,-4,z,'cobweb')
  elif r in [35,42]:
   col(x,z,-4,0,D if r==35 else 'cobblestone')
  elif r>=43:
   p(x,0,z,R.choice(['grass_block']*7+['coarse_dirt','podzol']))
   if not (abs(x)<=3 and z>0):
    if r in (44,46):p(x,1,z,'sweet_berry_bush[age=3]')
    elif r==45 and (x+z)%3!=0:p(x,1,z,'cobweb')
    elif r==43 and (x+z)%5==0:p(x,1,z,'cobweb')
   else:p(x,0,z,'gravel')
  elif r<35:
   b=R.choice(['grass_block']*8+['coarse_dirt','moss_block'])
   if r>=27:b='cobblestone'
   elif abs(x)<=3 or abs(z)<=2 or abs(z-21)<=2 or abs(x)>=24:b=R.choice(['gravel','andesite','cobblestone']*2+[S])
   p(x,0,z,b)
for x in [-2,2]:
 for z in (35,42):p(x,1,z,D);lit(x,2,z)
for t in range(-40,41,10):
 for x,z in ((t,-40),(t,40),(-40,t),(40,t)):
  if abs(x)>2:p(x,-5,z,'shroomlight')
B.cur='02 • 环墙'
for side in range(4):
 def xy(t,r):return [(t, r),(-r,t),(t,-r),(r,t)][side]
 for t in range(-25,26):
  for r in range(28,33):
   x,z=xy(t,r)
   if side==0 and abs(t)<=2:continue
   for y in range(1,9):
    p(x,y,z,D if y<3 else T if y==7 else stone())
   if r==32:
    p(x,9,z,S)
    if t%3!=0:p(x,10,z,D)
   if r==28 and t not in (-6,-5,-4,4,5,6):p(x,9,z,'stone_brick_wall')
  if t%6==0 and (side or abs(t)>9):
   x,z=xy(t,33);col(x,z,1,5,D);p(x,6,z,T)
   x,z=xy(t,31);lit(x,9,z)
for side in [-1,1]:
 for z in (-6,-5,-4,4,5,6):
  for i in range(8):
   x=side*(20+i)
   if i:col(x,z,1,i,S)
   p(x,i+1,z,stair('east' if side>0 else 'west'))
for x in [-18,18]:
 for z in [-30,30]:
  box(x-3,8,z-3,x+3,8,z+3,L)
  box(x-3,9,z-2,x+3,10,z+2,AIR)
  for u in (-3,3):
   p(x+u,9,z,D);lit(x+u,10,z)
  station(x,9,z+(1 if z>0 else -1),'siege_engineer',72)
  guns.append([x,9,z+(3 if z>0 else -3),'ballista_stand_turret' if x<0 else 'cannon_stand_turret',0 if z>0 else 180])
for x in [-30,30]:
 box(x-2,9,-3,x+2,10,3,AIR)
 station(x,9,1,'siege_engineer',68)
 guns.append([x+(2 if x>0 else -2),9,0,'ballista_stand_turret',90 if x<0 else -90])
def tower(x,z,r,base,h,roof=True):
 # Octagonal towers, corbel course, alternating crenels and open firing floor
 for i in range(-r,r+1):
  for j in range(-r,r+1):
   a,b=abs(i),abs(j)
   if a+b>r*2-2:continue
   edge=max(a,b)==r or a+b==r*2-2
   u,v=x+i,z+j
   if base<h:col(u,v,base,h-1,D if edge else S)
   p(u,h,v,T)
   if edge:
    for k in range(base+2,h):p(u,k,v,T if k==h-1 else stone())
    p(u,h+1,v,S)
    if (i+j)%3!=0:p(u,h+2,v,D)
    if (i==0 or j==0) and h>6:col(u,v,h-4,h-3,'iron_bars')
   else:col(u,v,h+1,h+4,AIR)
 if roof:
  for a in (-1,1):
   for b in (-1,1):col(x+a*(r-2),z+b*(r-2),h+1,h+4,W)
  for k in range(r+1):
   for a in range(-k,k+1):
    for u,v in ((a,k),(a,-k),(k,a),(-k,a)):
     if k==r and abs(a)>r-2:continue
     col(x+u,z+v,h+5,h+5+r-k,K if k==r else RD)
  col(x,z,h+6+r,h+7+r,'dark_oak_fence');p(x,h+r+8,z,'gold_block')
  p(x,h+1,z,'lantern')
B.cur='03 • 四角箭楼'
for x in [-29,29]:
 for z in [-29,29]:
  tower(x,z,5,1,8)
  for i in (-1,0,1):
   col(x-(5 if x>0 else -5),z+i,9,11,AIR)
   col(x+i,z-(5 if z>0 else -5),9,11,AIR)
  station(x-1,9,z);station(x+1,9,z)
B.cur='04 • 双塔门楼'
for x in (-7,7):
 tower(x,30,4,1,12)
 for i in range(4):
  for z in (29,30):
   u=x+(1 if x<0 else -1)*(4-i)
   col(u,z,9,15,AIR);p(u,9+i,z,stair('west' if x<0 else 'east'))
 station(x,13,31)
box(-3,6,28,3,8,32,S)
for x in (-2,2):box(x,5,28,x,5,32,D)
for x in range(-2,3):col(x,32,1,4 if abs(x)==2 else 5,'iron_bars')
for x in (-3,3):
 col(x,33,1,8,T);lit(x,9,33)
for z in (28,32):box(-3,9,z,3,9,z,D)
box(-2,10,32,2,12,32,C);col(0,32,10,12,Y);box(-1,11,32,1,11,32,Y)
for x in (-1,1):lit(x,9,29)
for x in [-2,2]:station(x,1,26,'soldier.elite',45)
for z in (-16,16):
 for x in (-30,30):station(x,9,z)
for x in [-11,11]:station(x,9,-30)
B.cur='05 • 营房与军械库'
def hall(x,z,w,d,h,roof,chapel=False):
 box(x-w,0,z-d,x+w,0,z+d,O)
 for i in range(-w,w+1):
  for j in range(-d,d+1):
   if abs(i)!=w and abs(j)!=d:continue
   u,v=x+i,z+j
   post=abs(i)==w and (abs(j)==d or j%4==0) or abs(j)==d and (abs(i)==w or i%4==0)
   col(u,v,1,h,W if post else ('calcite' if not chapel else S))
   p(u,1,v,D);p(u,h,v,'dark_oak_planks')
   if not post and (i+j)%2==0:col(u,v,2,h-1,'blue_stained_glass_pane' if chapel else 'glass_pane')
 for i in range(-w-1,w+2):
  y=h+1+w-abs(i)
  for j in [-d,d]:
   if y>h+1:col(x+i,z+j,h+1,y-1,'calcite' if i else W)
  box(x+i,y,z-d-1,x+i,y,z+d+1,stair('east' if i<0 else 'west',roof) if i else K)
  if i and abs(i)<=w:box(x+i,y-1,z-d-1,x+i,y-1,z+d+1,stair('west' if i<0 else 'east',roof).replace(']',',half=top]'))
 for j in range(-d,d+1,4):
  box(x-w,h,z+j,x+w,h,z+j,'dark_oak_log[axis=x]')
  p(x,h-1,z+j,'lantern[hanging=true]')
 for j in (-d,d):box(x-1,1,z+j,x+1,3,z+j,AIR)
for x in [-18,18]:
 hall(x,14,6,6,5,'deepslate_tile')
 box(x-(6 if x>0 else -6),1,13,x-(6 if x>0 else -6),3,15,AIR)
 for s in (-1,1):
  for z in (10,12,16,18):
   F.bed((-18+s*4,1,z),'east' if s>0 else 'west','red')
   p(-18+s*5,1,z+1,'barrel[facing=up]')
  for z in (10,11,12,16,17,18):
   p(18+s*5,1,z,'barrel[facing=up]');p(18+s*5,2,z,'iron_bars')
  for z in (10,18):p(x+s*2,1,z,'spruce_stairs[facing=south]')
 station(x,1,16,'soldier',38)
for i,b in enumerate(['smithing_table','anvil','blast_furnace','grindstone','fletching_table']):p(16+i,1,17,b)
loot(15,1,11,'arsenal');loot(21,1,11,'arsenal');loot(-21,1,14,'quarters','east')
B.cur='06 • 圣堂'
hall(18,-16,5,7,7,'red_nether_brick',True)
for z in [-18,-15,-12]:
 for x in [15,16,20,21]:p(x,1,z,stair('south','spruce'))
box(16,1,-21,20,1,-21,'smooth_quartz');col(18,-22,2,5,'gold_block');box(17,4,-22,19,4,-22,'gold_block')
for x in (16,20):lit(x,2,-21)
for z in range(-20,-8):p(18,1,z,'red_carpet')
p(20,1,-19,'lectern');loot(15,1,-20,'chapel')
station(16,1,-11,'priest',28)
col(18,-9,13,16,Y);box(17,15,-9,19,15,-9,Y)
B.cur='07 • 王冠堡'
box(-10,0,-23,10,0,-6,T)
for y in range(1,15):
 for x in range(-10,11):
  for z in range(-23,-5):
   if abs(x)!=10 and z not in (-23,-6):continue
   b=D if y<=2 or y==7 else T if y in [6,13] else stone()
   if y in (3,4,10,11) and ((z in (-6,-23) and x%4==0) or abs(x)==10 and z%4==0):b='iron_bars'
   p(x,y,z,b)
for x in (-8,-4,4,8):
 col(x,-5,1,13,D)
 if abs(x)==4:
  box(x-1,8,-4,x+1,12,-4,C);col(x,-4,8,12,Y);box(x-1,11,-4,x+1,11,-4,Y)
box(-2,1,-6,2,4,-6,AIR);p(0,5,-6,D)
box(-9,7,-22,9,7,-7,O)
box(-10,14,-23,10,14,-6,S)
for x in range(-10,11):
 for z in (-23,-6):col(x,z,15,15+(x%3!=0),D)
for x in (-10,10):
 for z in range(-22,-6):col(x,z,15,15+(z%3!=0),D)
for i in range(7):
 for x in (-8,-7):
  col(x,-10-i,1,8,AIR)
  if i:col(x,-10-i,1,i,S)
  p(x,i+1,-10-i,stair('north'))
 for x in (7,8):
  col(x,-19+i,8,15,AIR)
  if i:col(x,-19+i,8,7+i,S)
  p(x,i+8,-19+i,stair('south'))
for x in [-9,9]:
 for z in (-22,-7):
  tower(x,z,3,14,17)
  for i in range(3):
   u=x-(1 if x>0 else -1)*(3-i)
   col(u,z,15,19,AIR);p(u,15+i,z,stair('east' if x>0 else 'west'))
  station(x,18,z+1)
for x in [-5,5]:
 for z in (-20,-14,-9):
  col(x,z,1,6,W);col(x,z,8,13,W)
  for y in (1,8):p(x,y,z+1,D);lit(x,y+1,z+1)
for z in range(-20,-5):p(0,1,z,'red_carpet')
for x in (-3,3):
 box(x,1,-18,x,1,-11,'spruce_planks')
 for z in (-12,-15,-18):lit(x,2,z)
box(-2,1,-22,2,1,-21,D);p(0,2,-22,stair('north','dark_oak'))
box(-2,8,-17,2,8,-14,'cartography_table')
box(-4,8,-22,4,10,-22,'bookshelf')
loot(-3,1,-21,'treasury');loot(3,8,-20,'treasury');loot(-3,8,-11,'arsenal')
for x in (-2,2):
 station(x,1,-9,'knight',32);station(x,8,-18,'soldier.elite',28)
station(0,1,-19,'leader',28)
flag(0,15,-15)
B.cur='08 • 西院与井亭'
for x in [-23,-16]:
 for z in [-19,-13]:
  col(x,z,1,4,W)
  lit(x,5,z)
box(-24,4,-20,-15,4,-12,'spruce_planks')
for z in (-18,-16,-14):
 box(-22,1,z,-19,1,z,'hay_block')
 p(-17,1,z,'composter')
loot(-21,1,-12,'quarters')
for x in range(-3,4):
 for z in range(5,10):
  if abs(x)==3 or z in (5,9):p(x,1,z,S)
  else:p(x,1,z,'water')
for x in (-3,3):
 for z in (5,9):col(x,z,1,4,W)
box(-4,5,4,4,5,10,'spruce_slab[type=bottom]')
for x in (-10,10):
 for z in (-3,6,16,23):lamp(x,1,z)
for x in (-8,8):station(x,1,17,'soldier',42)
for x in (-20,20):station(x,1,-2,'soldier',34)
from lighting import light
light(B)
B.notes.append('南向双塔门楼，封闭铁闸。干壕外两道成熟甜浆果和蛛网。内院两翼石阶登墙，主堡内西梯上二楼，东梯到屋顶。')
json.dump(dict(posts=posts,guns=guns,chests=chests),open('defence.json','w'))
