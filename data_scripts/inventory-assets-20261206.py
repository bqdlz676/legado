#!/usr/bin/env python3
"""落文 · 数据资产全量盘点脚本（只读，不写任何数据文件，不联网，不编译）。

为什么需要它：数据资产是本项目重中之重，需要一份可重复运行的机械总账，
把 ``app/src/main/assets/`` 与 ``data_scripts/`` 的实际落盘情况按十域钉死，
每条结论可回源（文件路径 / 产出脚本名）。本脚本只做扫描与统计：

- 逐域统计：文件数、总字节、记录条数（文本数行；二进制记 ``-``）、最近修改时间、
  data_manifest.json 登记的产出脚本（generator）与回源标记（has_source）；
- ``_unresolved/`` 分组实测：按域前缀聚合文件 / 字节 / 行数，并对每组做等距抽样，
  按规则把条目粗分为「可直接归并 / 需人工判定 / 需外部数据」，比例仅为抽样估算；
- 脚本盘点：``data_scripts/`` 下 build / fetch / import / verify / backfill 类脚本按域归类。

口径（与项目铁律对齐）：
- 只读：全部文件以只读方式打开，不回写、不生成派生文件；
- 文本扩展名才数行；``.bin / 图片 / 字体`` 行数记 ``-``；
- 注释行（``#`` 起头）不计入记录条数；
- 行数 ≠ 去重条数；重复条目需另跑判重脚本核对。

用法（仓库根目录）：
    python3 data_scripts/inventory-assets-20261206.py
"""
from __future__ import annotations

import csv
import json
import os
import sys
from collections import Counter, defaultdict
from datetime import datetime, timezone

csv.field_size_limit(sys.maxsize)

# ---- 路径 ----
REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
SCRIPTS_DIR = os.path.join(REPO_ROOT, "data_scripts")
MANIFEST_PATH = os.path.join(ASSETS_DIR, "data_manifest.json")

TEXT_EXTS = {".txt", ".tsv", ".csv", ".json", ".md", ".js", ".html", ".css", ".xml"}
BINARY_EXTS = {".bin", ".png", ".jpg", ".jpeg", ".gif", ".webp", ".ttf", ".otf", ".woff"}

# ---- 十域定义（顺序即报告顺序）----
# predicate 接收相对 assets 的正斜杠路径，返回是否归入该域。
DOMAINS: list[tuple[str, str, tuple[str, ...], tuple[str, ...]]] = [
    ("CONTRACT", "数据契约", ("schema.txt", "data_manifest.json", "era.json",
     "artifact/schema.json"), ()),
    ("DICT", "字典词库", (), ("dict/", "lexicon/ci/")),
    ("PERSON", "人物", (), ("people/",)),
    ("GEO", "地名疆域", (), ("map/ancient/", "map/modern/", "map/world/",
     "map/campaigns/", "map/routes/", "map/events/")),
    ("WATER", "河流地形", (), ("map/water/", "map/heightmaps/", "map/satellite/")),
    ("ASTRO", "天文星表", (), ("astro/",)),
    ("ENTITY", "名物十七类", (), ("entity/", "lexicon/allusion/", "lexicon/bingshu/",
     "lexicon/dianzhang/", "lexicon/leishu/")),
    ("ANOMALY", "异象国学", ("allusion.txt",), ("poetry/", "reading/")),
    ("MARX", "马克思党史", (), ("topics/marx/", "topics/cpc/", "topics/civilizations/")),
    ("LICENSE", "许可", ("LICENSE.md", "disclaimer.md", "privacyPolicy.md"),
     ("licenses/",)),
]

# 资产根目录下归入人物域的散表文件名前缀 / 精确名。
PERSON_ROOT_PREFIX = ("person_",)
PERSON_ROOT_EXACT = {"person.txt", "person_core.txt", "person_l1.txt", "person_terms.txt",
                     "princes.txt"}
# 资产根目录下归入地名域的散表。
GEO_ROOT_EXACT = {"place.txt", "place_entity.txt", "place_name.txt", "place_geo.json"}


def classify(rel: str) -> str | None:
    """把一件资产按相对路径归入十域；归不进业务域返回 None。"""
    base = os.path.basename(rel)
    for code, _label, exact, prefixes in DOMAINS:
        if rel in exact or base in exact:
            return code
        if any(rel.startswith(p) for p in prefixes):
            return code
    if base in PERSON_ROOT_EXACT or base.startswith(PERSON_ROOT_PREFIX):
        return "PERSON"
    if rel in GEO_ROOT_EXACT:
        return "GEO"
    if rel.startswith("books/") or rel.startswith("epub/"):
        return "BOOK"
    if rel.startswith("_unresolved/"):
        return "UNRESOLVED"
    return None


