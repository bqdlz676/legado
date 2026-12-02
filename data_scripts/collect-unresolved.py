#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""未解条目单向汇总脚本（数据获取铁律机器底座，第二节）。

职责：
- 扫描 ``app/src/main/assets/`` 下各包既有 ``*_unresolved.tsv``，按域映射并合并进
  ``app/src/main/assets/_unresolved/<域>.tsv``（统一 11 列 schema，见目录 README.md）；
- 同一 id 重复出现只保留一条，``triedSources`` 按源名合并去重；
- 缺三要素（triedSources / nextSources / retryPolicy）的行标 ``status=INCOMPLETE``，
  并在 ``note`` 写明缺哪样；
- ``--check`` 只比对磁盘台账与源文件推导结果，不写任何文件。

单向汇总约束（铁律）：
- 只读取各包自己的未解源表，**禁止删除或改写**源文件（它们是各包自己的证据）；
- ``dict.tsv`` 归 R4 在飞流水线所有（``fill-dict-gloss3.py`` 写），本脚本只读不写，
  避免与回填进程抢文件；
- 幂等：同一输入多次汇总产出一致，台账行内不写时间戳。

纯标准库；不联网；不编译。

用法（仓库根）：
  python3 data_scripts/collect-unresolved.py            # 汇总写回 _unresolved/
  python3 data_scripts/collect-unresolved.py --check  # 只比对，漂移即 exit 1
  python3 data_scripts/collect-unresolved.py --domain people
