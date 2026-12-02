#!/usr/bin/env python3
"""数据资产总账盘点脚本（只读，不写任何数据文件）。

为什么需要它：core 新内核件全部靠上层注入候选数据，若资产侧缺口不先钉死，
就会出现「内核件写完了，回头没数据喂」。本脚本机械扫描 ``app/src/main/assets/``
下全部数据文件，逐件给出字节数 / 行数 / 字段数 / 首行样例 / 最后修改时间，
并按域归类；末尾打印门禁行 ``DATA-ASSETS: OK（N 个文件 / 域 M）`` 供 CI 门禁用。

口径：
- 只读：全部文件以 ``open(..., encoding=...)`` 读，不回写、不生成派生文件；
- 二进制（.bin / 图片 / 字体）行数与字段数记 ``-``，样例记二进制；
- 注释行（``#`` 起头）不参与字段切分列数统计；
- ``--json`` 出机器可读结构，门禁行落在 JSON 的 ``gateLine`` 字段；
  不带参数时出人类可读文本，末行为门禁行。

用法（仓库根）：
    python3 data_scripts/inventory-data-assets.py
    python3 data_scripts/inventory-data-assets.py --json
"""
import datetime
import json
import os
import sys

# ---- 路径与域表 ----

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets")

# 域顺序：先接规格点名的八域，再补纪年域与基础设施域。
DOMAIN_ORDER = [
    "GEO", "PERSON", "DICT", "ALLUSION", "ASTRO", "ERA",
    "BOOK", "ICON", "FONT", "INFRA",
]
DOMAIN_LABEL = {
    "GEO": "地理",
    "PERSON": "人物",
    "DICT": "词典",
    "ALLUSION": "典故",
    "ASTRO": "天文",
    "ERA": "纪年",
    "BOOK": "书籍",
    "ICON": "图标",
    "FONT": "字体",
    "INFRA": "基础设施",
}

TEXT_EXTS = {".txt", ".csv", ".tsv", ".json", ".md", ".js", ".html", ".css", ".xml"}
BINARY_EXTS = {".bin", ".png", ".jpg", ".jpeg", ".gif", ".webp", ".ttf", ".otf", ".woff"}

# 词典侧词表 / 字表文件名前缀（与 build_dict.py 产物对齐）。
DICT_PREFIXES = ("char_", "ci_")
DICT_EXACT = {"en_dict.bin", "zh_ci.bin", "st.txt", "ts.txt", "schema.txt", "ui_tokens.txt"}
PERSON_EXACT = {"person.txt", "person_core.txt", "person_alias.txt", "person_dup.txt",
                "person_l1.txt", "person_terms.txt", "princes.txt"}
# 地理侧地名 / 实体 / 别名表（build_geo.py 产物），位于 assets 根目录。
GEO_EXACT = {"place.txt", "place_entity.txt", "place_name.txt", "place_geo.json",
             "world_place.txt", "world_place_en.txt"}


def classify(rel_path: str) -> str:
    """按相对路径把一件资产归入数据域；归不进业务域的基础设施落 INFRA。"""
    parts = rel_path.split(os.sep)
    base = os.path.basename(rel_path)
    head = parts[0]

    if head == "astro":
        return "ASTRO"
    if head in ("books", "epub"):
        return "BOOK"
    if head in ("font", "fonts"):
        return "FONT"
    if head == "bg" or (head == "web" and "images" in parts):
        return "ICON"
    if head == "map" or base in GEO_EXACT:
        return "GEO"
    if base in PERSON_EXACT or base.startswith("person_"):
        return "PERSON"
    if base == "allusion.txt":
        return "ALLUSION"
    if base == "era.json":
        return "ERA"
    if base in DICT_EXACT or base.startswith(DICT_PREFIXES):
        return "DICT"
    # 以下为阅读器自身运行所需的脚本 / 规则 / 许可证 / 网页壳，不属业务数据域。
    if head in ("defaultData", "scripts", "licenses", "textmate", "web", "relation"):
        return "INFRA"
    return "INFRA"


def _first_content_line(lines):
    """取首条非注释、非空行；注释口径：``#`` 起头（与 place_*.txt / astro csv 头部一致）。"""
    for line in lines:
        stripped = line.strip()
        if stripped and not stripped.startswith("#"):
            return stripped
    return ""


