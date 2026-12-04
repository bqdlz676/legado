#!/usr/bin/env python3
# -*- coding: utf-8 -*-
# 只追加一条 aux（poetry-sametitle-exhausted），按实盘重算 poetry 域 bytes/sha256/rows，
# totals.auxRows 按 aux 实际 rows 合计重算；既有 12 条 aux 原样保留，不替换不删除。
import os, json, hashlib, sys

REPO = "/home/user/Doubao/chats/38454122521460994/legado"
UNRES = os.path.join(REPO, "app/src/main/assets/_unresolved")
INDEX = os.path.join(UNRES, "_index.json")
NEW_AUX = "_poetry_sametitle_exhausted_ids.tsv"
NEW_ROLE = "poetry-sametitle-exhausted"
NEW_NOTE = ("2026-12-04 同名同题歧义回源轮三轮回扫无命中的 id 清单；"
            "三轮回扫无命中，非待办台账，不参与源耗尽判定。")

def tsv_rows(path):
    n = 0
    with open(path, encoding="utf-8", errors="ignore") as f:
        for raw in f:
            line = raw.rstrip("\n")
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            if line.split("\t")[0] in ("id", "字头"):
                continue
            n += 1
    return n

def sha256_file(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()

idx = json.load(open(INDEX, encoding="utf-8"))

# 1) poetry 域按实盘重算
poetry = os.path.join(UNRES, "poetry.tsv")
idx["domains"]["poetry"] = {
    "form": "flat",
    "rows": tsv_rows(poetry),
    "bytes": os.path.getsize(poetry),
    "sha256": sha256_file(poetry),
    "shards": None,
}

# 2) aux 只追加：既有条目路径原样保留；重跑时仅刷新本 aux 实盘指标，不替换他人条目
prev_aux = idx["aux"]
prev_paths = [e["path"] for e in prev_aux]
assert len(prev_aux) >= 12, f"既有 aux 条数异常: {len(prev_aux)}"

aux_path = os.path.join(UNRES, NEW_AUX)
new_entry = {
    "path": NEW_AUX,
    "rows": tsv_rows(aux_path),
    "bytes": os.path.getsize(aux_path),
    "sha256": sha256_file(aux_path),
    "role": NEW_ROLE,
    "note": NEW_NOTE,
}
if NEW_AUX in prev_paths:
    idx["aux"] = [e if e["path"] != NEW_AUX else new_entry for e in prev_aux]
else:
    idx["aux"] = prev_aux + [new_entry]

# 3) totals.auxRows 按 aux 实际 rows 合计；域 rows 合计保持由 domains 重算
idx["totals"]["auxRows"] = sum(e["rows"] for e in idx["aux"])
idx["totals"]["rows"] = sum(v.get("rows", 0) for v in idx["domains"].values())

if "--dry" in sys.argv:
    print(json.dumps({"poetry": idx["domains"]["poetry"],
                      "aux_count": len(idx["aux"]),
                      "auxRows": idx["totals"]["auxRows"],
                      "new": new_entry}, ensure_ascii=False, indent=2))
    sys.exit(0)

tmp = INDEX + ".tmp"
with open(tmp, "w", encoding="utf-8") as f:
    json.dump(idx, f, ensure_ascii=False, indent=2)
    f.write("\n")
os.replace(tmp, INDEX)
print("index updated: aux", len(prev_aux), "->", len(idx["aux"]),
      "auxRows", idx["totals"]["auxRows"])
