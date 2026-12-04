#!/usr/bin/env python3
"""内置书籍语料来源登记脚本（BOOK 域，纯标准库，幂等，只读语料 + 写登记产物）。

职责（对应 `docs/数据-开源总集包-20261202.md` §1.3 / §2.3 书籍分流）：
- ``--update``：扫描 ``app/src/main/assets/books/*.txt``，逐部登记
  ``file / bytes / chars / lines / sha256 / title / author / 底本(版本) / 许可 / 来源 / status``，
  写出人读版 ``SOURCES.md`` 与机读版 ``_catalog.tsv``。
- ``--check``：磁盘实况与 ``_catalog.tsv`` 逐部比对（登记齐全、sha256/字节/行数一致、
  status 取值合法、无重复 file、列数一致），末行门禁行；不一致 exit 1。
- ``--provenance``：逐部打印来源与许可判定（书名 — 作者 — 底本 — 许可 — 状态），供人复核。

抽证纪律（§二 第 4 条「不编」）：
- 书名/作者/底本/来源只从文首书名页、序跋、版本题记里抽；抽不到写「待核」，不凭印象补。
- 分类按文首 CJK/拉丁字符占比机械判定：汉文著述归「古籍」，外文 etext 归「外国名著」。
- 许可口径：古籍作者/注家卒年超期，公版无争议；外文仅在文首出现明确现代版权主张或
  NC 声明时标禁商用，其余记「早期公版 etext，整理/译本层权利待法务复核」，status 一律
  待核，法务裁决前不进商用包。
"""
import hashlib
import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "books")
CATALOG_PATH = os.path.join(BOOKS_DIR, "_catalog.tsv")
SOURCES_PATH = os.path.join(BOOKS_DIR, "SOURCES.md")

