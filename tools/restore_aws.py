"""Refresh the converted AWR 1.21 index from AW2 1.12.x validation headers.
Usage: python restore_aws.py <assets/ancientwarfare/template> <src/main/resources/data/awr>
"""
import sys, re, json
from pathlib import Path
from awslots import key

def main():
    source, target = map(Path,sys.argv[1:])
    dest=target/'worldgen/structures.json'
    old={e['id']:e for e in json.loads(dest.read_text('utf8'))}
    result={}
    for p in sorted(source.rglob('*.aws')):
        if 'normal' not in p.parts:continue
        with p.open(encoding='utf8',errors='replace') as f:
            header={}
            for line in f:
                if line.strip()==':endvalidation':break
                k,sep,v=line.strip().partition('=')
                if sep:header[k]=v
        if header.get('worldGenEnabled')=='false':continue
        name=key(p.parent.name)+'/'+key(p.stem)
        assert name not in result and (target/'structure'/(name+'.nbt')).is_file(),name
        ints=lambda k: [int(v) for v in header.get(k,'').split(',') if v.strip()]
        strings=lambda k:[v.strip() for v in header.get(k,'').split(',') if v.strip()]
        e=old.get(name,dict(id=name,faction=key(p.parent.name),biomes=strings('biomeList')))
        e.update(territory=header['territoryName'],type=header['type'],size=ints('size'),offset=ints('offset'),worldGen=True)
        for k in ('selectionWeight','clusterValue','minDuplicateDistance','border','leveling','fill'):
            e[k]=int(header[k])
        for k in ('minWaterDepth','minGenerationHeight','maxWaterDepth','maxGenerationHeight'):
            e[k]=int(header.get(k,0 if k.startswith('min') else 255))
        for k in ('biomeWhiteList','unique','preserveBlocks','blockSwap','preventNaturalHostileSpawns'):
            e[k]=header.get(k,'false')=='true'
        e['biomeReplacement']=header.get('biomeReplacement','')
        e['biomeGroupList']=strings('biomeGroupList')
        dimensions=ints('dimensionList')
        e['dimensionList']=dimensions or [0]
        e['dimensionWhiteList']=not dimensions or header.get('dimensionWhiteList')=='true'
        result[name]=e
    if not result or old.keys()-result.keys():raise ValueError('Incomplete source pack')
    dest.write_text(json.dumps(list(result.values()),ensure_ascii=False,separators=(',',':'))+'\n','utf8')
    print('Indexed',len(result),'normal structures')
if __name__=='__main__':
    main()