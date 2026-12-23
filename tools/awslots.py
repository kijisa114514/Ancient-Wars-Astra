"""Rebuild the AWR placement manifest from a local AW2 1.12.x template directory."""
import argparse, collections, json, pathlib, re
from pathlib import Path

# AW2 VehicleRegistry numeric entries; table is not tied to the new enum order.
TYPES = 'catapult catapult_stand_turret catapult_mobile catapult_mobile_turret ballista ballista_stand_turret ballista_mobile ballista_mobile_turret battering_ram cannon cannon_stand_turret cannon_mobile hwacha trebuchet trebuchet_stand_turret trebuchet_mobile trebuchet_giant chest_cart boat_ballista boat_catapult'.split()

def key(s):
    return re.sub('[^a-z0-9_.-]', '_', s.lower())

def read(p):
    src = p.read_text('utf8', errors='replace')
    rows = [l for l in src.splitlines() if 'vehType:' in l]
    if not rows:
        return
    size = list(map(int, re.search(r'(?m)^size=([\d,]+)', src)[1].split(',')))
    factions = collections.Counter(re.findall(r'factionName:"([^"]+)"', src))
    result = []
    for row in rows:
        def get(name, cast=float):
            return cast(re.search(r'\b'+name+r':(-?[\d.]+(?:E-?\d+)?)', row)[1])
        packed = get('position', int)
        # 1.12 packed BlockPos: x:26, y:12, z:26.
        pos = [packed>>38, (packed>>26)&4095, packed&0x3ffffff]
        assert all(0<=i<n for i,n in zip(pos,[size[0],size[1]+1,size[2]])),(p,pos,size)
        xyz = [round(x+get(k+'Offset'),6) for k,x in zip('xyz',pos)]
        result.append([TYPES[get('vehType',int)],get('matLvl',int),*xyz,get('rotation'),get('turretRotation')])
    return dict(size=size, faction=factions.most_common(1)[0][0] if factions else '', slots=result)

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('template',type=Path)
    parser.add_argument('data',type=Path,help='src/main/resources/data/awr')
    a=parser.parse_args()
    manifest={}
    for p in sorted(a.template.rglob('*.aws')):
        data=read(p)
        if not data: continue
        name=key(p.parent.name)+'/'+key(p.stem)
        assert name not in manifest,name
        assert (a.data/'structure'/(name+'.nbt')).is_file(),name
        manifest[name]=data
    slots=[v for e in manifest.values() for v in e['slots']]
    assert slots
    print(len(manifest),len(slots),collections.Counter(v[1] for v in slots))
    print(collections.Counter((k.split('/')[0],v['faction']) for k,v in manifest.items()))
    (a.data/'worldgen'/'vehicle_slots.json').write_text(json.dumps(manifest,indent=1,ensure_ascii=False)+'\n','utf8')
if __name__=='__main__':
    main()
