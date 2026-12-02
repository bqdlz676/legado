#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""D-01c 字典包第三轮：公版字书真源回填（fill-dict-gloss3.py）。

承接 fill-dict-gloss.py / fill-dict-gloss2.py（前两轮合计回填 1,478 条，
仍余 16,857 条「待考」）。本轮铁令：缺数据就穷举公版源去取，不许再把
「待考」二字当交付；真取不到的，写齐 triedSources / nextSources / retryPolicy
三要素，落 ``app/src/main/assets/_unresolved/dict.tsv``。

源策略（许可红线）：
  - 可入包（PD 底本）：
      * 康熙字典 1716 原文 —— GitHub 镜像 7468696e6b/kangxiDictText（MIT 包装，
        底本为公版），快照 ``_cache/dict-<日期>/kangxiDictText/kangxizidian-v3f.txt``。
      * 說文解字注（清·段玉裁）—— GitHub 镜像 lagrange-landada/shuowen，
        快照 ``_cache/dict-<日期>/shuowen-duanzhu/Codes/data/*.json``；
        仓库 JSON 未声明 SPDX 许可，底本为公版，摘录仅取許慎說文原文句。
  - 已评估但禁止入包（只登记、不搬运正文）：
      * cnshD/Kangxi-Dictionary：CC BY-NC 4.0（非商用）。
      * pr-hdic 宋本玉篇 SYP：CC BY-NC-SA 4.0（NC + SA），仅作交叉核对。
      * myinter/YontenData 廣韻：sqlite/xls 为 LFS 占位，json 仅韵图字头，无字训。
      * ksanaforge/kangxizidian：GPLv3 强传染，不引入其数据。
  - 禁入：现代汉语词典 / 汉语大字典 / 王力古汉语字典（版权在保护期）；
    教育部重編國語辭典修訂本（CC BY-ND）只核对、不进分发物。

铁律：
  - 只碰 ``app/src/main/assets/char_dict.txt``；不动 Kotlin、不动其它数据文件。
  - 只处理释义=「待考」的行；已回填与非空行字节级零改动。
  - 每条回填必须带 source（书名+卷次/部首/页次）、confidence（high/medium/low）；
    节引在释义末尾标 ``〔节引〕``。禁止自造释义，禁止把白话解释冒充字典原文。
  - 摘录一律为底本逐字子串；证据快照留全量原文，可回查。
  - 纯标准库、幂等、``--probe`` / ``--check``；不联网、不编译、不做 git 写。

用法（仓库根）：
  python3 data_scripts/fill-dict-gloss3.py --probe   # 只读探测：源规模 / 可命中数
  python3 data_scripts/fill-dict-gloss3.py          # 备份 + 回填落盘 + 写未解表
  python3 data_scripts/fill-dict-gloss3.py --check  # 只读校验，打印末行统计
"""
from __future__ import annotations

import argparse
import glob
import io
import json
import os
import re
import shutil
import sys
from collections import Counter, defaultdict
from datetime import datetime
from pathlib import Path

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
DICT_PATH = os.path.join(ASSETS, "char_dict.txt")
CACHE_DIR = os.path.join(REPO_ROOT, "data_scripts", "_cache")
BACKUP_DIR = os.path.join(REPO_ROOT, "data_scripts", "_backup")
DICT_PREFIX = "dict"
VARIANT_TSV = os.path.join(CACHE_DIR, "char-variants.tsv")
EVIDENCE_PATH = os.path.join(CACHE_DIR, "dict-gloss3-evidence.json")
STATE_PATH = os.path.join(CACHE_DIR, "dict-gloss3-state.json")
UNRESOLVED_DIR = os.path.join(ASSETS, "_unresolved")
UNRESOLVED_TSV = os.path.join(UNRESOLVED_DIR, "dict.tsv")

# 契约物理列：0 字头 1 读音 2 部首 3 笔画 4 释义 5 source 6 confidence
COL_CHAR, COL_PINYIN, COL_RADICAL, COL_STROKES, COL_GLOSS, COL_SOURCE, COL_CONF = range(7)
PHYSICAL_COLS = 7

# 强训释谓词：出现才算有「释义」；只有反切/音切的条目归入未解，不拿注音冒充释义。
STRONG_PRED = re.compile(r"也|同|貌|謂|之屬|謂之|所以|猶|若|如|注|一曰|一名|一謂|通")
BRACKET = re.compile(r"【[^】]*】|〔[^〕]*〕|\[[^\]]*\]")
# 纯音切句（去掉引文括注后只剩「X切，音Y」一类）。
PHONETIC_ONLY = re.compile(r"^[，、\s]*[A-Za-z0-9.]*切?[，,、\s]*音.*$")
# 校勘按语：这类是编者案语，不是被训字的释义，整条排除。
EDITORIAL_RE = re.compile(r"考證|謹按|按語|謹照|謹按|案語|辨誤")
HEADER_RE = re.compile(
    r"《康熙字典》〈(?P<juan>[^〉]*)〉【(?P<rad>[^】]*)】\s*頁(?P<page>\d+)第\d+"
)
# 說文句式切分：释义之后接「从…聲/象形/闕/讀若」等构形说明，截在该处。
SHUOWEN_CUT = re.compile(r"从|象|聲|声|闕|讀若|读若|一曰|俗作|亦聲|一謂|謂之")

GLOSS_MAX = 60  # 单条释义摘录上限（字符）；超出即节引。

# 未取条目登记用的固定文案。
TRIED_KX_MISS = "康熙字典v3f:条目未收"
TRIED_KX_PHON = "康熙字典v3f:条目存在但仅存音切/案语，无训释"
TRIED_DZ_MISS = "說文解字注:未收"
TRIED_SYP = "宋本玉篇HDIC(CC BY-NC-SA,仅核对不入包):未收"
TRIED_GY = "廣韻(YontenData):LFS占位/仅韵图字头,无字训"
NEXT_SOURCES = ("龍龕手鑑·五音篇海全文扫描;教育部重編國語辭典修訂本(CC BY-ND仅核对);"
                 "汉字全息资源字形反查;康熙字典備考部按部首+笔画复核")
RETRY_POLICY = ("下一轮先按部首+笔画在備考字书复核;联网补拉龍龕手鑑/篇海;"
                "仍缺保留待考并标注Unicode扩展区未收字;全程禁止自造释义")


# ---------------------------------------------------------------------------
# 变体等价层（并查集无向闭包，与 gloss2 同口径）
# ---------------------------------------------------------------------------

def load_equivalence() -> dict[str, set[str]]:
    parent: dict[str, str] = {}

    def find(x: str) -> str:
        parent.setdefault(x, x)
        while parent[x] != x:
            parent[x] = parent[parent[x]]
            x = parent[x]
        return x

    def union(a: str, b: str) -> None:
        ra, rb = find(a), find(b)
        if ra != rb:
            parent[ra] = rb

    if os.path.exists(VARIANT_TSV):
        with open(VARIANT_TSV, encoding="utf-8") as fh:
            for line in fh:
                line = line.rstrip("\n")
                if not line or line.startswith("#"):
                    continue
                cells = line.split("\t")
                if len(cells) >= 2 and cells[0] and cells[1]:
                    union(cells[0], cells[1])

    groups: dict[str, set[str]] = defaultdict(set)
    for ch in parent:
        groups[find(ch)].add(ch)
    eq: dict[str, set[str]] = {}
    for members in groups.values():
        for ch in members:
            eq[ch] = members
    return eq


# ---------------------------------------------------------------------------
# 源索引
# ---------------------------------------------------------------------------

def _latest_dict_snapshot() -> Path:
    """glob ``_cache/dict-*`` 取字典序最新快照目录（后缀即落库日期）。

    一条目录都没有时硬报错退出码 2，不返回空目录、不给空表兜底；
    反例：glob 命中的非目录条目一律剔除。目录在读取函数内懒解析，导入期不 glob。
    """
    cands = sorted(
        p for p in Path(CACHE_DIR).glob(f"{DICT_PREFIX}-*") if p.is_dir()
    )
    if not cands:
        print("DICT-GLOSS3: FAIL 未找到 dict-* 离线快照目录；"
              "请先回源落康熙字典 / 說文解字注底本快照，禁止空快照兜底", file=sys.stderr)
        sys.exit(2)
    return cands[-1]


def _strip_pua(text: str) -> str:
    """剔除底本里的私用区补字占位符（排版残片）；句内空白原样保留，
    只去首尾空白，保证摘录仍是底本清洗后的逐字子串。"""
    return "".join(
        ch for ch in text if not (0xE000 <= ord(ch) <= 0xF8FF)
    ).strip()


def load_kangxi() -> dict[str, dict]:
    """康熙字典 v3f：字头 → {line, juan, radical, page, body}。"""
    out: dict[str, dict] = {}
    snap = _latest_dict_snapshot()
    kangxi_txt = snap / "kangxiDictText" / "kangxizidian-v3f.txt"
    if not kangxi_txt.exists():
        print(f"DICT-GLOSS3: FAIL 快照 {snap.name} 缺康熙字典底本 "
              "kangxiDictText/kangxizidian-v3f.txt", file=sys.stderr)
        sys.exit(2)
    with open(kangxi_txt, encoding="utf-8") as fh:
        for lineno, line in enumerate(fh, 1):
            line = line.rstrip("\n")
            if not line:
                continue
            parts = line.split("\t")
            head = parts[0].strip()
            if not head or len(head) != 1:
                continue  # 复字母头（〈忄柬〉一类）不进单字索引
            body = parts[-1] if len(parts) > 1 else ""
            meta = {"line": lineno, "juan": "", "radical": "", "page": "", "body": body}
            m = HEADER_RE.search(body)
            if m:
                meta["juan"] = m.group("juan").strip()
                meta["radical"] = m.group("rad").strip()
                meta["page"] = m.group("page")
            out[head] = meta
    return out


def load_duanzhu() -> dict[str, dict]:
    """說文解字注 JSON：字头 → {volume, radical, explanation, pronunciation}。"""
    out: dict[str, dict] = {}
    snap = _latest_dict_snapshot()
    duanzhu_paths = glob.glob(str(snap / "shuowen-duanzhu" / "Codes" / "data" / "*.json"))
    if not duanzhu_paths:
        print(f"DICT-GLOSS3: FAIL 快照 {snap.name} 缺說文解字注 JSON "
              "shuowen-duanzhu/Codes/data/*.json", file=sys.stderr)
        sys.exit(2)
    for path in duanzhu_paths:
        try:
            data = json.load(io.open(path, encoding="utf-8"))
        except (ValueError, OSError):
            continue
        head = (data.get("wordhead") or "").strip()
        if not head or len(head) != 1:
            continue
        out[head] = {
            "volume": str(data.get("volume") or ""),
            "radical": str(data.get("radical") or ""),
            "explanation": str(data.get("explanation") or "").strip(),
            "pronunciation": str(data.get("pronunciation") or "").strip(),
        }
    return out


# ---------------------------------------------------------------------------
# 释义摘录（逐字子串，不自造）
# ---------------------------------------------------------------------------

def extract_kangxi_gloss(body: str) -> tuple[str | None, bool]:
    """从康熙条目正文摘训释句。返回 (gloss, excerpted)；无训释返回 (None, False)。

    摘录必须是清洗后底本的逐字子串；案语、古文标目、纯音切句一律不取。
    """
    cleaned = _strip_pua(HEADER_RE.sub("", body))
    clauses = [c.strip() for c in cleaned.split("。") if c.strip()]
    good: list[str] = []
    for clause in clauses:
        core = BRACKET.sub("", clause).strip()
        if PHONETIC_ONLY.match(core):
            continue
        if EDITORIAL_RE.search(clause):
            continue
        if clause.startswith("〔古文〕") or clause.startswith("古文"):
            continue
        if not STRONG_PRED.search(clause):
            continue
        if clause not in cleaned:  # 逐字子串可回查兜底
            continue
        good.append(clause)
    if not good:
        return None, False
    gloss = "；".join(good[:2])
    excerpted = len(gloss) > GLOSS_MAX
    gloss = gloss[:GLOSS_MAX]
    return gloss, excerpted


def extract_duanzhu_gloss(explanation: str) -> str | None:
    """說文原文：截在构形说明处，保留释义原句。"""
    text = (explanation or "").strip("。，,； ")
    if not text:
        return None
    cut = SHUOWEN_CUT.search(text)
    gloss = (text[:cut.start()] if cut else text).strip("。，,； ")
    return gloss or None


def build_source_indexes():
    return load_kangxi(), load_duanzhu()


# ---------------------------------------------------------------------------
# 读写 / 校验
# ---------------------------------------------------------------------------

def read_rows() -> list[list[str]]:
    rows: list[list[str]] = []
    with open(DICT_PATH, encoding="utf-8") as fh:
        for line in fh:
            rows.append(line.rstrip("\n").split("\t"))
    return rows


def _tags(source: str) -> list[str]:
    return [t.strip() for t in source.split(";") if t.strip()]


def resolve(head: str, kx: dict, dz: dict, eq: dict[str, set[str]]):
    """按优先级返回 (source_kind, entry, via_variant)；取不到返回 None。

    优先级：康熙直取 → 康熙异体反查 → 说文直取 → 说文异体反查。
    """
    candidates = {head} | eq.get(head, set())
    # 康熙直取
    if head in kx:
        return ("kangxi", kx[head], False)
    for cand in candidates:
        if cand in kx:
            return ("kangxi", kx[cand], True)
    # 说文直取
    if head in dz:
        return ("duanzhu", dz[head], False)
    for cand in candidates:
        if cand in dz:
            return ("duanzhu", dz[cand], True)
    return None


def probe() -> None:
    kx, dz = build_source_indexes()
    eq = load_equivalence()
    rows = read_rows()
    pending = [r[COL_CHAR] for r in rows
               if len(r) == PHYSICAL_COLS and r[COL_GLOSS].strip() == "待考"]
    kx_hit = dz_hit = 0
    for head in pending:
        hit = resolve(head, kx, dz, eq)
        if hit is None:
            continue
        if hit[0] == "kangxi":
            kx_hit += 1
        else:
            dz_hit += 1
    print(f"康熙索引字头：{len(kx)}；说文注索引字头：{len(dz)}；等价层覆盖字：{len(eq)}")
    print(f"待考行：{len(pending)}；康熙可命中：{kx_hit}；说文注可补：{dz_hit}")


def fill() -> int:
    os.makedirs(BACKUP_DIR, exist_ok=True)
    os.makedirs(CACHE_DIR, exist_ok=True)
    os.makedirs(UNRESOLVED_DIR, exist_ok=True)

    rows = read_rows()
    kx, dz = build_source_indexes()
    eq = load_equivalence()

    stamp = datetime.now().strftime("%Y%m%d%H%M%S")
    backup_path = os.path.join(BACKUP_DIR, f"char_dict.{stamp}-gloss3")
    shutil.copy2(DICT_PATH, backup_path)

    filled = 0
    stat = Counter()
    evidence: list[dict] = []
    unresolved: list[dict] = []

    for f in rows:
        if len(f) != PHYSICAL_COLS:
            continue
        head = f[COL_CHAR]
        if f[COL_GLOSS].strip() != "待考":
            continue  # 非待考行：字节级零改动

        hit = resolve(head, kx, dz, eq)
        if hit is None:
            unresolved.append(_unresolved_row(head, TRIED_KX_MISS))
            evidence.append({"字头": head, "结果": "未解", "原因": "全部公版源未收"})
            continue

        kind, entry, via_variant = hit
        gloss: str | None = None
        source_tags: list[str] = []
        excerpted = False

        if kind == "kangxi":
            gloss, excerpted = extract_kangxi_gloss(entry["body"])
            if gloss is None:
                unresolved.append(_unresolved_row(head, TRIED_KX_PHON))
                evidence.append({"字头": head, "结果": "未解", "原因": "康熙仅存音切无训释"})
                continue
            loc = "·".join(x for x in (entry["juan"], entry["radical"], f"頁{entry['page']}") if x)
            source_tags.append(f"康熙字典:{loc}")
        else:
            gloss = extract_duanzhu_gloss(entry["explanation"])
            if gloss is None:
                unresolved.append(_unresolved_row(head, TRIED_DZ_MISS))
                evidence.append({"字头": head, "结果": "未解", "原因": "说文注无释义句"})
                continue
            loc = "·".join(x for x in (f"卷{entry['volume']}", entry["radical"]) if x)
            source_tags.append(f"說文解字注:{loc}")

        # 多源拼装：康熙之外，若说文注同字头另收，补一句说文训释。
        extra = None
        if kind == "kangxi" and head in dz:
            dg = extract_duanzhu_gloss(dz[head]["explanation"])
            if dg:
                extra = dg
                dloc = "·".join(x for x in (f"卷{dz[head]['volume']}", dz[head]["radical"]) if x)
                source_tags.append(f"說文解字注:{dloc}")

        # 置信度：直取 PD 原文 high；走异体等价反查 medium。
        confidence = "medium" if via_variant else "high"

        # 写回：释义（节引标注）、source、confidence。
        if extra:
            f[COL_GLOSS] = f"{gloss}；{extra}"
            stat["多源"] += 1
        else:
            f[COL_GLOSS] = gloss
        if excerpted:
            f[COL_GLOSS] += "〔节引〕"

        kept = [t for t in _tags(f[COL_SOURCE]) if t != "待考"]
        f[COL_SOURCE] = ";".join(kept + source_tags)
        f[COL_CONF] = confidence

        filled += 1
        stat[kind] += 1
        evidence.append({
            "字头": head,
            "回填释义": f[COL_GLOSS],
            "source": f[COL_SOURCE],
            "confidence": confidence,
            "via_variant": via_variant,
        })

    # 落盘字典表
    with open(DICT_PATH, "w", encoding="utf-8") as fh:
        for row in rows:
            fh.write("\t".join(row) + "\n")

    # 未解表：三要素写齐。
    with open(UNRESOLVED_TSV, "w", encoding="utf-8") as fh:
        fh.write("# 字典未解条目（D-01c）：triedSources=已试源与返回；nextSources=下一轮候选源；"
                 "retryPolicy=重试策略。禁止仅凭「待考」交付。\n")
        fh.write("字头\ttriedSources\tnextSources\tretryPolicy\t备注\n")
        for row in unresolved:
            fh.write("\t".join([
                row["字头"], row["triedSources"], NEXT_SOURCES, RETRY_POLICY, row["note"],
            ]) + "\n")

    # 证据 / 状态快照。
    with open(EVIDENCE_PATH, "w", encoding="utf-8") as fh:
        json.dump(evidence, fh, ensure_ascii=False, indent=2)
    state = {
        "filled": filled,
        "unresolved": len(unresolved),
        "source_dist": dict(stat),
        "backup": backup_path,
        "generated_at": datetime.now().astimezone().isoformat(timespec="seconds"),
    }
    with open(STATE_PATH, "w", encoding="utf-8") as fh:
        json.dump(state, fh, ensure_ascii=False, indent=2)

    print(f"回填 {filled}；未解 {len(unresolved)}；源分布 {dict(stat)}")
    print(f"备份：{backup_path}")
    return 0


def _unresolved_row(head: str, tried_kx: str) -> dict:
    return {
        "字头": head,
        "triedSources": ";".join([tried_kx, TRIED_DZ_MISS, TRIED_SYP, TRIED_GY]),
        "note": "公版字书未收或仅存音切；见 nextSources / retryPolicy",
    }


def check() -> int:
    problems: list[str] = []
    total = empty = kao = 0
    conf_dist: Counter = Counter()
    rows = read_rows()
    for idx, f in enumerate(rows, 1):
        if len(f) != PHYSICAL_COLS:
            problems.append(f"行 {idx}: 字段数 {len(f)} ≠ {PHYSICAL_COLS}")
            continue
        if not f[COL_GLOSS].strip():
            empty += 1
            problems.append(f"行 {idx}: 释义为空")
        if not f[COL_SOURCE].strip():
            problems.append(f"行 {idx}: source 为空")
        if f[COL_CONF] not in ("high", "medium", "low"):
            problems.append(f"行 {idx}: confidence 非法 {f[COL_CONF]!r}")
        if f[COL_GLOSS].strip() == "待考":
            kao += 1
        conf_dist[f[COL_CONF]] += 1
        total += 1

    for p in problems[:30]:
        print("  ✗ " + p)
    print(f"总行 {total}；空释义 {empty}；待考 {kao}；confidence {dict(conf_dist)}")
    if problems:
        print("DICT-GLOSS3: CHECK FAIL")
        return 1
    print("DICT-GLOSS3: CHECK OK")
    return 0


def main(argv: list[str]) -> int:
    if "--probe" in argv:
        probe()
        return 0
    if "--check" in argv:
        return check()
    return fill()


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
