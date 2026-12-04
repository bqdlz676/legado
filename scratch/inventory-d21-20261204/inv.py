import re, collections, os
rows=[]
for line in open('scratch/inventory-d21-20261204/head-tree.txt',encoding='utf-8'):
    parts=line.rstrip('\n').split('\t')
    if len(parts)!=2: continue
    meta,path=parts
    m=re.match(r'^(\d+) blob ([0-9a-f]+)\s+(\d+)$',meta.strip())
    if not m: continue
    size=int(m.group(3)); rows.append((path,size))
kt=[(p,s) for p,s in rows if p.endswith('.kt')]
def giu(p):
    # 估算行数：按 38 字节/行（中文注释多，偏保守）
    return s/38.0
# 按模块分组
def bucket(p):
    if p.startswith('core/src/main/'): return 'core.main'
    if p.startswith('core/src/test/'): return 'core.test'
    if p.startswith('app/src/main/java/'): return 'app.main.java'
    if p.startswith('app/src/test/'): return 'app.test'
    if p.startswith('app/src/androidTest/'): return 'app.androidTest'
    if p.startswith('screenshot/'): return 'screenshot'
    if p.startswith('modules/'): return 'modules'
    if p.startswith('legado-b/'): return 'legado-b'
    return 'other:'+p.split('/')[0]
agg=collections.Counter(); aggk=collections.Counter()
for p,s in kt:
    b=bucket(p); agg[b]+=s; aggk[b]+=1
print("== 全仓 .kt 分布（件数 / 估算行数）==")
tot=0;totk=0
for b,ss in agg.most_common():
    print(f"{b}\t{aggk[b]}\t{int(ss/38)}")
    tot+=ss;totk+=aggk[b]
print(f"TOTAL\t{totk}\t{int(tot/38)}")
# core 包级
pk=collections.Counter(); ps=collections.Counter()
for p,s in kt:
    if not p.startswith('core/src/main/java/'): continue
    rel=p[len('core/src/main/java/'):]
    d=os.path.dirname(rel)
    pkg=d.replace('/','.')
    pk[pkg]+=1; ps[pkg]+=s
print("\n== core main 包数 ==", len(pk))
a2=[k for k in pk if '.core.a2.' in k]
other=[k for k in pk if '.core.a2.' not in k]
print("core.a2 包数", len(a2), "件", sum(pk[k] for k in a2))
print("core 其他包数", len(other), "件", sum(pk[k] for k in other), "估算行", int(sum(ps[k] for k in other)/38))
