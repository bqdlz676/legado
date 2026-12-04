#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""20261203 典故回源轮 · 池分类与本地基线可解面分析（只读，不写主表）。"""
import re, struct, sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
SRC = ASSETS / "allusion.txt"
SEED_KT = ROOT / "app/src/main/java/io/legado/app/help/allusion/AllusionSeed.kt"
RESOLVED = ASSETS / "lexicon/allusion/allusion_resolved.tsv"
ZH_BIN = ASSETS / "zh_ci.bin"
PY_BIN = ASSETS / "ci_pinyin.bin"

TONE = set("āáǎàēéěèīíǐìōóǒòūúǔùǖǘǚǜ")
ALPHA = set("abcdefghijklmnopqrstuvwxyzü")
NEUTRAL = {"de","le","me","ne","ba","ma","zi","men","zhe","guo","li","jia","hu",
           "lu","tai","shang","xi","er","bo"}

def py_audit(py):
    py = py.strip()
    if not py: return "hard", "空"
    if "　" in py: return "hard", "全角空格"
    for syl in py.split(" "):
        if not syl or set(syl) - ALPHA - TONE: return "hard", "非法字符"
    for syl in py.split(" "):
        if syl and not(set(syl) & TONE) and syl not in NEUTRAL:
            return "untoned", syl
    return "ok", ""

def decode_ldic(blob):
    if blob[:4] != b"LDIC": raise ValueError("魔数")
    count, idx_off, data_off = struct.unpack(">iii", blob[4:16])
    out = {}
    for i in range(count):
        rel = struct.unpack(">i", blob[idx_off+i*4:idx_off+i*4+4])[0]
        off = data_off + rel
        end = blob.find(b"\n", off)
        raw = blob[off:end].decode("utf-8", "replace")
        k, _, rest = raw.partition("\t")
        out[k] = rest.split("\t")[0] if rest else ""
    return out

rows = []
for i, line in enumerate(SRC.read_text(encoding="utf-8").splitlines(), 1):
    if not line.strip(): continue
    f = line.split("\t")
    rows.append({"line": i, "word": f[0], "py": f[1], "def": f[2],
                 "src": f[3], "conf": f[4]})

p_src = [r for r in rows if not r["src"].strip() or r["src"].strip() == "待考"]
p_vol = [r for r in rows if r["src"].strip() and r["src"].strip() != "待考" and "·" not in r["src"]]
p_py = [r for r in rows if py_audit(r["py"])[0] in ("hard", "untoned")]
p_def = [r for r in rows if not r["def"].strip() or "待考" in r["def"]]
print(f"总 {len(rows)} | 缺出处 {len(p_src)} | 缺卷次 {len(p_vol)} | 缺拼音 {len(p_py)} | 缺释义 {len(p_def)}")

pymap = decode_ldic(PY_BIN.read_bytes())
zh = decode_ldic(ZH_BIN.read_bytes())
print(f"pymap {len(pymap)} zh_ci {len(zh)}")

# seeds
seeds = {}
kt = SEED_KT.read_text(encoding="utf-8")
for block in kt.split("AllusionEntry(")[1:]:
    mw = re.search(r'word\s*=\s*"([^"]+)"', block)
    ms = re.search(r"《([^》]+)》", block)
    mpy = re.search(r'phonetic\s*=\s*"([^"]+)"', block)
    if mw: seeds[mw.group(1)] = (ms.group(1) if ms else "", mpy.group(1) if mpy else "")

# resolved anchors
resolved = {}
for raw in RESOLVED.read_text(encoding="utf-8").splitlines():
    if not raw.strip() or raw.startswith("#"): continue
    c = raw.split("\t")
    if len(c) >= 6:
        resolved.setdefault(c[1], []).append({"book": c[2], "volume": c[3],
                                              "line": c[4], "evidence": c[5]})

# 缺出处：本地可解面
hit_seed = [r for r in p_src if r["word"] in seeds and seeds[r["word"]][0]]
hit_res = [r for r in p_src if r["word"] in resolved]
print(f"缺出处中: 种子带出处 {len(hit_seed)} | 已锚定表命中 {len(hit_res)}")
# 缺卷次：已锚定表带卷次
vol_res = [r for r in p_vol if r["word"] in resolved and any(x["volume"] for x in resolved[r["word"]])]
print(f"缺卷次中: 已锚定表带卷次 {len(vol_res)}")
# 缺拼音：本地词库可定
py_fix = []
for r in p_py:
    mp = pymap.get(r["word"])
    if mp and py_audit(mp)[0] == "ok":
        py_fix.append((r["word"], r["py"], mp))
print(f"缺拼音中: pymap 可核定 {len(py_fix)}（硬非法 {sum(1 for r in p_py if py_audit(r['py'])[0]=='hard')} / 未标调 {sum(1 for r in p_py if py_audit(r['py'])[0]=='untoned')}）")
for w, old, new in py_fix[:10]: print("  PY", w, old, "→", new)

# 释义本地覆盖（仅观察，本轮不填释义）
zh_hit = [r for r in p_def if r["word"] in zh]
print(f"缺释义中 zh_ci 命中 {len(zh_hit)}")
