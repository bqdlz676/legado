#!/usr/bin/env python3
"""CI 失败日志提取器（18 棒 / N-003、N-004、N-010）。

为什么要有它：修红要求「一次一处、修完立刻 push、拿差集证明」，可 Actions 页面只能人眼看。
本脚本把失败 job 的日志拉下来，剥成「文件:行: 错误」的行集合，于是两次 run 之间可以求差集，
从而证明「我修掉了这一处，且没引入新的」。

用法：
  python3 data_scripts/ci-log.py --run 48518783611              # 首 20 条错误
  python3 data_scripts/ci-log.py --run 48518783611 --all         # 全部
  python3 data_scripts/ci-log.py --run 48518783611 --jobs        # 只看哪些 job 红了
  python3 data_scripts/ci-log.py --diff 48506316815 48518783611  # A 为旧、B 为新：消失/新增
  python3 data_scripts/ci-log.py --run 48518783611 --shards      # 四分片谁先红

令牌：只从 ~/.git-credentials 读。日志下载走 302，必须跟随跳转。
退出码：0 正常；2 无令牌；3 API/下载失败；4 该 run 无失败 job。
"""
import argparse
import json
import os
import re
import sys
import urllib.error
import urllib.request

REPO = "bqdlz676/legado"
API = "https://api.github.com"
CRED = os.path.expanduser("~/.git-credentials")

# Kotlin/Gradle 的报错行都长这样：`e: file:///path/X.kt:123:45 message`。
# 也有 `X.kt:123: error: ...` 的 javac 形态，两种都收。
ERR = re.compile(r"^(?:e: )?(?:file://)?(?P<path>[^\s:]+\.(?:kt|kts|java)):(?P<line>\d+)(?::\d+)?:?\s*(?:error: )?(?P<msg>.+)$")

# 原始日志每行都带 GitHub 的 ISO 时间戳前缀，不去掉则行首匹配永远落空。
TS = re.compile(r"^\d{4}-\d\d-\d\dT[\d:.]+Z\s?")


def token() -> str:
    try:
        raw = open(CRED, encoding="utf-8", errors="ignore").read()
    except OSError:
        sys.exit(2)
    m = re.search(r"(gh[pou]_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,})", raw)
    if not m:
        sys.exit(2)
    return m.group(1)


def api(path: str, tok: str):
    req = urllib.request.Request(API + path, headers={
        "Authorization": "token " + tok, "Accept": "application/vnd.github+json"})
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            return json.load(r)
    except (urllib.error.URLError, urllib.error.HTTPError, TimeoutError) as e:
        print("api-error: %s" % e, file=sys.stderr)
        sys.exit(3)


def jobs(run_id: int, tok: str):
    out, page = [], 1
    while True:
        d = api("/repos/%s/actions/runs/%d/jobs?per_page=100&page=%d" % (REPO, run_id, page), tok)
        out += d.get("jobs", [])
        if len(d.get("jobs", [])) < 100:
            return out
        page += 1


class _NoRedirect(urllib.request.HTTPRedirectHandler):
    """拦住 302：GitHub 的日志地址会跳到 Azure 签名 URL，URL 自带签名后再带 Authorization 会被 403 拒。"""

    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


def job_log(job_id: int, tok: str) -> str:
    """先带令牌拿 302 的 Location，再不带令牌去取正文；两条请求各自只做该做的事。"""
    url = "%s/repos/%s/actions/jobs/%d/logs" % (API, REPO, job_id)
    req = urllib.request.Request(url, headers={
        "Authorization": "token " + tok, "Accept": "application/vnd.github+json"})
    opener = urllib.request.build_opener(_NoRedirect)
    try:
        try:
            opener.open(req, timeout=60)
            print("log-error job=%d: 期望 302 却拿到 2xx" % job_id, file=sys.stderr)
            return ""
        except urllib.error.HTTPError as e:
            if e.code not in (301, 302, 303, 307, 308):
                print("log-error job=%d: %s" % (job_id, e), file=sys.stderr)
                return ""
            location = e.headers.get("Location")
        if not location:
            return ""
        with urllib.request.urlopen(location, timeout=60) as r:
            return r.read().decode("utf-8", "replace")
    except (urllib.error.URLError, urllib.error.HTTPError, TimeoutError) as e:
        print("log-error job=%d: %s" % (job_id, e), file=sys.stderr)
        return ""


def errors_of(run_id: int, tok: str) -> dict:
    """返回 {「文件:行: 消息」: 出现次数}。按集合消费，天然去重。"""
    out = {}
    failed = [j for j in jobs(run_id, tok) if j.get("conclusion") == "failure"]
    if not failed:
        sys.exit(4)
    for j in failed:
        for line in job_log(j["id"], tok).splitlines():
            m = ERR.match(TS.sub("", line.strip()))
            if not m:
                continue
            key = "%s:%s: %s" % (os.path.basename(m.group("path")), m.group("line"), m.group("msg")[:160])
            out[key] = out.get(key, 0) + 1
    return out


def shard_first(run_id: int, tok: str):
    """四分片：按 job 的 started_at 排序取最早红的，回答「哪片先红」。"""
    rows = []
    for j in jobs(run_id, tok):
        if j.get("conclusion") != "failure":
            continue
        s = j.get("started_at")
        rows.append((s or "9999", j["name"]))
    return sorted(rows)


def main() -> int:
    p = argparse.ArgumentParser()
    p.add_argument("--run", type=int)
    p.add_argument("--diff", nargs=2, type=int, metavar=("OLD", "NEW"))
    p.add_argument("--all", action="store_true")
    p.add_argument("--jobs", action="store_true")
    p.add_argument("--shards", action="store_true")
    a = p.parse_args()
    tok = token()

    if a.diff:
        old, new = errors_of(a.diff[0], tok), errors_of(a.diff[1], tok)
        gone = sorted(set(old) - set(new))
        added = sorted(set(new) - set(old))
        print("== 消失的 error (%d)" % len(gone))
        for k in gone:
            print("  - " + k)
        print("== 新增的 error (%d)" % len(added))
        for k in added:
            print("  + " + k)
        return 0

    if not a.run:
        p.error("--run 或 --diff 必填")

    if a.jobs:
        for j in jobs(a.run, tok):
            if j.get("conclusion") == "failure":
                bad = [s["name"] for s in (j.get("steps") or []) if s.get("conclusion") == "failure"]
                print("%s\t%s" % (j["name"], ",".join(bad)))
        return 0

    if a.shards:
        for s, name in shard_first(a.run, tok):
            print("%s\t%s" % (s, name))
        return 0

    errs = errors_of(a.run, tok)
    keys = sorted(errs)
    print("== %d 条错误（去重后）" % len(keys))
    for k in (keys if a.all else keys[:20]):
        print("  " + k)
    return 0


if __name__ == "__main__":
    sys.exit(main())
