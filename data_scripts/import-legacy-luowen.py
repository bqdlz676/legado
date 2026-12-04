#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""旧项目（落文 Luowen）快照资产迁入脚本（纯标准库，幂等）。

为什么有这段
  当前仓只重建了排版层；旧项目 assets 里五/六类数据资产在新仓缺对应旁表。
  本脚本把旧库快照里、经对账确认新仓确实没有的资产迁入：
    1. 六部汉文典籍 → ``books/``（全唐诗、全宋词、国语、淮南子、列子、战国策）；
    2. 典故库 ``allu.db`` 表 ``a`` → ``dict/allusion_full.tsv``，并派生日记账差
       ``dict/allusion_delta.tsv``（只收新仓 allusion.txt 没有的词条）；
    3. 字典库 ``dict.db`` 表 ``hz`` / ``hz2`` → ``dict/char_dict_cn.tsv``、
       ``dict/char_dict_cn_short.tsv``，并出对账缺口 ``dict/char_dict_gap.tsv``；
    4. 诗经名物注 ``shijing_notes.json`` → ``entity/shijing_notes.tsv``；
    5. 若旧库存在 ``char_mean`` 表（字→书证），导出 ``dict/char_mean.tsv``；
       不存在则只在报告里写明，不造空表。

纪律（对应项目数据契约）：
  * 不改既有 52 部语料、不改 ``.kt``、不改总纲契约；``allusion.txt`` /
    ``char_dict.txt`` 本体只允许经 ``data_overlay.py --repair`` 回填台账登记的单元格；
    唯一例外是本脚本的 ``--merge-allusion``：只把旁表 ``dict/allusion_delta.tsv``
    中主表尚缺的词条整行追加进 ``allusion.txt``，既有行逐字节不动。
  * 台账（``data_scripts/_overlay/*.tsv``）只能由 ``data_overlay.py`` 写；本脚本通过
    子进程调 ``--promote`` 登记，不直接拼台账文件。
  * 旧库来源未核：许可口径一律 ``LICENSE-PENDING``，仅 app 内使用，不进开源包。

典故主表扩容（W387）列映射（主表物理 5 列：词 0 / 拼音 1 / 释义 2 / source 3 /
confidence 4；旁表 4 列：term / src / mean / use）：
  * term  → 列 0 词条；
  * 旁表无读音字段 → 列 1 拼音留空串，不造拼音；
  * mean  → 列 2 释义；use 非「无」/非空时并入释义末尾（「　用例：…」），
    主表无独立用例列，不新增列，例句事实不丢弃；
  * src   → 列 3 出处，剥外层书名号《》、保留内部 · 与并列书名；空出处记「待考」；
  * confidence 列 4 定档：出处带篇名（含 ·）high；仅著录书名 medium；
    无出处 / 待考 low（出处缺位不得占中高档）。

用法（仓库根）：
  python3 data_scripts/import-legacy-luowen.py --check   # 只比对不写盘
  python3 data_scripts/import-legacy-luowen.py --apply   # 落盘 + 台账登记 + 回填
  python3 data_scripts/import-legacy-luowen.py --merge-allusion  # 幂等追加典故缺行
  python3 data_scripts/import-legacy-luowen.py --merge-check      # 只校验扩容后口径
  python3 data_scripts/import-legacy-luowen.py --merge-from-wenzongji
  # 文总集引文候选幂等并入；复用上方同一套 5 列映射与 high/medium/low 定档。
  幂等：连续跑两次，所有产物 sha256 一致（manifest 时间戳除外）。
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
import shutil
import sqlite3
import subprocess
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
# 旧项目散件目录；可用环境变量 LEGACY_LEGADO 覆盖。备份 zip 与散件同一份内容（已对 sha256）。
LEGACY = os.environ.get(
    "LEGACY_LEGADO",
    os.path.join(REPO_ROOT, "..", "Luowen", "app", "src", "main", "assets"),
)
OVERLAY_SCRIPT = os.path.join(REPO_ROOT, "data_scripts", "data_overlay.py")
MANIFEST_SCRIPT = os.path.join(REPO_ROOT, "data_scripts", "data-manifest.py")

SNAPSHOT_TAG = "legacy-luowen-20261119"
SNAPSHOT_NOTE = ("宿主旧项目 2026-11-19 快照（backup/落文-旧项目-归档-20261124.zip）；"
                 "电子文本来源待核，仅 app 内使用，不进开源包")
LICENSE_PENDING = "LICENSE-PENDING（旧项目快照，来源未核，仅 app 内，不进开源包）"

# 六部典籍：旧库散件相对路径 / 新仓落点 / 书名 / 作者（传统题名归属）/ 朝代 / 体量档。
# 体量档：小 <100KB；中 100KB–1MB；大 1–3MB；巨 ≥3MB。
BOOK_SPECS = [
    dict(src="books/cn_tangshi.txt", dst="books/全唐诗.txt", title="全唐诗",
         author="唐代诗人群体", dynasty="唐"),
    dict(src="books/cn_songci.txt", dst="books/全宋词.txt", title="全宋词",
         author="宋代词人群体", dynasty="宋"),
    dict(src="books/guoyu.txt", dst="books/国语.txt", title="国语",
         author="左丘明（传）", dynasty="先秦"),
    dict(src="books/huainanzi.txt", dst="books/淮南子.txt", title="淮南子",
         author="刘安（撰）", dynasty="西汉"),
    dict(src="books/liezi.txt", dst="books/列子.txt", title="列子",
         author="列御寇（传）", dynasty="先秦"),
    dict(src="books/zhanguoce.txt", dst="books/战国策.txt", title="战国策",
         author="刘向（集录）", dynasty="西汉"),
]

NEW_DICT_FILES = {
    "dict/allusion_full.tsv", "dict/allusion_delta.tsv",
    "dict/char_dict_cn.tsv", "dict/char_dict_cn_short.tsv",
    "dict/char_dict_gap.tsv",
}
NEW_ENTITY_FILES = {"entity/shijing_notes.tsv"}

# 典故主表扩容（W387）：2026-12-02 对账基线 30140 行；旁表净新增 755 条，
# 已由 allu.db 表 a 逐条回源命中且与主表零重复。常量只用于扩容后口径断言。
MAIN_ALLUSION_REL = "allusion.txt"
DELTA_ALLUSION_REL = "dict/allusion_delta.tsv"
MAIN_ALLUSION_COLS = 5
BASELINE_MAIN_ROWS = 30140
DELTA_NEW_ROWS = 755
EXPECTED_MERGED_ROWS = BASELINE_MAIN_ROWS + DELTA_NEW_ROWS
ALLUSION_CONFIDENCE = ("high", "medium", "low")

# 文总集语料典故扩容（2026-12-02 单）：从 75 部新入库总集的「《书名》曰/云/稱」式
# 引文抽候选词条，复用上方 W387 同一套列映射与定档逻辑，不另写字段映射。
WENZONGJI_MANIFEST = os.path.join(
    REPO_ROOT, "data_scripts", "_cache", "wenzongji-import-20261202.json")
PERSON_NAMES_REL = "person.txt"
ANCIENT_PLACES_REL = "map/ancient/ancient_places.tsv"
# 引文动词后接的引号原句（与 analyze-wenzongji 剖面同一正则口径）。
import re as _re
RE_QUOTE = _re.compile(r"《([^》]{1,12})》(?:曰|云|言|谓|称|记|传)")
RE_QSEG = _re.compile(r"[「『“‘]([^」』”’]{1,40})[」』”’]")
# 词条内出现这些标点视为多句/多短语，不收（单短语才入典故表）。
RE_INNER_PUNCT = _re.compile(r"[，、；：？！?]")
# 出典书名属注疏/解题泛称者，不算独立出典，定档 medium（仅原句可据）。
META_CITED_TITLES = {
    "注", "疏", "笺", "正义", "索隐", "别录", "案", "志", "钞", "纂",
    "略", "类聚", "鉴", "衡", "林", "苑", "英华", "粹", "海", "纪",
    "音", "例", "物", "文", "说", "义", "篇", "赋", "记", "传", "录",
    "考", "辨", "解", "诂", "训", "故", "注疏", "笺注",
}


# ---------- 基础工具 ----------

def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def file_stats(path: str) -> dict:
    with open(path, "rb") as f:
        data = f.read()
    text = data.decode("utf-8")
    lines = [ln for ln in text.splitlines() if ln.strip()]
    chars = sum(1 for c in text if not c.isspace())
    return {
        "bytes": len(data),
        "chars": chars,
        "lines": len(lines),
        "sha256": sha256_bytes(data),
        "first": lines[0] if lines else "",
        "last": lines[-1] if lines else "",
    }


def tier_of(size: int) -> str:
    if size < 100 * 1024:
        return "小"
    if size < 1024 * 1024:
        return "中"
    if size < 3 * 1024 * 1024:
        return "大"
    return "巨"


def read_tsv_rows(path: str):
    rows = []
    with open(path, encoding="utf-8") as f:
        for line in f:
            line = line.rstrip("\n")
            if not line.strip():
                continue
            rows.append(line.split("\t"))
    return rows


def write_tsv(path: str, header: list[str], rows: list[list[str]]) -> None:
    # 表头按仓内实体表约定以 `#` 起头：清单行数只计数据行，不把表头算进去。
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write("# " + "\t".join(header) + "\n")
        for row in rows:
            f.write("\t".join(str(c) for c in row) + "\n")


# ---------- 对账读取（只读） ----------

def load_current_allusion() -> dict[str, list[str]]:
    out = {}
    path = os.path.join(ASSETS, "allusion.txt")
    for parts in read_tsv_rows(path):
        if len(parts) >= 5:
            out[parts[0].strip()] = parts
    return out


def load_current_char_dict() -> dict[str, list[str]]:
    out = {}
    path = os.path.join(ASSETS, "char_dict.txt")
    for parts in read_tsv_rows(path):
        if len(parts) >= 6:
            out[parts[0].strip()] = parts
    return out


def old_allusion() -> dict[str, tuple[str, str, str]]:
    con = sqlite3.connect(os.path.join(LEGACY, "allu.db"))
    out = {}
    for t, src, mean, use in con.execute("SELECT t,src,mean,use FROM a ORDER BY rowid"):
        out[t.strip()] = (src or "", mean or "", use or "")
    con.close()
    return out


def old_dict_hz() -> dict[str, tuple[str, str]]:
    con = sqlite3.connect(os.path.join(LEGACY, "dict.db"))
    out = {}
    for ch, py, mean in con.execute("SELECT ch,py,mean FROM hz ORDER BY rowid"):
        out[ch.strip()] = (py or "", mean or "")
    con.close()
    return out


def old_dict_hz2() -> dict[str, str]:
    con = sqlite3.connect(os.path.join(LEGACY, "dict.db"))
    out = {}
    for ch, mean in con.execute("SELECT ch,mean FROM hz2 ORDER BY rowid"):
        out[ch.strip()] = mean or ""
    con.close()
    return out


def table_exists(db_path: str, name: str) -> bool:
    con = sqlite3.connect(db_path)
    hit = con.execute(
        "SELECT 1 FROM sqlite_master WHERE type='table' AND name=?", (name,)
    ).fetchone()
    con.close()
    return hit is not None


def cjk_count(s: str) -> int:
    return sum(1 for c in s if "一" <= c <= "鿿")


def gloss_is_cjk(s: str) -> bool:
    """释义是否含中文详释；剥掉旧库前缀标记「（词）」再判，防标记字误命中。"""
    import re
    return cjk_count(re.sub(r"^[（(]词[)）]", "", s or "")) > 0


# ---------- 产物生成 ----------

def export_allusion(apply: bool) -> dict:
    old = old_allusion()
    cur = load_current_allusion()
    new_terms = sorted(set(old) - set(cur))
    overlap = set(old) & set(cur)
    fuller = sum(1 for k in overlap if len(old[k][1]) > len(cur[k][2]) + 2)
    # 重复项里现表出处缺失/待考、旧库有出处的候选（台账回填范围）。
    def norm(s: str) -> str:
        return (s or "").strip().strip("《》").strip()
    backfill = [(k, norm(old[k][0])) for k in overlap
                if cur[k][3].strip() in ("", "待考") and norm(old[k][0])]

    full_rows = [[t, *v] for t, v in old.items()]
    delta_rows = [[t, *old[t]] for t in new_terms]

    if apply:
        write_tsv(os.path.join(ASSETS, "dict", "allusion_full.tsv"),
                  ["term", "src", "mean", "use"], full_rows)
        write_tsv(os.path.join(ASSETS, "dict", "allusion_delta.tsv"),
                  ["term", "src", "mean", "use"], delta_rows)
    return {
        "old_rows": len(old), "current_rows": len(cur),
        "new": len(new_terms), "dup": len(overlap),
        "old_mean_fuller": fuller, "source_backfill": len(backfill),
        "backfill_pairs": backfill,
    }


def export_char_dict(apply: bool) -> dict:
    hz = old_dict_hz()
    hz2 = old_dict_hz2()
    cur = load_current_char_dict()

    hz_rows = [[ch, *v] for ch, v in hz.items()]
    hz2_rows = [[ch, py] for ch, py in hz2.items()]

    old_only = sorted(set(hz) - set(cur))
    cur_only = sorted(set(cur) - set(hz))
    both = set(hz) & set(cur)
    old_cn_cur_en = [k for k in both if gloss_is_cjk(hz[k][1]) and cjk_count(cur[k][4]) == 0]

    gap_rows = []
    for ch in sorted(hz):
        mean = hz[ch][1]
        gap_rows.append([ch, "1", "1" if ch in cur else "0",
                         hashlib.sha256(mean.encode("utf-8")).hexdigest()])
    for ch in cur_only:
        gap_rows.append([ch, "0", "1", ""])

    if apply:
        write_tsv(os.path.join(ASSETS, "dict", "char_dict_cn.tsv"),
                  ["ch", "py", "mean"], hz_rows)
        write_tsv(os.path.join(ASSETS, "dict", "char_dict_cn_short.tsv"),
                  ["ch", "py"], hz2_rows)
        write_tsv(os.path.join(ASSETS, "dict", "char_dict_gap.tsv"),
                  ["ch", "in_old", "in_current", "old_mean_sha"], gap_rows)
    return {
        "hz_rows": len(hz), "hz2_rows": len(hz2), "current_rows": len(cur),
        "old_only": len(old_only), "current_only": len(cur_only),
        "old_cn_cur_en": len(old_cn_cur_en),
        "old_cn_cur_en_keys": old_cn_cur_en,
    }


def export_shijing(apply: bool) -> int:
    path = os.path.join(LEGACY, "shijing_notes.json")
    with open(path, encoding="utf-8") as f:
        data = json.load(f)
    rows = []
    for poem, terms in data.items():
        for term, g in terms.items():
            if isinstance(g, list) and g and isinstance(g[0], list):
                # 多注：[source, gloss]
                for pair in g:
                    rows.append([poem, term, pair[1], pair[0]])
            else:
                # 单注：[gloss, source]
                rows.append([poem, term, g[0], g[1]])
    if apply:
        write_tsv(os.path.join(ASSETS, "entity", "shijing_notes.tsv"),
                  ["poem", "term", "gloss", "source"], rows)
    return len(rows)


def export_char_mean(apply: bool) -> str:
    """旧库 char_mean 表（字→书证：哪本书第几章）。两库都查；缺表不造空文件。"""
    targets = [os.path.join(LEGACY, "dict.db"), os.path.join(LEGACY, "allu.db")]
    found = None
    for db in targets:
        if table_exists(db, "char_mean"):
            found = db
            break
    if not found:
        return "absent"
    con = sqlite3.connect(found)
    rows = con.execute("SELECT ch,book,chap,keep,src FROM char_mean ORDER BY rowid").fetchall()
    con.close()
    if apply:
        write_tsv(os.path.join(ASSETS, "dict", "char_mean.tsv"),
                  ["ch", "book", "chap", "keep", "src"], [list(r) for r in rows])
    return "present:%d" % len(rows)


# ---------- 台账登记（只经 data_overlay.py） ----------

def overlay_promote(domain: str, key: str, field: str, value: str) -> None:
    subprocess.run(
        [sys.executable, OVERLAY_SCRIPT, "--promote", domain, key, field, value,
         "--source", SNAPSHOT_TAG],
        check=True, capture_output=True, text=True,
    )


def overlay_repair_and_check() -> str:
    subprocess.run(
        [sys.executable, OVERLAY_SCRIPT, "--repair",
         "--domain", "dict", "--domain", "allusion"],
        check=True, capture_output=True, text=True,
    )
    proc = subprocess.run(
        [sys.executable, OVERLAY_SCRIPT, "--check"],
        check=True, capture_output=True, text=True,
    )
    return proc.stdout.strip()


def promote_from_reconciliation(allusion_stat: dict, dict_stat: dict) -> list[str]:
    """按对账结果登记台账；主表回填走 --repair。旧库无置信字段，c4 不造值。"""
    promoted = []
    # 典故出处：现表出处缺失/待考而旧库有出处者，补 c3。
    for term, src in allusion_stat["backfill_pairs"]:
        overlay_promote("allusion", term, "c3", src)
        promoted.append("allusion/%s/c3" % term)
    # 字典中文详释：干净命中（旧库含中文详释、现表仅英文/空）才补 c4；实测为 0。
    for ch in dict_stat.get("old_cn_cur_en_keys", []):
        overlay_promote("dict", ch, "c4", old_dict_hz()[ch][1])
        promoted.append("dict/%s/c4" % ch)
    return promoted


# ---------- 书目登记 ----------

CATALOG_HEADER = ["file", "bytes", "chars", "lines", "sha256", "title",
                  "author", "底本(版本)", "许可", "来源", "status"]


def update_catalog(apply: bool) -> None:
    catalog = os.path.join(ASSETS, "books", "_catalog.tsv")
    existing = read_tsv_rows(catalog)
    header, body = existing[0], existing[1:]
    spec_bases = {os.path.basename(s["dst"]) for s in BOOK_SPECS}
    # 清掉早先误写的 books/ 前缀行与同名旧行，保证幂等不残留重复。
    body = [r for r in body if r and os.path.basename(r[0]) not in spec_bases]
    by_file = {r[0]: r for r in body if r}
    for spec in BOOK_SPECS:
        dst = os.path.join(ASSETS, spec["dst"])
        st = file_stats(dst)
        base = os.path.basename(spec["dst"])
        row = [base, str(st["bytes"]), str(st["chars"]), str(st["lines"]),
               st["sha256"], spec["title"], spec["author"],
               "%s · 旧项目快照" % spec["dynasty"], LICENSE_PENDING,
               "宿主旧项目 2026-11-19 快照；电子文本来源待核", "待核"]
        by_file[base] = row
    if not apply:
        return
    with open(catalog, "w", encoding="utf-8", newline="\n") as f:
        f.write("\t".join(header) + "\n")
        for row in by_file.values():
            f.write("\t".join(row) + "\n")


def update_language(apply: bool) -> None:
    lang = os.path.join(ASSETS, "books", "_language.tsv")
    existing = read_tsv_rows(lang)
    header, body = existing[0], existing[1:]
    spec_bases = {os.path.basename(s["dst"]) for s in BOOK_SPECS}
    body = [r for r in body if r and os.path.basename(r[0]) not in spec_bases]
    have = {r[0] for r in body if r}
    new_rows = []
    for spec in BOOK_SPECS:
        base = os.path.basename(spec["dst"])
        if base in have:
            continue
        dst = os.path.join(ASSETS, spec["dst"])
        text = open(dst, encoding="utf-8").read()
        cjk = cjk_count(text)
        ratio = round(cjk / max(1, sum(1 for c in text if not c.isspace())), 3)
        new_rows.append([base, "cn", str(ratio),
                         "正文前2万字 CJK 占比 ≥0.05 判中文正文"])
    if not apply or not new_rows:
        return
    with open(lang, "w", encoding="utf-8", newline="\n") as f:
        f.write("\t".join(header) + "\n")
        for r in body:
            f.write("\t".join(r) + "\n")
        for r in new_rows:
            f.write("\t".join(r) + "\n")


def update_sources_md(apply: bool) -> None:
    md = os.path.join(ASSETS, "books", "SOURCES.md")
    marker = "## 四、旧项目快照迁入（来源待核，仅 app 内，不进开源包）"
    text = open(md, encoding="utf-8").read()
    if marker in text:
        return
    lines = ["", marker, "",
             "> 电子文本来源待核，宿主旧项目 2026-11-19 快照，仅 app 内使用，不进开源包。", ""]
    for spec in BOOK_SPECS:
        lines.append("- %s — %s — %s — %s — 待核" % (
            spec["title"], spec["author"], spec["dynasty"], LICENSE_PENDING))
    if not apply:
        return
    with open(md, "a", encoding="utf-8", newline="\n") as f:
        f.write("\n" + "\n".join(lines) + "\n")


# ---------- manifest ----------

def refresh_manifest() -> None:
    subprocess.run([sys.executable, MANIFEST_SCRIPT, "--update"],
                   check=True, capture_output=True, text=True)
    manifest_path = os.path.join(ASSETS, "data_manifest.json")
    with open(manifest_path, encoding="utf-8") as f:
        manifest = json.load(f)
    new_paths = {spec["dst"] for spec in BOOK_SPECS} | NEW_DICT_FILES | NEW_ENTITY_FILES
    for entry in manifest["entries"]:
        if entry["path"] in new_paths:
            entry["generator"] = "import-legacy-luowen.py"
            entry["source_snapshot"] = SNAPSHOT_NOTE
    with open(manifest_path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=2)
        f.write("\n")


# ---------- 典故主表幂等扩容（W387） ----------

def read_allusion_main() -> tuple[bytes, list[list[str]], set[str]]:
    """只读主表：返回原始字节、逐行字段、词条集合；既有行不做任何改写。"""
    path = os.path.join(ASSETS, MAIN_ALLUSION_REL)
    data = open(path, "rb").read()
    rows: list[list[str]] = []
    terms: set[str] = set()
    for line in data.decode("utf-8").splitlines():
        if not line.strip():
            continue
        parts = line.split("\t")
        rows.append(parts)
        if parts:
            terms.add(parts[0].strip())
    return data, rows, terms


def load_delta_allusion() -> list[list[str]]:
    """读旁表 4 列（term / src / mean / use）；# 表头跳过。"""
    path = os.path.join(ASSETS, DELTA_ALLUSION_REL)
    out: list[list[str]] = []
    with open(path, encoding="utf-8") as f:
        for line in f:
            line = line.rstrip("\n")
            if not line.strip() or line.startswith("#"):
                continue
            out.append(line.split("\t"))
    return out


def normalize_allusion_source(raw: str) -> str:
    """出处归一：剥外层书名号《》，保留内部 · 与并列书名；不补造篇目。"""
    src = (raw or "").strip()
    if src.startswith("《") and src.endswith("》"):
        src = src[1:-1].strip()
    return src


def allusion_confidence(src: str) -> str:
    """定档沿用契约补列第一批规则：带篇名 high；仅书名 medium；无据 low。"""
    if not src:
        return "low"
    if "·" in src:
        return "high"
    return "medium"


def compose_allusion_row(term: str, src: str, mean: str, use: str) -> list[str]:
    """旁表一行 → 主表 5 列；缺列留空串，不新增列（映射见模块 docstring）。"""
    src_norm = normalize_allusion_source(src)
    conf = allusion_confidence(src_norm)
    if not src_norm:
        src_norm = "待考"
    gloss = (mean or "").strip()
    use_norm = (use or "").strip()
    if use_norm and use_norm != "无":
        gloss = "%s　用例：%s" % (gloss, use_norm)
    return [term.strip(), "", gloss, src_norm, conf]


def patch_manifest_allusion() -> None:
    """窄口径刷新清单：只更新 allusion.txt 这一条的 rows / bytes / sha256，
    其余条目逐字节不动；清单汇总块不由本脚本重算。"""
    manifest_path = os.path.join(ASSETS, "data_manifest.json")
    with open(manifest_path, encoding="utf-8") as f:
        manifest = json.load(f)
    entry = next((e for e in manifest["entries"] if e["path"] == MAIN_ALLUSION_REL), None)
    if entry is None:
        return
    st = file_stats(os.path.join(ASSETS, MAIN_ALLUSION_REL))
    entry["rows"] = st["lines"]
    entry["bytes"] = st["bytes"]
    entry["sha256"] = st["sha256"]
    with open(manifest_path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=2)
        f.write("\n")


def _generic_allusion_problems() -> list[str]:
    """通用口径体检：重复 / 列数 / 置信档 / 出处降档 / 台账漂移；不含历史行数断言。"""
    _data, rows, terms = read_allusion_main()
    problems: list[str] = []
    n = len(rows)
    if len(terms) != n:
        problems.append("存在重复词条：%d 行 / %d 词" % (n, len(terms)))
    bad_cols = [(i + 1, len(r)) for i, r in enumerate(rows) if len(r) != MAIN_ALLUSION_COLS]
    if bad_cols:
        problems.append("非 5 列行：%d 行 %s" % (len(bad_cols), bad_cols[:5]))
    bad_conf = [(i + 1, r[4]) for i, r in enumerate(rows)
                if len(r) == MAIN_ALLUSION_COLS and r[4] not in ALLUSION_CONFIDENCE]
    if bad_conf:
        problems.append("非法置信档：%d 行 %s" % (len(bad_conf), bad_conf[:5]))
    downgrade = [(i + 1, r[0], r[4]) for i, r in enumerate(rows)
                 if len(r) == MAIN_ALLUSION_COLS
                 and (not r[3].strip() or r[3].strip() == "待考") and r[4] != "low"]
    if downgrade:
        problems.append("无出处条目未降档：%d 行 %s" % (len(downgrade), downgrade[:5]))

    overlay = subprocess.run(
        [sys.executable, OVERLAY_SCRIPT, "--check", "--domain", "allusion"],
        capture_output=True, text=True,
    )
    print("  " + overlay.stdout.replace("\n", "\n  ").strip())
    if overlay.returncode != 0:
        problems.append("典故域台账漂移非 0")
    return problems


def check_allusion() -> int:
    """W387 旁表并入后口径校验：含历史基线/旁表行数断言（仅老流程使用）。"""
    _data, rows, _terms = read_allusion_main()
    problems = _generic_allusion_problems()
    n = len(rows)
    print("ALLUSION-MERGE-CHECK: 主表 %d 行（基线 %d + 旁表 %d）"
          % (n, BASELINE_MAIN_ROWS, DELTA_NEW_ROWS))
    if n != EXPECTED_MERGED_ROWS:
        problems.append("总行数不符：%d ≠ %d" % (n, EXPECTED_MERGED_ROWS))

    if problems:
        for p in problems:
            print("  ✗ " + p)
        print("ALLUSION-MERGE-CHECK: FAIL")
        return 1
    print("ALLUSION-MERGE-CHECK: OK（无重复 / 5 列齐 / 出处降档合规 / 台账漂移 0）")
    return 0


def merge_allusion(apply: bool) -> int:
    """幂等追加旁表缺行；apply=False 只预演将追加条数，不写盘。"""
    _data, rows, terms = read_allusion_main()
    delta = load_delta_allusion()
    pending = [r for r in delta if r[0].strip() not in terms]
    composed = [compose_allusion_row(*(r + ["", "", "", ""])[:4]) for r in pending]
    print("MERGE-ALLUSION: 旁表 %d 条 / 主表现有 %d 条 / 待追加 %d 条"
          % (len(delta), len(rows), len(composed)))

    if apply and composed:
        path = os.path.join(ASSETS, MAIN_ALLUSION_REL)
        out = _data
        if not out.endswith(b"\n"):
            out += b"\n"
        out += ("\n".join("\t".join(r) for r in composed)).encode("utf-8") + b"\n"
        with open(path, "wb") as f:
            f.write(out)
        print("MERGE-ALLUSION: 追加 %d 行；既有 %d 行字节未动" % (len(composed), len(rows)))
        patch_manifest_allusion()
    elif not composed:
        print("MERGE-ALLUSION: 无需追加（幂等重跑，主表字节不变）")

    if not apply:
        print("MERGE-ALLUSION: 预演未写盘")
        return 0
    return check_allusion()


# ---------- 文总集语料典故扩容（--merge-from-wenzongji） ----------

def load_person_names() -> set[str]:
    """人名精确撞名表：person.txt 首列本名 + 次列「、」分隔的字/号别名。"""
    names: set[str] = set()
    path = os.path.join(ASSETS, PERSON_NAMES_REL)
    if not os.path.exists(path):
        return names
    with open(path, encoding="utf-8", errors="replace") as f:
        for line in f:
            p = line.rstrip("\n").split("\t")
            if not p:
                continue
            if p[0].strip():
                names.add(p[0].strip())
            if len(p) > 1 and p[1].strip():
                for alias in p[1].split("、"):
                    if alias.strip():
                        names.add(alias.strip())
    return names


def load_place_names() -> set[str]:
    """地名精确撞名表：ancient_places.tsv 的 place 列（第 5 列）。"""
    names: set[str] = set()
    path = os.path.join(ASSETS, ANCIENT_PLACES_REL)
    if not os.path.exists(path):
        return names
    with open(path, encoding="utf-8", errors="replace") as f:
        for line in f:
            if line.startswith("#"):
                continue
            p = line.rstrip("\n").split("\t")
            if len(p) > 4 and p[4].strip():
                names.add(p[4].strip())
    return names


def _clean_wenzongji_term(seg: str) -> tuple[str | None, str | None]:
    """引号原句 → 候选词条；返回 (词条, None) 或 (None, 剔除原因)。规则见模块 docstring。"""
    term = seg.strip().strip("。！？；，、 ").strip()
    if not term:
        return None, "空短语"
    if "《" in term or "》" in term:  # 内嵌书名，非短语
        return None, "内嵌书名"
    if RE_INNER_PUNCT.search(term):  # 多句/多短语
        return None, "句内标点"
    if any("\ue000" <= ch <= "\uf8ff" for ch in term):  # 私用区乱码
        return None, "私用乱码"
    if any(ch in "□�◇◆○●" for ch in term):  # 底本缺字占位符
        return None, "含缺字占位"
    if len(term) > 8:
        return None, "词条超长"
    if len(term) < 3:
        return None, "词条过短"
    if sum(1 for ch in term if "一" <= ch <= "鿿") < 2:  # 汉字不足
        return None, "汉字不足"
    return term, None


def extract_wenzongji_candidates() -> tuple[dict[str, dict], dict[str, int], int]:
    """扫 75 部文总集引文行，产出候选词条；返回 (候选, 剔除计数, 回源失败数)。

    候选不写主表，只在本函数内完成：新词 / 长度 / 人名 / 地名 四道剔除；
    释义取引文原行上下文（逐字子串，≤120 字），source 记出典书名 + book:line 锚点。
    """
    with open(WENZONGJI_MANIFEST, encoding="utf-8") as f:
        manifest = json.load(f)
    persons = load_person_names()
    places = load_place_names()
    _data, _rows, main_terms = read_allusion_main()

    candidates: dict[str, dict] = {}
    reject: dict[str, int] = {}
    source_fail = 0

    def bump(reason: str) -> None:
        reject[reason] = reject.get(reason, 0) + 1

    for entry in manifest["entries"]:
        fname = entry["file"]
        path = os.path.join(ASSETS, "books", fname)
        if not os.path.exists(path):
            source_fail += 1  # 锚点回不到底本，计回源失败
            continue
        with open(path, encoding="utf-8", errors="replace") as f:
            lines = f.read().splitlines()
        for lineno, raw in enumerate(lines, start=1):
            line = raw.strip()
            if not line:
                continue
            for m in RE_QUOTE.finditer(line):
                cited = m.group(1).strip()
                qm = RE_QSEG.search(line[m.end():])
                if not qm:
                    bump("无引号原句")
                    continue
                term, why = _clean_wenzongji_term(qm.group(1))
                if term is None:
                    bump(why or "长度或字符越界")
                    continue
                if term in main_terms:
                    bump("主表已有")
                    continue
                if term in persons:
                    bump("纯人名")
                    continue
                if term in places:
                    bump("纯地名")
                    continue
                if term in candidates:
                    bump("候选内部重复")
                    continue
                anchor = "%s:%d" % (fname, lineno)
                if cited in META_CITED_TITLES:
                    # 注疏/解题泛称，无独立出典：source 只留锚点，定档 medium。
                    src = anchor
                else:
                    src = "%s · %s" % (cited, anchor)
                # 释义为原行上下文逐字子串；剥掉行内制表符/换行，避免拆列。
                gloss = line[:120].replace("\t", " ").replace("\n", " ").strip()
                candidates[term] = {
                    "term": term, "src": src, "mean": gloss, "use": "",
                }
    return candidates, reject, source_fail


def merge_from_wenzongji(apply: bool) -> int:
    """幂等追加文总集候选；apply=False 只预演计数，不写盘。"""
    candidates, reject, source_fail = extract_wenzongji_candidates()
    _data, rows, terms = read_allusion_main()
    pending = [c for c in candidates.values() if c["term"] not in terms]
    composed = [compose_allusion_row(c["term"], c["src"], c["mean"], c["use"])
                for c in pending]
    high = sum(1 for r in composed if r[4] == "high")
    medium = sum(1 for r in composed if r[4] == "medium")
    print("MERGE-WENZONGJI: 候选 %d 条 / 主表现有 %d 条 / 待追加 %d 条"
          % (len(candidates), len(rows), len(composed)))
    print("MERGE-WENZONGJI: 追加档 high %d / medium %d；回源失败 %d"
          % (high, medium, source_fail))
    for reason, n in sorted(reject.items()):
        print("  剔除 · %s: %d" % (reason, n))

    if apply and composed:
        path = os.path.join(ASSETS, MAIN_ALLUSION_REL)
        out = _data
        if not out.endswith(b"\n"):
            out += b"\n"
        out += ("\n".join("\t".join(r) for r in composed)).encode("utf-8") + b"\n"
        with open(path, "wb") as f:
            f.write(out)
        print("MERGE-WENZONGJI: 追加 %d 行；既有 %d 行字节未动"
              % (len(composed), len(rows)))
        patch_manifest_allusion()
    elif not composed:
        print("MERGE-WENZONGJI: 无需追加（幂等重跑，主表字节不变）")

    if not apply:
        print("MERGE-WENZONGJI: 预演未写盘")
        return 0
    problems = _generic_allusion_problems()
    if problems:
        for p in problems:
            print("  ✗ " + p)
        print("MERGE-WENZONGJI: FAIL")
        return 1
    print("MERGE-WENZONGJI: OK（无重复 / 5 列齐 / 出处降档合规 / 台账漂移 0）")
    return 0


# ---------- 主流程 ----------

def cmd_check() -> int:
    problems = []
    print("== 旧库源文件存在性 ==")
    for spec in BOOK_SPECS:
        src = os.path.join(LEGACY, spec["src"])
        ok = os.path.exists(src)
        print("  %-28s %s" % (spec["src"], "OK" if ok else "缺失"))
        if not ok:
            problems.append("源缺失：%s" % spec["src"])
    for db in ("allu.db", "dict.db", "shijing_notes.json"):
        ok = os.path.exists(os.path.join(LEGACY, db))
        print("  %-28s %s" % (db, "OK" if ok else "缺失"))
        if not ok:
            problems.append("源缺失：%s" % db)

    print("\n== 典籍落盘对账（目标已存在则比对字节/行数/首末行） ==")
    for spec in BOOK_SPECS:
        src = os.path.join(LEGACY, spec["src"])
        dst = os.path.join(ASSETS, spec["dst"])
        if not os.path.exists(src):
            continue
        s = file_stats(src)
        if os.path.exists(dst):
            d = file_stats(dst)
            same = (s["bytes"] == d["bytes"] and s["lines"] == d["lines"]
                    and s["sha256"] == d["sha256"]
                    and s["first"] == d["first"] and s["last"] == d["last"])
            print("  %s: 已存在，%s（源 %d 行 / %d 字节 / sha %s…）"
                  % (spec["title"], "一致" if same else "漂移",
                     s["lines"], s["bytes"], s["sha256"][:12]))
            if not same:
                problems.append("落盘漂移：%s" % spec["title"])
        else:
            print("  %s: 待迁入（%d 行 / %d 字节 / sha %s…，档 %s）"
                  % (spec["title"], s["lines"], s["bytes"], s["sha256"][:12],
                     tier_of(s["bytes"])))

    a = export_allusion(apply=False)
    d = export_char_dict(apply=False)
    n_shijing = export_shijing(apply=False)
    cm = export_char_mean(apply=False)

    print("\n== 典故对账 ==")
    print("  旧库 %d / 现表 %d；新增 %d / 重复 %d / 重复项旧释义更全 %d；出处待补 %d"
          % (a["old_rows"], a["current_rows"], a["new"], a["dup"],
             a["old_mean_fuller"], a["source_backfill"]))
    print("\n== 字典对账 ==")
    print("  hz %d / hz2 %d / 现表 %d；旧有现无 %d / 现有旧无 %d / 旧中现英 %d"
          % (d["hz_rows"], d["hz2_rows"], d["current_rows"],
             d["old_only"], d["current_only"], d["old_cn_cur_en"]))
    print("\n== 诗经名物注 ==")
    print("  叶子注条 %d" % n_shijing)
    print("\n== char_mean 表 ==")
    print("  %s" % ("库内无 char_mean，仅代码里有声明" if cm == "absent" else cm))

    if problems:
        print("\nCHECK: FAIL（%d）" % len(problems))
        for p in problems:
            print("  ✗ " + p)
        return 1
    print("\nCHECK: OK（只比对未写盘）")
    return 0


def cmd_apply() -> int:
    print("-- 1/6 复制六部典籍（二进制逐字落盘） --")
    for spec in BOOK_SPECS:
        src = os.path.join(LEGACY, spec["src"])
        dst = os.path.join(ASSETS, spec["dst"])
        shutil.copyfile(src, dst)
        s, d = file_stats(src), file_stats(dst)
        assert s == d, "落盘校验失败：%s" % spec["title"]
        print("  %s ← %s（%d 行 / %d 字节）" % (spec["dst"], spec["src"],
                                              d["lines"], d["bytes"]))

    print("-- 2/6 导出典故库 --")
    a = export_allusion(apply=True)
    print("  full %d / delta %d" % (a["old_rows"], a["new"]))

    print("-- 3/6 导出字典中文详释 --")
    d = export_char_dict(apply=True)
    print("  hz %d / hz2 %d / gap %d" % (d["hz_rows"], d["hz2_rows"],
                                        d["old_only"] + d["current_only"]))

    print("-- 4/6 导出诗经名物注 --")
    n = export_shijing(apply=True)
    print("  shijing_notes %d 条" % n)

    print("-- 5/6 char_mean 核查 --")
    cm = export_char_mean(apply=True)
    print("  %s" % cm)

    print("-- 6/6 台账登记（经 data_overlay.py）--")
    promote_from_reconciliation(a, d)
    overlay_log = overlay_repair_and_check()
    print("  " + overlay_log.replace("\n", "\n  "))

    print("-- 书目登记与 manifest 刷新 --")
    update_catalog(apply=True)
    update_language(apply=True)
    update_sources_md(apply=True)
    refresh_manifest()
    print("APPLY: OK")
    return 0


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--check", action="store_true", help="只比对不写盘")
    ap.add_argument("--apply", action="store_true", help="落盘并登记")
    ap.add_argument("--merge-allusion", action="store_true",
                    help="幂等把旁表缺行追加进典故主表")
    ap.add_argument("--merge-check", action="store_true",
                    help="只校验典故主表扩容后口径，不写盘")
    ap.add_argument("--merge-from-wenzongji", action="store_true",
                    help="从文总集引文抽候选，幂等追加进典故主表")
    args = ap.parse_args()
    if args.merge_from_wenzongji:
        return merge_from_wenzongji(apply=True)
    if args.merge_allusion:
        return merge_allusion(apply=True)
    if args.merge_check:
        return check_allusion()
    if args.check:
        return cmd_check()
    if args.apply:
        return cmd_apply()
    ap.print_help()
    return 0


if __name__ == "__main__":
    sys.exit(main())
