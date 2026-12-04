import subprocess, os, re, json
CACHE="data_scripts/_cache/dz-sparse"
def git(*a):
    p=subprocess.run(["git","-C",CACHE,*a],capture_output=True,check=True)
    return p.stdout
paths=[l for l in git("ls-tree","-r","--name-only","HEAD").decode().splitlines() if l.startswith("集藏/文总集/")]
out=[]
for path in sorted(paths):
    raw=git("cat-file","blob","HEAD:"+path)
    try:
        text=raw.decode("utf-8"); enc="ok"
    except UnicodeDecodeError as e:
        text=raw.decode("utf-8",errors="replace"); enc="FAIL:%s"%e
    lines=text.splitlines()
    non=[ln.strip() for ln in lines if ln.strip()]
    chars=sum(1 for c in text if not c.isspace())
    # 提要 author line
    tyti=""
    for ln in non[:12]:
        if "谨案" in ln or "提要" in ln:
            tyti=ln[:120]; break
    out.append(dict(path=os.path.basename(path), enc=enc, bytes=len(raw), chars=chars,
        lines=len(non), head=non[0][:50] if non else "", tail=non[-1][:50] if non else "", tyti=tyti))
with open("scratch/wenzongji/probe.json","w",encoding="utf-8") as f:
    json.dump(out,f,ensure_ascii=False,indent=1)
print(len(out),"books; total bytes",sum(o["bytes"] for o in out),"chars",sum(o["chars"] for o in out),"lines",sum(o["lines"] for o in out))