def count_rows(path: str) -> int | None:
    """文本文件数非空非注释行；二进制返回 None。"""
    ext = os.path.splitext(path)[1].lower()
    if ext in BINARY_EXTS:
        return None
    if ext not in TEXT_EXTS:
        return None
    n = 0
    try:
        with open(path, encoding="utf-8", errors="replace") as f:
            for line in f:
                s = line.strip()
                if not s or s.startswith("#"):
                    continue
                n += 1
    except OSError:
        return None
    return n


def load_manifest() -> dict[str, dict]:
    """读 data_manifest.json，返回 path -> entry 映射；文件缺失给空表。"""
    out: dict[str, dict] = {}
    if not os.path.isfile(MANIFEST_PATH):
        return out
    try:
        with open(MANIFEST_PATH, encoding="utf-8") as f:
            data = json.load(f)
        for e in data.get("entries", []):
            out[e["path"]] = e
    except (OSError, json.JSONDecodeError):
        pass
    return out


def fmt_bytes(n: int) -> str:
    if n >= 1 << 30:
        return f"{n / (1 << 30):.2f} GiB"
    if n >= 1 << 20:
        return f"{n / (1 << 20):.1f} MiB"
    if n >= 1 << 10:
        return f"{n / (1 << 10):.1f} KiB"
    return f"{n} B"


def scan_assets(manifest: dict[str, dict]):
    """遍历 assets，按域聚合文件 / 字节 / 行数 / 最新 mtime / 产出脚本。"""
    agg: dict[str, dict] = {code: {"files": 0, "bytes": 0, "rows": 0, "rows_known": True,
                                   "latest": "", "gens": Counter(), "no_source": 0}
                            for code, *_ in DOMAINS}
    agg["BOOK"] = {"files": 0, "bytes": 0, "rows": 0, "rows_known": True,
                   "latest": "", "gens": Counter(), "no_source": 0}
    agg["UNRESOLVED"] = {"files": 0, "bytes": 0, "rows": 0, "rows_known": True,
                         "latest": "", "gens": Counter(), "no_source": 0}
    per_file: dict[str, list[dict]] = defaultdict(list)

    for dirpath, _dirs, files in os.walk(ASSETS_DIR):
        for fn in files:
            full = os.path.join(dirpath, fn)
            rel = os.path.relpath(full, ASSETS_DIR).replace(os.sep, "/")
            code = classify(rel)
            if code is None:
                continue
            try:
                st = os.stat(full)
            except OSError:
                continue
            rows = count_rows(full)
            entry = manifest.get(rel, {})
            gen = entry.get("generator") or "—"
            if entry.get("has_source") is False:
                agg[code]["no_source"] += 1
            agg[code]["files"] += 1
            agg[code]["bytes"] += st.st_size
            if rows is not None:
                agg[code]["rows"] += rows
            else:
                agg[code]["rows_known"] = False
            mtime = datetime.fromtimestamp(st.st_mtime, timezone.utc).strftime("%Y-%m-%d")
            if mtime > agg[code]["latest"]:
                agg[code]["latest"] = mtime
            agg[code]["gens"][gen] += 1
            per_file[code].append({"rel": rel, "bytes": st.st_size, "rows": rows,
                                   "gen": gen})
    return agg, per_file


# ---- _unresolved 抽样三档估算 ----

EXT_HINTS = ("wikidata", "geonames", "dbpedia", "wikisource", "zhwiki",
             "wikipedia", "unihan")


def classify_row(row: dict[str, str]) -> str:
    """单条未解条目粗分：direct 可直接归并 / manual 需人工判定 / external 需外部数据。"""
    nf = (row.get("missingFields") or "").strip()
    ns = (row.get("nextSources") or "")
    tr = (row.get("triedSources") or "")
    if "local-derived" in tr and not nf:
        return "direct"
    if any(k in ns.lower() for k in EXT_HINTS):
        return "external"
    return "manual"


