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
# core 待写目录清单 -> tsv
agg=collections.defaultdict(lambda:[0,0,0])
for p,s in kt:
    if not p.startswith('core/src/main/java/'): continue
    d=os.path.dirname(p); a=agg[d]; a[0]+=1; a[1]+=s
    if p in aside: a[2]+=1
with open('scratch/inventory-d21-20261204/todo-core.tsv','w',encoding='utf-8') as f:
    f.write("dir\ttarget_kt\test_lines\taside_kt\tstatus\n")
    for d,v in sorted(agg.items(),key=lambda x:-x[1][1]):
        f.write(f"{d.removeprefix('core/src/main/java/io/legado/app/')}\t{v[0]}\t{v[1]//38}\t{v[2]}\t{'TODO' if v[2]==0 else 'COVERED'}\n")
# app 待写清单
ap=collections.defaultdict(lambda:[0,0,0])
for p,s in kt:
    if not p.startswith('app/src/main/java/'): continue
    parts=p[len('app/src/main/java/'):].split('/')
    key='/'.join(parts[3:5]) if len(parts)>4 else '/'.join(parts[:3])
    a=ap[key]; a[0]+=1; a[1]+=s
    if p in aside: a[2]+=1
with open('scratch/inventory-d21-20261204/todo-app.tsv','w',encoding='utf-8') as f:
    f.write("seg\ttarget_kt\test_lines\taside_kt\n")
    for k,v in sorted(ap.items(),key=lambda x:-x[1][1]):
        f.write(f"{k}\t{v[0]}\t{v[1]//38}\t{v[2]}\n")
print("core todo 目录数", sum(1 for d,v in agg.items() if v[2]==0))
print("app 段数", len(ap), "件", sum(v[0] for v in ap.values()), "~行", sum(v[1] for v in ap.values())//38)
print("app 无A侧件段", sum(1 for v in ap.values() if v[2]==0))
