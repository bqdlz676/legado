#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""未解条目机器重试（W321 / D-16 脚本层底座，按 retryPolicy 出本轮计划）。

职责：
- 读取 ``_unresolved/`` 各域台账，按 ``retryPolicy`` 与当前状态判定本轮该重试哪些条目；
- **默认干跑：不联网、不落盘、不写任何回执**；``--apply`` 才真实探测；
- ``--apply`` 的写动作被限制在 ``_unresolved/_evidence/`` 回执目录内：
  逐条回执写 lastTry 时间与判定结果；**绝不回写任何台账 tsv，绝不改各包主数据**。

结果分桶（四类必需 + 一个本地源辅助桶，互不混计）：
- ``SOLVED-CANDIDATE``（已解）：候选页可达、取回正文且命中对象；证据落 ``_evidence/``，
  只进复核清单，不回写主数据；
- ``SOURCE-DEAD``（源站不可达）：502/503/504、代理隧道失败、DNS 解析失败、连接拒绝、
  TLS 握手/读写超时；
- ``PAGE-NOT-FOUND``（页面无此条）：站点可达、正文取回，但内容里查不到该对象；
- ``PARSE-FAIL``（解析失败）：可达但正文为空、二进制/乱码、Content-Type 不可用，
  或 401/403/405 这类可达但取不到可用内容；
- ``NO-URL``（辅助桶）：nextSources 全是本地派生源（URL=-），本轮无可探测 URL，
  不计源失效、不算重试过失败。

探测口径（20261203 改版）：
- 直接 ``GET`` 候选页（不再先 HEAD 预检：HEAD 常被源站 405/403 拒、不带正文，
  旧版 HEAD 优先 + 4KB 截断是前几轮「新解 0」的主因之一）；
- 超时 8 秒；UA 带本脚本标识；正文取前 ``FETCH_BYTES``（默认 8192）做对象命中判断；
- **直取路径**：先按三元组 ``源名|URL|结果`` 里的 http(s) URL 直取；三元组没有 URL 时，
  从 nextSources 自由文本里抽取裸域名（如 ctext.org / unicode.org）补成 ``https://<host>/`` 直取；
- 离线环境（``LEGADO_DATA_OFFLINE=1``）跳过联网探测，只统计跳过。

幂等口径：
- 回执按条目 id 固定路径覆盖写，重复跑不追加、不堆积；
- 轮次流水表按 UTC 秒命名，同一秒内重跑覆盖；复核清单 ``_pending-review.tsv`` 每轮重建；
- 台账 tsv / 各包主数据全程只读。

纯标准库；不编译；不做 git 写操作。

用法（仓库根）：
  python3 data_scripts/retry-unresolved.py                 # 默认干跑，只出计划
  python3 data_scripts/retry-unresolved.py --dry-run        # 显式干跑（同上）
  python3 data_scripts/retry-unresolved.py --apply [--limit 200]
  python3 data_scripts/retry-unresolved.py --domain people --since 2026-11-01T00:00:00Z
  python3 data_scripts/retry-unresolved.py --apply --domain dict --include-readonly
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

# dict.tsv 由 R4 在飞流水线独占管理；默认不探测、不回写。
# --include-readonly 可放开只读探测，回执仍只落 _evidence/，绝不回写 dict.tsv。
READONLY_DOMAINS = {"dict"}

POLICY_ENUMS = {"weekly", "on-source-change", "manual"}
# 这些状态不在自动重试轮里空转（含已销账/已挂起/已入复核的既有态）。
SKIP_STATUSES = {"SOURCE-DEAD", "SOLVED-CANDIDATE", "MANUAL",
                 "RESOLVED-CENTER", "LEGACY-BACKLOG"}

UA = "Legado-DataRetry/1.1 (+data_scripts/retry-unresolved.py; data-getting iron rule)"
TIMEOUT = 8
FETCH_BYTES = 8192

