import re, collections, os
rows=[]
for line in open('scratch/inventory-d21-20261204/head-tree.txt',encoding='utf-8'):
    parts=line.rstrip('\n').split('\t')
    if len(parts)!=2: continue
    meta,path=parts
    m=re.match(r'^(\d+) blob ([0-9a-f]+)\s+(\d+)$',meta.strip())
    if not m: continue
    rows.append((path,int(m.group(3))))
kt=[(p,s) for p,s in rows if p.endswith('.kt')]
pk=collections.Counter(); ps=collections.Counter()
for p,s in kt:
    if not p.startswith('core/src/main/java/'): continue
    rel=p[len('core/src/main/java/'):]
    pkg=os.path.dirname(rel).replace('/','.')
    pk[pkg]+=1; ps[pkg]+=s
a2=set()
for k in pk:
    if '.core.a2.' in k:
        a2.add(k.split('.core.a2.')[1].split('.')[0])
other={k:(pk[k],int(ps[k]/38)) for k in pk if '.core.a2.' not in k}
# 目标包最后一段
def last(k):
    k2=k.replace('io.legado.app.core.','')
    return k2
unmatched=[];matched=[]
for k,(n,ln) in other.items():
    seg=last(k)
    tail=seg.split('.')[-1]
    hit=None
    for a in a2:
        if a==tail or a==tail+'2' or a.rstrip('2')==tail:
            hit=a;break
    if hit: matched.append((seg,n,ln,hit))
    else: unmatched.append((seg,n,ln))
matched.sort(key=lambda x:-x[2]); unmatched.sort(key=lambda x:-x[2])
print("a2 已建包(%d):"%len(a2)); print(' '.join(sorted(a2)))
print("\n== 已自动匹配（疑似有对照实现）%d 组 =="%len(matched))
for seg,n,ln,hit in matched: print(f"{seg}\t{n}件\t~{ln}行\t-> a2/{hit}")
print("\n== 未匹配（疑无对照）%d 组，合计 %d 件 ~%d 行 =="%(len(unmatched),sum(x[1] for x in unmatched),sum(x[2] for x in unmatched)))
for seg,n,ln in unmatched: print(f"{seg}\t{n}件\t~{ln}行")