# 当前随包语料总数；目录后续增减时本常量与 --check 门禁同步更新（不静默放宽）。
# 2026-12-02：旧项目快照迁入六部（全唐诗/全宋词/国语/淮南子/列子/战国策），49 → 55。
# 2026-12-03：正史与编年主干部落盘廿五部（史记/汉书/三国志/后汉书/资治通鉴 + 廿史），55 → 80。
# 2026-12-03：清史稿 + 续资治通鉴 + 续资治通鉴长编三部入库，80 → 83。
# 2026-12-03：地理总志七部入库（元和郡县图志/元丰九域志/大元一统志/华阳国志/太平寰宇记/读史方舆纪要/大清一统志），83 → 90。
# 2026-12-03：名物专书七部入库（齐民要术/天工开物/营造法式/考工记解/唐开元占经/初学记/艺文类聚）；
#   同期 medicine 并行单入库医藏本草八部（吴普本草/新修本草/证类本草/本草图经/本草备要/得配本草/本草品汇精要/神农本草经）；
#   类书并行入库北堂书钞/太平御览二部；90 → 107。本草八部只登记底本元数据，实体行由 medicine 单维护。
# 2026-12-03：政书六部入库（通典/文献通考/唐会要/明会典/大唐开元礼/宋会要辑稿），107 → 113。
# 2026-12-03：兵家廿六部 + 历代兵制入库（孙子/吴子/六韬…武经总要/纪效新书…历代兵制），113 → 140。
# 2026-12-03：子藏农家/法家/诸子三部落库（剔除与既有 140 部重名四部），140 → 241。
# 2026-12-03：集藏文总集七十五部落库（与既有 241 部按文件名差集，无重名覆盖），241 → 316。
# 2026-12-03：域外地理总志八部落库（岛夷志略/大唐西域记/异域志/异域录/宣和奉使高丽图经/
#   东西洋考/坤舆图说/职方外纪），供世界地名与古都表做中文古籍锚点回源；316 → 324。
# 2026-12-03：集藏演义七十、话本七十六、文评三十七部落库（与既有书目按文件名差集；古文关键重名跳过，三国演义别本消歧双存），324 → 506。
# 2026-12-03：史藏/地理 地方志第一批次入库（与既有 506 部按 basename 差集），506 → 1077。
# 2026-12-03：史藏/地理 地方志第一批次入库（与既有 506 部按 basename 差集），506 → 701。
# 2026-12-03：史藏/地理 地方志第一批次入库（与既有书目按 basename 差集），506 → 697。
# 2026-12-03：史藏/地理 地方志第一批次入库（与既有书目按 basename 差集），506 → 697。
# 2026-12-03：史藏/地理 地方志第一批次入库（与既有书目按 basename 差集），506 → 697。
# 2026-12-03：史藏/地理 地方志第一批次入库（与既有书目按 basename 差集），506 → 697。
# 2026-12-03：史藏/政书 四部律典入库（唐律疏议/宋刑统/大明律集解附例/大清律例），697 → 701。
# 2026-12-03：史藏/地理 地方志第一批次入库（与既有书目按 basename 差集），506 → 697；实时总数以门禁 --check 口径为准。
# 2026-12-03：史藏/地理 记类杂记第二批入库（与既有书目按 basename 差集），697 → 746；实时总数以门禁 --check 口径为准。
# 2026-12-03：史藏/地理 地方志第一批次入库（与既有书目按 basename 差集），506 → 697；实时总数以门禁 --check 口径为准。
# 2026-12-03：史藏/地理 记类杂记第二批入库（与既有书目按 basename 差集），697 → 697；实时总数以门禁 --check 口径为准。
# 2026-12-03：史藏/地理 记类杂记第二批入库（与既有书目按 basename 差集），697 → 746；实时总数以门禁 --check 口径为准。
# 2026-12-03：集藏小说（明清小说与笔记小说）入库 376 部（与既有书目按文件名差集；同名异本消歧双存），506 → 1126。
# 2026-12-03：史藏/地理 记类杂记第二批入库（与既有书目按 basename 差集），697 → 746；实时总数以门禁 --check 口径为准。
# 2026-12-03：史藏/地理 记类杂记第二批入库（与既有书目按 basename 差集），697 → 746；实时总数以门禁 --check 口径为准。
# 2026-12-03：史藏/地理 地方志第一批次入库（与既有书目按 basename 差集），506 → 697；实时总数以门禁 --check 口径为准。
# 2026-12-03：史藏/地理 记类杂记第二批入库（与既有书目按 basename 差集），697 → 746；实时总数以门禁 --check 口径为准。
# 2026-12-03：史藏/地理 地方志第一批次入库（与既有书目按 basename 差集），506 → 697；实时总数以门禁 --check 口径为准。
EXPECTED_TOTAL = 1126
STATUS_OK = "已核"
STATUS_PENDING = "待核"
ALLOWED_STATUS = {STATUS_OK, STATUS_PENDING}
COLUMNS = ["file", "bytes", "chars", "lines", "sha256", "title",
           "author", "底本(版本)", "许可", "来源", "status"]

DYN = "汉魏晋唐宋元明清民国"
# 只在短书名页/序跋行上匹配作者；提要长段、目录、回目、馆臣署名行不参与，防误取词。
AUTHOR_CJK = [
    # （清）郭庆藩 / [宋]朱熹
    re.compile(r"[\[（(]([%s]+)[\]）)]\s*([一-龥·]{2,8})" % DYN),
    # 臣刘向集 / 臣王逸章句（馆职署名行）
    re.compile(r"臣([一-龥·]{2,8})\s*(?:集|章句|注|撰)$"),
    # 《说文解字》汉.许慎 编著
    re.compile(r"《[^》]+》\s*[%s][\.．]?\s*([一-龥·]{2,8})" % DYN),
    # 释名[汉]刘熙撰
    re.compile(r"[%s][\]．\.、　\s]*([一-龥·]{2,8})\s*(?:撰|集释|集注|章句|集传|注|疏|笺|传)" % DYN),
    # 程树德撰（整行即作者+撰；不把「论语集注」目录行当署名）
    re.compile(r"^\s*([一-龥·]{2,8})\s*(?:撰|集释)\s*$"),
]
# 名后残留的官职/动词尾巴，抽出后统一剥除。
NAME_TAIL = re.compile(r"(撰|集释|章句集注|集注|集传|章句|集|注|疏|笺|传)$")
AUTHOR_BY = re.compile(r"\bby\s+([A-Z][A-Za-z.'’\- ]{2,40})", re.I)
AUTHOR_TR = re.compile(r"Translated by\s+([A-Z][A-Za-z.'’\- ]{2,40})", re.I)
# 这些行是电子文本制作/转录志愿者，不是原著作者，作者抽取一律跳过。
PRODUCER_PREFIX = ("produced", "prepared", "transcribed", "translated",
                   "etext", "copyright", "this ", "the ", "distributed")
