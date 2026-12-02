#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""未解条目机器重试脚本（数据获取铁律机器底座，第三节）。

逐条按台账 ``nextSources`` 里的 URL 做**真实探测**（不是假装）：
- HEAD 优先；源不支持 HEAD（405/403/连接异常）再 GET 前 4KB；
- 超时 8 秒；UA 带本脚本标识；只取前 4KB 做可解析性判断。

探测结果回写台账：
- 通且有可解析内容 → ``status=SOLVED-CANDIDATE``，取回片段落
  ``_unresolved/_evidence/<id>.txt`` 供人工/下一轮核对；**绝不自动改各包主数据**；
- 通但无有效内容 → ``status=STILL-MISSING``，该源从 ``nextSources`` 移到 ``triedSources``；
- 全源失败 → ``status=SOURCE-DEAD``，note 写「所有源失效，需换域外源」；
- ``retryPolicy=manual`` 的条目不自动跑，只进统计（status=MANUAL）。

约束：
- 纯标准库；不编译；不回写各包主数据；``dict.tsv`` 归 R4 在飞流水线，本脚本不读写。
- ``--dry-run`` 只出探测计划，不落盘、不写证据、不写日志。
- 离线环境（``LEGADO_DATA_OFFLINE=1``）跳过联网探测，只统计跳过。

用法（仓库根）：
  python3 data_scripts/retry-unresolved.py [--domain people] [--limit 200]
                                          [--dry-run] [--since 2026-11-01T00:00:00Z]
