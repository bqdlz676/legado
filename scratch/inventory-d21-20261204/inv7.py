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
targets=[(p,h) for p,h,s in kt if p.startswith('core/src/main/java/') ]
# 只算 A 侧件为 0 的目录
agg=collections.defaultdict(lambda:[0,0,0])
for p,h,s in kt:
    if not p.startswith('core/src/main/java/'): continue
    d=os.path.dirname(p); a=agg[d]; a[0]+=1
    if p in aside: a[2]+=1
todo_dirs={d for d,v in agg.items() if v[2]==0}
need=[(p,h) for p,h,s in kt if p.startswith('core/src/main/java/') and os.path.dirname(p) in todo_dirs]
# 批量取 blob 计行
inp=''.join(h+'\n' for _,h in need)
out=subprocess.run(['git','cat-file','--batch'],input=inp,capture_output=True,text=True).stdout
lines={};cur=None;buf=[]
for ln in out.split('\n'):
    if re.match(r'^[0-9a-f]{40} blob \d+$',ln):
        if cur: lines[cur]=buf.count('')  # placeholder
        cur=ln.split()[0]; buf=[]
    else:
        buf.append(ln)
if cur: lines[cur]=buf.count('')
# 上面计数近似：改用字节里 \n 计数
outb=subprocess.run(['git','cat-file','--batch'],input=inp,capture_output=True).stdout
# 重新解析二进制
total=0;cnt=0
idx=0;pos=0
data=outb
res={}
while pos<len(data):
    e=data.find(b'\n',pos)
    if e<0: break
    hdr=data[pos:e].decode()
    parts=hdr.split()
    if len(parts)==3 and parts[1]=='blob':
        size=int(parts[2]); body=data[e+1:e+1+size]
        res[parts[0]]=body.count(b'\n')
        pos=e+1+size+1
    else:
        pos=e+1
tot=sum(res.get(h,0) for _,h in need)
print("待写 core 目录 %d 个，%d 件，真实行数 %d"%(len(todo_dirs),len(need),tot))
# 按目录真实行
dl=collections.Counter()
for p,h in need: dl[os.path.dirname(p)]+=res.get(h,0)
for d,v in sorted(dl.items(),key=lambda x:-x[1])[:12]:
    print(d.replace('core/src/main/java/io/legado/app/',''),v)
open('scratch/inventory-d21-20261204/core-todo-lines.tsv','w',encoding='utf-8').write(
 '\n'.join(f"{d.replace('core/src/main/java/io/legado/app/','')}\t{agg[d][0]}\t{v}" for d,v in sorted(dl.items(),key=lambda x:-x[1])))