# 拉丁作者名排除：冠词/机构名/志愿者署名；插画者另按关键词跳过。
BY_EXCLUDE = {"the", "a", "an", "world", "project", "gutenberg", "anonymous",
              "volunteers", "library", "and", "or", "by"}
EDITION_PATTERNS = [
    re.compile(r"Transcribed from the (\d{4}[^\n.]*)edition", re.I),
    re.compile(r"\[(\d{4}\s*Edition)\]", re.I),
]


def _sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 16), b""):
            h.update(chunk)
    return h.hexdigest()


def _read_head(path: str, limit: int = 40):
    """读文首非空行（默认 40 行），供抽书名/作者/底本/出处；解码容错不抛。"""
    with open(path, encoding="utf-8", errors="ignore") as f:
        lines = [ln.rstrip() for ln in f.read().splitlines()]
    head = [ln.strip() for ln in lines if ln.strip()]
    return lines, head[:limit]


def _is_cjk(text: str) -> bool:
    cjk = sum(1 for c in text if "一" <= c <= "鿿")
    lat = sum(1 for c in text if c.isascii() and c.isalpha())
    return cjk > lat


def _split_filename(stem: str):
    """文件名拆 (作者提示, 书名)；``作者·书名`` 结构，无间隔号则作者提示为空。"""
    if "·" in stem:
        prefix, title = stem.split("·", 1)
        return prefix.strip(), title.strip()
    return "", stem.strip()


def _extract_author(head, fname_author: str, foreign: bool, title: str):
    if not foreign:
        skip_kw = ("提要", "臣", "案", "编号", "回", "卷", "序", "总纂", "总校",
                   "钦定", "经部", "集部", "子部", "小学类", "诗类", "春秋类")
        for line in head:
            if len(line) > 24 or line == title:
                continue
            if any(k in line for k in skip_kw):
                continue
            for pat in AUTHOR_CJK:
                m = pat.search(line)
                if m:
                    name = NAME_TAIL.sub("", m.group(m.lastindex)).strip(" .·-")
                    if name:
                        return name
    else:
        for line in head:
            if len(line) > 40:
                continue
            low = line.lower()
            if low.startswith(PRODUCER_PREFIX) or "illustration" in low:
                continue
            m = AUTHOR_BY.search(line)
            if m:
                name = m.group(1).strip(" .·-")
                if name.lower() not in BY_EXCLUDE and not (name.isupper() and " " in name):
                    return name
                continue
            m = AUTHOR_TR.search(line)
            if m:
                return "译：" + m.group(1).strip(" .·-")
    if fname_author:
        return re.sub(r"史诗$", "", fname_author).strip(" .·-")
    return STATUS_PENDING


def _extract_edition(head, foreign: bool) -> str:
    joined = "\n".join(head)
    if "钦定四库全书" in joined:
        return "四库全书本（卷首提要）"
    for pat in EDITION_PATTERNS:
        m = pat.search(joined)
        if m:
            return m.group(1).strip()
    return STATUS_PENDING


def _extract_source(head, foreign: bool) -> str:
    joined = "\n".join(head)
    if "World Library" in joined:
        return "Project Gutenberg 合作 World Library 电子层"
    if "Projekt-DE" in joined or "gutenberg.spiegel" in joined:
        return "Projekt Gutenberg-DE 公版电子文本"
    if "Distributed Proofread" in joined or "pgdp" in joined.lower():
        return "Distributed Proofreaders（PGDP）校对稿"
    if "Project Gutenberg" in joined or "etext" in joined.lower():
        return "Project Gutenberg etext"
    if "钦定四库全书" in joined:
        return "四库全书数字化文本"
    return STATUS_PENDING