"""
from __future__ import annotations

import argparse
import datetime
import os
import re
import sys
import urllib.error
import urllib.request

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
UNRESOLVED_DIR = os.path.join(ASSETS_DIR, "_unresolved")
EVIDENCE_DIR = os.path.join(UNRESOLVED_DIR, "_evidence")
RETRY_LOG = os.path.join(UNRESOLVED_DIR, "_retry_log.tsv")

COLUMNS = ["id", "domain", "subject", "missingFields", "triedSources",
           "nextSources", "retryPolicy", "attempts", "lastAttemptUtc",
           "status", "note"]

# dict.tsv 由 R4 在飞流水线独占管理，本脚本不探测、不回写。
READONLY_DOMAINS = {"dict"}

UA = "Legado-DataRetry/1.0 (+data_scripts/retry-unresolved.py; data-getting iron rule)"
TIMEOUT = 8
FETCH_BYTES = 4096
SKIP_STATUSES = {"SOURCE-DEAD"}  # 源已失效的条目等换域外源，不在自动轮里空转


def clean(cell: str) -> str:
    return (cell or "").replace("\t", " ").replace("\r", " ").replace("\n", " ").strip()


def parse_triples(cell: str) -> list[tuple[str, str, str]]:
    out: list[tuple[str, str, str]] = []
    for part in (cell or "").split(";"):
        part = part.strip()
        if not part:
            continue
        if "|" in part:
            pieces = part.split("|", 2)
            name, url, result = (pieces + ["", "", ""])[:3]
        else:
            name, url, result = part, "-", "pending"
        out.append((clean(name), clean(url) or "-", clean(result)))
    return out


def fmt_triples(triples: list[tuple[str, str, str]]) -> str:
    return ";".join(f"{n}|{u}|{r}" for n, u, r in triples)


def load_registry(domain: str) -> dict[str, dict]:
    path = os.path.join(UNRESOLVED_DIR, domain + ".tsv")
    rows: dict[str, dict] = {}
    if not os.path.exists(path):
        return rows
    with open(path, encoding="utf-8", errors="ignore") as f:
        for raw in f:
            line = raw.rstrip("\n")
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            cols = line.split("\t")
            if len(cols) < len(COLUMNS) or cols[0] == "id":
                continue
            rows[cols[0]] = dict(zip(COLUMNS, cols))
    return rows


def save_registry(domain: str, rows: dict[str, dict]) -> None:
    path = os.path.join(UNRESOLVED_DIR, domain + ".tsv")
    tmp = path + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        f.write(f"# {domain} 域未解台账（collect 汇总 + retry 回写状态；schema 见 README.md）\n")
        f.write("\t".join(COLUMNS) + "\n")
        for id_ in sorted(rows):
            f.write("\t".join(clean(rows[id_].get(c, "")) for c in COLUMNS) + "\n")
    os.replace(tmp, path)


def probe(url: str) -> dict:
    """真实探测一个 URL。返回 {reachable, httpStatus, kind, snippet, error}。

    kind: candidate=有可解析内容 / empty=通但无有效内容 / fail=不可达或 4xx/5xx。
    """
    result = {"reachable": False, "httpStatus": 0, "kind": "fail",
              "snippet": "", "error": ""}
    if not url or url == "-" or not url.startswith(("http://", "https://")):
        result["error"] = "非 http(s) URL，跳过探测"
        return result

    def _read_body(resp) -> str:
        body = resp.read(FETCH_BYTES)
        return body.decode("utf-8", errors="ignore")

    # 先 HEAD；不支持 HEAD 或连接异常再 GET 前 4KB。
    for method in ("HEAD", "GET"):
        req = urllib.request.Request(url, method=method, headers={"User-Agent": UA})
        try:
            with urllib.request.urlopen(req, timeout=TIMEOUT) as resp:
                result["reachable"] = True
                result["httpStatus"] = getattr(resp, "status", 200)
                ctype = resp.headers.get("Content-Type", "")
                clength = resp.headers.get("Content-Length")
                snippet = _read_body(resp) if method == "GET" else ""
                if method == "HEAD":
                    # HEAD 无正文：有 Content-Length 且 >0 视为可达有内容；
                    # 拿不到长度时退一步用 GET 复核。
                    if clength is None:
                        continue
                    if int(clength) <= 0:
                        result["kind"] = "empty"
                    else:
                        result["kind"] = "candidate"
                    return result
                if snippet.strip():
                    result["kind"] = "candidate"
                    result["snippet"] = snippet[:FETCH_BYTES]
                else:
                    result["kind"] = "empty"
                return result
        except urllib.error.HTTPError as e:
            result["httpStatus"] = e.code
            if e.code in (405, 403) and method == "HEAD":
                continue  # 源拒 HEAD，换 GET
            result["error"] = f"HTTP {e.code}"
            return result
        except (urllib.error.URLError, TimeoutError, OSError) as e:
            result["error"] = f"{type(e).__name__}: {e}"
            if method == "HEAD":
                continue
            return result
    result["error"] = "探测未返回有效响应"
    return result


def evidence_path(entry_id: str) -> str:
    safe = re.sub(r"[^\w.-]+", "_", entry_id)
    return os.path.join(EVIDENCE_DIR, safe + ".txt")


def write_evidence(row: dict, source: tuple[str, str, str], probe_result: dict) -> None:
    os.makedirs(EVIDENCE_DIR, exist_ok=True)
    path = evidence_path(row["id"])
    with open(path, "w", encoding="utf-8") as f:
        f.write(f"# 重试证据：{row['id']}\n")
        f.write(f"# 域：{row['domain']}　对象：{row['subject']}\n")
        f.write(f"# 候选源：{source[0]}　{source[1]}\n")
        f.write(f"# 探测时间(UTC)：{datetime.datetime.now(datetime.timezone.utc).isoformat(timespec='seconds')}\n")
        f.write(f"# HTTP 状态：{probe_result['httpStatus']}\n")
        f.write("\n")
        f.write(probe_result["snippet"] or "(HEAD 可达，无正文片段；请按源名/URL 人工复核)")
        f.write("\n")


def retry_one(row: dict, offline: bool) -> str:
    """重试单条；返回结果类别 solved / still / dead / manual。"""
    policy = row.get("retryPolicy", "")
    if policy.startswith("manual"):
        row["status"] = "MANUAL"
        return "manual"

    next_sources = parse_triples(row.get("nextSources", ""))
    # 只有 http(s) 源进入真实探测；本地派生源（URL=-）直接记已试，不算源失效。
    url_sources = [s for s in next_sources if s[1].startswith(("http://", "https://"))]
    local_sources = [s for s in next_sources if not s[1].startswith(("http://", "https://"))]
    if not url_sources:
        # 只有本地派生源，无可探测 URL：记仍缺，等对应包流水线消化。
        row["status"] = "STILL-MISSING"
        row["note"] = (row.get("note", "") + "；无可探测 URL 候选源").strip("；")
        return "still"

    if offline:
        return "skipped"

    tried = parse_triples(row.get("triedSources", ""))
    for s in local_sources:
        tried.append((s[0], "-", "local"))
    remaining: list[tuple[str, str, str]] = []
    candidate: tuple[str, str, str] | None = None
    candidate_probe: dict | None = None
    all_failed = True

    for source in url_sources:
        res = probe(source[1])
        tried.append((source[0], source[1], res["kind"]))
        if res["kind"] == "candidate":
            candidate, candidate_probe = source, res
            all_failed = False
            break
        if res["kind"] == "empty":
            all_failed = False  # 源可达，只是没有效内容，不算源失效
        else:
            remaining.append(source)

    if candidate is not None:
        write_evidence(row, candidate, candidate_probe or {})
        row["status"] = "SOLVED-CANDIDATE"
        row["triedSources"] = fmt_triples(tried)
        row["nextSources"] = fmt_triples(remaining)
        return "solved"

    if all_failed:
        row["status"] = "SOURCE-DEAD"
        row["note"] = (row.get("note", "") + "；所有源失效，需换域外源").strip("；")
    else:
        row["status"] = "STILL-MISSING"
    row["triedSources"] = fmt_triples(tried)
    row["nextSources"] = fmt_triples(remaining)
    return "dead" if all_failed else "still"


def append_log(domain: str, scanned: int, solved: int, still: int,
               dead: int, manual: int, note: str) -> None:
    new = not os.path.exists(RETRY_LOG)
    with open(RETRY_LOG, "a", encoding="utf-8") as f:
        if new:
            f.write("timeUtc\tdomain\tscanned\tsolved\tstill\tdead\tmanual\tnote\n")
        f.write("\t".join([
            datetime.datetime.now(datetime.timezone.utc).isoformat(timespec="seconds"),
            domain, str(scanned), str(solved), str(still), str(dead), str(manual), note,
        ]) + "\n")


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="未解条目机器重试（铁律底座）")
    parser.add_argument("--domain", default=None, help="只处理指定域")
    parser.add_argument("--limit", type=int, default=200, help="本轮最多探测条目数")
    parser.add_argument("--dry-run", action="store_true", help="只出计划，不落盘")
    parser.add_argument("--since", default=None, help="只重测 lastAttemptUtc 早于该 ISO 时间的条目")
    args = parser.parse_args(argv)

    offline = os.environ.get("LEGADO_DATA_OFFLINE", "0") == "1"
    domains = [args.domain] if args.domain else [
        d[:-4] for d in os.listdir(UNRESOLVED_DIR)
        if d.endswith(".tsv") and not d.startswith("_")
    ]
    domains = [d for d in sorted(domains) if d not in READONLY_DOMAINS]

    totals = {"scanned": 0, "solved": 0, "still": 0, "dead": 0, "manual": 0, "skipped": 0}
    plan_lines: list[str] = []

    for domain in domains:
        rows = load_registry(domain)
        selected: list[dict] = []
        for row in rows.values():
            if row.get("status") in SKIP_STATUSES:
                continue
            if args.since and row.get("lastAttemptUtc", "") >= args.since:
                continue
            selected.append(row)
        selected.sort(key=lambda r: r["id"])

        scanned = solved = still = dead = manual = 0
        for row in selected:
            if totals["scanned"] >= args.limit:
                break
            if row.get("retryPolicy", "").startswith("manual"):
                manual += 1
                totals["manual"] += 1
                if not args.dry_run:
                    row["status"] = "MANUAL"
                continue
            totals["scanned"] += 1
            scanned += 1
            if args.dry_run:
                plan_lines.append(f"  · [{domain}] {row['id']} → "
                                  + "; ".join(s[1] for s in parse_triples(row.get("nextSources", ""))))
                continue
            outcome = retry_one(row, offline)
            if outcome == "solved":
                solved += 1
                totals["solved"] += 1
            elif outcome == "still":
                still += 1
                totals["still"] += 1
            elif outcome == "dead":
                dead += 1
                totals["dead"] += 1
            else:
                totals["skipped"] += 1

        if not args.dry_run:
            save_registry(domain, rows)
            append_log(domain, scanned, solved, still, dead, manual,
                      "offline" if offline else "auto-retry")

    if args.dry_run:
        print("RETRY-UNRESOLVED: DRY-RUN（计划条目 %d；不落盘）" % totals["scanned"])
        for line in plan_lines[: args.limit]:
            print(line)
        return 0

    print(f"RETRY-UNRESOLVED: DONE（域 {len(domains)} / 条目 {totals['scanned']} / "
          f"新解 {totals['solved']} / 仍缺 {totals['still']} / 源失效 {totals['dead']}）")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