def analyze_unresolved(sample_each: int = 120) -> tuple[list[dict], dict]:
    """按域前缀聚合未解台账；每组等距抽样 sample_each 行做三档粗分。"""
    base = os.path.join(ASSETS_DIR, "_unresolved")
    groups: dict[str, dict] = defaultdict(lambda: {"files": 0, "bytes": 0, "rows": 0,
                                                     "sample": 0, "cls": Counter(),
                                                     "flags": Counter()})
    big_files: list[dict] = []
    for dirpath, _dirs, files in os.walk(base):
        for fn in files:
            full = os.path.join(dirpath, fn)
            rel = os.path.relpath(full, base).replace(os.sep, "/")
            group = rel.split("/")[0].replace(".tsv", "")
            try:
                st = os.stat(full)
            except OSError:
                continue
            groups[group]["files"] += 1
            groups[group]["bytes"] += st.st_size
            big_files.append({"rel": rel, "bytes": st.st_size})
            rows = count_rows(full)
            if rows:
                groups[group]["rows"] += rows

    # 逐文件抽样分类（仅主台账与分片，跳过 _evidence 留痕与 _retired 退役列）。
    for dirpath, _dirs, files in os.walk(base):
        for fn in files:
            full = os.path.join(dirpath, fn)
            rel = os.path.relpath(full, base).replace(os.sep, "/")
            if rel.startswith("_evidence/") or rel.startswith("_retired/"):
                continue
            group = rel.split("/")[0].replace(".tsv", "")
            try:
                with open(full, encoding="utf-8", errors="replace") as f:
                    lines = [l for l in f if l.strip() and not l.startswith("#")]
            except OSError:
                continue
            if not lines:
                continue
            step = max(1, len(lines) // sample_each)
            sample = lines[::step][:sample_each]
            schema = ["id", "domain", "subject", "missingFields", "triedSources",
                      "nextSources", "retryPolicy", "attempts", "lastAttemptUtc",
                      "status", "note"]
            for line in sample:
                try:
                    row = next(csv.DictReader([line], delimiter="\t",
                                              fieldnames=schema))
                except StopIteration:
                    continue
                if not row:
                    continue
                groups[group]["sample"] += 1
                groups[group]["cls"][classify_row(row)] += 1
                if not (row.get("id") or "").strip():
                    groups[group]["flags"]["缺主键"] += 1
                subject = row.get("subject") or ""
                missing = row.get("missingFields") or ""
                if "�" in (subject + missing):
                    groups[group]["flags"]["编码异常"] += 1
                if missing.strip():
                    groups[group]["flags"]["字段缺失"] += 1

    rows_out = []
    for g, v in sorted(groups.items(), key=lambda kv: -kv[1]["bytes"]):
        total = sum(v["cls"].values())
        def pct(k: str) -> str:
            return f"{v['cls'][k] / total * 100:.0f}%" if total else "—"
        rows_out.append({"group": g, "files": v["files"], "bytes": v["bytes"],
                         "rows": v["rows"], "sample": total,
                         "direct": pct("direct"), "manual": pct("manual"),
                         "external": pct("external"), "flags": dict(v["flags"])})
    big_files.sort(key=lambda x: -x["bytes"])
    return rows_out, {"top30": big_files[:30]}


# ---- 脚本盘点 ----

SCRIPT_DOMAIN_RULES: list[tuple[str, tuple[str, ...]]] = [
    ("CONTRACT", ("contract", "manifest", "ledger-schema", "anchor")),
    ("DICT", ("dict", "char-means", "char-variant", "char-cn", "en-dict", "fill-dict")),
    ("PERSON", ("people", "person", "harden-person", "audit-person")),
    ("GEO", ("place", "ancient", "world-place", "geonames", "campaign", "backfill-modern",
             "backfill-campaign", "resolve-modern")),
    ("WATER", ("water", "terrain", "landmask", "height", "shuijing")),
    ("ASTRO", ("astro", "asterism", "star", "deity")),
    ("ENTITY", ("entity", "artifact", "medicine", "herb", "prescription")),
    ("ANOMALY", ("allusion", "poetry", "anomaly", "reading")),
    ("MARX", ("marx", "cpc", "civilization", "relativity")),
]


def inventory_scripts() -> dict[str, list[str]]:
    out: dict[str, list[str]] = defaultdict(list)
    if not os.path.isdir(SCRIPTS_DIR):
        return out
    for fn in sorted(os.listdir(SCRIPTS_DIR)):
        if not fn.endswith(".py"):
            continue
        low = fn.lower()
        matched = False
        for code, keys in SCRIPT_DOMAIN_RULES:
            if any(k in low for k in keys):
                out[code].append(fn)
                matched = True
                break
        if not matched:
            out["OTHER"].append(fn)
    return out


def main() -> None:
    manifest = load_manifest()
    agg, per_file = scan_assets(manifest)

    print("# 落文 · 数据资产盘点（2026-12-06）\n")
    print("> 口径：只读扫描 `app/src/main/assets/` 与 `data_scripts/`；行数为非空非注释行，"
          "二进制行数记 `-`；产出脚本名取自 `data_manifest.json` 的 generator。\n")

    # 一、十域总账
    print("## 一、十域资产总账\n")
    print("| 域 | 文件数 | 字节 | 记录条数 | 最近修改 | 无回源标记 | 主要产出脚本 |")
    print("|---|---:|---:|---:|---|---:|---|")
    label = {code: label for code, label, *_ in DOMAINS}
    for code, *_ in DOMAINS:
        v = agg[code]
        rows = str(v["rows"]) if v["rows_known"] else f"{v['rows']}*"
        gens = ", ".join(f"{g}×{c}" for g, c in v["gens"].most_common(3)) or "—"
        print(f"| {label[code]} | {v['files']} | {fmt_bytes(v['bytes'])} | {rows} | "
              f"{v['latest']} | {v['no_source']} | {gens} |")
    v = agg["BOOK"]
    print(f"| 书籍语料 BOOK | {v['files']} | {fmt_bytes(v['bytes'])} | {v['rows']} | "
          f"{v['latest']} | {v['no_source']} | "
          f"{', '.join(f'{g}×{c}' for g, c in v['gens'].most_common(3)) or '—'} |")
    v = agg["UNRESOLVED"]
    print(f"| 未解台账 _unresolved | {v['files']} | {fmt_bytes(v['bytes'])} | {v['rows']} | "
          f"{v['latest']} | {v['no_source']} | — |")
    print("\n\\* 含二进制文件，条数不完整。\n")

    # 二、域 → 文件 → 条数 → 脚本（逐域明细，截断大域前 12 件）
    print("## 二、域 → 文件 → 条数 → 脚本（明细）\n")
    for code, *_ in DOMAINS:
        files = sorted(per_file[code], key=lambda x: -x["bytes"])
        if not files:
            continue
        print(f"### {label[code]}\n")
        print("| 文件 | 字节 | 条数 | 产出脚本 |")
        print("|---|---:|---:|---|")
        for f in files[:12]:
            rows = str(f["rows"]) if f["rows"] is not None else "-"
            print(f"| `{f['rel']}` | {fmt_bytes(f['bytes'])} | {rows} | {f['gen']} |")
        if len(files) > 12:
            print(f"| … 其余 {len(files) - 12} 件 | | | |")
        print()

    # 三、_unresolved 解剖
    groups, top = analyze_unresolved()
    print("## 三、`_unresolved/` 分组实测与三档抽样估算\n")
    print("抽样方法：跳过 `_evidence/` 留痕与 `_retired/` 退役列；每个台账文件等距抽至多 "
          "120 行；按规则粗分——`local-derived` 且无缺字段记「可直接归并」，"
          "`nextSources` 含 wikidata/geonames/dbpedia/wikisource/unihan 等记「需外部数据」，"
          "其余记「需人工判定」。比例为抽样估算，非全量定值。\n")
    print("| 分组 | 文件 | 字节 | 行数 | 抽样 | 可直接归并 | 需人工判定 | 需外部数据 | 标记 |")
    print("|---|---:|---:|---:|---:|---:|---:|---:|---|")
    for g in groups:
        flags = ", ".join(f"{k}:{v}" for k, v in g["flags"].items()) or "—"
        print(f"| {g['group']} | {g['files']} | {fmt_bytes(g['bytes'])} | {g['rows']} | "
              f"{g['sample']} | {g['direct']} | {g['manual']} | {g['external']} | {flags} |")
    print("\n### 体积前 30 的未解文件\n")
    print("| # | 文件 | 字节 |")
    print("|---:|---|---:|")
    for i, f in enumerate(top["top30"], 1):
        print(f"| {i} | `{f['rel']}` | {fmt_bytes(f['bytes'])} |")
    print()

    # 四、脚本盘点
    scripts = inventory_scripts()
    print("## 四、`data_scripts/` 产出脚本按域归类\n")
    print("| 域 | 脚本数 | 代表脚本 |")
    print("|---|---:|---|")
    for code, *_ in DOMAINS:
        names = scripts.get(code, [])
        rep = ", ".join(names[:5]) + ("…" if len(names) > 5 else "")
        print(f"| {label[code]} | {len(names)} | {rep or '—'} |")
    print(f"| 其他/门禁 | {len(scripts.get('OTHER', []))} | "
          f"{', '.join(scripts.get('OTHER', [])[:5])} |")

    print("\n---")
    print("RECEIPT: D01 | 报告 1 | 脚本 1 | 判废 0")
    print("CI: 不涉编译")
    print("OUT: docs/数据-资产盘点-20261206.md")


if __name__ == "__main__":
    main()