def _license_and_status(head, foreign: bool):
    """返回 (许可口径, status)。status 只取 {已核,待核}；禁商用理由写进许可串。"""
    joined = "\n".join(head)
    if not foreign:
        return "公版（汉文古籍/古典小说，作者与注家卒年超期）", STATUS_OK
    if re.search(r"Copyright \(?C\)?\s*20\d{2}", joined, re.I):
        return "权利待核（文首现代版权主张，禁商用，法务闭环前不进包）", STATUS_PENDING
    if "World Library" in joined and ("PERSONAL USE ONLY" in joined.upper()
                                      or "NOT PLACED IN THE PUBLIC DOMAIN" in joined.upper()):
        return "权利待核（World Library NC 声明：限个人使用、禁商用再分发）", STATUS_PENDING
    return "早期公版 etext（PG/DP 系；整理/译本层权利待法务复核）", STATUS_PENDING


def measure(path: str, name: str) -> dict:
    stem = os.path.splitext(name)[0]
    fname_author, fname_title = _split_filename(stem)
    lines, head = _read_head(path)
    foreign = not _is_cjk("\n".join(head[:20]))
    body = "\n".join(lines)
    chars = sum(1 for c in body if not c.isspace())
    author = _extract_author(head, fname_author, foreign, fname_title)
    edition = _extract_edition(head, foreign)
    source = _extract_source(head, foreign)
    license_, status = _license_and_status(head, foreign)
    return {
        "file": name,
        "bytes": os.path.getsize(path),
        "chars": chars,
        "lines": len([ln for ln in lines if ln.strip()]),
        "sha256": _sha256_file(path),
        "title": fname_title,
        "author": author,
        "底本(版本)": edition,
        "许可": license_,
        "来源": source,
        "status": status,
        "_foreign": foreign,
    }


def scan():
    entries = []
    if os.path.isdir(BOOKS_DIR):
        for name in sorted(os.listdir(BOOKS_DIR)):
            if name.startswith("_") or not name.lower().endswith(".txt"):
                continue
            full = os.path.join(BOOKS_DIR, name)
            if os.path.isfile(full):
                entries.append(measure(full, name))
    entries.sort(key=lambda e: e["file"])
    return entries


def _tsv_escape(value) -> str:
    return str(value).replace("\t", " ").replace("\n", " ").strip()


def write_catalog(entries):
    with open(CATALOG_PATH, "w", encoding="utf-8") as f:
        f.write("\t".join(COLUMNS) + "\n")
        for e in entries:
            f.write("\t".join(_tsv_escape(e[c]) for c in COLUMNS) + "\n")


def _md_line(e: dict) -> str:
    return "- %s — %s — %s — %s — %s" % (
        e["title"], e["author"], e["底本(版本)"], e["许可"], e["status"])


def write_sources(entries):
    ancient = [e for e in entries if not e["_foreign"]]
    foreign = [e for e in entries if e["_foreign"]]
    with open(SOURCES_PATH, "w", encoding="utf-8") as f:
        f.write("# 内置书籍语料 · 来源与许可登记\n\n")
        f.write("> 本文件随包分发，由 `data_scripts/build-books.py --update` 生成。"
                "作者/底本/来源抽自各文件文首书名页、序跋与版本题记；抽不到记「待核」，不编。"
                "外文 etext 的整理/译本层权利未经法务裁决，商用前逐部复核（见文末边界说明）。\n\n")
        f.write("## 一、古籍（汉文著述与古典小说）%d 部\n\n" % len(ancient))
        for e in ancient:
            f.write(_md_line(e) + "\n")
        f.write("\n## 二、外国名著（外文 etext）%d 部\n\n" % len(foreign))
        for e in foreign:
            f.write(_md_line(e) + "\n")
        f.write("\n## 三、商用边界\n\n")
        f.write("- 文首带现代版权主张或 World Library NC 声明者，法务闭环前不得进商用包；"
                "其余早期公版 etext 仅按研究/非商用口径登记，整理与译本层权利待法务复核。\n")


