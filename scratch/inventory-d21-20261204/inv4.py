import re,collections,os
rows=[]
for line in open('scratch/inventory-d21-20261204/head-tree.txt',encoding='utf-8'):
    p=line.rstrip('\n').split('\t')
    if len(p)!=2: continue
    m=re.match(r'^(\d+) blob ([0-9a-f]+)\s+(\d+)$',p[0].strip())
    if not m: continue
    rows.append((p[1],int(m.group(3))))
kt=[(p,s) for p,s in rows if p.endswith('.kt')]
aside=set(x.strip() for x in open('scratch/inventory-d21-20261204/a-side-added.txt',encoding='utf-8') if x.strip())
def pkg(p):
    return os.path.dirname(p)
agg=collections.defaultdict(lambda:[0,0,0])  # 总件,总字节,A侧件
for p,s in kt:
    if not p.startswith('core/src/main/java/'): continue
    d=pkg(p); a=agg[d]; a[0]+=1; a[1]+=s
    if p in aside: a[2]+=1
todo=[(d,v) for d,v in agg.items() if v[2]==0]
done=[(d,v) for d,v in agg.items() if v[2]>0]
print("core main 目录数", len(agg), "已有A侧件目录", len(done), "全无A侧件目录", len(todo))
print("待写目录件数 %d 估算行 %d"%(sum(v[0] for _,v in todo),sum(v[1] for _,v in todo)//38))
def seg(d):
    d2=d.replace('core/src/main/java/io/legado/app/','')
    if d2.startswith('core/text/layout'): return 'text.layout'
    if d2.startswith('core/a2'): return 'a2'
    return d2.split('/')[0] if '/' in d2 else d2
byseg=collections.Counter()
for d,v in todo: byseg[seg(d)]+=v[1]
print("\n== 待写目录按段汇总（~行） ==")
for k,v in byseg.most_common(40): print(f"{k}\t{int(v/38)}")
# app 层
ap=collections.Counter(); aps=collections.Counter()
for p,s in kt:
    if not p.startswith('app/src/main/java/'): continue
    d=p[len('app/src/main/java/'):]
    parts=d.split('/')
    key='/'.join(parts[3:5]) if len(parts)>4 else '/'.join(parts[:3])
    ap[key]+=1; aps[key]+=s
print("\n== app main 子域（件/~行） ==")
for k in sorted(ap,key=lambda k:-aps[k])[:25]: print(f"{k}\t{ap[k]}\t~{int(aps[k]/38)}")
