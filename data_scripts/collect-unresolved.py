#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""未解条目单向汇总（W321 / D-16 脚本层底座，只出统一视图）。

职责：
- 扫描 ``app/src/main/assets/`` 下各包既有 ``*_unresolved.tsv``（原始证据源表），
  并读取 ``_unresolved/`` 下各域台账 tsv，合成统一 11 列视图（schema 见
  ``_unresolved/README.md``）；
- **默认（含 ``--dry-run``）只打印摘要，不写任何文件**；
- ``--apply`` 显式落盘，且只允许写 ``_unresolved/_summary.tsv`` 这一个新文件；
  既有域 tsv 一律只读：不回写、不删除、不截断（四条 map 数据单并行在飞，
  重写整表会抹掉它们刚追加的未解行）。

边界兜底（铁律：禁崩溃、禁空白、禁静默跳过）：
- 源表为空 / 列数不足 / 表头注释 → 宽松解析，跳过无效行并计入 skipped 告警；
- 归不到已知域的源表 → 进 unmapped 清单明确告警，不强行归域；
- dict.tsv 为 R4 在飞流水线自有五列格式，只读不解析回写。

纯标准库；不联网；不编译；不做 git 写操作。

用法（仓库根）：
  python3 data_scripts/collect-unresolved.py                # 默认干跑，只打印摘要
  python3 data_scripts/collect-unresolved.py --dry-run     # 显式干跑（同上）
  python3 data_scripts/collect-unresolved.py --apply       # 仅写 _summary.tsv
  python3 data_scripts/collect-unresolved.py --domain people