"""
from __future__ import annotations

import argparse
import os
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
UNRESOLVED_DIR = os.path.join(ASSETS_DIR, "_unresolved")

DOMAINS = ["dict", "people", "place", "water", "campaign", "entity",
           "allusion", "astro", "books", "marx"]

COLUMNS = ["id", "domain", "subject", "missingFields", "triedSources",
           "nextSources", "retryPolicy", "attempts", "lastAttemptUtc",
           "status", "note"]

# dict.tsv 由 R4 在飞流水线（fill-dict-gloss3.py）独占写，本脚本不回写。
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

# 源文件（相对 assets）→ 域 + 适配器名；顺序即归属优先级，未命中者进 unmapped 报告。
SOURCE_RULES = [
    ("people/person_l1_unresolved.tsv", "people", "person_l1"),
    ("people/person_events_unresolved.tsv", "people", "person_events"),
    ("map/modern/coord_unresolved.tsv", "place", "coord"),
    ("map/modern/modern_unresolved.tsv", "place", "modern_unit"),
    ("entity/trees_unresolved.tsv", "entity", "trees"),
    ("astro/asterism_members_unresolved.tsv", "astro", "astro_mem"),
    ("topics/cpc/long_march_unresolved.tsv", "campaign", "long_march"),
    ("topics/cpc/events_unresolved.tsv", "campaign", "cpc_events"),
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


def ad_marx(rel: str, cols: list[str], lineno: int) -> dict | None:
    if len(cols) < 3:
        return None
    tried = f"{clean(cols[3])}|-|recorded" if len(cols) > 3 else "local-derived|-|流水线登记"
    return _row("marx", f"marx-{cols[0]}-{cols[1]}", cols[1], cols[2],
                tried, ";".join(DEFAULT_NEXT["marx"]), DEFAULT_POLICY, "")


ADAPTERS = {
    "person_l1": ad_person_l1,
    "person_events": ad_person_events,
    "coord": ad_coord,
    "modern_unit": ad_modern_unit,
    "trees": ad_trees,
    "astro_mem": ad_astro_mem,
    "long_march": ad_long_march,
    "cpc_events": ad_cpc_events,
    "marx": ad_marx,
}


def read_source_rows(path: str) -> list[list[str]]:
    rows: list[list[str]] = []
    with open(path, encoding="utf-8", errors="ignore") as f:
        for raw in f:
            line = raw.rstrip("\n")
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            rows.append(line.split("\t"))
    return rows


def collect_from_sources(domain_filter: str | None):
    """从各包源表推导出统一台账行；返回 registry {domain: {id: row}} 与 unmapped 清单。"""
    registry: dict[str, dict[str, dict]] = {d: {} for d in DOMAINS}
    unmapped: list[str] = []
    for base_dir, _dirs, names in os.walk(ASSETS_DIR):
        for name in sorted(names):
            if not name.endswith("_unresolved.tsv"):
                continue
            full = os.path.join(base_dir, name)
            rel = os.path.relpath(full, ASSETS_DIR)
            if rel.startswith("_unresolved" + os.sep):
                continue  # 本目录台账本身不是源表
            domain = next((d for suf, d, _a in SOURCE_RULES if rel.endswith(suf)), "")
            adapter = next((ADAPTERS[a] for suf, _d, a in SOURCE_RULES if rel.endswith(suf)), None)
            if not domain:
                for prefix, dom in PREFIX_DOMAIN:
                    if rel.startswith(prefix):
                        domain, adapter = dom, None
                        break
            if not domain:
                unmapped.append(rel)
                continue
            if domain_filter and domain != domain_filter:
                continue
            for lineno, cols in enumerate(read_source_rows(full), start=1):
                row = adapter(rel, cols, lineno) if adapter else None
                if row is None:
                    continue
                registry[domain].setdefault(row["id"], row)
    return registry, unmapped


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


def load_existing_registry() -> dict[str, dict[str, dict]]:
    """读磁盘既有台账（统一 schema）；dict.tsv 为 R4 自有格式，仅占位不解析回写。"""
    registry: dict[str, dict[str, dict]] = {d: {} for d in DOMAINS}
    for dom in DOMAINS:
        path = os.path.join(UNRESOLVED_DIR, dom + ".tsv")
        if not os.path.exists(path):
            continue
        with open(path, encoding="utf-8", errors="ignore") as f:
            for raw in f:
                line = raw.rstrip("\n")
                if not line.strip() or line.lstrip().startswith("#"):
                    continue
                cols = line.split("\t")
                if len(cols) < len(COLUMNS) or cols[0] == "id":
                    continue
                row = dict(zip(COLUMNS, cols))
                registry[dom][row["id"]] = row
    return registry


def merge_rows(old: dict | None, new: dict) -> tuple[dict, str]:
    """合并新旧行：旧行保留已探测状态/轮次；新行补空字段；triedSources 按源名并集。

    返回 (合并后行, 动作)：动作 `added` / `merged`。
    """
    if old is None:
        return new, "added"
    merged = dict(old)
    for col in COLUMNS:
        if not merged.get(col) and new.get(col):
            merged[col] = new[col]
    old_tried = {n: (n, u, r) for n, u, r in parse_triples(old.get("triedSources", ""))}
    for n, u, r in parse_triples(new.get("triedSources", "")):
        old_tried.setdefault(n, (n, u, r))
    merged["triedSources"] = fmt_triples(list(old_tried.values()))
    # 旧行已有判定状态时不被新推导覆盖；attempts / lastAttemptUtc 保留。
    return merged, "merged"


def mark_incomplete(row: dict) -> None:
    """缺三要素即标 INCOMPLETE，并在 note 写明缺哪样。"""
    missing = [name for name, col in
               (("triedSources", "triedSources"), ("nextSources", "nextSources"),
                ("retryPolicy", "retryPolicy")) if not row.get(col)]
    if missing:
        row["status"] = "INCOMPLETE"
        row["note"] = (row.get("note", "") + "；缺要素：" + "、".join(missing)).strip("；")


def write_registry(registry: dict[str, dict[str, dict]]) -> None:
    os.makedirs(UNRESOLVED_DIR, exist_ok=True)
    for dom, rows in registry.items():
        if dom in READONLY_DOMAINS:
            continue  # R4 独占写，跳过
        path = os.path.join(UNRESOLVED_DIR, dom + ".tsv")
        tmp = path + ".tmp"
        with open(tmp, "w", encoding="utf-8") as f:
            f.write(f"# {dom} 域未解台账（collect-unresolved.py 汇总生成；统一 schema 见 README.md）\n")
            f.write("\t".join(COLUMNS) + "\n")
            for id_ in sorted(rows):
                row = rows[id_]
                f.write("\t".join(clean(row.get(c, "")) for c in COLUMNS) + "\n")
        os.replace(tmp, path)


def render_registry(registry: dict[str, dict[str, dict]]) -> dict[str, dict[str, dict]]:
    """补 INCOMPLETE 标记后的最终台账。"""
    for dom in registry:
        for row in registry[dom].values():
            mark_incomplete(row)
    return registry


def cmd_check(domain_filter: str | None) -> int:
    derived, unmapped = collect_from_sources(domain_filter)
    collect_legacy_allusion(derived)
    render_registry(derived)
    existing = load_existing_registry()

    problems: list[str] = []
    total = 0
    # 重试脚本自管的运行态列不参与汇总比对：重试回写状态/轮次/时间，并在
    # tried↔next 之间搬动候选源，均属合法漂移；汇总只核对登记身份与静态口径。
    RUNTIME_COLS = {"status", "attempts", "lastAttemptUtc",
                    "triedSources", "nextSources"}
    for dom in DOMAINS:
        if domain_filter and dom != domain_filter:
            continue
        old, new = existing[dom], derived[dom]
        total += len(new)
        for id_, row in new.items():
            if id_ not in old:
                problems.append(f"{dom}/{id_}: 源文件有登记，磁盘台账缺行")
            else:
                for col in COLUMNS:
                    if col in RUNTIME_COLS:
                        continue
                    if clean(old[id_].get(col, "")) != clean(row.get(col, "")):
                        problems.append(f"{dom}/{id_}: 字段 {col} 漂移")
        for id_ in old:
            if id_ not in new:
                problems.append(f"{dom}/{id_}: 磁盘台账有行，源文件已无（待销账）")

    for rel in unmapped:
        problems.append(f"未归域未解源表：{rel}")

    for p in problems[:20]:
        print("  ✗ " + p)
    if problems:
        print(f"COLLECT-UNRESOLVED: MISMATCH（域 {len(DOMAINS)} / 条目 {total} / 漂移 {len(problems)}）")
        return 1
    print(f"COLLECT-UNRESOLVED: OK（域 {len(DOMAINS)} / 条目 {total} / 漂移 0）")
    return 0


def cmd_update(domain_filter: str | None) -> int:
    derived, unmapped = collect_from_sources(domain_filter)
    legacy_added = collect_legacy_allusion(derived)
    existing = load_existing_registry()

    stats = {"added": 0, "merged": 0}
    merged_registry: dict[str, dict[str, dict]] = {d: {} for d in DOMAINS}
    for dom in DOMAINS:
        if domain_filter and dom != domain_filter:
            continue
        for id_, new in derived[dom].items():
            row, action = merge_rows(existing[dom].get(id_), new)
            stats[action] += 1
            merged_registry[dom][id_] = row
    render_registry(merged_registry)
    write_registry(merged_registry)

    total = sum(len(v) for v in merged_registry.values())
    per_domain = {d: len(merged_registry[d]) for d in DOMAINS}
    for dom, n in per_domain.items():
        print(f"  · {dom}: {n}")
    if unmapped:
        print("  ! 未归域源表：" + ", ".join(unmapped))
    print(f"COLLECT-UNRESOLVED: DONE（域 {len(DOMAINS)} / 条目 {total} / "
          f"新增 {stats['added']} / 合并 {stats['merged']} / 遗留典故登记 {legacy_added}）")
    return 0


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="未解条目单向汇总（铁律底座）")
    parser.add_argument("--check", action="store_true", help="只比对不写")
    parser.add_argument("--domain", default=None, help="只处理指定域")
    args = parser.parse_args(argv)
    if args.check:
        return cmd_check(args.domain)
    return cmd_update(args.domain)


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
