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
def lines(items):
    tot=0; B=400
    for i in range(0,len(items),B):
        inp=('\n'.join(h for _,h in items[i:i+B])+'\n').encode()
        d=subprocess.run(['git','cat-file','--batch'],input=inp,capture_output=True).stdout
        pos=0
        while pos<len(d):
            e=d.find(b'\n',pos)
            if e<0: break
            parts=d[pos:e].decode().split()
            if len(parts)==3 and parts[1]=='blob':
                sz=int(parts[2]); tot+=d[e+1:e+1+sz].count(b'\n'); pos=e+1+sz+1
            else: pos=e+1
    return tot
for name,pref in [('core.test','core/src/test/java/'),('app.test','app/src/test/'),('app.androidTest','app/src/androidTest/'),('screenshot','screenshot/'),('modules','modules/')]:
    items=[(p,h) for p,h,s in kt if p.startswith(pref)]
    a=[1 for p,h in items if p in aside]
    print(f"{name}\t{len(items)}\t{lines(items)}\tA侧{len(a)}")
# core main 总量与 A 侧
cm=[(p,h) for p,h,s in kt if p.startswith('core/src/main/java/')]
print("core.main",len(cm),lines(cm),"A侧",sum(1 for p,h in cm if p in aside))