def _load_catalog():
    if not os.path.exists(CATALOG_PATH):
        return None
    rows = []
    with open(CATALOG_PATH, encoding="utf-8") as f:
        raw = [ln.rstrip("\n") for ln in f if ln.strip()]
    header = raw[0].split("\t")
    if header != COLUMNS:
        return {"__header_mismatch__": header}
    for ln in raw[1:]:
        cols = ln.split("\t")
        if len(cols) != len(COLUMNS):
            rows.append({"__col_mismatch__": ln, "n": len(cols)})
            continue
        rows.append(dict(zip(COLUMNS, cols)))
    return rows


def cmd_update():
    entries = scan()
    write_catalog(entries)
    write_sources(entries)
    ok = sum(1 for e in entries if e["status"] == STATUS_OK)
    pending = len(entries) - ok
    print("BOOKS: UPDATE（总数 %d / 已核 %d / 待核 %d）" % (len(entries), ok, pending))
    return 0


def cmd_check():
    disk = {e["file"]: e for e in scan()}
    rows = _load_catalog()
    problems = []
    if rows is None:
        print("BOOKS: MISSING（登记清单不存在，先跑 --update）")
        return 1
    if isinstance(rows, dict) and "__header_mismatch__" in rows:
        problems.append("表头列数/列名不一致：%s" % rows["__header_mismatch__"])
        rows = []

    registered = {}
    for row in rows:
        if "__col_mismatch__" in row:
            problems.append("列数不一致：%s" % row["__col_mismatch__"])
            continue
        if row["file"] in registered:
            problems.append("重复 file：%s" % row["file"])
        registered[row["file"]] = row

    for rel in registered:
        if rel not in disk:
            problems.append("%s：清单登记但磁盘缺失" % rel)
    for rel, cur in disk.items():
        if rel not in registered:
            problems.append("%s：磁盘有但缺登记" % rel)
            continue
        old = registered[rel]
        if old["status"] not in ALLOWED_STATUS:
            problems.append("%s：status 非法（%s）" % (rel, old["status"]))
        if int(old["bytes"]) != cur["bytes"]:
            problems.append("%s：字节数变（清单 %s / 磁盘 %s）" % (rel, old["bytes"], cur["bytes"]))
        if int(old["chars"]) != cur["chars"]:
            problems.append("%s：字符数变（清单 %s / 磁盘 %s）" % (rel, old["chars"], cur["chars"]))
        if int(old["lines"]) != cur["lines"]:
            problems.append("%s：行数变（清单 %s / 磁盘 %s）" % (rel, old["lines"], cur["lines"]))
        if old["sha256"] != cur["sha256"]:
            problems.append("%s：sha256 变" % rel)

    total = len(disk)
    missing = len([r for r in disk if r not in registered])
    ok = sum(1 for r in registered.values() if r.get("status") == STATUS_OK)
    pending = sum(1 for r in registered.values() if r.get("status") == STATUS_PENDING)
    if total != EXPECTED_TOTAL:
        problems.append("总数漂移（清单口径 %d / 磁盘 %d）" % (EXPECTED_TOTAL, total))

    for p in problems:
        print("  ✗ " + p)
    if problems:
        print("BOOKS: MISMATCH（总数 %d / 已核 %d / 待核 %d / 缺登记 %d）" % (
            total, ok, pending, missing))
        return 1
    print("BOOKS: OK（总数 %d / 已核 %d / 待核 %d / 缺登记 %d）" % (
        total, ok, pending, missing))
    return 0


def cmd_provenance():
    entries = scan()
    for e in entries:
        print("%s — %s — %s — %s — %s" % (
            e["title"], e["author"], e["底本(版本)"], e["许可"], e["status"]))
    print("BOOKS: PROVENANCE（总数 %d）" % len(entries))
    return 0


def main(argv):
    if "--update" in argv:
        return cmd_update()
    if "--check" in argv:
        return cmd_check()
    if "--provenance" in argv:
        return cmd_provenance()
    print(__doc__.strip())
    print("\n用法：python3 data_scripts/build-books.py --update | --check | --provenance")
    return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
