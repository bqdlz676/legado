#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · world 汉名回填第二通道：Wikidata QLever 镜像（P1566 GeoNames ID 直连 joins）。

背景
  ``build-world-name-zh.py`` 已采尽 GeoNames ``alternateNamesV2`` 的 zh 别名通道；
  ``dbpedia-sparql`` / ``geonames-alt-name`` 两轮后，剩余未解条目以海外小镇/聚落为主。
  本通道经 QLever 第三方 Wikidata 索引（CC0 事实层），按 **P1566（GeoNames ID）精确
  直连**取实体的 ``rdfs:label@zh*``，不做英文名模糊消歧，避免名称碰撞。

口径纪律
  - 身份锚定：``?q wdt:P1566 ?gid``，gid 即本地主表 geonameid；不用 label 反查实体。
  - 语区白名单：``zh / zh-Hans / zh-CN / zh-TW / zh-Hant``；其余语区不进旁表。
  - 国别约束：实体 ``P17→P297`` ISO alpha-2 与本地主表 ``country`` 比对；不一致剔除；
    实体无国别属性（cc_unknown）按保守原则保留，留痕待二次复核（沿用 DBpedia 轮口径）。
  - 多实体消歧：同一 gid 命中 ≥2 个 QID 时，仅当各家简体汉名一致才保留；否则剔除。
  - 文本过滤：须含 CJK；剔除括号消歧后缀；剔除标签即英文（无翻译）；剔除单字。
  - 繁简：主名经 zhconv 转简体；繁体/异写进别名列，``;`` 分隔。
  - 幂等：既有旁表行字节不动，仅尾部追加新 id；已存在 id 不覆写、不重复追加。
  - 本脚本**不写** ``world_unresolved.tsv``、域台账、``_index.json``、``data_manifest.json``；
    销账与索引/manifest 登记留待收口统一跑（并发隔离红线）。

网络纪律（--fetch）
  - 并发 1（串行批次）；批间间隔 1.2s；单请求超时 25s；429/超时按 3/6/9/12/15s 退避重试。
  - 单批 VALUES ≤100 个 gid；响应为 SPARQL JSON，体量远低于 50MB 上限。
  - 缓存 JSONL 落盘可断点续传：重跑只补缓存缺失的 gid。

用法（仓库根）
  python3 data_scripts/build-world-name-zh-qlever-20261207.py --fetch   # 拉 QLever 入离线缓存
  python3 data_scripts/build-world-name-zh-qlever-20261207.py          # 按缓存装配旁表
  python3 data_scripts/build-world-name-zh-qlever-20261207.py --check # 只读复核，不写产物
