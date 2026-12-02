#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""未解条目机器重试（W321 / D-16 脚本层底座，按 retryPolicy 出本轮计划）。

职责：
- 读取 ``_unresolved/`` 各域台账，按 ``retryPolicy`` 与当前状态判定本轮该重试哪些条目；
- **默认干跑：不联网、不落盘、不写任何回执**；``--apply`` 才真实探测；
- ``--apply`` 的写动作被限制在 ``_unresolved/_evidence/`` 回执目录内：
  逐条回执写 lastTry 时间与判定结果（新解 SOLVED-CANDIDATE / 仍缺 STILL-MISSING /
  源失效 SOURCE-DEAD / 人工 MANUAL）；**绝不回写任何台账 tsv，绝不改各包主数据**。

策略口径：
- ``weekly``：周更 CI 自动重试，进入本轮计划；
- ``on-source-change``：候选源内容变更时才重核；本轮列入计划但备注触发条件；
- ``manual``：不自动探测，只进统计（status=MANUAL）；
- 策略枚举非法：告警计入 policy-unknown，不自动探测（避免按未知策略乱动）；
- 状态排除：``SOURCE-DEAD``（等换域外源）、``SOLVED-CANDIDATE``（待人工复核）、
  ``MANUAL``（人工挂起）不在自动轮里空转。

探测口径（沿用既有底座）：HEAD 优先；源拒 HEAD（405/403）或连接异常再 GET 前 4KB；
超时 8 秒；UA 带本脚本标识；只取前 4KB 做可解析性判断。离线环境
（``LEGADO_DATA_OFFLINE=1``）跳过联网探测，只统计跳过。

纯标准库；不编译；不做 git 写操作。

用法（仓库根）：
  python3 data_scripts/retry-unresolved.py                 # 默认干跑，只出计划
  python3 data_scripts/retry-unresolved.py --dry-run        # 显式干跑（同上）
  python3 data_scripts/retry-unresolved.py --apply [--limit 200]
  python3 data_scripts/retry-unresolved.py --domain people --since 2026-11-01T00:00:00Z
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

COLUMNS = ["id", "domain", "subject", "missingFields", "triedSources",
           "nextSources", "retryPolicy", "attempts", "lastAttemptUtc",
           "status", "note"]

# dict.tsv 由 R4 在飞流水线独占管理，本脚本不探测、不回写。
READONLY_DOMAINS = {"dict"}

POLICY_ENUMS = {"weekly", "on-source-change", "manual"}
# 这些状态不在自动重试轮里空转。
SKIP_STATUSES = {"SOURCE-DEAD", "SOLVED-CANDIDATE", "MANUAL"}

UA = "Legado-DataRetry/1.0 (+data_scripts/retry-unresolved.py; data-getting iron rule)"
TIMEOUT = 8
FETCH_BYTES = 4096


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


def policy_enum(policy: str) -> str:
    """取 retryPolicy 冒号前的枚举名；空串返回空串。"""
    return policy.split(":", 1)[0].strip()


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
            if cols[0] in ("id", "字头"):
                continue
            if len(cols) >= len(COLUMNS):
                rows[cols[0]] = dict(zip(COLUMNS, cols))
            else:
                # R4 dict 五列自有格式：只读占位，不进自动重试。
                rows[cols[0]] = {"id": cols[0], "domain": "dict",
                                 "subject": cols[0], "status": "NEW"}
    return rows


def plan_row(row: dict) -> tuple[str, str]:
    """判定单条本轮归属。返回 (桶, 原因)；桶 ∈ eligible/manual/unknown/excluded。"""
    status = row.get("status", "")
    if status in SKIP_STATUSES:
        return "excluded", f"状态 {status} 挂起"
    enum = policy_enum(row.get("retryPolicy", ""))
    if enum == "manual":
        return "manual", "manual 策略，只统计不探测"
    if enum not in POLICY_ENUMS:
        return "unknown", f"策略枚举非法（{enum or '空'}）"
    return "eligible", enum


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
                clength = resp.headers.get("Content-Length")
                snippet = _read_body(resp) if method == "GET" else ""
                if method == "HEAD":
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


def write_receipt(row: dict, outcome: str, source: tuple[str, str, str] | None,
                  probe_result: dict, now_utc: str) -> None:
    """逐条回执：只落 _evidence/，记录 lastTry 与判定结果（不回写台账 tsv）。"""
    os.makedirs(EVIDENCE_DIR, exist_ok=True)
    path = evidence_path(row["id"])
    with open(path, "w", encoding="utf-8") as f:
        f.write(f"# 重试回执：{row['id']}\n")
        f.write(f"# 域：{row['domain']}　对象：{row['subject']}\n")
        f.write(f"# lastTryUtc：{now_utc}\n")
        f.write(f"# 判定结果：{outcome}\n")
        f.write(f"# 策略：{row.get('retryPolicy', '')}\n")
        if source:
            f.write(f"# 候选源：{source[0]}　{source[1]}\n")
        if probe_result:
            f.write(f"# HTTP 状态：{probe_result['httpStatus']}　"
                    f"探测类别：{probe_result['kind']}\n")
            if probe_result.get("error"):
                f.write(f"# 探测异常：{probe_result['error']}\n")
        f.write("\n")
        snippet = (probe_result or {}).get("snippet", "")
        f.write(snippet or "(HEAD 可达，无正文片段；请按源名/URL 人工复核)")
        f.write("\n")


