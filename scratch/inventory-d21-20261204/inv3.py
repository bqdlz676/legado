import re, collections, os
rows=[]
for line in open('scratch/inventory-d21-20261204/head-tree.txt',encoding='utf-8'):
    p=line.rstrip('\n').split('\t')
    if len(p)!=2: continue
    m=re.match(r'^(\d+) blob ([0-9a-f]+)\s+(\d+)$',p[0].strip())
    if not m: continue
    rows.append((p[1],int(m.group(3))))
kt=[(p,s) for p,s in rows if p.endswith('.kt')]
# core main 包
pk=collections.Counter(); ps=collections.Counter()
for p,s in kt:
    if p.startswith('core/src/main/java/'):
        pkg=os.path.dirname(p[len('core/src/main/java/'):]).replace('/','.')
        pk[pkg]+=1; ps[pkg]+=s
layout=[]; a2=[]; rest=[]
for k in pk:
    if '.core.a2.' in k: a2.append(k)
    elif '.core.text.layout.' in k: layout.append(k)
    elif k.endswith('.core.text.layout'): layout.append(k)
    else: rest.append(k)
def summ(lst,name):
    n=sum(pk[k] for k in lst); s=sum(ps[k] for k in lst)
    print(f"{name}: 包 {len(lst)} / 件 {n} / ~{int(s/38)} 行")
    return n,s
print("== core main 三段 ==")
summ(layout,'text.layout B侧'); summ(a2,'a2 A侧'); summ(rest,'core 其他域')
print("\n== core 其他域 TOP20（未写域）==")
for k in sorted(rest,key=lambda k:-ps[k])[:20]:
    print(f"{k.replace('io.legado.app.core.','')}\t{pk[k]}\t~{int(ps[k]/38)}")
print("\n== text.layout B侧 包数与件数分布 ==")
cnt=collections.Counter(pk[k] for k in layout)
print(dict(cnt))
# app 层
ap=collections.Counter(); aps=collections.Counter()
for p,s in kt:
    if p.startswith('app/src/main/java/'):
        parts=p[len('app/src/main/java/'):].split('/')
        key='/'.join(parts[:3]) if len(parts)>3 else '/'.join(parts[:-1])
        ap[key]+=1; aps[key]+=s
print("\n== app main 一级子域（件 / ~行）==")
for k in sorted(ap,key=lambda k:-aps[k])[:30]:
    print(f"{k}\t{ap[k]}\t~{int(aps[k]/38)}")
print("app main 合计", sum(ap.values()), "件 ~", int(sum(aps.values())/38),"行")
# 顶层文件
top=[p for p,s in kt if p.startswith('app/src/main/java/') and p.count('/')==4]
print("app main 顶层散件", len(top))
