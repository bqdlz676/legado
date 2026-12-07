#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""未解条目单向汇总（W321 / D-16 脚本层底座；源表 → 域级台账对账机械化）。

职责：
- 扫描 ``app/src/main/assets/`` 下各包既有 ``*_unresolved.tsv``（原始证据源表），
  并读取 ``_unresolved/`` 下各域台账 tsv，合成统一 11 列视图（schema 见
  ``_unresolved/README.md``）；
- **默认（含 ``--dry-run``）只打印摘要，不写任何文件**；
- ``--apply`` 显式落盘，且只允许写 ``_unresolved/_summary.tsv`` 这一个新文件；
- ``--sync-ledger`` 按源表重建域级台账：新 id 追加、源表已无的 id 销账（留痕到
  ``_unresolved/_retired.tsv``，不直接删）、对象名以源表为准更新；既有行的
  ``attempts`` / ``lastAttemptUtc`` / ``status`` 一律保留不动（不清零已重试记录）。
  不带本开关时既有域 tsv 只读：不回写、不删除、不截断。

边界兜底（铁律：禁崩溃、禁空白、禁静默跳过）：
- 源表为空 / 列数不足 / 表头注释 → 宽松解析，跳过无效行并计入 skipped 告警；
- 归不到已知域的源表 → 进 unmapped 清单明确告警，不强行归域；
- 源表行缺三要素（triedSources/nextSources/retryPolicy）→ 台账里补可读默认值，
  备注写明「自动补：源表未给，周更 CI 重试」，不判失败放过；
- dict.tsv 为 R4 在飞流水线自有五列格式，只读不解析回写。

纯标准库；不联网；不编译；不做 git 写操作。

用法（仓库根）：
  python3 data_scripts/collect-unresolved.py                # 默认干跑，只打印摘要
  python3 data_scripts/collect-unresolved.py --dry-run     # 显式干跑（同上）
  python3 data_scripts/collect-unresolved.py --apply       # 仅写 _summary.tsv
  python3 data_scripts/collect-unresolved.py --sync-ledger   # 对账重建域台账
  python3 data_scripts/collect-unresolved.py --domain people