"""
from __future__ import annotations

import argparse
import json
import re
import sys
import time
import urllib.parse
import urllib.request
from pathlib import Path

try:
    from zhconv import convert as zh_convert
except ImportError:  # pragma: no cover
    zh_convert = None

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
WORLD_DIR = ASSETS / "map" / "world"
SIDE_TSV = WORLD_DIR / "world_name_zh.tsv"
UNRES_TSV = WORLD_DIR / "world_unresolved.tsv"
CACHE_DIR = ROOT / "data_scripts" / "_cache" / "wikidata-qlever-20261207"
ENTITY_CACHE = CACHE_DIR / "entities.jsonl"
DROPPED = CACHE_DIR / "dropped.jsonl"
SUMMARY = CACHE_DIR / "summary.json"
STATE_FILE = CACHE_DIR / "state.json"

EP = "https://qlever.dev/api/wikidata"
UA = "luowen-data-builder/1.0 (world zh names via wikidata qlever mirror)"
SRC_PREFIX = "wikidata-qlever:"
MAIN_TABLES = ["world_city.tsv", "world_admin1.tsv", "world_country.tsv"]

BATCH = 100
# 限流红线（2026-12-07 紧急约束）：并发严格 1；单请求间隔 ≥3s，宁可慢不可触发限流。
INTERVAL_S = 3.0
TIMEOUT_S = 25
# 瞬断（连接重置/超时）指数退避：5→10→20→40s；连续 3 批失败即停本轮，留待续跑。
TRANSIENT_BACKOFF = [5, 10, 20, 40]
TRANSIENT_FAIL_STOP = 3
RATE_LIMIT_STATUSES = {403, 429}
RATE_LIMIT_MARKS = ("rate limit", "ratelimit", "too many requests",
                    "budget", "429", "403")
ZH_LANGS = {"zh", "zh-Hans", "zh-CN", "zh-TW", "zh-Hant"}
LANG_TIER = {"zh-Hans": 1, "zh-CN": 1, "zh": 2, "zh-Hant": 3, "zh-TW": 3}

CJK_RE = re.compile(r"[一-鿿]")
BRACKET_RE = re.compile(r"[（(]")
LATIN_RE = re.compile(r"[A-Za-z0-9]")

PREFIX_SPARQL = """PREFIX wd: <http://www.wikidata.org/entity/>
PREFIX wdt: <http://www.wikidata.org/prop/direct/>
PREFIX rdfs: <http://www.w3.org/2000/01/rdf-schema#>
"""


# --------------------------------------------------------------------------- #
# 本地表读取
# --------------------------------------------------------------------------- #

def _rows(path: Path) -> list[list[str]]:
    out: list[list[str]] = []
    for line in path.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        out.append(line.split("\t"))
    return out


def load_local() -> tuple[dict[str, dict], dict[str, list[str]]]:
    """返回 main{gid: {cc, table}} 与 unres[{gid: row}]。"""
    main: dict[str, dict] = {}
    for fname in MAIN_TABLES:
        for r in _rows(WORLD_DIR / fname):
            gid = r[0].strip()
            if not gid:
                continue
            cc = r[1].strip() if len(r) > 1 else ""
            main.setdefault(gid, {"cc": cc, "table": fname})
    unres: dict[str, list[str]] = {}
    for r in _rows(UNRES_TSV):
        unres[r[0].strip()] = r
    return main, unres


def load_side_ids() -> set[str]:
    if not SIDE_TSV.is_file():
        return set()
    return {r[0].strip() for r in _rows(SIDE_TSV)}


# --------------------------------------------------------------------------- #
# QLever 拉取（并发 1；≥3s 间隔；429/403 立即停本轮；断点续传）
# --------------------------------------------------------------------------- #

class RateLimited(Exception):
    """命中限流信号（403/429 或预算/限流文案）：立即停本轮，不猛拉重试。"""


def _is_rate_limited(status: int | None, body: str) -> bool:
    if status in RATE_LIMIT_STATUSES:
        return True
    low = body.lower()
    return any(m in low for m in RATE_LIMIT_MARKS)


def sparql_query(gids: list[str]) -> tuple[dict, int]:
    vals = " ".join(f'"{g}"' for g in gids)
    query = PREFIX_SPARQL + f"""SELECT ?gid ?q ?label ?lang ?iso ?inst WHERE {{
  VALUES ?gid {{ {vals} }}
  ?q wdt:P1566 ?gid .
  OPTIONAL {{ ?q rdfs:label ?label
    FILTER(LANG(?label) IN ("zh","zh-Hans","zh-CN","zh-TW","zh-Hant")) }}
  OPTIONAL {{ ?q wdt:P17 ?c . ?c wdt:P297 ?iso }}
  OPTIONAL {{ ?q wdt:P31 ?inst }}
}}"""
    url = EP + "?" + urllib.parse.urlencode({"query": query})
    req = urllib.request.Request(url, headers={
        "User-Agent": UA, "Accept": "application/sparql-results+json"})
    try:
        with urllib.request.urlopen(req, timeout=TIMEOUT_S) as resp:
            body = resp.read().decode("utf-8")
            status = resp.status
    except urllib.error.HTTPError as exc:
        body = exc.read().decode("utf-8", errors="ignore") if exc.fp else ""
        if exc.code in RATE_LIMIT_STATUSES or _is_rate_limited(exc.code, body):
            raise RateLimited(f"HTTP {exc.code}：{body[:120]}")
        raise
    if _is_rate_limited(status, body):
        raise RateLimited(f"HTTP {status} 限流文案：{body[:120]}")
    return json.loads(body), status


def _write_state(state: dict) -> None:
    STATE_FILE.write_text(json.dumps(state, ensure_ascii=False, indent=2) + "\n",
                          encoding="utf-8")


def fetch(candidates: list[str], max_batches: int | None = None) -> dict[str, dict]:
    """串行批次拉取；边拉边写缓存 JSONL；限流/连续瞬断即停本轮，留待续跑。"""
    import datetime
    CACHE_DIR.mkdir(parents=True, exist_ok=True)
    cached: dict[str, dict] = {}
    if ENTITY_CACHE.is_file():
        for line in ENTITY_CACHE.read_text(encoding="utf-8").splitlines():
            if line.strip():
                rec = json.loads(line)
                cached[rec["gid"]] = rec
    todo = [g for g in candidates if g not in cached]
    print(f"[fetch] 候选 {len(candidates)}；缓存已有 {len(candidates) - len(todo)}；"
          f"待拉 {len(todo)}；间隔 {INTERVAL_S}s；并发 1")

    agg: dict[str, dict] = cached
    requests = 0
    rate_signals = 0
    consecutive_fail = 0
    state: dict[str, object] = {
        "status": "running", "interval_s": INTERVAL_S, "concurrency": 1,
        "requests": 0, "rate_limit_signals": 0, "cached_gids": len(agg),
        "updatedUtc": datetime.datetime.now(datetime.timezone.utc).strftime(
            "%Y-%m-%dT%H:%M:%SZ"),
    }
    batches = (len(todo) + BATCH - 1) // BATCH
    if max_batches is not None:
        batches = min(batches, max_batches)

    with ENTITY_CACHE.open("a", encoding="utf-8") as buf:
        for bi in range(batches):
            batch = todo[bi * BATCH:(bi + 1) * BATCH]
            try:
                data, _status = sparql_query(batch)
                requests += 1
                consecutive_fail = 0
            except RateLimited as exc:
                rate_signals += 1
                state.update({"status": "paused-rate-limited", "requests": requests,
                              "rate_limit_signals": rate_signals,
                              "cached_gids": len(agg), "last_error": str(exc),
                              "updatedUtc": datetime.datetime.now(
                                  datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")})
                _write_state(state)
                print(f"[fetch] 命中限流信号，立即停本轮：{exc}；已缓存 {len(agg)}，断点可续",
                      file=sys.stderr)
                return agg
            except Exception as exc:  # 瞬断指数退避；连续失败达阈值即停本轮
                consecutive_fail += 1
                wait = TRANSIENT_BACKOFF[min(consecutive_fail - 1,
                                             len(TRANSIENT_BACKOFF) - 1)]
                print(f"  [fetch] 瞬断 {consecutive_fail}/{TRANSIENT_FAIL_STOP}：{exc}；"
                      f"{wait}s 后退避", file=sys.stderr)
                if consecutive_fail >= TRANSIENT_FAIL_STOP:
                    state.update({"status": "paused-network", "requests": requests,
                                  "rate_limit_signals": rate_signals,
                                  "cached_gids": len(agg), "last_error": str(exc),
                                  "updatedUtc": datetime.datetime.now(
                                      datetime.timezone.utc).strftime(
                                          "%Y-%m-%dT%H:%M:%SZ")})
                    _write_state(state)
                    print("[fetch] 连续瞬断达阈值，停本轮，留待续跑", file=sys.stderr)
                    return agg
                time.sleep(wait)
                continue

            batch_rec: dict[str, dict] = {}
            for b in data["results"]["bindings"]:
                gid = b["gid"]["value"]
                qid = b["q"]["value"].rsplit("/", 1)[-1]
                label = b.get("label", {}).get("value", "")
                lang = b.get("label", {}).get("xml:lang", "")
                iso = b.get("iso", {}).get("value", "")
                inst = b.get("inst", {}).get("value", "").rsplit("/", 1)[-1]
                rec = batch_rec.setdefault(gid, {"gid": gid, "qids": {}, "iso": set(),
                                                  "insts": set(), "labels": []})
                rec["qids"].setdefault(qid, [])
                if label:
                    rec["labels"].append({"qid": qid, "label": label, "lang": lang})
                    rec["qids"][qid].append(label)
                if iso:
                    rec["iso"].add(iso.upper())
                if inst:
                    rec["insts"].add(inst)
            for gid, rec in batch_rec.items():
                rec["iso"] = sorted(rec["iso"])
                rec["insts"] = sorted(rec["insts"])
                rec["qids"] = {q: v for q, v in rec["qids"].items()}
                agg[gid] = rec
                buf.write(json.dumps(rec, ensure_ascii=False) + "\n")
            # 无实体命中的 gid 写 NONE 哨兵，续跑不重复询问。
            for gid in batch:
                if gid not in batch_rec:
                    sentinel = {"gid": gid, "none": True}
                    agg[gid] = sentinel
                    buf.write(json.dumps(sentinel, ensure_ascii=False) + "\n")
            buf.flush()
            print(f"  [fetch] 批次 {bi + 1}/{batches}：{len(batch)} gid，累计缓存 {len(agg)}")
            time.sleep(INTERVAL_S)

    state.update({"status": "completed" if len(todo) <= batches * BATCH else "paused-resume",
                  "requests": requests, "rate_limit_signals": rate_signals,
                  "cached_gids": len(agg),
                  "updatedUtc": datetime.datetime.now(datetime.timezone.utc).strftime(
                      "%Y-%m-%dT%H:%M:%SZ")})
    _write_state(state)
    return agg


# --------------------------------------------------------------------------- #
# 过滤与装配
# --------------------------------------------------------------------------- #

def _simp(s: str) -> str:
    if zh_convert is not None:
        return zh_convert(s, "zh-cn")
    return s


def accept(rec: dict, cc_local: str, en_name: str) -> tuple[bool, str, dict]:
    """返回 (是否采纳, 剔除原因, 装配行 dict)。"""
    labels = rec.get("labels", [])
    zh = [x for x in labels if x["lang"] in ZH_LANGS or not x["lang"]]
    if not zh:
        return False, "无 zh 语区标签", {}

    # 主名排序：语区层级 → 原标签；同实体多语区取最优。
    zh.sort(key=lambda x: (LANG_TIER.get(x["lang"], 9), x["label"]))
    by_qid: dict[str, list[str]] = {}
    for x in zh:
        by_qid.setdefault(x["qid"], []).append(x["label"])

    # 多 QID 一致性：各家简体主名必须相同，否则身份有歧义。
    simp_per_qid = {q: _simp(labs[0]) for q, labs in by_qid.items()}
    if len(set(simp_per_qid.values())) > 1:
        return False, "多实体汉名不一致", {}

    primary_raw = zh[0]["label"]
    primary = _simp(primary_raw)

    if not CJK_RE.search(primary):
        return False, "标签无 CJK", {}
    if LATIN_RE.search(primary):
        return False, "标签含拉丁字母/数字", {}
    if BRACKET_RE.search(primary):
        return False, "含括号消歧后缀", {}
    if len(primary) < 2:
        return False, "单字标签", {}
    if primary.strip().lower() == en_name.strip().lower():
        return False, "标签即英文未译", {}

    iso = {x.upper() for x in rec.get("iso", [])}
    cc_status = "ok"
    if iso:
        if cc_local and cc_local.upper() not in iso:
            return False, f"国别碰撞 {cc_local} vs {','.join(sorted(iso))}", {}
    else:
        cc_status = "unknown"

    aliases: list[str] = []
    seen = {primary}
    for x in zh[1:]:
        sim = _simp(x["label"])
        if sim not in seen and x["label"] != primary_raw:
            aliases.append(x["label"])
            seen.add(sim)

    qid = zh[0]["qid"]
    row = {
        "id": rec["gid"],
        "name_zh": primary,
        "aliases": ";".join(aliases),
        "lang": "zh",
        "is_preferred": "",
        "source": SRC_PREFIX + qid,
        "qid": qid,
        "cc_status": cc_status,
    }
    return True, "", row


def assemble(cache: dict[str, dict], main: dict[str, dict],
             side_ids: set[str]) -> tuple[list[dict], list[dict]]:
    accepted: list[dict] = []
    dropped: list[dict] = []
    for gid, rec in sorted(cache.items(), key=lambda kv: int(kv[0]) if kv[0].isdigit() else 0):
        if gid in side_ids:
            continue
        info = main.get(gid)
        if not info:
            dropped.append({"gid": gid, "reason": "主表无此行"})
            continue
        en_name = ""
        ok, reason, row = accept(rec, info["cc"], en_name)
        if ok:
            accepted.append(row)
        else:
            dropped.append({"gid": gid, "reason": reason,
                            "qids": list(rec.get("qids", {}).keys())})
    return accepted, dropped


def write_side(accepted: list[dict]) -> int:
    """尾部追加新 id；既有行字节不动。返回新增条数。"""
    existing = load_side_ids()
    fresh = [r for r in accepted if r["id"] not in existing]
    if not fresh:
        return 0
    tmp = SIDE_TSV.with_suffix(".tsv.tmp")
    # 读既有全文（保留原行序与字节），尾部追加。
    lines = SIDE_TSV.read_text(encoding="utf-8").splitlines()
    with tmp.open("w", encoding="utf-8", newline="") as f:
        for line in lines:
            f.write(line + "\n")
        for r in fresh:
            f.write("\t".join([r["id"], r["name_zh"], r["aliases"], r["lang"],
                               r["is_preferred"], r["source"]]) + "\n")
    tmp.replace(SIDE_TSV)
    return len(fresh)


def verify(cache: dict[str, dict], main: dict[str, dict]) -> list[str]:
    """只读复核：旁表 wikidata-qlever 行须能回源缓存通过过滤。"""
    problems: list[str] = []
    side_rows = _rows(SIDE_TSV)
    n = 0
    for r in side_rows:
        if len(r) < 6 or not r[5].startswith(SRC_PREFIX):
            continue
        n += 1
        gid, name_zh, _aliases, _lang, _pref, source = r[:6]
        rec = cache.get(gid)
        if not rec:
            problems.append(f"{gid}: 缓存无记录（{source}）")
            continue
        info = main.get(gid, {"cc": ""})
        ok, reason, row = accept(rec, info["cc"], "")
        if not ok:
            problems.append(f"{gid}: 复核未过（{reason}）")
            continue
        if row["name_zh"] != name_zh:
            problems.append(f"{gid}: 汉名不符（{name_zh} vs {row['name_zh']}）")
        if row["source"] != source:
            problems.append(f"{gid}: 源锚不符（{source} vs {row['source']}）")
    print(f"[check] wikidata-qlever 旁表行：{n}")
    return problems


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="world 汉名 QLever 通道回填")
    ap.add_argument("--fetch", action="store_true", help="联网拉取 QLever 入离线缓存")
    ap.add_argument("--check", action="store_true", help="只读复核，不写产物")
    ap.add_argument("--max-batches", type=int, default=None,
                    help="本轮最多拉多少批（断点续跑限流保护）")
    args = ap.parse_args(argv)

    main, unres = load_local()
    side_ids = load_side_ids()
    candidates = [g for g in unres if g in main and g not in side_ids]
    print(f"[local] 未解 {len(unres)}；主表在册 {len(main)}；旁表已有 {len(side_ids)}；"
          f"待补候选 {len(candidates)}")

    if args.fetch:
        fetch(candidates, max_batches=args.max_batches)
        return 0

    if not ENTITY_CACHE.is_file():
        print("FAIL: 缓存缺失，先跑 --fetch", file=sys.stderr)
        return 2

    cache: dict[str, dict] = {}
    for line in ENTITY_CACHE.read_text(encoding="utf-8").splitlines():
        if line.strip():
            rec = json.loads(line)
            if not rec.get("none"):
                cache[rec["gid"]] = rec

    if args.check:
        problems = verify(cache, main)
        if problems:
            print("QLEVER-ZH-CHECK: FAIL")
            for p in problems[:30]:
                print("  ✗ " + p)
            return 1
        print("QLEVER-ZH-CHECK: PASS")
        return 0

    accepted, dropped = assemble(cache, main, side_ids)
    added = write_side(accepted)

    CACHE_DIR.mkdir(parents=True, exist_ok=True)
    with DROPPED.open("w", encoding="utf-8") as f:
        for d in dropped:
            f.write(json.dumps(d, ensure_ascii=False) + "\n")
    summary = {
        "candidates": len(candidates),
        "cache_records": len(cache),
        "accepted": len(accepted),
        "added": added,
        "dropped": len(dropped),
        "drop_reasons": {},
    }
    for d in dropped:
        summary["drop_reasons"][d["reason"]] = summary["drop_reasons"].get(d["reason"], 0) + 1
    SUMMARY.write_text(json.dumps(summary, ensure_ascii=False, indent=2) + "\n",
                       encoding="utf-8")
    print("QLEVER-ZH-BUILD: PASS")
    print(json.dumps(summary, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
