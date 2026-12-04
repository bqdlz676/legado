import re,collections,os,subprocess
rows=[]
for line in open('scratch/inventory-d21-20261204/head-tree.txt',encoding='utf-8'):
    p=line.rstrip('\n').split('\t')
    if len(p)!=2: continue
    m=re.match(r'^(\d+) blob ([0-9a-f]+)\s+(\d+)$',p[0].strip())
    if not m: continue
    rows.append((p[1],m.group(2),int(m.group(3))))
kt=[(p,h,s) for p,h,s in rows if p.endswith('.kt')]
aside=set(x.strip() for x in open('scratch/inventory-d21-20261204/a-side-added.txt',encoding='utf-8') if x.strip())
agg=collections.defaultdict(lambda:[0,0,0])
for p,h,s in kt:
    if not p.startswith('core/src/main/java/'): continue
    d=os.path.dirname(p); agg[d][0]+=1
    if p in aside: agg[d][2]+=1
todo_dirs={d for d,v in agg.items() if v[2]==0}
need=[(p,h) for p,h,s in kt if p.startswith('core/src/main/java/') and os.path.dirname(p) in todo_dirs]
res={}
B=400
for i in range(0,len(need),B):
    chunk=need[i:i+B]
    inp=('\n'.join(h for _,h in chunk)+'\n').encode()
    data=subprocess.run(['git','cat-file','--batch'],input=inp,capture_output=True).stdout
    pos=0
    while pos<len(data):
        e=data.find(b'\n',pos)
        if e<0: break
        parts=data[pos:e].decode().split()
        if len(parts)==3 and parts[1]=='blob':
            size=int(parts[2]); res[parts[0]]=data[e+1:e+1+size].count(b'\n'); pos=e+1+size+1
        else: pos=e+1
tot=sum(res.get(h,0) for _,h in need)
print("待写 core 目录 %d / %d 件 / 真实行 %d"%(len(todo_dirs),len(need),tot))
dl=collections.Counter()
for p,h in need: dl[os.path.dirname(p)]+=res.get(h,0)
with open('scratch/inventory-d21-20261204/core-todo-lines.tsv','w',encoding='utf-8') as f:
    f.write("dir\ttarget_kt\treal_lines\n")
    for d,v in sorted(dl.items(),key=lambda x:-x[1]):
        f.write(f"{d.replace('core/src/main/java/io/legado/app/','')}\t{agg[d][0]}\t{v}\n")
for d,v in sorted(dl.items(),key=lambda x:-x[1])[:10]: print(d.replace('core/src/main/java/io/legado/app/',''),v)
# app 真实行（全量）
app=[(p,h) for p,h,s in kt if p.startswith('app/src/main/java/')]
tot_app=0
for i in range(0,len(app),B):
    chunk=app[i:i+B]
    inp=('\n'.join(h for _,h in chunk)+'\n').encode()
    data=subprocess.run(['git','cat-file','--batch'],input=inp,capture_output=True).stdout
    pos=0
    while pos<len(data):
        e=data.find(b'\n',pos)
        if e<0: break
        parts=data[pos:e].decode().split()
        if len(parts)==3 and parts[1]=='blob':
            size=int(parts[2]); tot_app+=data[e+1:e+1+size].count(b'\n'); pos=e+1+size+1
        else: pos=e+1
print("app main .kt %d 件 真实行 %d"%(len(app),tot_app))
open('scratch/inventory-d21-20261204/app-lines.txt','w').write(f"{len(app)}\t{tot_app}\n")