"""
from __future__ import annotations

import argparse
import datetime
import hashlib
import json
import os
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
UNRESOLVED_DIR = os.path.join(ASSETS_DIR, "_unresolved")
SUMMARY_FILE = os.path.join(UNRESOLVED_DIR, "_summary.tsv")
RETIRED_FILE = os.path.join(UNRESOLVED_DIR, "_retired.tsv")
# 台账顶层登记索引：区分 flat（根目录 <域>.tsv）与 sharded（<域>/part-*.tsv 分片）。
INDEX_FILE = os.path.join(UNRESOLVED_DIR, "_index.json")

# 域清单：前十个为铁律前既有；world（域外地名层）、reading（读书札记层）为本轮新增；
# dianzhang（典籍条目立目层）、leishu（类书条目切分层）、civ（文明年表层）为收敛轮接入。
DOMAINS = ["dict", "people", "place", "water", "campaign", "entity",
           "allusion", "astro", "books", "marx", "world", "reading",
           "dianzhang", "leishu", "civ", "poetry"]

POLICY_ENUMS = {"weekly", "on-source-change", "manual"}

# 三要素自动补位口径：源表没给时写入可读默认值，备注留痕「自动补」。
# 为什么不留空：完整性闸三样缺一会判 FAIL；留空等于把缺口推给下一轮人工。
AUTO_TRIED = "auto-derived|-|自动补：源表未给已试路径，周更 CI 重试"
AUTO_NEXT = "auto-next|-|自动补：源表未给候选源，周更 CI 重试"
AUTO_POLICY = "weekly: 自动补：源表未给重试策略，周更 CI 重试"
AUTO_NOTE_MARK = "自动补：源表未给，周更 CI 重试"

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
    "world": ["geonames|https://www.geonames.org/|pending",
              "wikidata-entity|https://www.wikidata.org/|pending"],
    "reading": ["books-public-domain|-|pending",
                "note-alias-recheck|-|pending"],
    "dict": [],
    "dianzhang": ["dianzhang-index-recheck|-|pending",
                  "public-annals-recheck|-|pending"],
    "leishu": ["leishu-index-recheck|-|pending",
               "public-classic-recheck|-|pending"],
    "civ": ["chronology-public-source|-|pending",
            "scholar-dispute-crosscheck|-|pending"],
    "poetry": ["books-public-domain|-|pending",
               "poetry-anchor-recheck|-|pending"],
}
DEFAULT_POLICY = "weekly: 周更 CI 自动重试；连续三轮仍缺转人工核源"

# 源文件（相对 assets）→ 域 + 适配器名；顺序即归属优先级，未命中者进 unmapped。
SOURCE_RULES = [
    ("people/person_l1_unresolved.tsv", "people", "person_l1"),
    ("people/person_events_unresolved.tsv", "people", "person_events"),
    ("people/person_alias_unresolved.tsv", "people", "person_alias"),
    ("people/person_relation_unresolved.tsv", "people", "person_relation"),
    ("map/modern/coord_unresolved.tsv", "place", "coord"),
    ("map/modern/modern_unresolved.tsv", "place", "modern_unit"),
    ("entity/trees_unresolved.tsv", "entity", "trees"),
    ("astro/asterism_members_unresolved.tsv", "astro", "astro_mem"),
    ("topics/cpc/long_march_unresolved.tsv", "campaign", "long_march"),
    ("topics/cpc/events_unresolved.tsv", "campaign", "cpc_events"),
    ("map/campaigns/battle_unresolved.tsv", "campaign", "battlefield"),
    ("topics/marx/marx_unresolved.tsv", "marx", "marx"),
    ("map/world/world_unresolved.tsv", "world", "world_place"),
    ("map/water/water_unresolved.tsv", "water", "water_ledger"),
    ("reading/notes/notes_unresolved.tsv", "reading", "reading_note"),
    ("lexicon/dianzhang/_unresolved.tsv", "dianzhang", "dianzhang"),
    ("lexicon/leishu/_unresolved.tsv", "leishu", "leishu"),
    ("topics/civilizations/civ_unresolved.tsv", "civ", "civ"),
    ("poetry/_unresolved.tsv", "poetry", "poetry"),
]

# 路径前缀兜底映射：将来新增未解源表按目录归域；猜不到的不强行归域。
PREFIX_DOMAIN = [
    ("people/", "people"), ("map/modern/", "place"), ("map/historical/", "place"),
    ("map/ancient/", "place"), ("map/campaigns/", "campaign"),
    ("map/water/", "water"), ("map/world/", "world"),
    ("entity/", "entity"), ("astro/", "astro"),
    ("topics/cpc/", "campaign"), ("topics/marx/", "marx"),
    ("reading/", "reading"),
    ("lexicon/dianzhang/", "dianzhang"), ("lexicon/leishu/", "leishu"),
    ("topics/civilizations/", "civ"),
    ("poetry/", "poetry"),
]

# 对账销账豁免域：dict 由 R4 流水线独占（只读不碰）；allusion/books 含人工回填
# 积压行，sync 只追加不销账（预留理由见 check 闸 RESERVED_REGISTRY_ONLY）；
# cpc 为党史规格 1921—2021 时间轴缺口年台账，被补对象是 events.json 主表本身，
# 无独立 *_unresolved.tsv 源表，sync 不得按源表空集销账。
NO_RETIRE_DOMAINS = {"dict", "allusion", "books", "cpc"}

# aux 辅助台账登记：下划线（或点前缀）命名、不属于任何域、但仍属台账体的
# 留痕 / 派生视图 / 状态 / 证据文件。为什么单列一块而不进 domains：
# 它们不参与源耗尽判定与域对账，混进 domains 会让孤儿域闸误判、让 totals.rows
# 虚高；rows/bytes/sha256 由 _refresh_index_flat_entries 按实盘重算，role/note
# 为声明式归属说明。适用条件：仅登记本目录下实盘存在的辅助文件；缺失文件不补登。
AUX_REGISTRY = [
    {"path": "_person_office_unresolved.tsv", "role": "person-office-unresolved",
     "note": "人物职官未解台账（收敛流水线留痕）；不参与源耗尽判定与域对账，故不列 domains。"},
    {"path": "_person_office_subreason.tsv", "role": "person-office-subreason",
     "note": "五类×子原因归并留痕表；支撑 unresolved 表回源，非待办域台账。"},
    {"path": "_people_alias.tsv", "role": "people-alias",
     "note": "人物别名/字归属待考留痕；别名归并流水线产物，不进域对账。"},
    {"path": "_summary.tsv", "role": "summary",
     "note": "collect-unresolved --apply 生成的统一视图；域台账行投影，物理行单独登记避免漏统。"},
    {"path": "_converge_report.tsv", "role": "converge-report",
     "note": "收敛轮域/reason/条数/处置/依据只读报告；非待办条目。"},
    {"path": "_settled_candidates.tsv", "role": "settled-candidates",
     "note": "命中本地已有产物的销账候选；待下轮 sync-ledger 移出，非域台账。"},
    {"path": "_person_office_converge_state.json", "role": "person-office-converge-state",
     "note": "收敛流水线状态计数 JSON；无 TSV 行（rows=0）。"},
    {"path": ".converge_state.json", "role": "converge-state",
     "note": "收敛轮完成域标记状态 JSON；无 TSV 行（rows=0）。"},
    {"path": "_evidence/", "role": "evidence-dir",
     "note": "重试探测片段证据目录聚合；逐件证据不进包，目录合计登记，sha256 记 null。"},
    # 为什么单列：该清单只登记早期已丢回扫锚点的 allusion id（只判定不恢复），
    # 不是待办条目；进 domains 会让未解总数虚高、被孤儿域闸误判。适用条件：
    # 仅当清单实盘存在时由 _refresh_aux_block 按实盘补算 rows/bytes/sha256。
    {"path": "_allusion_lost_tail_ids.tsv", "role": "allusion-lost-note-tail",
     "note": "allusion 重合行中早期轮次已丢「回扫候选：」锚点尾巴的 id 清单；只判定不恢复，非待办域台账。"},
    # 以下三条同为派生留痕清单：此前直接手写进 index，未登记进单一来源常量，
    # 首次 --sync-ledger 即被 _refresh_aux_block 静默剔除；本轮补登回归一注册表。
    {"path": "_allusion_lost_anchor_ids.tsv", "role": "allusion-lost-anchor",
     "note": "2026-12-04 典故丢锚回扫轮三轮回扫仍无逐字回源锚点的 id 清单；非待办域台账，不参与源耗尽判定。"},
    {"path": "_poetry_cipai_exhausted_ids.tsv", "role": "poetry-cipai-exhausted",
     "note": "2026-12-04 词牌缺失回源轮三轮回扫无命中的 id 清单；三轮回扫无命中，非待办台账，不参与源耗尽判定。"},
    {"path": "_poetry_sametitle_exhausted_ids.tsv", "role": "poetry-sametitle-exhausted",
     "note": "2026-12-04 同名同题歧义回源轮三轮回扫无命中的 id 清单；三轮回扫无命中，非待办台账，不参与源耗尽判定。"},
    # 为什么补这两条：D19 只落数据不改脚本，sync 会按单一来源重建 aux 块并剔除未登记项。
    # 适用条件：仅当清单实盘存在时由 _refresh_aux_block 补算 rows/bytes/sha256。
    {"path": "_poetry_author_exhausted_ids.tsv", "role": "poetry-author-exhausted",
     "note": "2026-12-04 作者缺失回源轮三轮回扫无命中的 id 清单（底本块头未署作者或署名残缺）；非待办台账。"},
    {"path": "_poetry_title_exhausted_ids.tsv", "role": "poetry-title-exhausted",
     "note": "2026-12-04 题行不可判回源轮三轮回扫无命中的 id 清单（全唐诗残块）；非待办台账。"},
    # 为什么补这条：缺源条目即便本轮永不重试也必须登记进单一来源常量，否则
    # --sync-ledger 重建 aux 块时会把未登记辅助清单静默剔除（D17 曾因此丢过 2211 行）。
    # 适用条件：仅当清单实盘存在时由 _refresh_aux_block 按实盘补算 rows/bytes/sha256。
    {"path": "_allusion_lost_anchor_exhausted_ids.tsv", "role": "allusion-lost-anchor-exhausted",
     "note": "2026-12-04 D20 离线多源交叉收敛后仍无可回源锚点的典故 id 清单；缺源条目永不重试也需登记以免被静默剔除；非待办域台账，不参与源耗尽判定。"},
    # 人物收敛流水线派生结果视图：自有列 schema，非 11 列未解台账；登记 aux 后不参与
    # 孤儿域判定 / 跨表对账 / 三样检查，避免被动态发现误当域台账（2026-12-07 归位）。
    {"path": "person_round1_outcome.tsv", "role": "person-round1-outcome",
     "note": "首轮五池判定结果视图（落定=SOLVED-CANDIDATE 候选；仍不定=留台账标注缺维）；派生留痕，不进域对账。"},
    {"path": "person_round1_pool.tsv", "role": "person-round1-pool",
     "note": "首轮无主候选分池视图（朝代池 × 身份组条数，实数不含百分比）；派生留痕，不进域对账。"},
    {"path": "person_round1_settled.tsv", "role": "person-round1-settled",
     "note": "首轮落定候选视图（未回写主表；待人工复核后由 L1 补录流程入主表）；派生留痕，不进域对账。"},
    {"path": "person_round2_candidates.tsv", "role": "person-round2-candidates",
     "note": "二轮归并候选视图（SOLVED-CANDIDATE 层）；注意：无独立 id 列，台账读取时 id 塌缩为 group 值（物理 8,111 行仅解析 2 行）；待流水线 owner 补 id 列，本轮不擅自改视图数据。派生留痕，不进域对账。"},
    {"path": "person_round2_dynasty_backfill.tsv", "role": "person-round2-dynasty-backfill",
     "note": "二轮朝代推补候选视图（唯一命中主表且主表有朝代与生卒；未回写主表）；派生留痕，不进域对账。"},
    {"path": "person_round2_office_triage.tsv", "role": "person-round2-office-triage",
     "note": "二轮官署/机构 token 三类判定视图（官署 / 官署兼人名 / 存疑）；派生留痕，不进域对账。"},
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


def _autofill(row: dict, domain: str) -> dict:
    """三要素缺省补位：源表未给 tried/next/policy 时写可读默认值并在备注留痕。"""
    auto: list[str] = []
    if not row["triedSources"]:
        row["triedSources"] = AUTO_TRIED
        auto.append("triedSources")
    if not row["nextSources"]:
        row["nextSources"] = ";".join(DEFAULT_NEXT.get(domain, [])) or AUTO_NEXT
        auto.append("nextSources")
    if not row["retryPolicy"]:
        row["retryPolicy"] = AUTO_POLICY
        auto.append("retryPolicy")
    else:
        enum = row["retryPolicy"].split(":", 1)[0].strip()
        if enum not in POLICY_ENUMS:
            row["retryPolicy"] = "weekly: " + row["retryPolicy"]
    if auto:
        row["note"] = (row["note"] + "；" + AUTO_NOTE_MARK).strip("；")
    return row


# 后补锚点尾巴片段前缀：回扫候选是唯一可回源线索（底本:行号）；同类由回填
# 流水线追加、不属于源表产物的诊断片段也在尾巴块内。将来新前缀在此登记。
NOTE_TAIL_MARKERS = ("回扫候选：",)


def _preserve_note_tail(old_note: str, new_note: str) -> str:
    """既有行重写时，把旧 note 里后补的锚点尾巴片段原样接回新 note 末尾。

    根因：``--sync-ledger`` 按源表重算 note 基座，旧盘上回填流水线追加的
    「回扫候选：底本:行号;…」片段源表并不知情，覆盖即凭空丢锚点
    （2026-12-04 allusion 实测 4713→18）。口径：从旧 note 首个回扫候选
    片段起取到末尾，逐字接回新 note；已在新 note 中的片段不重复拼接；
    二次 sync 时尾巴仍不在源表产物中，结果逐字相同（幂等判据）。
    适用条件：仅盘上既有行走本函数；新增行旧盘不存在，不造尾巴。
    """
    old_segs = [s.strip() for s in (old_note or "").split("；") if s.strip()]
    new_segs = [s.strip() for s in (new_note or "").split("；") if s.strip()]
    # 新产物已自带锚点片段：旧尾巴整段让位，不并列两套互相竞争的回源线索。
    if any(s.startswith(NOTE_TAIL_MARKERS) for s in new_segs):
        return "；".join(new_segs)
    cut = next((i for i, s in enumerate(old_segs)
                if s.startswith(NOTE_TAIL_MARKERS)), len(old_segs))
    kept: list[str] = []
    seen = set(new_segs)
    for seg in old_segs[cut:]:
        if seg not in seen:  # 片段级去重：防连续 sync 把尾巴重复拼接撑大行字节
            kept.append(seg)
            seen.add(seg)
    return "；".join(new_segs + kept)


# ---- 各源表适配器：返回统一行 dict；解析不出有效行返回 None --------------------
# 适配器统一签名 (rel, cols, lineno, domain, header)；header 为源表表头列名列表。

def ad_person_l1(rel: str, cols: list[str], lineno: int,
                 domain: str = "", header: list[str] | None = None) -> dict | None:
    if len(cols) < 3:
        return None
    return _row("people", f"people-l1-{cols[0]}", cols[1], cols[2],
                "local-derived|-|条目由 build-person-l1.py 登记",
                ";".join(DEFAULT_NEXT["people"]), DEFAULT_POLICY,
                cols[3] if len(cols) > 3 else "")


def ad_person_events(rel: str, cols: list[str], lineno: int,
                     domain: str = "", header: list[str] | None = None) -> dict | None:
    if len(cols) < 3:
        return None
    return _row("people", f"people-ev-{cols[0]}#{cols[1]}",
                f"{cols[0]} 行{cols[1]}", cols[2],
                "local-derived|-|条目由 build-person-events.py 登记",
                ";".join(DEFAULT_NEXT["people"]), DEFAULT_POLICY,
                cols[3] if len(cols) > 3 else "")


def ad_person_alias(rel: str, cols: list[str], lineno: int,
                     domain: str = "", header: list[str] | None = None) -> dict | None:
    # 别名未解账：别名 / 推定人物 / 为什么对不上 / 出处（含 book:line 可回源）。
    if len(cols) < 3:
        return None
    return _row("people", f"people-alias-{cols[0]}#{cols[1]}",
                f"{cols[0]} 归 {cols[1]}", cols[2],
                "local-derived|-|条目由 build-person-alias-expand.py 登记",
                ";".join(DEFAULT_NEXT["people"]), DEFAULT_POLICY,
                cols[3] if len(cols) > 3 else "")


def ad_coord(rel: str, cols: list[str], lineno: int,
             domain: str = "", header: list[str] | None = None) -> dict | None:
    if len(cols) < 5:
        return None
    policy = cols[7].strip() if len(cols) > 7 and cols[7].strip() else DEFAULT_POLICY
    if not policy.startswith(("weekly", "on-source-change", "manual")):
        policy = "weekly: " + policy
    return _row("place", f"place-coord-{cols[0]}", cols[1], cols[4],
                fmt_triples(parse_triples(cols[5] if len(cols) > 5 else "")),
                fmt_triples(parse_triples(cols[6] if len(cols) > 6 else "")),
                policy, "")


def ad_modern_unit(rel: str, cols: list[str], lineno: int,
                    domain: str = "", header: list[str] | None = None) -> dict | None:
    if len(cols) < 5:
        return None
    tried = f"local-snapshot|-|{clean(cols[5])}" if len(cols) > 5 else "local-snapshot|-|快照未收录"
    return _row("place", f"place-unit-{cols[0]}", cols[1], cols[4],
                tried, ";".join(DEFAULT_NEXT["place"]), DEFAULT_POLICY, "")


def ad_trees(rel: str, cols: list[str], lineno: int,
             domain: str = "", header: list[str] | None = None) -> dict | None:
    if len(cols) < 2:
        return None
    subject = cols[4] if len(cols) > 4 and cols[4] else cols[0]
    tried = f"erya-public|-|{clean(cols[3])}" if len(cols) > 3 else "erya-public|-|公版尔雅层"
    return _row("entity", f"entity-tree-{lineno}", subject, cols[1],
                tried, ";".join(DEFAULT_NEXT["entity"]), DEFAULT_POLICY,
                cols[4] if len(cols) > 4 else "")


def ad_astro_mem(rel: str, cols: list[str], lineno: int,
                 domain: str = "", header: list[str] | None = None) -> dict | None:
    if len(cols) < 4:
        return None
    tried = f"public-classic|-|{clean(cols[4])}" if len(cols) > 4 else "public-classic|-|传世星占文献"
    return _row("astro", f"astro-mem-{cols[0]}-{cols[1]}", cols[2], cols[3],
                tried, ";".join(DEFAULT_NEXT["astro"]), DEFAULT_POLICY, "")


def ad_long_march(rel: str, cols: list[str], lineno: int,
                  domain: str = "", header: list[str] | None = None) -> dict | None:
    if len(cols) < 5:
        return None
    return _row("campaign", f"campaign-lm-{cols[0]}-{cols[1]}-{cols[2]}",
                cols[2], cols[4],
                "local-derived|-|条目由 build-campaigns.py 登记",
                ";".join(DEFAULT_NEXT["campaign"]), DEFAULT_POLICY,
                cols[5] if len(cols) > 5 else "")


def ad_cpc_events(rel: str, cols: list[str], lineno: int,
                  domain: str = "", header: list[str] | None = None) -> dict | None:
    # 当前为纯注释表头，无数据行；保留适配器占位，将来加行即按五列登记。
    return None


def ad_battlefield(rel: str, cols: list[str], lineno: int,
                   domain: str = "", header: list[str] | None = None) -> dict | None:
    # 战役域坐标未解源表：列序 id / subject / missingFields / triedSources /
    # nextSources / retryPolicy / note，与台账 campaign.tsv 对账。
    if len(cols) < 6 or cols[0] == "id":
        return None
    return _row("campaign", cols[0], cols[1], cols[2], cols[3], cols[4],
                cols[5], cols[6] if len(cols) > 6 else "")


def ad_marx(rel: str, cols: list[str], lineno: int,
            domain: str = "", header: list[str] | None = None) -> dict | None:
    if len(cols) < 3:
        return None
    tried = f"{clean(cols[3])}|-|recorded" if len(cols) > 3 else "local-derived|-|流水线登记"
    return _row("marx", f"marx-{cols[0]}-{cols[1]}", cols[1], cols[2],
                tried, ";".join(DEFAULT_NEXT["marx"]), DEFAULT_POLICY, "")


def ad_person_relation(rel: str, cols: list[str], lineno: int,
                       domain: str = "", header: list[str] | None = None) -> dict | None:
    # 人物关系未解：id / subject_a / subject_b / relation / hint / book / chapter /
    # line / raw / reason / triedSources / nextSources / retryPolicy。
    if len(cols) < 4:
        return None
    a, b, rel_name = (cols[1].strip(), cols[2].strip(), cols[3].strip())
    subject = f"{a or b}｜{b or a} {rel_name}".strip(" ｜")
    note = f"{cols[5].strip()}:{cols[7].strip()}" if len(cols) > 7 else ""
    row = _row("people", cols[0].strip() or f"people-rel-{lineno}", subject,
               cols[9].strip() if len(cols) > 9 else "",
               cols[10].strip() if len(cols) > 10 else "",
               cols[11].strip() if len(cols) > 11 else "",
               cols[12].strip() if len(cols) > 12 else "", note)
    return _autofill(row, "people")


def ad_world_place(rel: str, cols: list[str], lineno: int,
                   domain: str = "", header: list[str] | None = None) -> dict | None:
    # 域外地名层未解：id / reason / subject / country / tried / next / policy。
    if len(cols) < 3:
        return None
    row = _row("world", f"world-{cols[0].strip()}", cols[2].strip(),
               cols[1].strip(),
               cols[4].strip() if len(cols) > 4 else "",
               cols[5].strip() if len(cols) > 5 else "",
               cols[6].strip() if len(cols) > 6 else "", "")
    return _autofill(row, "world")


def ad_water_ledger(rel: str, cols: list[str], lineno: int,
                     domain: str = "", header: list[str] | None = None) -> dict | None:
    # 水系层台账式源表：id / domain / subject / missingFields / triedSources /
    # nextSources / retryPolicy / reason / note。
    if len(cols) < 3:
        return None
    note = cols[8].strip() if len(cols) > 8 else (cols[7].strip() if len(cols) > 7 else "")
    row = _row("water", cols[0].strip(), cols[2].strip(),
               cols[3].strip() if len(cols) > 3 else "",
               cols[4].strip() if len(cols) > 4 else "",
               cols[5].strip() if len(cols) > 5 else "",
               cols[6].strip() if len(cols) > 6 else "", note)
    return _autofill(row, "water")


def ad_dianzhang(rel: str, cols: list[str], lineno: int,
                 domain: str = "", header: list[str] | None = None) -> dict | None:
    # 典籍条目层源表：book / line / title / reason；题名空时以 book:line 立目。
    if len(cols) < 4 or not cols[0].strip():
        return None
    book, line, title, reason = (clean(cols[0]), clean(cols[1]),
                                 clean(cols[2]), clean(cols[3]))
    subject = title or f"{book}:{line}"
    row = _row("dianzhang", f"dianzhang-{book}-{line}", subject, reason,
               "local-derived|-|典籍索引流水线登记",
               ";".join(DEFAULT_NEXT["dianzhang"]), DEFAULT_POLICY,
               f"{book}:{line}")
    return _autofill(row, "dianzhang")


def ad_leishu(rel: str, cols: list[str], lineno: int,
              domain: str = "", header: list[str] | None = None) -> dict | None:
    # 类书条目切分层源表：book / line / title / reason。
    if len(cols) < 4 or not cols[0].strip():
        return None
    book, line, title, reason = (clean(cols[0]), clean(cols[1]),
                                 clean(cols[2]), clean(cols[3]))
    subject = title or f"{book}:{line}"
    row = _row("leishu", f"leishu-{book}-{line}-{lineno}", subject, reason,
               "local-derived|-|类书索引流水线登记",
               ";".join(DEFAULT_NEXT["leishu"]), DEFAULT_POLICY,
               f"{book}:{line}")
    return _autofill(row, "leishu")


def ad_civ(rel: str, cols: list[str], lineno: int,
           domain: str = "", header: list[str] | None = None) -> dict | None:
    # 文明年表层源表：kind / anchor / reason / source / confidence。
    if len(cols) < 3 or not cols[1].strip():
        return None
    kind, anchor, reason = clean(cols[0]), clean(cols[1]), clean(cols[2])
    src = clean(cols[3]) if len(cols) > 3 else ""
    conf = clean(cols[4]) if len(cols) > 4 else ""
    row = _row("civ", f"civ-{kind}-{anchor}", anchor, reason,
               f"local-derived|-{src}",
               ";".join(DEFAULT_NEXT["civ"]), DEFAULT_POLICY,
               f"{kind}；{conf}".strip("；"))
    return _autofill(row, "civ")


# 表头首列已知 token：用于把首行识别为表头而非数据行。
HEADER_FIRST_TOKENS = {"id", "name", "book", "code", "kind", "route_id",
                       "l1_id", "alias", "ancient_name", "civ", "subject",
                       "person", "civ_unresolved.tsv", "title", "字头"}

# 表头列名 → 台账角色；按顺序回退别名。
HEADER_ROLES = {
    "id": ["id"],
    "subject": ["subject", "name"],
    "missing": ["missingFields", "reason"],
    "tried": ["triedSources"],
    "next": ["nextSources"],
    "policy": ["retryPolicy"],
    "note": ["note", "excerpt", "books_seen"],
}


def ad_generic(rel: str, cols: list[str], lineno: int,
               domain: str = "", header: list[str] | None = None) -> dict | None:
    # 兜底适配器：前缀归域但无专用适配器的源表，按表头列名对齐角色；表头缺失按位置猜。
    hmap: dict[str, int] = {}
    if header:
        for i, h in enumerate(header):
            hmap[h.strip().lower()] = i

    def pick(names: list[str]) -> str:
        for n in names:
            idx = hmap.get(n.lower())
            if idx is not None and idx < len(cols):
                return cols[idx].strip()
        return ""

    subject = pick(["subject", "name"])
    if not subject:
        subject = next((c.strip() for c in cols if c.strip()), "")
    if not subject:
        return None
    missing = pick(["missingFields", "reason"])
    tried = pick(["triedSources"])
    next_ = pick(["nextSources"])
    policy = pick(["retryPolicy"])
    note = pick(["note", "excerpt", "books_seen"])
    id_idx = hmap.get("id")
    if id_idx is not None and id_idx < len(cols) and cols[id_idx].strip():
        id_ = cols[id_idx].strip()
    else:
        anchor = clean(subject)[:60]
        id_ = f"{domain}-{anchor}" if anchor else f"{domain}-{lineno}"
    row = _row(domain, id_, subject, missing, tried, next_, policy, note)
    return _autofill(row, domain)


def ad_poetry(rel: str, cols: list[str], lineno: int,
              domain: str = "", header: list[str] | None = None) -> dict | None:
    # 诗词曲未解：每行一条独立台账，id 带 book+起止行+类别，避免按书名去重塌缩；
    # subject 保留题名提示与双锚，便于回源复核。
    if len(cols) < 4:
        return None
    hmap: dict[str, int] = {h.strip().lower(): i for i, h in enumerate(header or [])}

    def pick(names: list[str], default: str = "") -> str:
        for n in names:
            idx = hmap.get(n.lower())
            if idx is not None and idx < len(cols):
                return cols[idx].strip()
        return default

    book, start, end = pick(["book"]), pick(["start_line"]), pick(["end_line"])
    reason, title = pick(["reason"]), pick(["title_hint"])
    first_line, note = pick(["first_line"]), pick(["note"])
    if not book and not title:
        return None
    anchor = f"{book}:{start}-{end}"
    id_ = f"poetry-{anchor}:{reason or 'unknown'}"
    subject = f"{title or '（无题）'}（{anchor}）"
    note_full = (f"{note}；首行：{first_line}".strip("；")
                 if first_line else note)
    row = _row(domain, id_, subject, reason,
               "local-derived|-|诗词曲生成器登记",
               ";".join(DEFAULT_NEXT.get(domain, [])), DEFAULT_POLICY, note_full)
    return _autofill(row, domain)


ADAPTERS = {
    "person_l1": ad_person_l1,
    "person_events": ad_person_events,
    "person_alias": ad_person_alias,
    "person_relation": ad_person_relation,
    "coord": ad_coord,
    "modern_unit": ad_modern_unit,
    "trees": ad_trees,
    "astro_mem": ad_astro_mem,
    "long_march": ad_long_march,
    "cpc_events": ad_cpc_events,
    "battlefield": ad_battlefield,
    "marx": ad_marx,
    "world_place": ad_world_place,
    "water_ledger": ad_water_ledger,
    "reading_note": ad_generic,
    "dianzhang": ad_dianzhang,
    "leishu": ad_leishu,
    "civ": ad_civ,
    "poetry": ad_poetry,
}


def read_source_file(path: str) -> tuple[list[str] | None, list[list[str]], int]:
    """宽松读源表：跳过空行/注释行；返回 (表头列名, 有效列行, 解析跳过行数)。"""
    rows: list[list[str]] = []
    skipped = 0
    header: list[str] | None = None
    with open(path, encoding="utf-8", errors="ignore") as f:
        for raw in f:
            line = raw.rstrip("\n")
            if not line.strip():
                continue
            stripped = line.lstrip()
            if header is None:
                cand = stripped.lstrip("#").strip()
                if cand.split("\t")[0].strip() in HEADER_FIRST_TOKENS:
                    header = [c.strip() for c in cand.split("\t")]
                    continue  # 表头行不进数据行
            if stripped.startswith("#"):
                continue
            cols = line.split("\t")
            if len(cols) < 2:
                skipped += 1  # 列数不足：告警计数，不崩溃
                continue
            rows.append(cols)
    return header, rows, skipped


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
            header, rows, skipped_rows = read_source_file(full)
            for _ in range(skipped_rows):
                skipped.append(f"{rel}: 列数不足的无效行")
            for lineno, cols in enumerate(rows, start=1):
                row = (adapter(rel, cols, lineno, domain, header) if adapter
                       else ad_generic(rel, cols, lineno, domain, header))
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


def _aux_basenames() -> set[str]:
    """已登记 aux 辅助文件的去扩展名基名；域台账发现/装载须排除，避免误判孤儿域。"""
    return {os.path.splitext(os.path.basename(r["path"]))[0] for r in AUX_REGISTRY}


def discover_registry_files() -> list[tuple[str, str]]:
    """磁盘动态发现台账域 tsv（排除 ``_`` 开头的汇总/回执文件与已登记 aux 视图）。

    为什么动态发现：四条 map 数据单并行在飞，会在本目录追加新域 tsv；
    写死域清单会让完整性闸看不见新域（2026-12-02 terrain.tsv 实测暴露）。
    """
    out: list[tuple[str, str]] = []
    aux = _aux_basenames()
    if not os.path.isdir(UNRESOLVED_DIR):
        return out
    for name in sorted(os.listdir(UNRESOLVED_DIR)):
        if not name.endswith(".tsv") or name.startswith("_"):
            continue
        if name[:-4] in aux:
            continue  # aux 派生视图：不参与域台账对账
        out.append((name[:-4], os.path.join(UNRESOLVED_DIR, name)))
    return out


def _sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 16), b""):
            h.update(chunk)
    return h.hexdigest()


_RETIRED_FIXED_KEYS = ("form", "dir", "path", "shardCount", "totalRows",
                      "shards", "bytes", "sha256")


def _aux_metrics(rel: str) -> tuple[int, int, str | None]:
    """按实盘算 aux 条目的 (rows, bytes, sha256)；目录走聚合，sha256 记 None。

    口径：TSV 行数与域台账一致（空行/注释/表头不计）；JSON 状态文件无 TSV 行记 0；
    目录聚合非空行与字节合计。为什么目录不出单文件哈希：目录由多件证据组成，
    单哈希无法对应任一实盘文件，强算一个等于造锚点。
    """
    full = os.path.join(UNRESOLVED_DIR, rel)
    if os.path.isdir(full):
        rows, total_bytes = 0, 0
        for root, _dirs, names in os.walk(full):
            for name in sorted(names):
                p = os.path.join(root, name)
                total_bytes += os.path.getsize(p)
                with open(p, encoding="utf-8", errors="ignore") as f:
                    rows += sum(1 for ln in f if ln.strip())
        return rows, total_bytes, None
    if not os.path.exists(full):
        return 0, 0, None
    rows = _count_tsv_rows(full) if rel.endswith(".tsv") else 0
    return rows, os.path.getsize(full), _sha256_file(full)


def _refresh_aux_block(payload: dict) -> None:
    """按 AUX_REGISTRY 重算 aux 块指标并回填 totals.auxRows；声明式 role/note 不覆写。

    为什么 aux 块由脚本常量 owning：域清单有 DOMAINS 单一来源，aux 同样需要单一
    来源，避免 index 里残留已删除辅助文件的死登记；实盘不存在的条目本轮不写出。
    """
    entries: list[dict] = []
    for reg in AUX_REGISTRY:
        full = os.path.join(UNRESOLVED_DIR, reg["path"])
        if not os.path.exists(full):
            continue  # 辅助文件已撤：不补登死锚点
        rows, total_bytes, sha = _aux_metrics(reg["path"])
        entries.append({"path": reg["path"], "rows": rows, "bytes": total_bytes,
                        "sha256": sha, "role": reg["role"], "note": reg["note"]})
    payload["aux"] = entries
    payload.setdefault("totals", {})["auxRows"] = sum(e["rows"] for e in entries)


def _retired_extras(prev: dict) -> dict:
    """取他单写进 retired 块的附加键（如 enriched）；实盘字段以外的东西语义未知，
    重写时吞掉等于静默丢信息，故原样带回去。"""
    return {k: v for k, v in (prev or {}).items() if k not in _RETIRED_FIXED_KEYS}


def _refresh_index_flat_entries() -> None:
    """把新落盘的扁平台账补登进顶层 _index.json；既有条目原样保留。

    只补缺失的 flat 登记（form/rows/bytes/sha256/shards），不重算、不覆写
    既有域条目，避免动到其他写码单的台账；分片域不在此处理。
    """
    try:
        with open(INDEX_FILE, encoding="utf-8") as f:
            payload = json.load(f)
    except (OSError, ValueError):
        payload = {"schemaVersion": 1, "domains": {}, "totals": {}}
    domains = payload.setdefault("domains", {})
    for dom in DOMAINS:
        flat = os.path.join(UNRESOLVED_DIR, dom + ".tsv")
        if not os.path.exists(flat):
            continue
        # 扁平域元数据按实盘重算（rows/bytes/sha256）；不改动分片域条目。
        domains[dom] = {
            "form": "flat",
            "rows": _count_tsv_rows(flat),
            "bytes": os.path.getsize(flat),
            "sha256": _sha256_file(flat),
            "shards": None,
        }
    # 动态补扫：cpc 等预留/后接域不在 DOMAINS 常量里，只按常量刷新会漏算其实盘
    # 指标（2026-12-04 实测 cpc bytes/sha256 登记陈旧即此因）。分片域条目不降级、
    # 不覆写；实盘缺盘的既有条目保持原样，不在此造空登记。
    for dom, flat in discover_registry_files():
        if domains.get(dom, {}).get("form") == "sharded":
            continue
        domains[dom] = {
            "form": "flat",
            "rows": _count_tsv_rows(flat),
            "bytes": os.path.getsize(flat),
            "sha256": _sha256_file(flat),
            "shards": None,
        }
    # 已归位 aux 的派生视图：从域登记块摘除（其指标进 aux 块，不占 domains 计数）。
    for aux_base in _aux_basenames():
        domains.pop(aux_base, None)
    payload["totals"] = {
        "domains": len(domains),
        "rows": sum(v.get("rows", 0) for v in domains.values()),
    }
    # 销账留痕实盘登记：分片与单体二选一，谁在算谁；不并进 totals.domains，
    # 因为它不是待办台账，混进去会让「未解总数」虚高。
    shards = _retired_shards()
    prev_retired = payload.get("retired") or {}
    if shards:
        payload["retired"] = {
            # 附加键（如 enriched 计数）在下面 update 回填，保持原有键序
            "form": "sharded",
            "dir": "_retired",
            "shardCount": len(shards),
            "totalRows": sum(_count_tsv_rows(os.path.join(RETIRED_DIR, n))
                             for n in shards),
            "shards": [{"part": n,
                        "rows": _count_tsv_rows(os.path.join(RETIRED_DIR, n)),
                        "bytes": os.path.getsize(os.path.join(RETIRED_DIR, n)),
                        "sha256": _sha256_file(os.path.join(RETIRED_DIR, n))}
                       for n in shards],
        }
        payload["retired"].update(_retired_extras(prev_retired))
    elif os.path.exists(RETIRED_FILE):
        payload["retired"] = {
            "form": "flat",
            "path": "_retired.tsv",
            "totalRows": _count_tsv_rows(RETIRED_FILE),
            "bytes": os.path.getsize(RETIRED_FILE),
            "sha256": _sha256_file(RETIRED_FILE),
        }
        payload["retired"].update(_retired_extras(prev_retired))
    # aux 辅助台账块随实盘刷新；必须在 totals 重建之后跑，auxRows 才不会被丢掉
    # （旧版 totals 只写 domains/rows，会把上一轮登记的 auxRows 抹掉）。
    _refresh_aux_block(payload)
    tmp = INDEX_FILE + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(payload, f, ensure_ascii=False, indent=2)
        f.write("\n")
    os.replace(tmp, INDEX_FILE)


def load_registry_index() -> dict:
    """读台账顶层 ``_index.json``；缺失/损坏时退回空骨架（纯扁平发现，不崩）。

    返回 ``{"domains": {域: 登记条目}, "sharded": {分片域名集合}}``。
    两形态：``form=flat`` 读根目录 ``<域>.tsv``；``form=sharded`` 读
    ``<域>/part-*.tsv`` 全部分片。
    """
    empty: dict = {"domains": {}, "sharded": set()}
    if not os.path.exists(INDEX_FILE):
        return empty
    try:
        with open(INDEX_FILE, encoding="utf-8") as f:
            doc = json.load(f)
    except (ValueError, OSError):
        return empty
    domains = doc.get("domains", {}) or {}
    sharded = {d for d, e in domains.items() if e.get("form") == "sharded"}
    return {"domains": domains, "sharded": sharded}


def _read_registry_tsv(path: str, dom: str) -> dict[str, dict]:
    """读单个台账 tsv 为 ``{id: row}``；dict 五列自有格式宽松读，仅占位。"""
    rows: dict[str, dict] = {}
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
            rows[row["id"]] = row
    return rows


def _read_sharded_registry(dom: str, entry: dict) -> dict[str, dict]:
    """读分片域全部分片为 ``{id: row}``；缺片由 verify_shards 点名，此处不崩。"""
    rows: dict[str, dict] = {}
    dom_dir = os.path.join(UNRESOLVED_DIR, dom)
    for shard in entry.get("shards") or []:
        part = shard.get("part", "")
        spath = os.path.join(dom_dir, part)
        if not os.path.exists(spath):
            continue
        rows.update(_read_registry_tsv(spath, dom))
    return rows


def _count_tsv_rows(path: str) -> int:
    """数据行计数口径与 converge-unresolved._count_rows 对齐：空行/注释/表头不计。"""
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


def verify_shards(index: dict | None = None) -> list[str]:
    """分片域自检：分片行数合计 == index 总行数；每片 sha256/bytes 与登记一致。

    返回问题清单（空即通过）；不一致逐条点名「域/片」，不静默跳过。
    为什么独立成函数：完整性闸与 --sync-ledger 共用同一套校验口径，避免两套漂移。
    """
    problems: list[str] = []
    if index is None:
        index = load_registry_index()
    for dom, entry in index["domains"].items():
        if entry.get("form") != "sharded":
            continue
        dom_dir = os.path.join(UNRESOLVED_DIR, dom)
        shards = entry.get("shards") or []
        actual_total = 0
        for shard in shards:
            part = shard.get("part", "")
            spath = os.path.join(dom_dir, part)
            label = f"{dom}/{part}"
            if not os.path.exists(spath):
                problems.append(f"{label}：分片缺失（登记 {shard.get('rows')} 行 / "
                                f"{shard.get('bytes')} 字节）")
                continue
            actual_rows = _count_tsv_rows(spath)
            actual_total += actual_rows
            if actual_rows != shard.get("rows"):
                problems.append(f"{label}：分片行数不符（登记 {shard.get('rows')} / "
                                f"实盘 {actual_rows}）")
            actual_bytes = os.path.getsize(spath)
            if actual_bytes != shard.get("bytes"):
                problems.append(f"{label}：字节数不符（登记 {shard.get('bytes')} / "
                                f"实盘 {actual_bytes}）")
            actual_sha = _sha256_file(spath)
            if actual_sha != shard.get("sha256"):
                problems.append(f"{label}：sha256 不符（登记 "
                                f"{str(shard.get('sha256'))[:12]}… / 实盘 "
                                f"{actual_sha[:12]}…）")
        if actual_total != entry.get("rows"):
            problems.append(f"{dom}：分片行数合计 {actual_total} ≠ 台账登记总行数 "
                            f"{entry.get('rows')}")
    return problems


def load_existing_registry() -> dict[str, dict[str, dict]]:
    """读磁盘既有台账：按 ``_index.json`` 两形态分别装载；index 外新扁平域动态补入。"""
    registry: dict[str, dict[str, dict]] = {d: {} for d in DOMAINS}
    index = load_registry_index()
    indexed: set[str] = set()
    for dom, entry in index["domains"].items():
        registry.setdefault(dom, {})
        indexed.add(dom)
        if entry.get("form") == "sharded":
            registry[dom] = _read_sharded_registry(dom, entry)
        else:
            flat = os.path.join(UNRESOLVED_DIR, dom + ".tsv")
            if os.path.exists(flat):
                registry[dom] = _read_registry_tsv(flat, dom)
    # 动态发现：index 之外并行写码单新落盘的扁平域 tsv，照样纳入对账。
    for dom, path in discover_registry_files():
        if dom in indexed:
            continue
        registry.setdefault(dom, {})
        registry[dom].update(_read_registry_tsv(path, dom))
    # aux 派生视图即便残留在 index 登记里也不进域台账对账口径。
    for aux_base in _aux_basenames():
        registry.pop(aux_base, None)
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


# ---- --sync-ledger：源表 → 域级台账对账机械化 -------------------------------

RETIRED_COLUMNS = ["id", "domain", "subject", "retiredFromSource",
                   "retiredAtUtc", "note"]


def _now_utc() -> str:
    return datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


RETIRED_DIR = os.path.join(UNRESOLVED_DIR, "_retired")


def _retired_shards() -> list[str]:
    """列既有 ``_retired/part-*.tsv``；为什么按名字排序：重写要按同一顺序，否则分片内容不可复现。"""
    if not os.path.isdir(RETIRED_DIR):
        return []
    return sorted(n for n in os.listdir(RETIRED_DIR)
                  if n.startswith("part-") and n.endswith(".tsv"))


def _read_retired_tsv(path: str, out: dict[str, dict]) -> None:
    with open(path, encoding="utf-8", errors="ignore") as f:
        for raw in f:
            line = raw.rstrip("\n")
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            cols = line.split("\t")
            if cols[0] == "id":
                continue
            rec = {RETIRED_COLUMNS[i]: (cols[i] if i < len(cols) else "")
                   for i in range(len(RETIRED_COLUMNS))}
            out[rec["id"]] = rec


def load_retired() -> dict[str, dict]:
    """读既往销账留痕；二次对账时保留，避免时间戳反复重写。

    两种形态都要读：早年是单体 ``_retired.tsv``，D10 起改为 ``_retired/part-*.tsv``
    分片（单体超 50 MB 会被远端告警）。只读单体的话，下次 ``--sync-ledger`` 会把
    分片里的销账当成没见过，从而把已退役条目重新写回域台账。
    """
    out: dict[str, dict] = {}
    for name in _retired_shards():
        _read_retired_tsv(os.path.join(RETIRED_DIR, name), out)
    if os.path.exists(RETIRED_FILE):
        _read_retired_tsv(RETIRED_FILE, out)
    return out


def write_retired(retired: dict[str, dict]) -> None:
    """落销账留痕：已分片则按同一分片数重写分片，未分片则维持单体。

    分片归属用 id 的 sha1 取模决定，而不是按顺序切块——这样新增销账不会让
    已有条目在分片间挪位，diff 才不会整片翻红。
    """
    os.makedirs(UNRESOLVED_DIR, exist_ok=True)
    shards = _retired_shards()
    header_shard = ("# _retired 分片（分类收敛留痕；schema 见 README.md 退役列）\n"
                    + "\t".join(RETIRED_COLUMNS) + "\n")
    header_flat = ("# _retired.tsv — --sync-ledger 销账留痕；源表已无的 id 从域台账移出，"
                   "不在此删除。\n" + "\t".join(RETIRED_COLUMNS) + "\n")
    if not shards:
        tmp = RETIRED_FILE + ".tmp"
        with open(tmp, "w", encoding="utf-8") as f:
            f.write(header_flat)
            for id_ in sorted(retired):
                f.write("\t".join(clean(retired[id_].get(c, ""))
                                  for c in RETIRED_COLUMNS) + "\n")
        os.replace(tmp, RETIRED_FILE)
        return
    buckets: list[list[str]] = [[] for _ in shards]
    # 已在某分片的 id 留在原分片（读现盘），只有新 id 才按 sha1 分配——
    # 否则每次 sync 都整体重排，40 万行 diff 全翻红，没法审。
    home: dict[str, int] = {}
    for idx, name in enumerate(shards):
        with open(os.path.join(RETIRED_DIR, name), encoding="utf-8", errors="ignore") as f:
            for raw in f:
                line = raw.rstrip("\n")
                if not line.strip() or line.lstrip().startswith("#"):
                    continue
                cols = line.split("\t")
                if cols[0] == "id":
                    continue
                home[cols[0]] = idx
    for id_ in sorted(retired):
        idx = home.get(id_)
        if idx is None:
            h = int(hashlib.sha1(id_.encode("utf-8")).hexdigest()[:8], 16)
            idx = h % len(shards)
        buckets[idx].append(id_)
    for name, ids in zip(shards, buckets):
        path = os.path.join(RETIRED_DIR, name)
        tmp = path + ".tmp"
        with open(tmp, "w", encoding="utf-8") as f:
            f.write(header_shard)
            for id_ in ids:
                f.write("\t".join(clean(retired[id_].get(c, ""))
                                  for c in RETIRED_COLUMNS) + "\n")
        os.replace(tmp, path)
    # 单体若还在，说明是迁移残留：分片已含全量，删掉它，否则两份真相会漂。
    if os.path.exists(RETIRED_FILE):
        os.remove(RETIRED_FILE)


def write_domain_ledger(dom: str, rows: dict[str, dict]) -> None:
    """确定性落盘单域台账：按 id 排序、统一 11 列；空表不写空文件。"""
    if not rows:
        return
    path = os.path.join(UNRESOLVED_DIR, dom + ".tsv")
    tmp = path + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        f.write(f"# {dom} 域未解台账（collect-unresolved.py --sync-ledger 对账生成；"
                "统一 schema 见 README.md）\n")
        f.write("\t".join(COLUMNS) + "\n")
        for id_ in sorted(rows):
            f.write("\t".join(clean(rows[id_].get(c, "")) for c in COLUMNS) + "\n")
    os.replace(tmp, path)


def sync_ledger(derived: dict[str, dict[str, dict]],
                existing: dict[str, dict[str, dict]],
                force_flat: bool = False) -> dict[str, int]:
    """按源表重建域级台账，返回对账计数（新增/销账/更新/保留）。

    保留口径（不许把已重试记录清零）：既有行的 ``attempts`` / ``lastAttemptUtc``
    / ``status`` 原样保留；身份字段（subject/missing/三要素/note）以源表为准覆盖，
    源表为空则沿用旧值。

    分片域口径：``form=sharded`` 的域只校验分片、不重建；禁止把分片展平写回单体
    （避免 94 MB 单文件复活）。``force_flat=True`` 是显式逃生口，默认关，仅在确需
    历史回退时人工开启；默认路径对分片域既不写单体 tsv，也不进销账流程。
    """
    stats = {"added": 0, "retired": 0, "updated": 0, "preserved": 0,
             "shardSkipped": 0}
    retired = load_retired()
    os.makedirs(UNRESOLVED_DIR, exist_ok=True)
    index = load_registry_index()

    for dom in sorted(set(derived) | set(existing)):
        if dom in READONLY_DOMAINS:
            continue  # dict：R4 流水线独占，脚本不碰
        if dom in index["sharded"] and not force_flat:
            # 分片域：只校验不重建；展平写回单体会复活 94 MB 单体文件，默认拒绝。
            stats["shardSkipped"] += 1
            continue
        old_rows = existing.get(dom, {})
        new_rows = derived.get(dom, {})
        out: dict[str, dict] = {}
        changed_cols = ("subject", "missingFields", "triedSources", "nextSources",
                        "retryPolicy", "note")
        for id_, new in new_rows.items():
            if id_ in old_rows:
                old = old_rows[id_]
                merged = dict(old)
                for col in changed_cols:
                    if new.get(col):
                        merged[col] = new[col]
                # note 基座以源表为准覆盖后，接回旧盘回填流水线追加的锚点尾巴；
                # 不接回等于把可回源线索随 sync 丢掉（见 _preserve_note_tail 注释）。
                merged["note"] = _preserve_note_tail(old.get("note", ""),
                                                     merged.get("note", ""))
                out[id_] = merged
                if any(old.get(c) != merged.get(c) for c in changed_cols):
                    stats["updated"] += 1
                else:
                    stats["preserved"] += 1
            else:
                out[id_] = dict(new)
                stats["added"] += 1
        if dom not in NO_RETIRE_DOMAINS:
            for id_, old in old_rows.items():
                if id_ not in new_rows:
                    if id_ not in retired:
                        retired[id_] = {
                            "id": id_, "domain": dom,
                            "subject": old.get("subject", ""),
                            "retiredFromSource": "",
                            "retiredAtUtc": _now_utc(),
                            "note": old.get("note", ""),
                        }
                        stats["retired"] += 1
        else:
            # 预留人工积压域：台账独有行原样保留，不进销账流程。
            for id_, old in old_rows.items():
                out.setdefault(id_, dict(old))
        write_domain_ledger(dom, out)

    write_retired(retired)
    _refresh_index_flat_entries()
    return stats


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="未解条目单向汇总（脚本层）")
    parser.add_argument("--dry-run", action="store_true",
                        help="只打印摘要，不落盘（默认行为）")
    parser.add_argument("--apply", action="store_true",
                        help="显式落盘；只写 _unresolved/_summary.tsv")
    parser.add_argument("--sync-ledger", action="store_true",
                        help="按源表对账重建域台账：追加新 id、销账失效 id、更新对象名")
    parser.add_argument("--force-flat", action="store_true",
                        help="逃生口：允许把分片域展平重建为单体 tsv（默认关；禁止 94 MB 单体复活）")
    parser.add_argument("--domain", default=None, help="只处理指定域")
    args = parser.parse_args(argv)

    derived, unmapped, skipped, scanned = collect_from_sources(args.domain)
    legacy_added = collect_legacy_allusion(derived)
    existing = load_existing_registry()
    merged = merge_view(derived, existing)

    if args.sync_ledger:
        shard_problems = verify_shards()
        for p in shard_problems[:20]:
            print("  ✗ " + p)
        stats = sync_ledger(derived, existing, force_flat=args.force_flat)
        print(f"COLLECT-UNRESOLVED: SYNC-LEDGER（新增 {stats['added']} / "
              f"销账 {stats['retired']} / 更新 {stats['updated']} / "
              f"保留 {stats['preserved']} / 分片域跳过 {stats['shardSkipped']}）")
        if unmapped:
            print("  ! 未归域源表：" + ", ".join(unmapped))
        return 0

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