"""
from __future__ import annotations

import argparse
import os
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
UNRESOLVED_DIR = os.path.join(ASSETS_DIR, "_unresolved")
SUMMARY_FILE = os.path.join(UNRESOLVED_DIR, "_summary.tsv")

DOMAINS = ["dict", "people", "place", "water", "campaign", "entity",
           "allusion", "astro", "books", "marx"]

COLUMNS = ["id", "domain", "subject", "missingFields", "triedSources",
           "nextSources", "retryPolicy", "attempts", "lastAttemptUtc",
           "status", "note"]

# dict.tsv 由 R4 在飞流水线（fill-dict-gloss3.py）独占写，本脚本只读不回写。
READONLY_DOMAINS = {"dict"}

# 各域候选源默认值：源名|URL|结果；URL 无则填 -。
DEFAULT_NEXT = {
    "people": ["wikidata-entity|https://www.wikidata.org/|pending",
               "dbpedia-lookup|http://dbpedia.org/|pending"],
    "place": ["geonames|https://www.geonames.org/|pending",
              "gns-mirror|https://geonames.nga.mil/|pending"],
    "water": ["water-public-geo|https://www.openstreetmap.org/|pending"],
    "campaign": ["wikisource-zh|https://zh.wikisource.org/|pending",
                 "public-yearbook|https://people.com.cn/|pending"],
    "entity": ["erya-derived|-|pending",
               "kangxi-recheck|https://www.kangxizidian.com/|pending"],
    "allusion": ["allusion-index|-|pending"],
    "astro": ["tycho-local|-|pending",
              "schlyter-catalog|https://www.ian.org/|pending"],
    "books": ["book-source-recheck|-|pending"],
    "marx": ["dbpedia-marx|http://dbpedia.org/resource/Karl_Marx|pending",
             "wikisource-marx|https://zh.wikisource.org/|pending"],
    "dict": [],
}
DEFAULT_POLICY = "weekly: 周更 CI 自动重试；连续三轮仍缺转人工核源"

# 源文件（相对 assets）→ 域 + 适配器名；顺序即归属优先级，未命中者进 unmapped。
SOURCE_RULES = [
    ("people/person_l1_unresolved.tsv", "people", "person_l1"),
    ("people/person_events_unresolved.tsv", "people", "person_events"),
    ("people/person_alias_unresolved.tsv", "people", "person_alias"),
    ("map/modern/coord_unresolved.tsv", "place", "coord"),
    ("map/modern/modern_unresolved.tsv", "place", "modern_unit"),
    ("entity/trees_unresolved.tsv", "entity", "trees"),
    ("astro/asterism_members_unresolved.tsv", "astro", "astro_mem"),
    ("topics/cpc/long_march_unresolved.tsv", "campaign", "long_march"),
    ("topics/cpc/events_unresolved.tsv", "campaign", "cpc_events"),
    ("map/campaigns/battle_unresolved.tsv", "campaign", "battlefield"),
    ("topics/marx/marx_unresolved.tsv", "marx", "marx"),
]

# 路径前缀兜底映射：将来新增未解源表按目录归域；猜不到的不强行归域。
PREFIX_DOMAIN = [
    ("people/", "people"), ("map/modern/", "place"), ("map/historical/", "place"),
    ("map/water/", "water"), ("entity/", "entity"), ("astro/", "astro"),
    ("topics/cpc/", "campaign"), ("topics/marx/", "marx"),
]


def clean(cell: str) -> str:
    """去掉单元格内的制表符/换行，避免撑破 TSV 列。"""
    return (cell or "").replace("\t", " ").replace("\r", " ").replace("\n", " ").strip()


def parse_triples(cell: str) -> list[tuple[str, str, str]]:
    """把 `源名;源名|URL|结果` 单元格解析成三元组列表。"""
    out: list[tuple[str, str, str]] = []
    for part in (cell or "").split(";"):
        part = part.strip()
        if not part:
            continue
        if "|" in part:
            pieces = part.split("|", 2)
            name, url, result = (pieces + ["", "", ""])[:3]
        else:
            name, url, result = part, "-", "recorded"
        out.append((clean(name), clean(url) or "-", clean(result)))
    return out


def fmt_triples(triples: list[tuple[str, str, str]]) -> str:
    return ";".join(f"{n}|{u}|{r}" for n, u, r in triples)


def _row(domain: str, id_: str, subject: str, missing: str,
         tried: str, next_: str, policy: str, note: str) -> dict:
    return {
        "id": clean(id_), "domain": domain, "subject": clean(subject),
        "missingFields": clean(missing), "triedSources": clean(tried),
        "nextSources": clean(next_), "retryPolicy": clean(policy),
        "attempts": "0", "lastAttemptUtc": "", "status": "NEW",
        "note": clean(note),
    }


# ---- 各源表适配器：返回统一行 dict；解析不出有效行返回 None --------------------

def ad_person_l1(rel: str, cols: list[str], lineno: int) -> dict | None:
    if len(cols) < 3:
        return None
    return _row("people", f"people-l1-{cols[0]}", cols[1], cols[2],
                "local-derived|-|条目由 build-person-l1.py 登记",
                ";".join(DEFAULT_NEXT["people"]), DEFAULT_POLICY,
                cols[3] if len(cols) > 3 else "")


def ad_person_events(rel: str, cols: list[str], lineno: int) -> dict | None:
    if len(cols) < 3:
        return None
    return _row("people", f"people-ev-{cols[0]}#{cols[1]}",
                f"{cols[0]} 行{cols[1]}", cols[2],
                "local-derived|-|条目由 build-person-events.py 登记",
                ";".join(DEFAULT_NEXT["people"]), DEFAULT_POLICY,
                cols[3] if len(cols) > 3 else "")


def ad_person_alias(rel: str, cols: list[str], lineno: int) -> dict | None:
    # 别名未解账：别名 / 推定人物 / 为什么对不上 / 出处（含 book:line 可回源）。
    if len(cols) < 3:
        return None
    return _row("people", f"people-alias-{cols[0]}#{cols[1]}",
                f"{cols[0]} 归 {cols[1]}", cols[2],
                "local-derived|-|条目由 build-person-alias-expand.py 登记",
                ";".join(DEFAULT_NEXT["people"]), DEFAULT_POLICY,
                cols[3] if len(cols) > 3 else "")


def ad_coord(rel: str, cols: list[str], lineno: int) -> dict | None:
    if len(cols) < 5:
        return None
    policy = cols[7].strip() if len(cols) > 7 and cols[7].strip() else DEFAULT_POLICY
    if not policy.startswith(("weekly", "on-source-change", "manual")):
        policy = "weekly: " + policy
    return _row("place", f"place-coord-{cols[0]}", cols[1], cols[4],
                fmt_triples(parse_triples(cols[5] if len(cols) > 5 else "")),
                fmt_triples(parse_triples(cols[6] if len(cols) > 6 else "")),
                policy, "")


def ad_modern_unit(rel: str, cols: list[str], lineno: int) -> dict | None:
    if len(cols) < 5:
        return None
    tried = f"local-snapshot|-|{clean(cols[5])}" if len(cols) > 5 else "local-snapshot|-|快照未收录"
    return _row("place", f"place-unit-{cols[0]}", cols[1], cols[4],
                tried, ";".join(DEFAULT_NEXT["place"]), DEFAULT_POLICY, "")


def ad_trees(rel: str, cols: list[str], lineno: int) -> dict | None:
    if len(cols) < 2:
        return None
    subject = cols[4] if len(cols) > 4 and cols[4] else cols[0]
    tried = f"erya-public|-|{clean(cols[3])}" if len(cols) > 3 else "erya-public|-|公版尔雅层"
    return _row("entity", f"entity-tree-{lineno}", subject, cols[1],
                tried, ";".join(DEFAULT_NEXT["entity"]), DEFAULT_POLICY,
                cols[4] if len(cols) > 4 else "")


def ad_astro_mem(rel: str, cols: list[str], lineno: int) -> dict | None:
    if len(cols) < 4:
        return None
    tried = f"public-classic|-|{clean(cols[4])}" if len(cols) > 4 else "public-classic|-|传世星占文献"
    return _row("astro", f"astro-mem-{cols[0]}-{cols[1]}", cols[2], cols[3],
                tried, ";".join(DEFAULT_NEXT["astro"]), DEFAULT_POLICY, "")


def ad_long_march(rel: str, cols: list[str], lineno: int) -> dict | None:
    if len(cols) < 5:
        return None
    return _row("campaign", f"campaign-lm-{cols[0]}-{cols[1]}-{cols[2]}",
                cols[2], cols[4],
                "local-derived|-|条目由 build-campaigns.py 登记",
                ";".join(DEFAULT_NEXT["campaign"]), DEFAULT_POLICY,
                cols[5] if len(cols) > 5 else "")


def ad_cpc_events(rel: str, cols: list[str], lineno: int) -> dict | None:
    # 当前为纯注释表头，无数据行；保留适配器占位，将来加行即按五列登记。
    return None


def ad_battlefield(rel: str, cols: list[str], lineno: int) -> dict | None:
    # 战役域坐标未解源表：列序 id / subject / missingFields / triedSources /
    # nextSources / retryPolicy / note，与台账 campaign.tsv 对账。
    if len(cols) < 6 or cols[0] == "id":
        return None
    return _row("campaign", cols[0], cols[1], cols[2], cols[3], cols[4],
                cols[5], cols[6] if len(cols) > 6 else "")


def ad_marx(rel: str, cols: list[str], lineno: int) -> dict | None:
    if len(cols) < 3:
        return None
    tried = f"{clean(cols[3])}|-|recorded" if len(cols) > 3 else "local-derived|-|流水线登记"
    return _row("marx", f"marx-{cols[0]}-{cols[1]}", cols[1], cols[2],
                tried, ";".join(DEFAULT_NEXT["marx"]), DEFAULT_POLICY, "")


ADAPTERS = {
    "person_l1": ad_person_l1,
    "person_events": ad_person_events,
    "person_alias": ad_person_alias,
    "coord": ad_coord,
    "modern_unit": ad_modern_unit,
    "trees": ad_trees,
    "astro_mem": ad_astro_mem,
    "long_march": ad_long_march,
    "cpc_events": ad_cpc_events,
    "battlefield": ad_battlefield,
    "marx": ad_marx,
}


def read_source_rows(path: str) -> tuple[list[list[str]], int]:
    """宽松读源表：跳过空行/注释行；返回 (有效列行, 解析跳过行数)。"""
    rows: list[list[str]] = []
    skipped = 0
    with open(path, encoding="utf-8", errors="ignore") as f:
        for raw in f:
            line = raw.rstrip("\n")
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            cols = line.split("\t")
            if len(cols) < 2:
                skipped += 1  # 列数不足：告警计数，不崩溃
                continue
            rows.append(cols)
    return rows, skipped


def collect_from_sources(domain_filter: str | None):
    """从各包源表推导出统一台账行。

    返回 (registry {domain: {id: row}}, unmapped 源表清单, skipped 告警清单,
    已扫描源表数)。
    """
    registry: dict[str, dict[str, dict]] = {d: {} for d in DOMAINS}
    unmapped: list[str] = []
    skipped: list[str] = []
    scanned = 0
    for base_dir, _dirs, names in os.walk(ASSETS_DIR):
        for name in sorted(names):
            if not name.endswith("_unresolved.tsv"):
                continue
            full = os.path.join(base_dir, name)
            rel = os.path.relpath(full, ASSETS_DIR)
            if rel.startswith("_unresolved" + os.sep):
                continue  # 本目录台账本身不是源表
            scanned += 1
            domain = next((d for suf, d, _a in SOURCE_RULES if rel.endswith(suf)), "")
            adapter = next((ADAPTERS[a] for suf, _d, a in SOURCE_RULES if rel.endswith(suf)), None)
            if not domain:
                for prefix, dom in PREFIX_DOMAIN:
                    if rel.startswith(prefix):
                        domain, adapter = dom, None
                        break
            if not domain:
                unmapped.append(rel)  # 归域失败：明确告警，不强行归类
                continue
            if domain_filter and domain != domain_filter:
                continue
            rows, skipped_rows = read_source_rows(full)
            for _ in range(skipped_rows):
                skipped.append(f"{rel}: 列数不足的无效行")
            for lineno, cols in enumerate(rows, start=1):
                row = adapter(rel, cols, lineno) if adapter else None
                if row is None:
                    skipped.append(f"{rel}:{lineno} 适配器未产出有效行")
                    continue
                registry[domain].setdefault(row["id"], row)
    return registry, unmapped, skipped, scanned


def collect_legacy_allusion(registry: dict[str, dict[str, dict]]) -> int:
    """铁律前遗留：allusion.txt 里标「待考」的典故行，登记为 LEGACY-BACKLOG 跟踪。

    只读取 allusion.txt，不改写；这些条目必须进台账才算被跟踪，否则完整性闸会判裸待考。
    """
    path = os.path.join(ASSETS_DIR, "allusion.txt")
    if not os.path.exists(path):
        return 0
    added = 0
    bucket = registry["allusion"]
    with open(path, encoding="utf-8", errors="ignore") as f:
        for raw in f:
            line = raw.rstrip("\n")
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            cols = line.split("\t")
            if len(cols) < 4 or cols[3].strip() != "待考":
                continue
            id_ = f"allusion-legacy-{cols[0].strip()}"
            if id_ in bucket:
                continue
            bucket[id_] = _row(
                "allusion", id_, cols[0].strip(),
                "典故出处待补（铁律前遗留批量回填项）",
                "legacy-conflict|-|铁律前登记为低置信待考",
                ";".join(DEFAULT_NEXT["allusion"]),
                "weekly: 随典故回填流水线消化；周更核对进度",
                "由 allusion.txt 待考行登记；回填后由对应包脚本销账")
            bucket[id_]["status"] = "LEGACY-BACKLOG"
            added += 1
    return added


def discover_registry_files() -> list[tuple[str, str]]:
    """磁盘动态发现台账域 tsv（排除 ``_`` 开头的汇总/回执文件）。

    为什么动态发现：四条 map 数据单并行在飞，会在本目录追加新域 tsv；
    写死域清单会让完整性闸看不见新域（2026-12-02 terrain.tsv 实测暴露）。
    """
    out: list[tuple[str, str]] = []
    if not os.path.isdir(UNRESOLVED_DIR):
        return out
    for name in sorted(os.listdir(UNRESOLVED_DIR)):
        if not name.endswith(".tsv") or name.startswith("_"):
            continue
        out.append((name[:-4], os.path.join(UNRESOLVED_DIR, name)))
    return out


def load_existing_registry() -> dict[str, dict[str, dict]]:
    """读磁盘既有台账（统一 schema；dict 五列自有格式宽松读，仅占位）。"""
    registry: dict[str, dict[str, dict]] = {d: {} for d in DOMAINS}
    for dom, path in discover_registry_files():
        registry.setdefault(dom, {})
        with open(path, encoding="utf-8", errors="ignore") as f:
            for raw in f:
                line = raw.rstrip("\n")
                if not line.strip() or line.lstrip().startswith("#"):
                    continue
                cols = line.split("\t")
                if cols[0] in ("id", "字头"):
                    continue
                if len(cols) >= len(COLUMNS):
                    row = dict(zip(COLUMNS, cols))
                elif dom == "dict":
                    # R4 dict.tsv 五列自有格式：宽松读，仅占位不回写。
                    row = {"id": cols[0], "domain": "dict", "subject": cols[0],
                           "triedSources": cols[1] if len(cols) > 1 else "",
                           "nextSources": cols[2] if len(cols) > 2 else "",
                           "retryPolicy": cols[3] if len(cols) > 3 else "",
                           "status": "NEW", "note": cols[4] if len(cols) > 4 else ""}
                else:
                    row = {COLUMNS[i]: (cols[i] if i < len(cols) else "")
                           for i in range(len(COLUMNS))}
                registry[dom][row["id"]] = row
    return registry


def merge_view(derived: dict[str, dict[str, dict]],
               existing: dict[str, dict[str, dict]]) -> dict[str, dict[str, dict]]:
    """合成统一视图：以磁盘台账运行态为准，源表推导只补空身份字段。"""
    merged: dict[str, dict[str, dict]] = {d: {} for d in DOMAINS}
    for dom in DOMAINS:
        for id_, old in existing[dom].items():
            merged[dom][id_] = dict(old)
        for id_, new in derived[dom].items():
            if id_ in merged[dom]:
                for col in COLUMNS:
                    if not merged[dom][id_].get(col) and new.get(col):
                        merged[dom][id_][col] = new[col]
            else:
                merged[dom][id_] = dict(new)
    return merged


def print_summary(merged: dict[str, dict[str, dict]], scanned: int,
                  unmapped: list[str], skipped: list[str],
                  legacy_added: int) -> int:
    total = sum(len(v) for v in merged.values())
    per_domain = {d: len(merged[d]) for d in DOMAINS if merged[d]}
    for dom, n in sorted(per_domain.items()):
        print(f"  · {dom}: {n}")
    print(f"  · 源表扫描：{scanned} 个 *_unresolved.tsv；遗留典故登记：{legacy_added}")
    if unmapped:
        print(f"  ! 未归域源表 {len(unmapped)}：" + ", ".join(unmapped))
    if skipped:
        print(f"  ! 宽松解析告警 {len(skipped)} 行（前 10）：")
        for s in skipped[:10]:
            print("    - " + s)
    print(f"COLLECT-UNRESOLVED: DRY-RUN（域 {len(per_domain)} / 条目 {total} / "
          f"源表 {scanned} / 未归域 {len(unmapped)} / 解析告警 {len(skipped)}）")
    return total


def write_summary(merged: dict[str, dict[str, dict]]) -> int:
    """--apply 唯一允许的写动作：覆写 _summary.tsv；绝不触碰既有域 tsv。"""
    os.makedirs(UNRESOLVED_DIR, exist_ok=True)
    tmp = SUMMARY_FILE + ".tmp"
    total = 0
    with open(tmp, "w", encoding="utf-8") as f:
        f.write("# _summary.tsv — collect-unresolved.py --apply 生成的统一视图；"
                "只读各域台账与源表，不改写域 tsv。\n")
        f.write("\t".join(COLUMNS) + "\n")
        for dom in DOMAINS:
            for id_ in sorted(merged[dom]):
                row = merged[dom][id_]
                f.write("\t".join(clean(row.get(c, "")) for c in COLUMNS) + "\n")
                total += 1
    os.replace(tmp, SUMMARY_FILE)
    return total


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="未解条目单向汇总（脚本层）")
    parser.add_argument("--dry-run", action="store_true",
                        help="只打印摘要，不落盘（默认行为）")
    parser.add_argument("--apply", action="store_true",
                        help="显式落盘；只写 _unresolved/_summary.tsv")
    parser.add_argument("--domain", default=None, help="只处理指定域")
    args = parser.parse_args(argv)

    derived, unmapped, skipped, scanned = collect_from_sources(args.domain)
    legacy_added = collect_legacy_allusion(derived)
    existing = load_existing_registry()
    merged = merge_view(derived, existing)

    if args.apply:
        total = write_summary(merged)
        print(f"COLLECT-UNRESOLVED: APPLY（条目 {total}；仅写 _summary.tsv，域 tsv 未改）")
        if unmapped:
            print("  ! 未归域源表：" + ", ".join(unmapped))
        return 0

    print_summary(merged, scanned, unmapped, skipped, legacy_added)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