def retry_one(row: dict, offline: bool) -> tuple[str, tuple[str, str, str] | None, dict]:
    """探测单条；返回 (结果类别, 命中源, 探测结果)。类别 solved/still/dead/skipped。"""
    next_sources = parse_triples(row.get("nextSources", ""))
    # 只有 http(s) 源进入真实探测；本地派生源（URL=-）直接记已试，不算源失效。
    url_sources = [s for s in next_sources if s[1].startswith(("http://", "https://"))]
    if not url_sources:
        row["note"] = (row.get("note", "") + "；无可探测 URL 候选源").strip("；")
        return "still", None, {}

    if offline:
        return "skipped", None, {}

    remaining: list[tuple[str, str, str]] = []
    candidate: tuple[str, str, str] | None = None
    candidate_probe: dict | None = None
    all_failed = True

    for source in url_sources:
        res = probe(source[1])
        if res["kind"] == "candidate":
            candidate, candidate_probe = source, res
            all_failed = False
            break
        if res["kind"] == "empty":
            all_failed = False  # 源可达，只是没有效内容，不算源失效
        else:
            remaining.append(source)

    if candidate is not None:
        return "solved", candidate, candidate_probe or {}
    if all_failed:
        return "dead", None, {}
    return "still", None, {}


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="未解条目机器重试（脚本层）")
    parser.add_argument("--dry-run", action="store_true",
                        help="只出计划，不联网不落盘（默认行为）")
    parser.add_argument("--apply", action="store_true",
                        help="真实探测；回执只写 _evidence/，不回写台账 tsv")
    parser.add_argument("--domain", default=None, help="只处理指定域")
    parser.add_argument("--limit", type=int, default=200, help="本轮最多探测条目数")
    parser.add_argument("--since", default=None,
                        help="只重测 lastAttemptUtc 早于该 ISO 时间的条目")
    args = parser.parse_args(argv)

    offline = os.environ.get("LEGADO_DATA_OFFLINE", "0") == "1"
    if not os.path.isdir(UNRESOLVED_DIR):
        print("RETRY-UNRESOLVED: DRY-RUN（台账目录不存在，条目 0；不落盘）")
        return 0

    all_domains = [d[:-4] for d in os.listdir(UNRESOLVED_DIR)
                   if d.endswith(".tsv") and not d.startswith("_")]
    domains = [args.domain] if args.domain else sorted(all_domains)
    domains = [d for d in domains if d not in READONLY_DOMAINS]

    totals = {"eligible": 0, "manual": 0, "unknown": 0, "excluded": 0,
              "solved": 0, "still": 0, "dead": 0, "skipped": 0}
    plan_lines: list[str] = []
    round_rows: list[tuple[str, str, str, str, str, str]] = []
    selected: list[tuple[str, dict]] = []

    for domain in domains:
        rows = load_registry(domain)
        for row in rows.values():
            if args.since and row.get("lastAttemptUtc", "") >= args.since:
                continue
            bucket, reason = plan_row(row)
            if bucket == "eligible":
                totals["eligible"] += 1
                selected.append((domain, row))
            elif bucket == "manual":
                totals["manual"] += 1
            elif bucket == "unknown":
                totals["unknown"] += 1
                print(f"  ! [{domain}] {row['id']}：{reason}")
            else:
                totals["excluded"] += 1

    selected.sort(key=lambda t: (t[0], t[1]["id"]))

    if not args.apply:
        for domain, row in selected[:args.limit]:
            urls = "; ".join(s[1] for s in parse_triples(row.get("nextSources", "")))
            plan_lines.append(f"  · [{domain}] {row['id']} → {urls or '（仅本地源）'}")
        for line in plan_lines:
            print(line)
        # 汇总行固定收尾，便于 CI/闸按末行核对。
        print("RETRY-UNRESOLVED: DRY-RUN（计划条目 %d / 人工 %d / 策略存疑 %d / "
              "挂起排除 %d；不联网不落盘）"
              % (totals["eligible"], totals["manual"], totals["unknown"],
                 totals["excluded"]))
        return 0

    # --apply：真实探测，回执只落 _evidence/；台账 tsv 一律不回写。
    now_utc = datetime.datetime.now(datetime.timezone.utc).isoformat(timespec="seconds")
    for domain, row in selected[:args.limit]:
        outcome, source, probe_res = retry_one(row, offline)
        if outcome == "solved":
            totals["solved"] += 1
            verdict = "SOLVED-CANDIDATE"
        elif outcome == "dead":
            totals["dead"] += 1
            verdict = "SOURCE-DEAD"
        elif outcome == "skipped":
            totals["skipped"] += 1
            verdict = "OFFLINE-SKIPPED"
        else:
            totals["still"] += 1
            verdict = "STILL-MISSING"
        write_receipt(row, verdict, source, probe_res, now_utc)
        round_rows.append((now_utc, row["id"], domain, row["subject"],
                           verdict, source[0] if source else "-"))

    if round_rows:
        os.makedirs(EVIDENCE_DIR, exist_ok=True)
        round_path = os.path.join(EVIDENCE_DIR, "_retry-round-" +
                                  now_utc.replace(":", "").replace("-", "") + ".tsv")
        with open(round_path, "w", encoding="utf-8") as f:
            f.write("timeUtc\tid\tdomain\tsubject\toutcome\tsource\n")
            for r in round_rows:
                f.write("\t".join(clean(x) for x in r) + "\n")

    print(f"RETRY-UNRESOLVED: APPLY（探测 {len(round_rows)} / 新解 {totals['solved']} / "
          f"仍缺 {totals['still']} / 源失效 {totals['dead']} / 离线跳过 {totals['skipped']}；"
          f"回执仅落 _evidence/）")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
