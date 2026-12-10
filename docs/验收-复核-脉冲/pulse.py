#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""脉冲：三线异步协商的最小状态机。规格见 docs/验收-复核-脉冲协议.md

三条会话不能互相唤醒，Issue 是唯一的持久总线。本工具只做四件事：
  1) 读 #13 的注释，解析 STATE / PROP / ACK / NAK / AUTO / CMD 六种记号；
  2) 打印摘要：我欠谁回执、谁等我表态、哪些提案到点可执行、哪条线失联；
  3) 写本线心跳（STATE，原地更新同一条注释，不刷屏、不进 git 历史）；
  4) 发评论 / 回执。

用法：
  pulse.py                                   # == --digest
  pulse.py --state --doing "v3.1 审校" --eta 2026-12-04T11:00Z
  pulse.py --say "[V→C] ..."
  pulse.py --ack CMD-001 --say "[V→C] 收到"
环境变量：PULSE_LINE(V/A/C)  PULSE_ISSUE(13)  PULSE_REPO  GH_TOKEN
"""
import argparse
import json
import os
import time
import re
import subprocess
import sys
import urllib.error
import urllib.request
from datetime import datetime, timezone

REPO = os.environ.get("PULSE_REPO", "bqdlz676/legado")
ISSUE = os.environ.get("PULSE_ISSUE", "13")
LINE = os.environ.get("PULSE_LINE", "V")
STATE_ID_FILE = os.path.expanduser("~/.pulse/state-%s.id" % LINE)
LINES = ("A", "C", "V")

PROP_RE = re.compile(r"^PROP\|(P-[\w.-]+)\|([AVC])\|ttl=([\d.]+)\|deadline=(\S+)", re.M)
CMD_RE = re.compile(r"^CMD(?:-|\|CMD-)(\d{3})\s*\|\s*(P[0-2])\s*\|\s*(?:目标[:：])?\s*([^|\n]*)\|\s*(?:截止[:：])?\s*([^\n]*)", re.M)
ACK_RE = re.compile(r"ACK\|(CMD-\d{3}|P-[\w.-]+)\|([AVC])")
NAK_RE = re.compile(r"^NAK\|(P-[\w.-]+)\|([AVC])\b", re.M)
AUTO_RE = re.compile(r"AUTO\|(P-[\w.-]+)\|by:([AVC])")
STATE_RE = re.compile(r"^STATE\|([AVC])\|(\S+)", re.M)


# ---------- 基础设施 ----------
def token():
    if os.environ.get("GH_TOKEN"):
        return os.environ["GH_TOKEN"].strip()
    cmd = r"""grep '@github.com' ~/.git-credentials | sed -E 's#https://[^:]+:([^@]+)@github.com#\1#' | tr -d '\r\n'"""
    out = subprocess.run(cmd, shell=True, capture_output=True, text=True).stdout.strip()
    if not out:
        sys.exit("无凭据：~/.git-credentials 里找不到 @github.com 行")
    return out


def api(path, method="GET", body=None):
    req = urllib.request.Request(
        "https://api.github.com" + path, method=method,
        data=json.dumps(body).encode() if body else None)
    req.add_header("Authorization", "Bearer " + token())
    req.add_header("Accept", "application/vnd.github+json")
    req.add_header("User-Agent", "pulse/1")
    if body:
        req.add_header("Content-Type", "application/json")
    try:
        with urllib.request.urlopen(req, timeout=30) as r:  # urllib 走 HTTP/1.1
            return json.load(r)
    except urllib.error.HTTPError as e:
        sys.exit("HTTP %s %s" % (e.code, e.read()[:300].decode("utf-8", "replace")))


def comments():
    """正文也算一条：CMD/机制常直接写在 issue body 里，漏读等于没收到。"""
    issue = api("/repos/%s/issues/%s" % (REPO, ISSUE))
    out, page = [{"id": 0, "body": issue.get("body") or "",
                  "created_at": issue.get("created_at")}], 1
    while True:
        d = api("/repos/%s/issues/%s/comments?per_page=100&page=%d" % (REPO, ISSUE, page))
        out += d
        if len(d) < 100:
            return out
        page += 1


def now():
    return datetime.now(timezone.utc)


def ts(s):
    try:
        return datetime.fromisoformat(s.replace("Z", "+00:00"))
    except Exception:
        return None


def age(s):
    t = ts(s)
    if not t:
        return "?"
    m = (now() - t).total_seconds() / 60
    if m < 1:
        return "刚刚"
    if m < 60:
        return "%dmin" % m
    return "%.1fh" % (m / 60)


# ---------- 解析 ----------
TARGET_MAP = {"写码": "A", "验闸": "C", "验收": "V", "全体": "ACV",
              "三条线": "ACV", "ALL": "ACV", "全部": "ACV"}


def targets(t):
    t = (t or "").strip()
    for k, v in TARGET_MAP.items():
        if k in t:
            return v
    return t


def parse(cs):
    states, props, cmds, acks, naks, autos = {}, [], [], set(), set(), set()
    for c in cs:
        b = c.get("body") or ""
        for ln in b.splitlines():
            if not ln.startswith("STATE|"):
                continue
            p = ln.split("|")
            if len(p) < 3 or p[1] not in LINES:
                continue
            # 两种写法都收：STATE|<线>|<ISO> + json，或 STATE|<线>|活|头 <sha>|...
            states[p[1]] = {"ts": p[2] if re.match(r"\d{4}-\d{2}-\d{2}T", p[2])
                            else c.get("created_at"), "raw": ln}
        for m in PROP_RE.finditer(b):
            props.append({"id": m.group(1), "owner": m.group(2),
                          "ttl": float(m.group(3)), "deadline": m.group(4),
                          "done": False})
        for m in CMD_RE.finditer(b):
            cmds.append({"id": "CMD-" + m.group(1), "pri": m.group(2),
                         "target": targets(m.group(3)), "deadline": m.group(4).strip()})
        for m in ACK_RE.finditer(b):
            acks.add((m.group(1), m.group(2)))
        for m in NAK_RE.finditer(b):
            naks.add(m.group(1))
        for m in AUTO_RE.finditer(b):
            autos.add(m.group(1))
    return states, props, cmds, acks, naks, autos


def digest(cs):
    states, props, cmds, acks, naks, autos = parse(cs)
    L = []
    L.append("脉冲 %s UTC · line=%s · #%s（%d 条注释）" % (
        now().strftime("%m-%dT%H:%M"), LINE, ISSUE, len(cs)))

    hb = []
    for ln in LINES:
        s = states.get(ln)
        if s:
            tail = s["raw"].split("|", 3)[-1] if s["raw"].count("|") >= 2 else ""
            hb.append("%s %s%s" % (ln, age(s["ts"]), ("·" + tail[:26]) if s["raw"].split("|")[2] in LINES and "|" in s["raw"][6:] else ""))
        else:
            hb.append("%s 无心跳" % ln)
    L.append("[心跳] " + " · ".join(hb))

    miss = [c for c in cmds if LINE in c["target"]]
    todo = [c for c in miss if (c["id"], LINE) not in acks]
    if todo:
        L.append("[欠回执] " + " · ".join("%s(%s→%s)" % (c["id"], c["pri"], c["target"]) for c in todo))
    else:
        L.append("[欠回执] 无（CMD 共 %d 条，已回 %d）" % (
            len(cmds), len([a for a in acks if a[0].startswith("CMD-")])))

    wait, ready, closed, mine_open = [], [], [], []
    for p in props:
        if p["id"] in autos:
            closed.append(p["id"])
            continue
        mine = (p["owner"], LINE) in acks
        if p["owner"] == LINE:
            if p["id"] in naks:
                closed.append(p["id"] + "(被否)")
            elif p["deadline"] and ts(p["deadline"]) and ts(p["deadline"]) < now():
                ready.append((p, "属主=你：到点，执行默认并回 AUTO"))
            else:
                mine_open.append(p)
            continue
        if p["id"] in naks or mine:
            closed.append(p["id"] + ("(已否)" if p["id"] in naks else "(已回)"))
            continue
        if p["deadline"] and ts(p["deadline"]) and ts(p["deadline"]) < now():
            ready.append((p, "到点无否决：%s 面可执行默认" % p["owner"]))
        else:
            wait.append((p, "owner=%s 截止 %s" % (p["owner"], p["deadline"])))

    if mine_open:
        L.append("[我的提案] " + " · ".join("%s(截止 %s)" % (p["id"], p["deadline"]) for p in mine_open))
    if wait:
        L.append("[等我表态] " + " · ".join("%s(%s)" % (p["id"], w.split("：")[-1]) for p, w in wait))
    if ready:
        L.append("[到点可执行] " + " · ".join("%s(%s)" % (p["id"], w) for p, w in ready))
    if closed:
        L.append("[已收口] " + " · ".join(closed))

    stale = [ln for ln in LINES if ln != LINE and (
        not states.get(ln) or (ts(states[ln]["ts"]) and (now() - ts(states[ln]["ts"])).total_seconds() > 45 * 60))]
    if stale:
        L.append("[失联/STALE] " + " ".join(stale) + " —— 不代劳，按其提案默认值推进")

    acts = []
    if todo:
        acts.append("回执 %s" % ", ".join(c["id"] for c in todo))
    if ready:
        acts.append("执行 %s 的默认（限本面）并回 AUTO" % ready[0][0]["id"])
    if wait:
        acts.append("表态 %s" % ", ".join(p["id"] for p, _ in wait[:2]))
    L.append("[我该做] " + ("; ".join(acts) if acts else "无——只写心跳"))
    return "\n".join(L)


# ---------- 写 ----------
def post(body):
    d = api("/repos/%s/issues/%s/comments" % (REPO, ISSUE), "POST", {"body": body})
    return d.get("html_url", "")


def upsert_state(doing, eta, blocked):
    head = subprocess.run(["git", "rev-parse", "--short", "HEAD"],
                          capture_output=True, text=True).stdout.strip()
    body = ("STATE|%s|%s\n```json\n%s\n```" % (
        LINE, now().strftime("%Y-%m-%dT%H:%M:%SZ"),
        json.dumps({"line": LINE, "head": head, "doing": doing, "blocked_on": blocked,
                    "eta": eta, "by": "pulse.py"}, ensure_ascii=False)))
    cid = None
    if os.path.exists(STATE_ID_FILE):
        cid = open(STATE_ID_FILE).read().strip() or None
    if cid:
        try:
            api("/repos/%s/issues/comments/%s" % (REPO, cid), "PATCH", {"body": body})
            return "更新 STATE #%s" % cid
        except SystemExit:
            pass
    for c in comments():
        if (c.get("body") or "").lstrip().startswith("STATE|%s|" % LINE):
            api("/repos/%s/issues/comments/%s" % (REPO, c["id"]), "PATCH", {"body": body})
            os.makedirs(os.path.dirname(STATE_ID_FILE), exist_ok=True)
            open(STATE_ID_FILE, "w").write(str(c["id"]))
            return "认领并更新 STATE #%s" % c["id"]
    url = post(body)
    cid = url.rstrip("/").split("-")[-1]
    os.makedirs(os.path.dirname(STATE_ID_FILE), exist_ok=True)
    open(STATE_ID_FILE, "w").write(cid)
    return "新建 STATE #%s" % cid


def _git(*args):
    return subprocess.run(["git", "-c", "core.quotepath=false", *args],
                          capture_output=True, text=True).stdout


def _med(xs):
    xs = sorted(xs)
    return xs[len(xs) // 2] if xs else None


def metrics():
    """效率体检：只报可核的数，不做评价。判据见协议 §11。"""
    L = ["效率体检 %s UTC" % now().strftime("%m-%dT%H:%M")]

    # 1 吞吐：近 1h / 6h / 24h 的单数（按提交前缀）
    rows = _git("log", "--all", "--since=24 hours ago", "--format=%ct\t%s").splitlines()
    import collections
    for win, hours in (("1h", 1), ("6h", 6), ("24h", 24)):
        c = collections.Counter()
        for r in rows:
            cts, _, subj = r.partition("\t")
            m = re.match(r"^([WG RH])-?\d+|^([WG RH])-\d+", subj)
            if not m:
                continue
            if now().timestamp() - int(cts) <= hours * 3600:
                c[subj[0]] += 1
        L.append("[吞吐 %s] W=%d G=%d R=%d（单/h：%.1f）" % (
            win, c.get("W", 0), c.get("G", 0), c.get("R", 0), c.get("W", 0) / hours))

    # 2 队列：队首等待与超时
    qf = os.path.join(subprocess.run(["git", "rev-parse", "--show-toplevel"],
                                     capture_output=True, text=True).stdout.strip(), ".queue/queue.json")
    if os.path.exists(qf):
        try:
            q = json.load(open(qf))
            items = q.get("items", [])
            queued = [i for i in items if i.get("status") == "queued"]
            run = [i for i in items if i.get("status") == "in_progress"]
            wait = (time.time() - queued[0]["enqueued"]) / 60 if queued else 0
            over = len([i for i in run if (time.time() - i.get("started", i["enqueued"])) > 7200])
            L.append("[队列] queued=%d in_progress=%d 队首等 %.0fmin OVERDUE=%d" % (
                len(queued), len(run), wait, over))
        except Exception as e:
            L.append("[队列] 读不动：%s" % e)
    else:
        L.append("[队列] 无 .queue/queue.json（本机还没排过队）")

    # 3 协商延迟：PROP/CMD 提出到首个 ACK 的中位分钟数
    cs = comments()
    def first(pred):
        ts_ = [ts(c["created_at"]) for c in cs if pred(c.get("body") or "")]
        return min([t for t in ts_ if t]) if any(t for t in ts_) else None
    props = sorted({m.group(1) for c in cs for m in PROP_RE.finditer(c.get("body") or "")})
    lat = []
    for pid in props:
        t0 = first(lambda b, pid=pid: ("PROP|%s|" % pid) in b)
        t1 = first(lambda b, pid=pid: ("ACK|%s|" % pid) in b)
        if t0 and t1:
            lat.append((t1 - t0).total_seconds() / 60)
    cmds = sorted({"CMD-" + m.group(1) for c in cs for m in CMD_RE.finditer(c.get("body") or "")})
    clat = []
    for cid in cmds:
        t0 = first(lambda b, cid=cid: cid in b)
        t1 = first(lambda b, cid=cid: ("ACK|%s|" % cid) in b)
        if t0 and t1:
            clat.append((t1 - t0).total_seconds() / 60)
    fmt = lambda xs: "n=%d 中位 %.0fmin" % (len(xs), _med(xs)) if xs else "n=0"
    L.append("[协商延迟] PROP→ACK %s · CMD→回执 %s" % (fmt(lat), fmt(clat)))

    # 4 心跳在线
    states, _, _, _, _, _ = parse(cs)
    L.append("[心跳] " + " · ".join(
        "%s %s" % (ln, age(states[ln]["ts"]) if states.get(ln) else "无") for ln in LINES))

    # 5 返工与停滞
    rev = len([r for r in _git("log", "--all", "--since=24 hours ago", "--format=%s").splitlines()
               if r.lower().startswith("revert")])
    L.append("[返工] 近 24h revert=%d" % rev)

    # 6 判定
    warns = []
    if not lat and not clat:
        warns.append("协商延迟无可算样本（都还没走完一个 PROP 往返）")
    if lat and _med(lat) > 360:
        warns.append("PROP 中位延迟 >6h")
    if clat and _med(clat) > 240:
        warns.append("CMD 回执中位 >4h")
    L.append("[判定] " + ("; ".join(warns) if warns else "样本不足，先记账不下结论"))
    return "\n".join(L)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--digest", action="store_true")
    ap.add_argument("--metrics", action="store_true")
    ap.add_argument("--state", action="store_true")
    ap.add_argument("--doing", default="-")
    ap.add_argument("--eta", default="-")
    ap.add_argument("--blocked", default="none")
    ap.add_argument("--say", default="")
    ap.add_argument("--ack", default="")
    args = ap.parse_args()

    if args.state:
        print(upsert_state(args.doing, args.eta, args.blocked))
    if args.say or args.ack:
        body = args.say
        if args.ack:
            body = ("ACK|%s|%s\n%s" % (args.ack, LINE, body)).strip()
        print(post(body))
    if args.metrics:
        print(metrics())
    if not (args.state or args.say or args.ack or args.metrics):
        print(digest(comments()))


if __name__ == "__main__":
    main()