# 5xx / 限流 / 隧道失败归入「源站不可达」；404 单独算「页面无此条」。
DEAD_HTTP_CODES = {502, 503, 504, 429}
NOTFOUND_HTTP_CODES = {404}
# 可达但取不到可用内容（鉴权/方法禁/其他 4xx）→ 解析失败桶。
UNUSABLE_HTTP_CODES = {401, 403, 405, 410, 422}

_HOST_RE = re.compile(r"[a-z0-9-]+(?:\.[a-z0-9-]+)*\.[a-z]{2,}")
_TAG_RE = re.compile(r"<[^>]+>")
_WS_RE = re.compile(r"\s+")

# 本轮运行内的 URL 探测缓存：同一首页/检索页被成百条条目重复引用时，
# 只真实请求一次，避免重复 8s 超时拖垮整轮；缓存不带入台账、不跨轮持久化。
_PROBE_CACHE: dict[str, dict] = {}
# 裸域名抽取时要排除的伪主机（协议名、许可短语片段）。
_HOST_STOP = {"http", "https", "cc", "by", "nc", "sa"}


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


def extract_host_urls(text: str) -> list[str]:
    """从自由文本 nextSources 里抽裸域名，补成 https://<host>/ 直取 URL。

    为什么需要这条兜底：dict 等域的 nextSources 是「源名(站点描述)」自由文本，
    没有三元组 URL；旧脚本因此把它们全判成「无可探测 URL」，直接漏出本轮计划。
    """
    urls: list[str] = []
    seen: set[str] = set()
    for host in _HOST_RE.findall((text or "").lower()):
        labels = host.split(".")
        if len(labels) < 2:
            continue
        if labels[0] in _HOST_STOP:
            continue
        url = "https://" + host + "/"
        if url not in seen:
            seen.add(url)
            urls.append(url)
    return urls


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


def _classify_network_error(exc: Exception) -> str:
    """把连接层异常归到死源桶；返回可读错误串。"""
    msg = f"{type(exc).__name__}: {exc}"
    low = msg.lower()
    if any(k in low for k in ("timeout", "timed out", "handshake")):
        return "dead: 超时/TLS 握手失败 " + msg
    if any(k in low for k in ("gaierror", "name or service not known", "getaddrinfo",
                               "dns", "no address associated")):
        return "dead: DNS 解析失败 " + msg
    if any(k in low for k in ("refused", "reset", "tunnel connection failed",
                               "502", "503", "504", "proxy")):
        return "dead: 连接被拒/代理隧道失败 " + msg
    return "dead: 连接层异常 " + msg


def _plain_text(html: str) -> str:
    """去标签、压空白，供对象命中判断；不用于回执正文。"""
    return _WS_RE.sub(" ", _TAG_RE.sub(" ", html)).strip()


def _needles(subject: str) -> list[str]:
    """从对象名拆出可匹配词：整名 + 括号外/内的长词（≥2 字符）。"""
    subj = clean(subject)
    if not subj:
        return []
    if len(subj) == 1:
        return [subj]  # 单字字头（dict 域）单独保留，不靠长度门槛
    needles = [subj]
    for tok in re.split(r"[\s/（）()、,，;：:]+", subj):
        tok = tok.strip("·.-_")
        # 纯数字片段（如 HD 编号里的 81797）不作命中词，避免首页数字串误判已解；
        # 拉丁词短于 3 字符也不收，只留中文词或较长拉丁词。
        if not tok or tok in needles or tok.isdigit():
            continue
        if re.search(r"[一-鿿]", tok) or len(tok) >= 3:
            needles.append(tok)
    return needles


def _subject_hit(subject: str, plain: str) -> bool:
    if not plain:
        return False
    for n in _needles(subject):
        if n and n in plain:
            return True
    return False


def probe(url: str) -> dict:
    """直取一个 URL（带本轮缓存）。返回 {reachable, httpStatus, kind, snippet, error, ctype}。

    kind:
      candidate=可达且正文命中对象；notfound=可达但无此条；
      parsefail=可达但内容不可用；dead=源站不可达；reachable=可达待命中判断。
    """
    if url in _PROBE_CACHE:
        return dict(_PROBE_CACHE[url])
    result = _probe_uncached(url)
    _PROBE_CACHE[url] = dict(result)
    return result


