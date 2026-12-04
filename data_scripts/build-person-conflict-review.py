#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 人物域冲突归档 + 高价值消歧 + 未解分类（只读原表，离线，幂等）。

为什么:
  人物域是全仓最大未解面（主表 88,578 行 / 冲突 14,100 / 台账 258,060 条），
  一轮清不完。本轮只做三件可回源的事:
    1. 冲突归档: 把 person_conflicts.tsv 14,100 条按五类归档
       （同名异人 / 生卒矛盾 / 籍贯矛盾 / 身份矛盾 / 重复条目），实数落表；
       person_dup_groups.tsv 6,215 组作为同名/重复候选层交叉计数。
    2. 高价值消歧: 同名异人挑 300 组、生卒矛盾池挑 300 条；判定依据必须
       「朝代 / 身份 / 生卒段至少两项可分 + 原文锚点」，判不定的进未解台账三要素。
    3. 未解分类: 台账 people.tsv 按缺生卒 / 缺籍贯 / 缺身份 / 仅有无主候选
       归桶，给每类实数与建议次源，作为下一轮派单依据。

适用:
  python3 data_scripts/build-person-conflict-review.py            生成/刷新产物
  python3 data_scripts/build-person-conflict-review.py --check    字节一致则退出 0

许可红线:
  CBDB 仅作内部研究核对，不复制进任何进包产物；Wikidata/DBpedia 只作候选核对源；
  生卒无本地原文依据一律留空，不臆造年份。

只读输入（不改动）:
  app/src/main/assets/person.txt                 主表（6 列）
  app/src/main/assets/person_conflicts.tsv       冲突清单
  app/src/main/assets/person_dup_groups.tsv      同名分组候选
  app/src/main/assets/_unresolved/people.tsv     未解台账（追加前先去重）

本包产物（app/src/main/assets/people/）:
  person_conflict_taxonomy.tsv   冲突归档明细（冲突层 + 分组层）
  person_disambiguated.tsv        本轮消歧判定（已判条目 + 依据 + 锚点）
  _unresolved_taxonomy.tsv        未解台账分类（桶 / 原始理由 / 实数 / 建议次源）
  person_review_unresolved.tsv    判不定条目源表（collect 扫描后 sync 进台账）

幂等保证:
  字段固定列序；id 按内容哈希确定；无时间戳、无随机序；同一输入两次跑出字节一致。
