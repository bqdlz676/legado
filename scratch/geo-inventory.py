#!/usr/bin/env python3
# -*- coding: utf-8 -*-
# 只读盘点：史藏/地理 候选池，sha1 复算 + UTF-8 体检 + 字节升序预算。
import os, subprocess, sys, json

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CACHE = os.path.join(REPO, "data_scripts", "_cache", "dz-sparse")
BOOKS = os.path.join(REPO, "app", "src", "main", "assets", "books")

def git(*args, inp=None):
    p = subprocess.run(["git", "-C", CACHE, *args], input=inp,
                       capture_output=True, check=True)
    return p.stdout

existing = {n for n in os.listdir(BOOKS) if n.endswith(".txt")}

raw_ls = git("ls-tree", "-r", "HEAD").decode("utf-8")
tree_map = {}
geo = []
for ln in raw_ls.splitlines():
    meta, path = ln.split("\t", 1)
    sha = meta.split()[2]
    tree_map[path] = sha
    if path.startswith("史藏/地理/"):
        geo.append(path)
zhi = [p for p in geo if "志" in os.path.basename(p)]
ji_only = [p for p in geo if "志" not in os.path.basename(p) and "记" in os.path.basename(p)]
print("地理总数 %d；含志 %d；记-only %d" % (len(geo), len(zhi), len(ji_only)))

rows = []
skipped_existing, bad = [], []
for path in zhi:
    name = os.path.basename(path)
    raw = git("cat-file", "blob", "HEAD:" + path)
    obj = git("hash-object", "-t", "blob", "--stdin", inp=raw).decode().strip()
    sha_ok = obj == tree_map[path]
    try:
        text = raw.decode("utf-8")
        utf8 = True
    except UnicodeDecodeError:
        utf8 = False
        text = ""
    nonempty = [ln for ln in text.splitlines() if ln.strip()] if utf8 else []
    rec = {"path": path, "file": name, "bytes": len(raw),
           "sha1_ok": sha_ok, "utf8": utf8, "lines": len(nonempty),
           "chars": sum(1 for c in text if not c.isspace())}
    if name in existing:
        skipped_existing.append(rec)
    elif not utf8 or not nonempty:
        bad.append(rec)
    else:
        rows.append(rec)

rows.sort(key=lambda r: (r["bytes"], r["file"]))
total = sum(r["bytes"] for r in rows)
print("候选（含志、未在库、可解码）%d 部，总字节 %d（%.1f MB）" % (len(rows), total, total/1048576))
print("已在库跳过 %d；异常 %d" % (len(skipped_existing), len(bad)))
for r in bad:
    print("  BAD", r["file"], r["utf8"], r["lines"])

# 预算：升序累计 ≤250MB；若池总量 >250MB，按提示只取前 150 部。
BUDGET = 250 * 1048576
cap = 150 if total > BUDGET else len(rows)
acc, picked = 0, []
for r in rows:
    if len(picked) >= cap:
        break
    if acc + r["bytes"] > BUDGET and picked:
        break
    acc += r["bytes"]
    picked.append(r)
print("预算内入 %d 部，累计 %d 字节（%.1f MB）；余量 %d 部，余量字节 %d（%.1f MB）" % (
    len(picked), acc, acc/1048576, len(rows)-len(picked), total-acc, (total-acc)/1048576))
print("cap=%d" % cap)
for r in rows[len(picked):][:10]:
    print("  余", r["bytes"], r["file"])

json.dump({"rows": rows, "picked": [r["path"] for r in picked],
           "skipped": [r["path"] for r in skipped_existing],
           "bad": bad},
          open(os.path.join(REPO, "scratch", "geo-inventory.json"), "w"),
          ensure_ascii=False, indent=1)
