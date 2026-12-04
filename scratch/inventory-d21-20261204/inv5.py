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
agg=collections.defaultdict(lambda:[0,0,0])
for p,s in kt:
    if not p.startswith('core/src/main/java/'): continue
    d=os.path.dirname(p); a=agg[d]; a[0]+=1; a[1]+=s
    if p in aside: a[2]+=1
todo=sorted([(d,v) for d,v in agg.items() if v[2]==0], key=lambda x:-x[1][1])
print("== 全无 A 侧件的 core 目录（%d 个 / %d 件 / ~%d 行）=="%(len(todo),sum(v[0] for _,v in todo),sum(v[1] for _,v in todo)//38))
for d,v in todo:
    rel=d.replace('core/src/main/java/io/legado/app/core/','core:')
    print(f"{rel}\t{v[0]}\t~{v[1]//38}")
# layout 中 A 侧缺失的 5 件包数
lay=[(d,v) for d,v in agg.items() if 'core/text/layout' in d]
lay_todo=[x for x in lay if x[1][2]==0]
print("\nlayout 包 %d，其中全无 A 侧件 %d"%(len(lay),len(lay_todo)))
# 已有 A 侧件的目录里，A 侧件数分布
part=collections.Counter(v[2] for d,v in agg.items() if v[2]>0)
print("有A侧件的目录，A侧件数分布", dict(part))
# 测试侧
tp=collections.defaultdict(lambda:[0,0])
for p,s in kt:
    if p.startswith('core/src/test/java/'):
        d=os.path.dirname(p); tp[d][0]+=1; tp[d][1]+=s
tta=[d for d in tp if any(x in aside for x in [])]
t_a=sum(1 for p,s in kt if p.startswith('core/src/test/java/') and p in aside)
print("core test 目录 %d 件 %d 其中A侧新增 %d"%(len(tp),sum(v[0] for v in tp.values()),t_a))