def _probe_uncached(url: str) -> dict:
    result = {"reachable": False, "httpStatus": 0, "kind": "dead",
              "snippet": "", "error": "", "ctype": ""}
    if not url or url == "-" or not url.startswith(("http://", "https://")):
        result["error"] = "非 http(s) URL，跳过探测"
        return result

    req = urllib.request.Request(
        url, method="GET",
        headers={"User-Agent": UA, "Accept": "text/html,text/plain,*/*;q=0.8"})
    try:
        with urllib.request.urlopen(req, timeout=TIMEOUT) as resp:
            result["reachable"] = True
            result["httpStatus"] = getattr(resp, "status", 200)
            result["ctype"] = resp.headers.get("Content-Type", "") or ""
            body = resp.read(FETCH_BYTES)
        snippet = body.decode("utf-8", errors="ignore")
        result["snippet"] = snippet[:FETCH_BYTES]
        if not snippet.strip():
            result["kind"] = "parsefail"
            result["error"] = "正文为空"
            return result
        if result["ctype"].startswith(("image/", "font/", "application/octet-stream",
                                       "video/", "audio/")):
            result["kind"] = "parsefail"
            result["error"] = "Content-Type 非文本：" + result["ctype"]
            return result
        # 命中判断交给 retry_one 结合 subject 做；这里只标 reachable+有正文。
        result["kind"] = "reachable"
        return result
    except urllib.error.HTTPError as e:
        result["httpStatus"] = e.code
        if e.code in DEAD_HTTP_CODES:
            result["error"] = f"HTTP {e.code}（源站/限流）"
            result["kind"] = "dead"
        elif e.code in NOTFOUND_HTTP_CODES:
            result["reachable"] = True
            result["error"] = f"HTTP {e.code}"
            result["kind"] = "notfound"
        elif e.code in UNUSABLE_HTTP_CODES:
            result["reachable"] = True
            result["error"] = f"HTTP {e.code}（可达但取内容受限）"
            result["kind"] = "parsefail"
        elif 500 <= e.code <= 599:
            result["error"] = f"HTTP {e.code}（服务端错误）"
            result["kind"] = "dead"
        else:
            result["reachable"] = True
            result["error"] = f"HTTP {e.code}"
            result["kind"] = "parsefail"
        return result
    except (urllib.error.URLError, TimeoutError, OSError) as e:
        result["error"] = _classify_network_error(e)
        result["kind"] = "dead"
        return result


def candidate_urls(row: dict) -> list[tuple[str, str, str]]:
    """汇总一条条目的全部直取候选：三元组 URL 优先，自由文本裸域名兜底去重。"""
    triples = parse_triples(row.get("nextSources", ""))
    urls: list[tuple[str, str, str]] = []
    seen: set[str] = set()
    for name, url, res in triples:
        if url.startswith(("http://", "https://")) and url not in seen:
            seen.add(url)
            urls.append((name, url, res))
    for host_url in extract_host_urls(row.get("nextSources", "")):
        if host_url not in seen:
            seen.add(host_url)
            urls.append(("free-text-host", host_url, "pending"))
    return urls


def evidence_path(entry_id: str) -> str:
    safe = re.sub(r"[^\w.-]+", "_", entry_id)
    return os.path.join(EVIDENCE_DIR, safe + ".txt")


