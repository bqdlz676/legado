#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""D-01 字典未解回源·汉典 zdic.net 续跑（20261207 轮，线上唯一稳定自动化源）。

背景：``_unresolved/dict.tsv`` 5,719 条待考字头；前几轮已挖本地公版字书
（玉篇/类篇/集韵/五音集韵/康熙本地本/说文段注/龙龛/慧琳·玄应音义）与
Unihan 快照，ExtB/C/D/E 生僻字本地未收成训。本轮按派单口径，仅以汉典
``zdic.net`` 条目页（robots 允许 /hans/ 路径）为自动化源，逐条回查「基本解释」
成训；其余字书源不可达，本轮不重试。

纪律（对齐 backfill-dict-gap-20261206 / backfill-dict-books-gloss-20261207）：
  * 释义必须取自汉典条目页「基本解释」义项原文；剔标签/注音/引书例句后逐字保留，
    禁止自造释义、禁止拿注音/音译/互见/案语/讹字注冒充训释。
  * 弱义项拒收：义未详、音译字、讹字、类推/简化字、部件、见“X”纯互见、
    〈韩〉/〈韩国释义〉朝鲜半岛专用义项（与本部汉语字书域不属同一语境）。
  * 已填值只经 ``data_overlay.py --promote`` 登记，``--repair`` 落盘，``--check``
    只读对账；不手改 char_dict.txt，不碰 books 正文，不跑 manifest --update。
  * 联网口径：并发 1、请求间隔限速、断点缓存续传、指数退避重试；单批总量 ≤50MB；
    纯标准库；不执行 git 写操作；不本地编译。

用法（仓库根）：
  python3 data_scripts/backfill-dict-zdic-20261207.py --plan [--limit N]
  python3 data_scripts/backfill-dict-zdic-20261207.py --apply [--limit N]
