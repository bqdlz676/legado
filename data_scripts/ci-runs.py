#!/usr/bin/env python3
"""CI run 采集器（18 棒 / N-002）。

为什么单独写：红的判定必须建立在「同一 sha 前后两次结论」上，网页点不出差集，
所以先把 run 的元信息拉成行，供台账与差集脚本消费。

用法：
  python3 data_scripts/ci-runs.py            # 最近 10 次
  python3 data_scripts/ci-runs.py -n 40      # 最近 40 次
  python3 data_scripts/ci-runs.py -n 20 --branch wip/mech-20261207
  python3 data_scripts/ci-runs.py -n 10 --jobs   # 失败 run 追加失败 job 名

令牌：只从 ~/.git-credentials 读，绝不写进仓库、绝不打印。
退出码：0 正常；2 无令牌；3 无网络或 API 失败。
"""
import argparse
import json
import os
import re
import sys
import urllib.error
import urllib.parse
import urllib.request
from datetime import datetime

REPO = "bqdlz676/legado"
API = "https://api.github.com"
CRED = os.path.expanduser("~/.git-credentials")


def token() -> str:
    """从 git 凭据库取第一个 ghp_/gho_/github_pat_ 令牌；找不到直接退 2，不做交互提示。"""
    try:
        raw = open(CRED, encoding="utf-8", errors="ignore").read()
    except OSError:
        sys.exit(2)
    m = re.search(r"(gh[pou]_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,})", raw)
    if not m:
        sys.exit(2)
    return m.group(1)


def api(path: str, tok: str) -> dict:
    """单次 GET；403/404 与网络错误统一折算成退出码 3，避免脚本静默返回空表。"""
    req = urllib.request.Request(API + path, headers={
        "Authorization": "token " + tok,
        "Accept": "application/vnd.github+json",
    })
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            return json.load(r)
    except (urllib.error.URLError, urllib.error.HTTPError, TimeoutError) as e:
        print("api-error: %s" % e, file=sys.stderr)
        sys.exit(3)


def queue_seconds(run: dict) -> int:
    """排队时长 = started_at - created_at；未开跑记 -1，不是 0（0 会被误读成秒起）。"""
    try:
        c = datetime.fromisoformat(run["created_at"].replace("Z", "+00:00"))
        s = run.get("run_started_at") or run.get("started_at")
        if not s:
            return -1
        return int((datetime.fromisoformat(s.replace("Z", "+00:00")) - c).total_seconds())
    except Exception:
        return -1


def failed_jobs(run_id: int, tok: str) -> str:
    """只对失败 run 取 job 名，省掉 90% 的 API 调用。"""
    data = api("/repos/%s/actions/runs/%d/jobs?per_page=100" % (REPO, run_id), tok)
    return ";".join(j["name"] for j in data.get("jobs", []) if j.get("conclusion") == "failure")


def main() -> int:
    p = argparse.ArgumentParser()
    p.add_argument("-n", type=int, default=10, help="次数，默认 10")
    p.add_argument("--branch", default="", help="按分支过滤")
    p.add_argument("--jobs", action="store_true", help="失败 run 追加失败 job 名")
    a = p.parse_args()

    tok = token()
    path = "/repos/%s/actions/runs?per_page=%d" % (REPO, max(1, min(a.n, 100)))
    if a.branch:
        path += "&branch=" + urllib.parse.quote(a.branch, safe="")
    runs = api(path, tok).get("workflow_runs", [])

    print("id\tbranch\tsha9\tstatus\tconclusion\tqueue_s\tfailed_jobs")
    for r in runs:
        jobs = failed_jobs(r["id"], tok) if (a.jobs and r.get("conclusion") == "failure") else ""
        print("%d\t%s\t%s\t%s\t%s\t%d\t%s" % (
            r["id"], r.get("head_branch", ""), r.get("head_sha", "")[:9],
            r.get("status", ""), r.get("conclusion") or "-", queue_seconds(r), jobs))
    return 0


if __name__ == "__main__":
    sys.exit(main())