def write_receipt(row: dict, outcome: str, sources: list[dict],
                  now_utc: str) -> None:
    """逐条回执：只落 _evidence/，记录 lastTry 与判定结果（不回写台账 tsv）。

    幂等：同 id 固定路径覆盖写，不追加。
    """
    os.makedirs(EVIDENCE_DIR, exist_ok=True)
    path = evidence_path(row["id"])
    hit = next((s for s in sources if s["kind"] == "candidate"), None)
    # 已解用命中片段；非已解但可达的，留首份可达正文供人工复核，不留空。
    reachable = hit or next((s for s in sources if s["kind"] in
                             ("notfound", "reachable", "parsefail")), None)
    with open(path, "w", encoding="utf-8") as f:
        f.write(f"# 重试回执：{row['id']}\n")
        f.write(f"# 域：{row['domain']}　对象：{row['subject']}\n")
        f.write(f"# lastTryUtc：{now_utc}\n")
        f.write(f"# 判定结果：{outcome}\n")
        f.write(f"# 策略：{row.get('retryPolicy', '')}\n")
        for s in sources:
            f.write(f"# 候选：{s['name']}　{s['url']}\n")
            f.write(f"#   HTTP {s['httpStatus']}　类别：{s['kind']}　"
                    f"异常：{s['error'] or '-'}\n")
        f.write("\n")
        snippet = (reachable or {}).get("snippet", "")
        f.write(snippet or "(无可取回正文片段；请按源名/URL 人工复核)")
        f.write("\n")