"""
from __future__ import annotations

import argparse
import datetime
import html
import json
import os
import re
import shutil
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
DICT_PATH = os.path.join(ASSETS, "char_dict.txt")
UNRES_TSV = os.path.join(ASSETS, "_unresolved", "dict.tsv")
OVERLAY = os.path.join(REPO_ROOT, "data_scripts", "data_overlay.py")
CACHE_DIR = os.path.join(REPO_ROOT, "data_scripts", "_cache", "zdic-20261207")
BACKUP_DIR = os.path.join(REPO_ROOT, "data_scripts", "_backup")
REPORT = os.path.join(REPO_ROOT, "data_scripts", "_cache",
                      "dict-zdic-backfill-20261207.json")

COL_CHAR, COL_PY, COL_RAD, COL_STROKES, COL_GLOSS, COL_SRC, COL_CONF = range(7)
PHYSICAL_COLS = 7
BASE_URL = "https://zdic.net/hans/"
UA = ("Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 "
      "(KHTML, like Gecko) Chrome/120.0 Safari/537.36")
# 紧急限流约束（2026-12-07 用户令）：并发严格 1；单请求间隔 ≥3s，宁可慢不赶进度；
# 收到 429/403 或站点限流墙立即停止本轮，断点保留，下轮续跑，严禁猛拉重试。
DELAY_SEC = 3.0
TIMEOUT_SEC = 25
RETRY_TRANSIENT = 1       # 5xx/网络瞬断仅重试 1 次；限流信号不重试
BACKOFF_BASE = 2.0
LIMIT_STATUSES = {403, 429}
WALL_MARKERS = ("访问频繁", "请求过于频繁", "操作频繁", "安全验证", "访问被拒绝")
MAX_PAGE_BYTES = 2 * 1024 * 1024   # 单页上限 2MB
BATCH_BUDGET_BYTES = 50 * 1024 * 1024  # 单批总量 ≤50MB
SOURCE_TAG = "zdic:汉典20261207"

# 弱义项拒收标记（对齐本地字书训释口径）。
WEAK_PATTERNS = [
    "义未详", "未詳", "音译", "譯音", "讹字", "訛字", "譌字",
    "类推简化", "简化字", "部件", "见“", "見“", "→",
    "日本简体", "日本国字", "疑同", "见《",
]
# 境外专用义项（朝鲜/日本语境，不属本部汉语字书域），整义项拒收。
FOREIGN_PREFIX = ("〈韓〉", "〈韩〉", "〈韩国释义〉", "〈日本释义〉",
                  "〈日本〉", "〈朝鮮〉", "〈朝鲜〉")
STRONG_PRED = re.compile(
    r"也|貌|謂|之屬|謂之|所以|猶|若|如|一曰|一名|通[於]?|"
    r"姓|國名|国名|山名|水名|地名|草名|木名|獸名|鳥名|蟲名|魚名|"
    r"器|衣|冠|劍|琴|車|馬|宮|人名用字")
CITE_SPLIT = re.compile(r"例如|例：|例:|《|〔|【")
QUOTE_STRIP = re.compile(r"[“”\"'〈〉（）()\[\]〔〕～·\sA-Za-z0-9]")


def zone_of(ch: str) -> str:
    o = ord(ch)
    if 0x3400 <= o <= 0x4DBF: return "ExtA"
    if 0x20000 <= o <= 0x2A6DF: return "ExtB"
    if 0x2A700 <= o <= 0x2B73F: return "ExtC"
    if 0x2B740 <= o <= 0x2B81F: return "ExtD"
    if 0x2B820 <= o <= 0x2CEAF: return "ExtE"
    if 0x30000 <= o <= 0x3134F: return "ExtF"
    if 0xF900 <= o <= 0xFAFF: return "Compat"
    if 0x4E00 <= o <= 0x9FFF: return "CJK"
    return "other"


def cjk_count(s: str) -> int:
    return sum(1 for c in s if
               "\u4e00" <= c <= "\u9fff" or 0x3400 <= ord(c) <= 0x4DBF
               or 0x20000 <= ord(c) <= 0x2CEAF)


def read_rows() -> list[list[str]]:
    rows = []
    with open(DICT_PATH, encoding="utf-8") as fh:
        for line in fh:
            rows.append(line.rstrip("\n").split("\t"))
    return rows


def cache_paths(ch: str) -> tuple[str, str]:
    hx = f"{ord(ch):05x}"
    return (os.path.join(CACHE_DIR, hx + ".html"),
            os.path.join(CACHE_DIR, hx + ".json"))


def fetch_page(ch: str) -> tuple[int, str, int, bool]:
    """断点续传；返回 (http_code, html, bytes, limited)。

    limited=True 表示命中 403/429 或站点限流墙，本轮必须立即停止，不再发新请求。
    缓存命中不联网；瞬断/5xx 仅退避重试一次；限流信号不重试。
    """
    html_path, _ = cache_paths(ch)
    if os.path.exists(html_path):
        with open(html_path, encoding="utf-8") as fh:
            return 200, fh.read(), os.path.getsize(html_path), False
    url = BASE_URL + urllib.parse.quote(ch)
    code, body, size = 0, "", 0
    for attempt in range(RETRY_TRANSIENT + 1):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": UA,
                                                       "Referer": "https://zdic.net/"})
            with urllib.request.urlopen(req, timeout=TIMEOUT_SEC) as resp:
                raw = resp.read(MAX_PAGE_BYTES)
                code = resp.status
            body = raw.decode("utf-8", errors="replace")
            size = len(raw)
            if code in LIMIT_STATUSES or any(m in body for m in WALL_MARKERS):
                return code, body, size, True
            os.makedirs(CACHE_DIR, exist_ok=True)
            with open(html_path, "w", encoding="utf-8") as fh:
                fh.write(body)
            return code, body, size, False
        except urllib.error.HTTPError as e:
            code = e.code
            if code in LIMIT_STATUSES:
                return code, "", 0, True
            if code in (404, 410):
                return code, "", 0, False
            body = f"HTTP {code}"
        except Exception as exc:  # noqa: BLE001 — 瞬断如实记录，退避后重试一次
            body = f"{type(exc).__name__}: {exc}"
        if attempt < RETRY_TRANSIENT:
            time.sleep(BACKOFF_BASE ** (attempt + 1))
    return code, body, size, False


def parse_defs(body: str) -> list[str]:
    """提取「基本解释」义项；整 li 去标签，保留透明 fallback 字形文本。"""
    m = re.search(r'id="sense-jbjs".*?</ol>', body, re.S)
    if not m:
        return []
    defs: list[str] = []
    for li in re.findall(r'<li class="jbjs-item">.*?</li>', m.group(0), re.S):
        x = re.sub(r"<img[^>]*>", "", li)
        x = re.sub(r"<script.*?</script>", "", x, flags=re.S)
        x = re.sub(r"<[^>]+>", "", x)
        x = html.unescape(re.sub(r"\s+", " ", x)).strip()
        if x:
            defs.append(x)
    return defs


def clean_sense(raw: str) -> str:
    """切到引书/例句之前，保留训释主句。"""
    x = CITE_SPLIT.split(raw, maxsplit=1)[0]
    return x.strip(" 　，,、。；;")


def gate_defs(defs: list[str]) -> tuple[list[str], list[str]]:
    """返回 (可用义项, 拒收义项)。"""
    kept: list[str] = []
    dropped: list[str] = []
    for raw in defs:
        y = raw.strip()
        if y.startswith(FOREIGN_PREFIX):
            dropped.append(y)
            continue
        if any(p in y for p in WEAK_PATTERNS):
            dropped.append(y)
            continue
        sense = clean_sense(y)
        if cjk_count(sense) < 2:
            dropped.append(y)
            continue
        if QUOTE_STRIP.sub("", sense) == "":
            dropped.append(y)
            continue
        kept.append(sense[:48])
    # 去重保序
    seen: set[str] = set()
    uniq: list[str] = []
    for s in kept:
        if s not in seen:
            seen.add(s)
            uniq.append(s)
    return uniq, dropped


def build_gloss(senses: list[str]) -> tuple[str, str]:
    gloss = "；".join(senses)[:120]
    conf = "high" if len(senses) >= 2 or STRONG_PRED.search(gloss) else "medium"
    return gloss, conf


def probe(pending: list[str], limit: int | None) -> dict:
    results: list[dict] = []
    budget = BATCH_BUDGET_BYTES
    scanned = 0
    live_requests = 0          # 实际发出的网络请求数（缓存命中不计）
    limited = False
    limited_ch = ""
    for ch in pending:
        if limit is not None and scanned >= limit:
            break
        html_path, _ = cache_paths(ch)
        cached = os.path.exists(html_path)
        code, body, size, limited_hit = fetch_page(ch)
        if not cached:
            live_requests += 1
        if limited_hit:
            # 限流信号：立即停止本轮，不再发新请求；断点缓存保留待下轮续跑。
            limited, limited_ch = True, ch
            results.append({"ch": ch, "zone": zone_of(ch), "verdict": "rate-limited",
                            "gloss": "", "conf": "", "senses": [], "raw_defs": []})
            break
        budget -= size
        if code == 200 and body:
            defs = parse_defs(body)
            kept, dropped = gate_defs(defs)
            if kept:
                gloss, conf = build_gloss(kept)
                verdict = "accept"
            else:
                gloss, conf = "", ""
                verdict = "weak" if defs else "no-entry"
        else:
            defs, kept, dropped = [], [], []
            gloss, conf = "", ""
            verdict = f"http-{code}"
        _, sidecar = cache_paths(ch)
        os.makedirs(CACHE_DIR, exist_ok=True)
        with open(sidecar, "w", encoding="utf-8") as fh:
            json.dump({"ch": ch, "zone": zone_of(ch), "code": code,
                       "verdict": verdict, "defs": defs, "kept": kept,
                       "dropped": dropped, "bytes": size},
                      fh, ensure_ascii=False, indent=2)
        results.append({"ch": ch, "zone": zone_of(ch), "verdict": verdict,
                        "gloss": gloss, "conf": conf, "senses": kept,
                        "raw_defs": defs})
        scanned += 1
        if budget <= 0:
            results.append({"ch": "__budget__", "verdict": "budget-exhausted"})
            break
        if not cached:
            time.sleep(DELAY_SEC)   # 仅对真实联网请求限速；缓存命中不等待
    return {"results": results, "scanned": scanned, "live_requests": live_requests,
            "limited": limited, "limited_ch": limited_ch}


def promote(ch: str, value: str, source: str, conf: str) -> None:
    subprocess.run(
        [sys.executable, OVERLAY, "--promote", "dict", ch, "c4", value,
         "--source", source],
        check=True, capture_output=True, text=True,
    )


def rebuild_unresolved(remaining: list[str], prior: dict[str, dict],
                       accepted: set[str]) -> list[dict]:
    now = datetime.datetime.now(datetime.timezone.utc).isoformat(timespec="seconds")
    out: list[dict] = []
    for head in remaining:
        old = prior.get(head, {})
        zone = zone_of(head)
        tried = old.get("triedSources", "")
        zdic_tried = f"汉典zdic.net|{BASE_URL}{urllib.parse.quote(head)}|missing-gloss"
        if tried:
            tried = tried + ";" + zdic_tried
        else:
            tried = zdic_tried
        attempts = str(int(old.get("attempts", "1") or "1") + 1)
        out.append({
            "id": head, "domain": "dict", "subject": head, "missingFields": "释义",
            "triedSources": tried,
            "nextSources": old.get("nextSources",
                "希麟《續一切經音義》;可洪《新集藏經音義隨函錄》;五音篇海/歷代鐘鼎字源;"
                "教育部重編國語辭典修訂本(仅核对不入包);漢語大字典(在保护期,仅人工查检)"),
            "retryPolicy": "weekly: 先按部首+笔画在備考字书/篇海复核;联网补拉 PD 续音义与随函錄;"
                           "仍缺保留待考并标注 Unicode 扩展区未收字;全程禁止自造释义",
            "attempts": attempts, "lastAttemptUtc": now, "status": "STILL-MISSING",
            "note": f"扩展区 {zone}；汉典 20261207 复核无成训（义未详/弱训释/互见/半岛专用义项），待下一轮 PD 字书补拉复核",
        })
    return out


def write_unresolved(rows: list[dict]) -> None:
    cols = ["id", "domain", "subject", "missingFields", "triedSources", "nextSources",
            "retryPolicy", "attempts", "lastAttemptUtc", "status", "note"]
    tmp = UNRES_TSV + ".tmp"
    with open(tmp, "w", encoding="utf-8") as fh:
        fh.write("# dict 域未解台账（D-01 backfill-dict-zdic-20261207.py 重建；统一 schema 见 README.md）\n")
        fh.write("\t".join(cols) + "\n")
        for row in rows:
            fh.write("\t".join(row.get(c, "") for c in cols) + "\n")
    os.replace(tmp, UNRES_TSV)


def load_prior_ledger() -> dict[str, dict]:
    prior: dict[str, dict] = {}
    if not os.path.exists(UNRES_TSV):
        return prior
    with open(UNRES_TSV, encoding="utf-8") as fh:
        header: list[str] | None = None
        for line in fh:
            if line.startswith("#") or not line.strip():
                continue
            parts = line.rstrip("\n").split("\t")
            if header is None:
                header = parts
                continue
            if len(parts) == len(header):
                prior[parts[0]] = dict(zip(header, parts))
    return prior


def main() -> int:
    global DELAY_SEC
    ap = argparse.ArgumentParser()
    ap.add_argument("--plan", action="store_true")
    ap.add_argument("--apply", action="store_true")
    ap.add_argument("--limit", type=int, default=None)
    ap.add_argument("--delay", type=float, default=DELAY_SEC,
                    help="单请求间隔秒数（默认 3.0，不得低于 3.0）")
    args = ap.parse_args()
    DELAY_SEC = max(3.0, args.delay)

    rows = read_rows()
    pending = [r[COL_CHAR] for r in rows
               if len(r) == PHYSICAL_COLS and r[COL_GLOSS].strip() == "待考"]
    prior = load_prior_ledger()

    probe_out = probe(pending, args.limit)
    results = probe_out["results"]
    accepted = [r for r in results if r["verdict"] == "accept"]
    weak = [r for r in results if r["verdict"] == "weak"]
    noentry = [r for r in results if r["verdict"] == "no-entry"]
    errs = [r for r in results if r["verdict"].startswith("http-")]
    limited = bool(probe_out.get("limited"))

    by_zone: dict[str, int] = {}
    for r in results:
        if "zone" in r:
            by_zone[r["zone"]] = by_zone.get(r["zone"], 0) + 1

    status = "PAUSED-RATE-LIMIT" if limited else (
        "COMPLETE" if probe_out["scanned"] >= len(pending) else "RESUMABLE")
    report = {
        "round": "D-01 backfill-dict-zdic-20261207",
        "pending_before": len(pending),
        "scanned": probe_out["scanned"],
        "live_requests": probe_out.get("live_requests", 0),
        "delay_sec": DELAY_SEC,
        "concurrency": 1,
        "limit_signal_received": limited,
        "limited_ch": probe_out.get("limited_ch", ""),
        "status": status,
        "by_zone_scanned": by_zone,
        "accepted": len(accepted),
        "weak_dropped": len(weak),
        "no_entry": len(noentry),
        "fetch_error": len(errs),
        "candidates": [{k: r[k] for k in ("ch", "zone", "gloss", "conf", "senses")}
                       for r in accepted],
        "generated_at": datetime.datetime.now().astimezone().isoformat(timespec="seconds"),
    }
    os.makedirs(CACHE_DIR, exist_ok=True)
    with open(REPORT, "w", encoding="utf-8") as fh:
        json.dump(report, fh, ensure_ascii=False, indent=2)

    print(f"待考 {len(pending)}；本轮扫描 {probe_out['scanned']}；"
          f"真实请求 {probe_out.get('live_requests', 0)}；间隔 {DELAY_SEC}s；状态 {status}")
    print(f"可回填 {len(accepted)}；弱训释拒收 {len(weak)}；无条目 {len(noentry)}；抓取错误 {len(errs)}")
    for r in accepted[:50]:
        print(f"  ✓ {r['ch']} ← {r['gloss']}〔{r['conf']}〕")
    if len(accepted) > 50:
        print(f"  …其余 {len(accepted) - 50} 条见报告 JSON")

    if limited:
        # 命中限流信号：本轮不落盘（不 promote/repair/重建台账），缓存断点保留，下轮续跑。
        print("命中站点限流信号，本轮暂停拉取；已缓存页面保留，未回填任何条目。", file=sys.stderr)
        return 0

    if not args.apply:
        print("（--plan 预演，未写盘；报告草稿：%s）" % os.path.relpath(REPORT, REPO_ROOT))
        return 0

    if errs:
        # 抓取失败的字头不回填、保留待考；不阻断本批已核成训落盘，下轮断点续跑。
        print(f"警告：{len(errs)} 条抓取失败，未回填，保留待考："
              + "、".join(r["ch"] for r in errs[:10]))

    os.makedirs(BACKUP_DIR, exist_ok=True)
    stamp = datetime.datetime.now().strftime("%Y%m%d%H%M%S")
    backup = os.path.join(BACKUP_DIR, f"char_dict.{stamp}-zdic")
    shutil.copy2(DICT_PATH, backup)

    for r in accepted:
        promote(r["ch"], r["gloss"], SOURCE_TAG, r["conf"])

    subprocess.run([sys.executable, OVERLAY, "--repair", "--domain", "dict"],
                   check=True, capture_output=True, text=True)
    proc = subprocess.run([sys.executable, OVERLAY, "--check", "--domain", "dict"],
                          capture_output=True, text=True)
    print(proc.stdout.strip())

    rows2 = read_rows()
    remaining = [r[COL_CHAR] for r in rows2
                 if len(r) == PHYSICAL_COLS and r[COL_GLOSS].strip() == "待考"]
    write_unresolved(rebuild_unresolved(remaining, prior, {r["ch"] for r in accepted}))

    report["pending_after"] = len(remaining)
    report["backup"] = backup
    with open(REPORT, "w", encoding="utf-8") as fh:
        json.dump(report, fh, ensure_ascii=False, indent=2)

    print(f"回填 {len(accepted)}；未解 {len(remaining)}；备份：{os.path.relpath(backup, REPO_ROOT)}")
    return 0 if proc.returncode == 0 else proc.returncode


if __name__ == "__main__":
    raise SystemExit(main())