"""

from __future__ import annotations

import argparse
import hashlib
import sys
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"

MAIN = ASSETS / "person.txt"
CONFLICTS = ASSETS / "person_conflicts.tsv"
DUP_GROUPS = ASSETS / "person_dup_groups.tsv"
LEDGER = ASSETS / "_unresolved" / "people.tsv"

PEOPLE_DIR = ASSETS / "people"
OUT_TAXONOMY = PEOPLE_DIR / "person_conflict_taxonomy.tsv"
OUT_DISAMB = PEOPLE_DIR / "person_disambiguated.tsv"
OUT_UNRES_TAXONOMY = PEOPLE_DIR / "_unresolved_taxonomy.tsv"
# 判不定条目的源表（collect-unresolved.py 扫描 people/*_unresolved.tsv 归 people 域，
# 再由 --sync-ledger 进 _unresolved/people.tsv）；不直接写台账，避免跨表对账判销账。
OUT_REVIEW_UNRES = PEOPLE_DIR / "person_review_unresolved.tsv"

# 主表列位（同 audit-people.py / harden-people.py，现场核对 6 列）。
COL_NAME, COL_ALIAS, COL_BIRTH, COL_DEATH, COL_DYNASTY, COL_IDENTITY = range(6)

# 本轮批次规模（任务书口径；实际池子不足时按实数收，不凑数）。
BATCH_SAME_NAME = 300
BATCH_YEAR = 300

# 建议次源（按桶；CBDB 标注内部研究，禁商用发布）。
NEXT_SOURCE = {
    "缺生卒": "史传本传|二十四史列传公版|pending;历代人物年表|公版年表|pending;wikidata-entity|https://www.wikidata.org/|pending",
    "缺籍贯": "地方志索引|公版地方志|pending;cbdb-internal|https://cbdb.fas.harvard.edu/|pending;wikidata-entity|https://www.wikidata.org/|pending",
    "缺身份": "史传职官志|公版职官志|pending;人物关系表|本地 person_relation|pending",
    "仅有无主候选": "原文回切|本地公版原文回目|pending;别名扩写|本地 person_alias|pending;wikidata-entity|https://www.wikidata.org/|pending;dbpedia-lookup|http://dbpedia.org/|pending",
}

# 原始理由 → 未解桶映射。为什么逐条写死: 台账理由是各流水线历史措辞，
# 不做模糊猜测；未命中默认归「仅有无主候选」，交下一轮人工复核再挪桶。
REASON_BUCKET = {
    "纪年歧义": "缺生卒",
    "别名候选与生卒年份冲突，疑异代人物，未猜": "缺生卒",
    "缺朝代上下文": "缺生卒",
    "官职未命中": "缺身份",
    "动作词缺": "缺身份",
}

BUCKETS = ("缺生卒", "缺籍贯", "缺身份", "仅有无主候选")


# ── 基础读取（只读） ──────────────────────────────────────────────────────────

def _read_rows(path: Path) -> list[list[str]]:
    """读表拆列；跳注释行/空行。文件缺失返回空表并继续，不崩（边界迂回）。"""
    if not path.exists():
        return []
    out: list[list[str]] = []
    for ln in path.read_text(encoding="utf-8").splitlines():
        if not ln.strip() or ln.lstrip().startswith("#"):
            continue
        out.append(ln.split("\t"))
    return out


def _load_main() -> dict[int, list[str]]:
    """主表按行号索引（行号从 1 起，与 source_ref 锚点一致）。"""
    table: dict[int, list[str]] = {}
    for i, r in enumerate(_read_rows(MAIN), start=1):
        table[i] = r
    return table


def _year(value: str):
    """年份解析: None=空；'INVALID'=非数字；int 否则。"""
    s = (value or "").strip()
    if not s:
        return None
    try:
        return int(s)
    except ValueError:
        return "INVALID"


def _split_keys(raw: str) -> list[str]:
    """分组键集合拆分: '唐/明' → ['唐','明']；'·' → []。"""
    raw = (raw or "").strip()
    if not raw or raw == "·":
        return []
    return [x.strip() for x in raw.split("/") if x.strip()]


def _hash8(text: str) -> str:
    return hashlib.md5(text.encode("utf-8")).hexdigest()[:8]


# ── 冲突归档 ──────────────────────────────────────────────────────────────────

def classify_conflict(kind: str) -> str:
    """冲突表五类归档。

    口径:
      倒挂 / 超长 / 负数待核 → 生卒矛盾
      别名复用（谥号、称谓、字号跨多人）→ 身份矛盾（称谓谥号复用）
      籍贯矛盾: 主表无籍贯列，本轮不可判，实数 0
      同名异人 / 重复条目: 冲突表未单列，由分组层给出（见 dup_groups 计数）
    """
    if kind in ("倒挂", "超长", "负数待核"):
        return "生卒矛盾"
    if kind == "别名复用":
        return "身份矛盾（称谓谥号复用）"
    return "其他待核"


def group_separators(dynasty: str, birth: str, death: str, identity: str) -> tuple[list[str], int]:
    """统计可分键: 朝代 / 生年 / 卒年 / 身份 各自是否出现 ≥2 个不同值。

    返回 (可分键名列表, 个数)。消歧要求 ≥2 项可分才敢判同名异人。
    """
    keys: list[str] = []
    if len(set(_split_keys(dynasty))) >= 2:
        keys.append("朝代")
    if len(set(_split_keys(birth))) >= 2:
        keys.append("生年")
    if len(set(_split_keys(death))) >= 2:
        keys.append("卒年")
    if len(set(_split_keys(identity))) >= 2:
        keys.append("身份")
    return keys, len(keys)


def _ref_lines(refs: str) -> list[int]:
    """'person.txt#L47187;person.txt#L74100' → [47187, 74100]。"""
    out: list[int] = []
    for token in (refs or "").split(";"):
        token = token.strip()
        if not token:
            continue
        try:
            out.append(int(token.rsplit("#L", 1)[1]))
        except (ValueError, IndexError):
            continue
    return out


# ── 消歧判定 ──────────────────────────────────────────────────────────────────

def review_group(row: list[str], main: dict[int, list[str]]) -> dict:
    """对一个同名分组做本地判定。

    判定口径（离线、不联网、不猜年份；严格按任务书「籍贯/朝代/身份至少两项」）:
      * 主表无籍贯列，可核规则键只有 朝代 / 身份 两项:
          - 朝代与身份均可分 → 同名异人确认（high）；
          - 仅朝代可分，且生/卒段旁证不相容 → 同名异人旁证（medium）；
          - 其余（仅身份可分缺朝代、仅年份可分、同键重复）→ 判不定，进台账。
      * 年份（生/卒）只作旁证，不能单独充当消歧依据: 系年异说与源表错位
        都可能表现为年份差，单凭年份不敢判异人（二阶影响: 关系网挂错人）。
    """
    gid, name, member_count, key_conflict, dynasty, birth, death, identity, refs, note = (
        row[0], row[1], row[2], row[3], row[4], row[5], row[6], row[7], row[8],
        row[9] if len(row) > 9 else "")
    dyn_split = len(set(_split_keys(dynasty))) >= 2
    id_split = len(set(_split_keys(identity))) >= 2
    year_split = (len(set(_split_keys(birth))) >= 2 or len(set(_split_keys(death))) >= 2)
    sep_keys, sep_n = group_separators(dynasty, birth, death, identity)
    lines = _ref_lines(refs)
    pairs = [("朝代", dynasty), ("生年", birth), ("卒年", death), ("身份", identity)]
    evidence = "；".join(
        f"{k}:{v}" for k, v in pairs if v and v != "·"
    ) or "组内键均空，无可分证据"

    if key_conflict == "0":
        return {
            "verdict": "判不定·同名同键重复候选", "gid": gid, "name": name,
            "sep_keys": "", "sep_n": 0, "evidence": evidence, "refs": refs,
            "confidence": "low", "missing": "同朝代同生卒同身份，本地无法区分是否重复条目",
        }
    if dyn_split and id_split:
        return {
            "verdict": "同名异人确认", "gid": gid, "name": name,
            "sep_keys": "朝代/身份", "sep_n": 2,
            "evidence": evidence, "refs": refs, "confidence": "high", "missing": "",
        }
    if dyn_split and year_split:
        return {
            "verdict": "同名异人旁证（朝代+生卒段）", "gid": gid, "name": name,
            "sep_keys": "朝代/生卒段", "sep_n": 2,
            "evidence": evidence, "refs": refs, "confidence": "medium", "missing": "",
        }
    if dyn_split:
        return {
            "verdict": "判不定·缺身份第二键", "gid": gid, "name": name,
            "sep_keys": "朝代", "sep_n": 1,
            "evidence": evidence, "refs": refs, "confidence": "low",
            "missing": "仅朝代一项可分，身份/籍贯空缺，缺第二规则键",
        }
    return {
        "verdict": "判不定·区分键不足", "gid": gid, "name": name,
        "sep_keys": "/".join(sep_keys), "sep_n": sep_n,
        "evidence": evidence, "refs": refs, "confidence": "low",
        "missing": "朝代不可分；仅 " + ("、".join(sep_keys) if sep_keys else "无") +
                   " 旁证，缺朝代/身份规则键",
    }


def review_year_conflict(row: list[str], main: dict[int, list[str]]) -> dict:
    """生卒矛盾逐条本地复核。

    口径:
      * 倒挂 / 超长: 无外部史传依据不重排年份 → 判不定，进未解；
      * 负数待核: 公元前负数约定与 L1 契约一致（公元前记负数，无公元 0 年）；
        本地仅校验 生≤卒（空年不否决），通过则记「约定成立·年份待史传核」；
        不通过则判不定。
    """
    kind, subject, detail, _names, refs = row[0], row[1], row[2], row[3], row[4]
    lines = _ref_lines(refs)
    b = d = None
    if lines and lines[0] in main:
        m = main[lines[0]]
        b = _year(m[COL_BIRTH])
        d = _year(m[COL_DEATH])
    evidence = f"{kind}: {detail}；锚点 {refs}"

    if kind in ("倒挂", "超长"):
        return {
            "verdict": "判不定·年份错位待史传核", "gid": f"year-{_hash8(subject + refs)}",
            "name": subject, "sep_keys": "", "sep_n": 0,
            "evidence": evidence, "refs": refs, "confidence": "low",
            "missing": "生卒倒挂/超长，本地无史传本传可校，不臆造年份",
        }
    # 负数待核
    if b == "INVALID" or d == "INVALID":
        return {
            "verdict": "判不定·年份畸形", "gid": f"year-{_hash8(subject + refs)}",
            "name": subject, "sep_keys": "", "sep_n": 0,
            "evidence": evidence, "refs": refs, "confidence": "low",
            "missing": "年份非数字，待校",
        }
    if b is not None and d is not None and b > d:
        return {
            "verdict": "判不定·负数倒挂", "gid": f"year-{_hash8(subject + refs)}",
            "name": subject, "sep_keys": "", "sep_n": 0,
            "evidence": evidence, "refs": refs, "confidence": "low",
            "missing": "公元前负数项下生年仍晚于卒年，待史传核",
        }
    return {
        "verdict": "约定成立·公元前负数（年份待史传核）",
        "gid": f"year-{_hash8(subject + refs)}", "name": subject,
        "sep_keys": "公元前负数约定", "sep_n": 1,
        "evidence": evidence, "refs": refs, "confidence": "low",
        "missing": "",
    }


# ── 未解台账分类 ──────────────────────────────────────────────────────────────

def bucket_of_reason(reason: str) -> str:
    return REASON_BUCKET.get(reason.strip(), "仅有无主候选")


def review_ledger() -> tuple[dict[str, int], dict[str, int], list[tuple[str, str, int]]]:
    """台账归桶。返回 (桶计数, 理由计数, 明细三元组)。"""
    bucket_n: dict[str, int] = {b: 0 for b in BUCKETS}
    reason_n: dict[str, int] = defaultdict(int)
    details: list[tuple[str, str, int]] = []
    for r in _read_rows(LEDGER):
        if len(r) < 4 or not r[0].strip() or r[0].strip() == "id":
            continue
        # 本轮自查追加的 people-review-* 条目不计入存量台账分类:
        # 它们的去向已在 person_disambiguated.tsv 留痕，避免自循环改变桶计数。
        if r[0].strip().startswith("people-review-"):
            continue
        reason = r[3].strip()
        bucket = bucket_of_reason(reason)
        bucket_n[bucket] += 1
        reason_n[reason] += 1
    for reason, n in sorted(reason_n.items(), key=lambda kv: (-kv[1], kv[0])):
        details.append((bucket_of_reason(reason), reason, n))
    return bucket_n, dict(reason_n), details


# ── 产物拼装 ──────────────────────────────────────────────────────────────────

def build() -> dict:
    main = _load_main()
    conflicts = _read_rows(CONFLICTS)
    groups = _read_rows(DUP_GROUPS)

    # 1. 冲突归档计数
    conflict_bucket: dict[str, int] = defaultdict(int)
    conflict_rows: list[list[str]] = []
    for r in conflicts:
        kind, subject, detail, members, refs = r[0], r[1], r[2], r[3], r[4]
        bucket = classify_conflict(kind)
        conflict_bucket[bucket] += 1
        conflict_rows.append(["conflict", bucket, kind, subject, detail, members, refs])

    # 2. 分组层归档
    group_bucket: dict[str, int] = defaultdict(int)
    group_sep = {"朝代": 0, "生年": 0, "卒年": 0, "身份": 0}
    group_rows: list[list[str]] = []
    same_name_pool: list[list[str]] = []
    year_group_pool: list[list[str]] = []
    for r in groups:
        gid, name, _mc, key_conflict, dynasty, birth, death, identity, refs, _note = (
            r[0], r[1], r[2], r[3], r[4], r[5], r[6], r[7], r[8],
            r[9] if len(r) > 9 else "")
        sep_keys, sep_n = group_separators(dynasty, birth, death, identity)
        for k in sep_keys:
            group_sep[k] += 1
        if key_conflict == "0":
            bucket = "重复条目（同名同键候选）"
            group_bucket[bucket] += 1
        else:
            bucket = "同名异人（同名异键候选）"
            group_bucket[bucket] += 1
            same_name_pool.append(r)
            if "/" in birth:
                year_group_pool.append(r)
        group_rows.append(["dup_group", bucket, gid, name,
                           f"朝代={dynasty};生={birth};卒={death};身份={identity}",
                           "/".join(sep_keys), refs])

    # 3. 消歧批次
    # 同名异人批次: 异键组按 gid 顺序取前 BATCH_SAME_NAME。
    same_batch = same_name_pool[:BATCH_SAME_NAME]
    # 生卒矛盾批次: 原始冲突 32 条 + 生年冲突分组补足到 BATCH_YEAR。
    raw_year = [r for r in conflicts if r[0] in ("倒挂", "超长", "负数待核")]
    year_remain = max(0, BATCH_YEAR - len(raw_year))
    # 同名批次已处理的组不再进生卒批次，避免同组两次判定、台账 gid 去重丢行。
    same_gids = {r[0] for r in same_batch}
    year_group_batch = [r for r in year_group_pool if r[0] not in same_gids][:year_remain]

    disamb: list[dict] = []
    unresolved_new: list[dict] = []

    for r in same_batch:
        v = review_group(r, main)
        v["batch"] = "same-name"
        disamb.append(v)
        if v["verdict"].startswith("判不定"):
            unresolved_new.append(v)

    for r in raw_year:
        v = review_year_conflict(r, main)
        v["batch"] = "year-conflict"
        disamb.append(v)
        if v["verdict"].startswith("判不定"):
            unresolved_new.append(v)
    for r in year_group_batch:
        v = review_group(r, main)
        v["batch"] = "year-conflict"
        disamb.append(v)
        if v["verdict"].startswith("判不定"):
            unresolved_new.append(v)

    resolved_n = sum(1 for v in disamb if not v["verdict"].startswith("判不定"))
    unresolved_n = len(unresolved_new)

    # 4. 台账分类
    bucket_n, reason_n, details = review_ledger()

    return {
        "main_n": len(main),
        "conflict_rows": conflict_rows,
        "conflict_bucket": dict(conflict_bucket),
        "group_rows": group_rows,
        "group_bucket": dict(group_bucket),
        "group_sep": group_sep,
        "disamb": disamb,
        "unresolved_new": unresolved_new,
        "resolved_n": resolved_n,
        "unresolved_n": unresolved_n,
        "bucket_n": bucket_n,
        "reason_n": reason_n,
        "details": details,
        "batch": {"same_name": len(same_batch), "year_raw": len(raw_year),
                  "year_group": len(year_group_batch), "year_total": len(raw_year) + len(year_group_batch)},
    }


# ── 写盘（仅本包产物 + 台账追加去重） ──────────────────────────────────────────

def compose_taxonomy(res: dict) -> str:
    lines = [
        "# 人物冲突归档明细（build-person-conflict-review.py 生成；只读回源锚点）",
        "# 列: layer\tbucket\tsource_key\tsubject\tdetail\tmembers\trefs",
    ]
    for row in res["conflict_rows"]:
        lines.append("\t".join(row))
    for row in res["group_rows"]:
        lines.append("\t".join(row))
    return "\n".join(lines) + "\n"


def compose_disamb(res: dict) -> str:
    lines = [
        "# 本轮高价值消歧判定（依据: 朝代/身份/生卒段至少两项可分 + 原文锚点）",
        "# 列: batch\tverdict\tgid\tname\tsep_keys\tevidence\trefs\tconfidence\tmissing",
    ]
    for v in res["disamb"]:
        lines.append("\t".join([
            v["batch"], v["verdict"], v["gid"], v["name"], v["sep_keys"],
            v["evidence"], v["refs"], v["confidence"], v["missing"],
        ]))
    return "\n".join(lines) + "\n"


def compose_unres_taxonomy(res: dict) -> str:
    lines = [
        "# 未解台账分类（people.tsv 按缺失字段归桶；建议次源供下一轮派单）",
        "# 列: bucket\traw_reason\tcount\tsuggested_next_sources",
    ]
    for bucket in BUCKETS:
        lines.append("\t".join([bucket, "（桶合计）", str(res["bucket_n"][bucket]),
                                NEXT_SOURCE[bucket]]))
    for bucket, reason, n in res["details"]:
        lines.append("\t".join([bucket, reason, str(n), NEXT_SOURCE[bucket]]))
    return "\n".join(lines) + "\n"


def compose_review_unres(unresolved_new: list[dict]) -> str:
    """判不定条目源表（11 列台账契约；collect 扫描后 sync 进 people.tsv）。"""
    lines = [
        "# 本轮人物冲突复核判不定条目（build-person-conflict-review.py 生成；源表，非台账）",
        "# id\tdomain\tsubject\tmissingFields\ttriedSources\tnextSources\tretryPolicy\tattempts\tlastAttemptUtc\tstatus\tnote",
    ]
    for v in unresolved_new:
        rid = f"people-review-{v['gid']}"
        if v["batch"] == "year-conflict":
            reason = "纪年歧义"
            next_bucket = "缺生卒"
        else:
            reason = "同名多指·一侧命中多人未消歧"
            next_bucket = "仅有无主候选"
        lines.append("\t".join([
            rid, "people", v["name"], reason,
            "local-derived|-|本轮本地分组键核对未通过第二区分键",
            NEXT_SOURCE[next_bucket],
            "weekly: 周更 CI 重试；连续三轮仍缺转人工核源",
            "0", "", "NEW", v["missing"] + "｜" + v["refs"],
        ]))
    return "\n".join(lines) + "\n"


def write_outputs(res: dict) -> int:
    PEOPLE_DIR.mkdir(parents=True, exist_ok=True)
    OUT_TAXONOMY.write_text(compose_taxonomy(res), encoding="utf-8")
    OUT_DISAMB.write_text(compose_disamb(res), encoding="utf-8")
    OUT_UNRES_TAXONOMY.write_text(compose_unres_taxonomy(res), encoding="utf-8")
    OUT_REVIEW_UNRES.write_text(compose_review_unres(res["unresolved_new"]), encoding="utf-8")
    return len(res["unresolved_new"])


def main() -> int:
    ap = argparse.ArgumentParser(description="落文人物冲突归档 / 消歧 / 未解分类")
    ap.add_argument("--check", action="store_true", help="字节一致则退出 0")
    args = ap.parse_args()

    res = build()

    if args.check:
        drift = []
        for path, expect in (
            (OUT_TAXONOMY, compose_taxonomy(res)),
            (OUT_DISAMB, compose_disamb(res)),
            (OUT_UNRES_TAXONOMY, compose_unres_taxonomy(res)),
            (OUT_REVIEW_UNRES, compose_review_unres(res["unresolved_new"])),
        ):
            if not path.exists():
                drift.append(f"{path.name}: 缺失")
                continue
            if path.read_text(encoding="utf-8") != expect:
                drift.append(f"{path.name}: 字节漂移")
        if drift:
            print("[check] " + "; ".join(drift))
            return 1
        print("[check] 四份产物与重算结果字节一致（幂等通过）")
        return 0

    appended = write_outputs(res)
    gate = (
        f"PERSON-REVIEW: OK（主表 {res['main_n']} / 冲突归档 {len(res['conflict_rows'])} / "
        f"分组归档 {len(res['group_rows'])} / 消歧批次 同名 {res['batch']['same_name']} + "
        f"生卒 {res['batch']['year_total']}（原始 {res['batch']['year_raw']} + 分组 "
        f"{res['batch']['year_group']}）/ 已判 {res['resolved_n']} / 判不定入源表 {appended}）"
    )
    print(gate)
    print("  冲突桶: " + "，".join(f"{k}={v}" for k, v in sorted(res["conflict_bucket"].items())))
    print("  分组桶: " + "，".join(f"{k}={v}" for k, v in sorted(res["group_bucket"].items())))
    print("  分组可分键交叉: " + "，".join(f"{k}={v}" for k, v in res["group_sep"].items()))
    print("  未解桶: " + "，".join(f"{k}={v}" for k, v in res["bucket_n"].items()))
    return 0


if __name__ == "__main__":
    sys.exit(main())
