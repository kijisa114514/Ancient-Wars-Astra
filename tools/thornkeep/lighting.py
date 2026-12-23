# Pick recessed lights on unlit paving. Avoid intrusive torches in combat lanes.
from mcbuild.registry import facts
from mcbuild.verify import _grid,_spawn_clear
from mcbuild.light import block_light
def light(B):
 box=(-52,57,-52,53,98,53)
 for _ in range(5):
  grid,states,_org=_grid(B.getw,box)
  L=block_light(grid,states)
  chosen=[]
  for (x,y,z),st in sorted(B.blocks().items()):
   if not facts(st).spawnable or not _spawn_clear(B.getw((x,y+1,z))) or not _spawn_clear(B.getw((x,y+2,z)),head=True) or L[y+1-57,z+52,x+52]:continue
   if any(abs(x-u)+abs(y-v)+abs(z-w)<10 for u,v,w in chosen):continue
   if B.getw((x,y+1,z)).short=="sweet_berry_bush":x,z=(x-(1 if x>0 else -1),z) if abs(x)>=abs(z) else (x,z-(1 if z>0 else -1))
   chosen.append((x,y,z))
   B.putw((x,y,z),'shroomlight')
  if not chosen:break
  print('paving lights',len(chosen))