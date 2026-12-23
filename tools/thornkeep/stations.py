import json,re,sys,pathlib,collections
sys.path.insert(0,sys.argv[1])
import aws_convert
result={}
for file in pathlib.Path(sys.argv[2]).rglob('*.aws'):
 if b'remainingSpawnCount:1,' not in file.read_bytes():continue
 size,layers,rules=aws_convert.parse_aws(str(file))
 ids={i for i,s in rules.items() if re.search(r'remainingSpawnCount:1[,}]',s) and 'ancientwarfarenpc:faction.' in s}
 if not ids:continue
 ones=[x+(z+y*size[2])*size[0] for y,layer in enumerate(layers) for z,row in enumerate(layer) for x,v in enumerate(row) if v in ids]
 name='/'.join(re.sub('[^a-z0-9_.-]','_',v.lower()) for v in (file.parent.name,file.stem))
 if ones and (pathlib.Path(sys.argv[3])/'structure'/(name+'.nbt')).exists():result[name]=sorted(ones)
print(len(result),sum(map(len,result.values())))
(pathlib.Path(sys.argv[3])/'worldgen/once.json').write_text(json.dumps(result,separators=(',',':')),'utf8')