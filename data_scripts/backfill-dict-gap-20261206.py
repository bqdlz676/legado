#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""D-01 字典缺口离线回填（保守口径，纯标准库，幂等）。

目标产物：``app/src/main/assets/char_dict.txt``（7 列：字/读音/部首/笔画/释义/source/confidence）。
缺口口径：释义列 == 「待考」，或读音列为空。

离线源（只读本仓与本地缓存，不联网）:
  1. ``dict/char_dict_cn.tsv`` 旧库快照字头表（来源待核，台账 source 如实记 legacy-cn-20261119）；
  2. 殆知阁克隆 ``儒藏/小学/康熙字典.txt``（1716 公版原文，source 记 kangxi-dz-20261206）；
  3. Unihan 本地快照 kMandarin（仅补读音；source 记 unihan）。

纪律（对齐 build-char-cn-expand / fill-dict-gloss3）:
  * 不拿注音冒充释义：剔掉反切/音切片后残余须是真训释（强训释谓词/名词），纯音切、
    「出《X》」「書作 X」「又音 X」一律不收，落未决清单。
  * 读音只收已带声调符号的单音节；数字调号、双读连写（如 li3wa3）不收，不转写造音。
  * 台账只经 ``data_overlay.py --promote`` 写；产物经 ``--repair`` 落盘，不手改 char_dict.txt。

用法（仓库根）:
  python3 data_scripts/backfill-dict-gap-20261206.py --plan    # 只预演，不写盘
  python3 data_scripts/backfill-dict-gap-20261206.py --apply   # 登记台账 + repair + 自检