def retry_one(row: dict, offline: bool) -> tuple[str, list[dict]]:
    """探测单条；返回 (结果桶, 逐源探测明细)。

    桶 ∈ solved/notfound/parsefail/dead/nourl/skipped。
    """
    sources = candidate_urls(row)
    if not sources:
        return "nourl", []

    if offline:
        return "skipped", []

    details: list[dict] = []
    saw: dict[str, int] = {"candidate": 0, "notfound": 0, "parsefail": 0, "dead": 0}
    for name, url, res in sources:
        probed = probe(url)
        # 第二遍：在可达正文里判对象命中，命中才升 candidate。
        if probed["kind"] == "reachable":
            if _subject_hit(row.get("subject", ""), _plain_text(probed["snippet"])):
                probed["kind"] = "candidate"
            else:
                probed["kind"] = "notfound"
        details.append({"name": name, "url": url, "result": res, **probed})
        saw[probed["kind"]] = saw.get(probed["kind"], 0) + 1
        if probed["kind"] == "candidate":
            break  # 命中即收，不再耗后续候选

    if saw["candidate"]:
        return "solved", details
    if saw["notfound"]:
        return "notfound", details
    if saw["parsefail"]:
        return "parsefail", details
    if saw["dead"]:
        return "dead", details
    return "nourl", details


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
    parser.add_argument("--include-readonly", action="store_true",
                        help="放开 READONLY_DOMAINS（dict）只读探测；回执仍只落 _evidence/")
    args = parser.parse_args(argv)

    offline = os.environ.get("LEGADO_DATA_OFFLINE", "0") == "1"
    if not os.path.isdir(UNRESOLVED_DIR):
        print("RETRY-UNRESOLVED: DRY-RUN（台账目录不存在，条目 0；不落盘）")
        return 0

    all_domains = [d[:-4] for d in os.listdir(UNRESOLVED_DIR)
                   if d.endswith(".tsv") and not d.startswith("_")]
    domains = [args.domain] if args.domain else sorted(all_domains)
    if not args.include_readonly:
        domains = [d for d in domains if d not in READONLY_DOMAINS]

    totals = {"eligible": 0, "manual": 0, "unknown": 0, "excluded": 0,
              "solved": 0, "notfound": 0, "parsefail": 0, "dead": 0,
              "nourl": 0, "skipped": 0}
    plan_lines: list[str] = []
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
            urls = "; ".join(u for _, u, _ in candidate_urls(row))
            plan_lines.append(f"  · [{domain}] {row['id']} → {urls or '（仅本地源）'}")
        for line in plan_lines:
            print(line)
        print("RETRY-UNRESOLVED: DRY-RUN（计划条目 %d / 人工 %d / 策略存疑 %d / "
              "挂起排除 %d；不联网不落盘）"
              % (totals["eligible"], totals["manual"], totals["unknown"],
                 totals["excluded"]))
        return 0

    # --apply：真实探测，回执只落 _evidence/；台账 tsv 一律不回写。
    _PROBE_CACHE.clear()  # 每轮重开缓存，不带上一轮的可达性结论
    now_utc = datetime.datetime.now(datetime.timezone.utc).isoformat(timespec="seconds")
    round_rows: list[tuple[str, str, str, str, str, str, str]] = []
    review_rows: list[tuple[str, str, str, str, str]] = []
    probed_domains: set[str] = set()

    for domain, row in selected[:args.limit]:
        outcome, details = retry_one(row, offline)
        totals[outcome] = totals.get(outcome, 0) + 1
        probed_domains.add(domain)
        if outcome == "solved":
            verdict = "SOLVED-CANDIDATE"
            hit = next((d for d in details if d["kind"] == "candidate"), None)
            review_rows.append((row["id"], domain, row["subject"],
                                hit["url"] if hit else "-", now_utc))
        elif outcome == "dead":
            verdict = "SOURCE-DEAD"
        elif outcome == "notfound":
            verdict = "PAGE-NOT-FOUND"
        elif outcome == "parsefail":
            verdict = "PARSE-FAIL"
        elif outcome == "skipped":
            verdict = "OFFLINE-SKIPPED"
        elif outcome == "nourl":
            verdict = "NO-URL"
        else:
            verdict = "STILL-MISSING"
        write_receipt(row, verdict, details, now_utc)
        hit_url = next((d["url"] for d in details if d["kind"] == "candidate"), "-")
        round_rows.append((now_utc, row["id"], domain, row["subject"],
                           verdict, hit_url, "; ".join(
                               f"{d['kind']}:{d['httpStatus']}" for d in details)))

    if round_rows:
        os.makedirs(EVIDENCE_DIR, exist_ok=True)
        round_path = os.path.join(EVIDENCE_DIR, "_retry-round-" +
                                  now_utc.replace(":", "").replace("-", "") + ".tsv")
        with open(round_path, "w", encoding="utf-8") as f:
            f.write("timeUtc\tid\tdomain\tsubject\toutcome\tsource\ttrace\n")
            for r in round_rows:
                f.write("\t".join(clean(x) for x in r) + "\n")

        # 复核清单：按 id 与既有清单合并（幂等：同 id 不重复登记，首见时间保留）；
        # 只列已解候选，等人工复核后才许入主表。多轮/多域分批跑时清单累积不丢。
        review_path = os.path.join(EVIDENCE_DIR, "_pending-review.tsv")
        merged: dict[str, tuple[str, str, str, str, str]] = {}
        if os.path.exists(review_path):
            with open(review_path, encoding="utf-8", errors="ignore") as f:
                for raw in f:
                    line = raw.rstrip("\n")
                    if not line.strip() or line.startswith("#") or \
                            line.startswith("id\t"):
                        continue
                    cols = line.split("\t")
                    if len(cols) >= 5:
                        merged[cols[0]] = tuple(cols[:5])
        for r in review_rows:
            merged.setdefault(r[0], r)
        with open(review_path, "w", encoding="utf-8") as f:
            f.write("# SOLVED-CANDIDATE 复核清单；未回写主数据，待人工/下一轮核对\n")
            f.write("id\tdomain\tsubject\tcandidateUrl\tfirstSeenUtc\n")
            for r in merged.values():
                f.write("\t".join(clean(x) for x in r) + "\n")

    probed = len(round_rows)
    still = totals["notfound"] + totals["parsefail"] + totals["nourl"] + totals["skipped"]
    print(f"  四类明细：已解 {totals['solved']} / 页面无此条 {totals['notfound']} / "
          f"解析失败 {totals['parsefail']} / 源站不可达 {totals['dead']} / "
          f"本地源无可探测 {totals['nourl']} / 离线跳过 {totals['skipped']}")
    # 末行固定收尾，便于 CI/闸按末行核对（仍缺 = 无此条+解析失败+本地源+跳过）。
    print(f"RETRY-UNRESOLVED: DONE（域 {len(probed_domains)} / 条目 {probed} / "
          f"新解 {totals['solved']} / 仍缺 {still} / 源失效 {totals['dead']}）")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