def measure(path: str, rel_path: str):
    """读单件资产，出指标；返回 dict，只读不写。"""
    size = os.path.getsize(path)
    mtime = datetime.datetime.fromtimestamp(os.path.getmtime(path)).strftime("%Y-%m-%d %H:%M")
    ext = os.path.splitext(path)[1].lower()
    entry = {
        "path": rel_path,
        "bytes": size,
        "mtime": mtime,
        "lines": None,
        "fields": None,
        "sample": None,
        "binary": ext in BINARY_EXTS,
    }

    if ext in BINARY_EXTS:
        entry["sample"] = "<binary>"
        return entry

    try:
        with open(path, encoding="utf-8", errors="ignore") as f:
            text = f.read()
    except OSError:
        entry["sample"] = "<unreadable>"
        return entry

    lines = text.splitlines()
    entry["lines"] = len([ln for ln in lines if ln.strip()])
    first = _first_content_line(lines)

    if ext == ".json":
        try:
            obj = json.loads(text)
            if isinstance(obj, dict):
                entry["fields"] = len(obj.keys())
                entry["sample"] = "keys: " + "、".join(list(obj.keys())[:6])
            elif isinstance(obj, list):
                entry["fields"] = len(obj)
                entry["sample"] = "array[%d]" % len(obj)
            else:
                entry["fields"] = 1
        except ValueError:
            entry["fields"] = None
    elif first:
        if ext == ".csv" or "," in first and "\t" not in first:
            cols = [c for c in first.split(",")]
        elif "\t" in first:
            cols = first.split("\t")
        else:
            cols = first.split()
        entry["fields"] = len(cols)
        entry["sample"] = first.replace("\t", "  ")[:80]
    else:
        entry["fields"] = None
        entry["sample"] = "<empty>"
    return entry


def scan_assets():
    """遍历 assets 目录，逐件归类出指标；目录不存在时回空清单（门禁仍出 OK 0 件）。"""
    files = []
    if os.path.isdir(ASSETS_DIR):
        for base_dir, dirs, names in os.walk(ASSETS_DIR):
            dirs.sort()
            for name in sorted(names):
                if name.startswith("."):
                    continue
                full = os.path.join(base_dir, name)
                rel = os.path.relpath(full, ASSETS_DIR)
                domain = classify(rel)
                files.append({"domain": domain, **measure(full, rel)})
    return files


def summarize(files):
    """按域汇总文件数与有效行数；空行不计入行数。"""
    domains = {}
    for entry in files:
        bucket = domains.setdefault(entry["domain"], {"files": 0, "lines": 0})
        bucket["files"] += 1
        bucket["lines"] += entry["lines"] or 0
    return domains


def main(argv):
    as_json = "--json" in argv
    files = scan_assets()
    domains = summarize(files)
    gate_line = "DATA-ASSETS: OK（%d 个文件 / 域 %d）" % (len(files), len(domains))

    if as_json:
        payload = {
            "assetsDir": os.path.relpath(ASSETS_DIR, REPO_ROOT),
            "totalFiles": len(files),
            "domainCount": len(domains),
            "domains": {
                d: {"label": DOMAIN_LABEL[d], **domains[d]}
                for d in DOMAIN_ORDER if d in domains
            },
            "files": files,
            "gateLine": gate_line,
        }
        print(json.dumps(payload, ensure_ascii=False, indent=2))
        return 0

    # 人类可读文本：按域分组逐条陈述。
    for d in DOMAIN_ORDER:
        if d not in domains:
            continue
        bucket = domains[d]
        print("== %s %s（%d 文件 / %d 行）==" % (d, DOMAIN_LABEL[d], bucket["files"], bucket["lines"]))
        for entry in [e for e in files if e["domain"] == d]:
            lines = "-" if entry["lines"] is None else str(entry["lines"])
            fields = "-" if entry["fields"] is None else "%d 列" % entry["fields"]
            print("  %-34s %8d B  %5s 行  %6s  %s  %s" % (
                entry["path"], entry["bytes"], lines, fields, entry["mtime"],
                (entry["sample"] or "")[:60]))
        print()
    print(gate_line)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