"""
from __future__ import annotations

import argparse
import json
import os
import re
import subprocess
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
DICT_TXT = os.path.join(ASSETS, "char_dict.txt")
CN_TSV = os.path.join(ASSETS, "dict", "char_dict_cn.tsv")
KANGXI_TXT = os.path.join(REPO_ROOT, "data_scripts", "_cache", "dz-sparse",
                           "儒藏", "小学", "康熙字典.txt")
UNIHAN_ZIP = os.path.join(REPO_ROOT, "data_scripts", "_cache",
                          "unihan-20261206", "Unihan.zip")
OVERLAY = os.path.join(REPO_ROOT, "data_scripts", "data_overlay.py")
REPORT = os.path.join(REPO_ROOT, "data_scripts", "_cache",
                      "dict-gap-backfill-20261206.json")

# 强训释谓词 / 名词（出现才算真释义；对齐 expand 脚本口径，去掉过宽的 聲/色/味 单字）。
STRONG_PRED = re.compile(
    r"也|同[於與]?|貌|謂|之屬|謂之|所以|猶|若|如|一曰|一名|通[於]?|"
    r"本字|俗字|古文|器|姓|狀|國名|山名|水名|地名|草名|木名|獸名|鳥名|蟲名|魚名|宮|車|馬|衣|冠|劍|琴|書|職|官|號")
BRACKET = re.compile(r"【([^】]*)】|〔[^〕]*〕|\[[^\]]*\]")
# 纯音切 / 注音句：剔括注后只剩「X 切，音 Y / 聲 Y / 上聲 / 去聲 / 又音」一类。
PHONETIC = re.compile(r"^[，,、\s]*(?:[A-Za-z0-9.]*切?[，,、]*)?(?:音|聲|上聲|去聲|平聲|入聲|又音)[^\s。，,；;]*$")
EDITORIAL = re.compile(r"考證|謹按|按語|謹照|案語|辨誤|正字通|^[◎○]\s*按|字書無|當是|字之譌|亦書作|或書作|書作|註詳|注詳|俱作")
# 合法拼音（声调符号单音节；不收数字调号、连写双读）。
PY_OK = re.compile(r"^[a-zāáǎàēéěèīíǐìōóǒòūúǔùǖǘǚǜüńňǹ]+(?:r|er)?$")


def cjk_count(s: str) -> int:
    return sum(1 for c in s if "一" <= c <= "鿿")


def strip_anchor(mean: str) -> str:
    """去掉 mean 尾部 ``〔book｜src｜conf〕`` 锚点，返回核心训释文本。"""
    return re.sub(r"\s*〔[^〕]*〕\s*$", "", mean or "").strip()


def residual_after_fanqie(clause: str) -> str:
    parts = re.split(r"[，,、]", clause)
    if parts and "切" in parts[0]:
        return "，".join(parts[1:]).strip(" 　，,、。；;")
    return re.sub(r"[^\s。，,；;]*切[，,、][^。，,；;]*?(?:音|聲)[^。，,；;]*", "", clause).strip(" 　，,、。；;")


def clean_gloss(mean: str) -> str | None:
    """从旧库 mean 提一条干净训释；不成立返回 None。"""
    core = BRACKET.sub("", strip_anchor(mean)).strip()
    if not core or EDITORIAL.search(core):
        return None
    for clause in re.split(r"。", core):
        clause = clause.strip()
        if not clause:
            continue
        residual = residual_after_fanqie(clause)
        if PHONETIC.match(clause) or PHONETIC.match(residual):
            continue
        if cjk_count(residual) < 3:
            continue
        if residual.startswith("出《") or residual.startswith("書作"):
            continue
        if EDITORIAL.search(clause) or EDITORIAL.search(residual):
            continue
        if STRONG_PRED.search(residual):
            return residual[:60]
    return None


def clean_pinyin(py: str) -> str | None:
    py = (py or "").strip()
    if not py or re.search(r"[0-9]", py):
        return None
    if " " in py or "、" in py:
        return None
    return py if PY_OK.match(py) else None


def load_main() -> tuple[dict[str, list[str]], list[str]]:
    rows: dict[str, list[str]] = {}
    order: list[str] = []
    with open(DICT_TXT, encoding="utf-8") as fh:
        for line in fh:
            parts = line.rstrip("\n").split("\t")
            if len(parts) != 7:
                continue
            ch = parts[0].strip()
            if ch and ch not in rows:
                rows[ch] = parts
                order.append(ch)
    return rows, order


def load_legacy_cn() -> dict[str, tuple[str, str]]:
    out: dict[str, tuple[str, str]] = {}
    if not os.path.exists(CN_TSV):
        return out
    with open(CN_TSV, encoding="utf-8") as fh:
        for line in fh:
            if line.startswith("#") or not line.strip():
                continue
            f = line.rstrip("\n").split("\t")
            if len(f) >= 3 and f[0]:
                out[f[0].strip()] = (f[1].strip(), f[2].strip())
    return out


def load_kangxi() -> dict[str, str]:
    """康熙 v3f 文本：字头 → 正文。一字一条；复字母头跳过。"""
    out: dict[str, str] = {}
    if not os.path.exists(KANGXI_TXT):
        return out
    with open(KANGXI_TXT, encoding="utf-8") as fh:
        for line in fh:
            f = line.rstrip("\n").split("\t")
            if len(f) >= 4 and len(f[0].strip()) == 1:
                out.setdefault(f[0].strip(), f[-1])
    return out


def load_unihan_py() -> dict[str, str]:
    out: dict[str, str] = {}
    if not os.path.exists(UNIHAN_ZIP):
        return out
    import zipfile
    with zipfile.ZipFile(UNIHAN_ZIP) as z:
        for line in z.read("Unihan_Readings.txt").decode("utf-8").splitlines():
            if line.startswith("#") or not line.strip():
                continue
            f = line.split("\t")
            if len(f) >= 3 and f[1] == "kMandarin":
                out[chr(int(f[0][2:], 16))] = f[2].split()[0]
    return out


def plan() -> dict:
    main, _ = load_main()
    legacy = load_legacy_cn()
    kangxi = load_kangxi()
    uh_py = load_unihan_py()

    pending_gloss = {c for c, r in main.items() if r[4].strip() == "待考"}
    pending_py = {c for c, r in main.items() if not r[1].strip()}

    fills: list[dict] = []
    unresolved: dict[str, list[str]] = {"phonetic_only": [], "no_offline_gloss": [],
                                       "no_offline_pinyin": []}
    seen: set[tuple[str, str]] = set()

    def add(ch: str, field: str, value: str, source: str) -> None:
        if (ch, field) in seen:
            return
        seen.add((ch, field))
        fills.append({"ch": ch, "field": field, "value": value, "source": source})

    # 释义：旧库快照 → 康熙公版
    for ch in sorted(pending_gloss):
        gloss = None
        source = ""
        if ch in legacy:
            gloss = clean_gloss(legacy[ch][1])
            if gloss:
                source = "legacy-cn-20261119"
        if gloss is None and ch in kangxi:
            gloss = clean_gloss(kangxi[ch])
            if gloss:
                source = "kangxi-dz-20261206"
        if gloss:
            add(ch, "c4", gloss, source)
        else:
            unresolved["phonetic_only" if ch in legacy else "no_offline_gloss"].append(ch)

    # 读音：旧库快照 → Unihan kMandarin
    for ch in sorted(pending_py):
        py = None
        source = ""
        if ch in legacy:
            py = clean_pinyin(legacy[ch][0])
            if py:
                source = "legacy-cn-20261119"
        if py is None and ch in uh_py:
            cand = clean_pinyin(uh_py[ch])
            if cand:
                py, source = cand, "unihan"
        if py:
            add(ch, "c1", py, source)
        else:
            unresolved["no_offline_pinyin"].append(ch)

    return {"pending_gloss": len(pending_gloss), "pending_pinyin": len(pending_py),
            "fills": fills, "unresolved": unresolved}


def promote(ch: str, field: str, value: str, source: str) -> None:
    subprocess.run(
        [sys.executable, OVERLAY, "--promote", "dict", ch, field, value,
         "--source", source],
        check=True, capture_output=True, text=True,
    )


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--plan", action="store_true")
    ap.add_argument("--apply", action="store_true")
    args = ap.parse_args()

    report = plan()
    fills = report["fills"]
    n_gloss = sum(1 for f in fills if f["field"] == "c4")
    n_py = sum(1 for f in fills if f["field"] == "c1")
    print("DICT-GAP: 待释义 %d / 待读音 %d；可回填 释义 %d / 读音 %d"
          % (report["pending_gloss"], report["pending_pinyin"], n_gloss, n_py))
    for f in fills:
        print("  %s %s ← %s 〔%s〕" % (f["ch"], f["field"], f["value"], f["source"]))
    print("未决：纯音切/弱训释 %d；无离线释义 %d；无离线读音 %d"
          % (len(report["unresolved"]["phonetic_only"]),
             len(report["unresolved"]["no_offline_gloss"]),
             len(report["unresolved"]["no_offline_pinyin"])))

    os.makedirs(os.path.dirname(REPORT), exist_ok=True)
    with open(REPORT, "w", encoding="utf-8") as fh:
        json.dump(report, fh, ensure_ascii=False, indent=2)

    if not args.apply:
        print("（--plan 预演，未写盘）")
        return 0

    for f in fills:
        promote(f["ch"], f["field"], f["value"], f["source"])
    subprocess.run([sys.executable, OVERLAY, "--repair", "--domain", "dict"],
                   check=True, capture_output=True, text=True)
    proc = subprocess.run([sys.executable, OVERLAY, "--check", "--domain", "dict"],
                          capture_output=True, text=True)
    print(proc.stdout.strip())
    return proc.returncode


if __name__ == "__main__":
    sys.exit(main())
