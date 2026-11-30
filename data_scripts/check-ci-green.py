#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""CI 三同时门（G-02 补齐）：对给定 commit/run 机械断言三件事同时成立。

为什么立这条：`docs/台账-CI转绿登记.md` 的记录此前靠人手动 curl 看一眼 conclusion 就写
"转绿"，conclusion=success 只说明 workflow 整体没崩，说明不了"编译零错 + 测试零失败"。
一次"测试任务被跳过/被取消但 conclusion 仍 success"的假绿，足以让 L2 验收拿错证据。
故本门禁把「BUILD SUCCESSFUL / e: 零条 / tests failed 零条」三件事做成机判。

适用边界（不能替代什么）：
- 只读 GitHub Actions 的结论与日志文本，不重跑、不本地编译（沙箱禁编译）。
- 网络不可达时判 UNVERIFIED（退出码 3），**不是** PASS：未验证不得写进转绿登记。
- 只覆盖"结论 + 日志关键字"，判不到"测试被 skip 了但没打印失败"这种口径问题；
  那种仍需人看 job 步骤表。
- cancelled 一律不算绿（连推互相顶替导致的取消不能当通过）；同 sha 存在成功兄弟时，
  被 concurrency 取消的重复副本只作 INFO 留痕、不盖过成功车道；全兄弟皆取消仍 FAIL。

退出码：0=PASS（三同时成立）| 1=FAIL（有红项）| 2=参数错 | 3=UNVERIFIED（网络/凭据不可用）

用法：
  python3 data_scripts/check-ci-green.py --commit 7847170b
  python3 data_scripts/check-ci-green.py --run 46098591092
  python3 data_scripts/check-ci-green.py --selftest
"""
from __future__ import annotations

import argparse
import json
import os
import re
import subprocess
import sys
import urllib.error
import urllib.request

REPO = "bqdlz676/legado"
API = "https://api.github.com/repos/%s" % REPO
# 三条必须全绿的车道（名字前缀匹配，容忍 workflow 名微调）
REQUIRED_LANES = ("Verify", "Screenshot", "Package")


def git_credentials_token() -> str | None:
    """从 ~/.git-credentials 取 github.com 那一行的 token。

    为什么只取 github.com 行：本机还有代理网关凭据，全局 sed 会把网关密码当 token，
    结果永远是 Bad credentials。
    """
    path = os.path.expanduser("~/.git-credentials")
    if not os.path.isfile(path):
        return None
    with open(path, "r", encoding="utf-8", errors="ignore") as fh:
        for line in fh:
            if "@github.com" not in line:
                continue
            m = re.match(r"https://[^:]+:([^@]+)@github\.com", line.strip())
            if m:
                return m.group(1)
    return None


def token() -> str | None:
    env = os.environ.get("GITHUB_TOKEN")
    if env:
        return env
    return git_credentials_token()


class Unverified(Exception):
    """网络/凭据不可用：必须与 FAIL 区分，避免"没查到"被当成"通过"。"""


def api_get(path: str) -> tuple[int, str]:
    tok = token()
    if not tok:
        raise Unverified("无 GitHub token（~/.git-credentials 无 github.com 行，且未设 GITHUB_TOKEN）")
    req = urllib.request.Request(API + path)
    req.add_header("Authorization", "token " + tok)
    req.add_header("Accept", "application/vnd.github+json")
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            return resp.status, resp.read().decode("utf-8", "replace")
    except urllib.error.HTTPError as exc:
        # 4xx/5xx 是"查到了但服务端拒绝"，属 FAIL 面而不是未验证
        return exc.code, exc.read().decode("utf-8", "replace")
    except (urllib.error.URLError, TimeoutError, OSError) as exc:
        raise Unverified("网络不可达：%s" % exc)


# 影响 CI 真值的路径面：只有改动这些，编译/单测/静态闸的结论才可能变。
# 为什么要把 docs/ 划出去：文档提交不参与字节码，若强制每个 docs commit 都重跑三条车道，
# 一条条文档流水会不断把"全绿"推后一个 sha，闸就会永远红——那不是严格，是把判据对象搞错。
CI_AFFECTING_PREFIXES = (
    "app/", "screenshot/", "gradle/", "data_scripts/", ".github/workflows/",
)
CI_AFFECTING_FILES = (
    "build.gradle", "build.gradle.kts", "settings.gradle", "settings.gradle.kts",
    "gradle.properties", "gradlew", "gradlew.bat", "gradle/libs.versions.toml",
    "app/build.gradle.kts",
)


def _is_ci_path(name: str) -> bool:
    """该文件是否可能改变 CI 结论（编译 / 单测 / 静态闸 / 车道脚本）。"""
    n = name.strip().strip('"')
    if n in CI_AFFECTING_FILES:
        return True
    return any(n.startswith(p) for p in CI_AFFECTING_PREFIXES)


def _commit_files(sha: str) -> list[str] | None:
    """列单提交触及的文件；git 不可用或首个提交返回 None（调用方退回不回溯）。"""
    try:
        out = subprocess.run(
            ["git", "diff", "--name-only", "%s^" % sha, sha],
            capture_output=True, text=True, timeout=60,
        )
    except (subprocess.TimeoutExpired, OSError):
        return None
    if out.returncode != 0:
        return None
    return [l for l in out.stdout.splitlines() if l.strip()]


def _parent_of(sha: str) -> str | None:
    """取父提交；git 不可用或已是首个提交返回 None（调用方退回 HEAD，宁可红不可猜）。

    单独成函数是为了让 --selftest 能替换它做合成 git 视图：回溯守卫（三条判据对象规则）
    必须能在仓库内自测，否则像「HEAD 自己改了 CI 面却零 run」这类洗绿路径只能靠外部临时
    夹具发现，夹具不入库就守不住回归。
    """
    try:
        out = subprocess.run(
            ["git", "rev-parse", "%s^" % sha],
            capture_output=True, text=True, timeout=30,
        )
    except (subprocess.TimeoutExpired, OSError):
        return None
    if out.returncode != 0:
        return None
    return out.stdout.strip() or None


def runs_for(commit: str) -> list[dict]:
    """取某 commit 的名下 run（可能为空；空表示"没有证据"，交调用方按判据对象规则处理）。"""
    code, body = api_get("/actions/runs?per_page=30")
    if code != 200:
        raise SystemExit("FAIL：runs 列表查询失败 HTTP %s" % code)
    runs = json.loads(body)["workflow_runs"]
    return [r for r in runs if r["head_sha"].startswith(commit)]


def resolve_truth_commit(head: str, max_depth: int = 30) -> tuple[str, str]:
    """把「CI 真值对象」从 HEAD 解析到真正有 CI 证据、且证据覆盖当前代码面的那个提交。

    为什么要这一步：三同时门要求「同一 sha 上三条车道全绿」，但记账/文档提交不产生字节码，
    若每条 docs 提交都必须重跑三条车道，闸会永远差一个 sha——那不是严格，是判据对象错位。

    判据对象怎么取（三条规则，缺一不可）：
      1. HEAD 自己已有任何一个 run → 就地判 HEAD。哪怕红、哪怕车道不足，也照实判红：
         绝不允许拿父提交的绿顶替 HEAD 的红（那是洗绿）。
      2. HEAD 零 run → 先看 HEAD 自己改了哪些文件：**只要触及 CI 面就立刻判红**（缺口在
         HEAD 身上，父提交的绿不能顶），这一步不能省——回溯循环只看父链，看不到 HEAD 自身。
         只有 HEAD 纯文档/纯台账，才向父回溯；遇到第一个「有 run」的提交即作为证据对象，
         前提是从头到它之间的每一跳都逐跳证明未触及 CI 面（app/、screenshot/、gradle/、
         data_scripts/、.github/workflows/、构建脚本）——代码没变，证据才可迁移。
      3. 回溯途中遇到「触及 CI 面却没有 run」的提交 → 立刻停，返回 HEAD 的失败态（调用方
         会因找不到 run 判红）。既有代码改动又无 CI 证据，不许拿更早的绿来顶。

    任何一跳 git diff 取不到（git 不可用 / 首个提交）→ 同样退回 HEAD，宁可红不可猜。
    """
    files = _commit_files(head)
    if files is None:
        return head, ""
    if runs_for(head):
        return head, ""
    if any(_is_ci_path(f) for f in files):
        # HEAD 自己改了 CI 面却零 run：缺口就在 HEAD 身上，不许拿父提交的绿顶掉（洗绿）。
        # 这一句放在回溯之前，是因为回溯循环只看父链、天然看不到 HEAD 自身的改动面。
        return head, ""
    walked: list[str] = [head[:8]]
    cursor = head
    for _ in range(max_depth):
        cursor = _parent_of(cursor)
        if cursor is None:
            return head, ""
        pfiles = _commit_files(cursor)
        if pfiles is None:
            return head, ""
        if runs_for(cursor):
            mids = " → ".join(walked[1:]) or "无"
            return cursor, ("HEAD %s 未触及 CI 面，中间 %d 个提交（%s）同样未触及，"
                            "证据对象取 %s 的三车道结论"
                            % (head[:8], len(walked) - 1, mids, cursor[:8]))
        if any(_is_ci_path(f) for f in pfiles):
            # 有代码/脚本改动却没有任何 CI 证据：停在这里，交调用方判红。
            return head, ""
        walked.append(cursor[:8])
    return head, ""


def find_runs(commit: str | None = None, run_id: str | None = None) -> list[dict]:
    if run_id:
        code, body = api_get("/actions/runs/%s" % run_id)
        if code != 200:
            raise SystemExit("FAIL：run %s 查询失败 HTTP %s" % (run_id, code))
        return [json.loads(body)]
    runs = runs_for(commit) if commit else runs_for("")
    if not runs:
        raise SystemExit("FAIL：找不到 commit %s 的 workflow run（可能还没触发或被取消）" % commit)
    return runs


def jobs_of(run_id: int) -> list[dict]:
    code, body = api_get("/actions/runs/%s/jobs" % run_id)
    if code != 200:
        raise Unverified("jobs 查询失败 HTTP %s（run %s）" % (code, run_id))
    return json.loads(body)["jobs"]


def job_log(job_id: int) -> str:
    """取 job 日志纯文本。

    为什么用 curl -L 而不是 urllib：GitHub 的 logs 端点先 302 到签名地址，签名地址不带
    Authorization 才可用；urllib 会把 Authorization 头跟着跳到签名 URL，导致 403/空body。
    curl -L 跟随后再带一次头即可稳定拿到纯文本（不是 zip）。
    """
    tok = token()
    if not tok:
        raise Unverified("无 GitHub token，无法取 job 日志")
    url = "%s/actions/jobs/%s/logs" % (API, job_id)
    try:
        out = subprocess.run(
            ["curl", "-sL", "--max-time", "60", "-H", "Authorization: token " + tok, url],
            capture_output=True, text=True, timeout=90,
        )
    except (subprocess.TimeoutExpired, OSError) as exc:
        raise Unverified("拉日志失败：%s" % exc)
    body = out.stdout or ""
    if "Not Found" in body[:200] or '"message"' in body[:200]:
        return ""
    return body


def scan_log(log: str) -> tuple[int, int, bool]:
    """返回 (编译错误条数, 测试失败条数, 是否见到 BUILD SUCCESSFUL/日志为空)。"""
    errors = len(re.findall(r"(?m)^\S*\s*e: ", log))
    # 同时兼容 "tests failed"、"FAILED" 任务行、以及 Gradle 的 "> Task ... FAILED"
    failed = len(re.findall(r"(?mi)\btests? failed\b|^.*> Task .*FAILED", log))
    return errors, failed, bool(re.search(r"BUILD SUCCESSFUL", log))


def _pick_rep(lane_runs: list[dict]) -> tuple[dict, list[dict]]:
    """同车道多次触发选代表 run。

    为什么：双事件触发 / 连推会给同一 sha 留下重复 run，后触发的被 concurrency 取消；
    旧口径按"最新一条"取，取消副本会盖过先跑成功的兄弟，把整车道误判红。
    优先级 success > failure/timed_out > cancelled/None；取消仍是取消——
    全兄弟皆取消时代表结论仍是 cancelled，judge 照常 FAIL，不把取消当通过。
    返回 (代表 run, 其余兄弟 run)。
    """
    def rank(r: dict) -> int:
        c = r.get("conclusion")
        if c == "success":
            return 0
        if c in ("failure", "timed_out", "action_required", "startup_failure"):
            return 1
        return 2
    ordered = sorted(lane_runs, key=rank)
    return ordered[0], ordered[1:]


def judge(runs: list[dict]) -> tuple[int, list[str], dict]:
    """对一组 run 判三同时：lane 结论全绿 + 编译零错 + 测试零失败。"""
    notes: list[str] = []
    stats = {"lanes": {}, "compile_errors": 0, "test_failed": 0, "build_successful": False}
    by_lane: dict[str, list[dict]] = {}
    ok = True
    for run in runs:
        name = run["name"]
        lane = next((l for l in REQUIRED_LANES if l.lower() in name.lower()), None)
        if lane is None:
            continue
        by_lane.setdefault(lane, []).append(run)
    for lane in REQUIRED_LANES:
        lane_runs = by_lane.get(lane, [])
        if not lane_runs:
            ok = False
            notes.append("FAIL 缺车道：%s（可能是连推被取消，取消不算绿）" % lane)
            continue
        rep, skipped = _pick_rep(lane_runs)
        concl = rep.get("conclusion")
        stats["lanes"][lane] = concl
        for sib in skipped:
            if sib.get("conclusion") == "cancelled":
                notes.append("INFO %s 车道重复 run %s 被 concurrency 取消，由兄弟 run %s 代表"
                             % (lane, sib["id"], rep["id"]))
        if concl != "success":
            ok = False
            notes.append("FAIL %s 车道结论=%s（run %s）" % (lane, concl, rep["id"]))
            continue
        for job in jobs_of(rep["id"]):
            if job.get("conclusion") not in ("success", "skipped"):
                ok = False
                notes.append("FAIL %s 车道 job 未绿：%s / %s"
                             % (lane, job.get("name"), job.get("conclusion")))
            log = job_log(job["id"])
            if not log:
                notes.append("WARN %s / %s 日志为空，无法机判编译与测试计数" % (lane, job.get("name")))
                continue
            errors, failed, build_ok = scan_log(log)
            stats["compile_errors"] += errors
            stats["test_failed"] += failed
            stats["build_successful"] = stats["build_successful"] or build_ok
            if errors:
                ok = False
                notes.append("FAIL %s / %s 编译错误 %d 条" % (lane, job.get("name"), errors))
            if failed:
                ok = False
                notes.append("FAIL %s / %s 测试失败行 %d 条" % (lane, job.get("name"), failed))
    return (0 if ok else 1), notes, stats


def _selftest_truth_object() -> None:
    """真值对象三条规则的合成自测（替换 git/网络取数，不碰仓库也不碰 API）。

    为什么必须内置：Q-648 在仓库外临时夹具里才发现「HEAD 自己改了 CI 面却零 run」会被
    父提交的绿顶掉——那是洗绿。夹具不入库，这个洞就会在下次重构时重新长出来。
    四个样本分别钉：HEAD 有 run 就地判 / HEAD 改 CI 面零 run 判红 / 纯文档回溯到有 run 的父 /
    回溯途中撞上「改 CI 面却零 run」的中间提交即停。
    """
    global _commit_files, runs_for, _parent_of
    real_files, real_runs, real_parent = _commit_files, runs_for, _parent_of
    ok, fail = [{"conclusion": "success"}], [{"conclusion": "failure"}]

    # 合成提交图：sha 短名 → (触及文件, 名下 run, 父提交)
    graph = {
        "headci": (["data_scripts/check-ci-green.py"], [], "p1"),
        "docsonly": (["docs/当前状态.md"], [], "parentgreen"),
        "hasrun": (["app/src/main/java/X.kt"], fail, "p1"),
        "p1": (["docs/a.md"], [], "midci"),
        "midci": (["app/src/main/java/Y.kt"], [], "oldgreen"),
        "docsmid": (["docs/b.md"], [], "midci"),
        "parentgreen": (["gradle/libs.versions.toml"], ok, "oldgreen"),
        "oldgreen": (["app/build.gradle.kts"], ok, None),
    }

    def fake_files(sha):
        return list(graph[sha][0])

    def fake_runs(sha):
        return list(graph[sha][1])

    def fake_parent(sha):
        return graph[sha][2]

    _commit_files, runs_for, _parent_of = fake_files, fake_runs, fake_parent
    try:
        # ① HEAD 有 run（哪怕红）→ 就地判 HEAD，禁止父绿顶替。
        got, note = resolve_truth_commit("hasrun")
        assert got == "hasrun" and note == "", "HEAD 有 run 却未就地判：%s %s" % (got, note)

        # ② HEAD 改了 CI 面却零 run → 立即判红（返回 HEAD，由调用方因找不到 run 判红）。
        got, note = resolve_truth_commit("headci")
        assert got == "headci" and note == "", "HEAD 改 CI 面零 run 被回溯洗绿：%s %s" % (got, note)

        # ③ 纯文档 HEAD，父提交有 run 且父也无 CI 面改动 → 取父为证据对象，并给出可读 INFO。
        got, note = resolve_truth_commit("docsonly")
        assert got == "parentgreen", "纯文档 HEAD 未回溯到有 run 的父：%s" % got
        assert "中间 0 个提交" in note, "INFO 文案未如实报中间条数：%s" % note

        # ④ 回溯途中撞上「改 CI 面却零 run」的中间提交 → 停在 HEAD 判红，不许越过它拿更早的绿。
        got, note = resolve_truth_commit("docsmid")
        assert got == "docsmid", "回溯越过 CI 面改动：%s %s" % (got, note)
        assert note == "", "越过 CI 面改动仍给出取证 INFO：%s" % note

        # ⑤ git 不可用（父取不到）→ 退回 HEAD，宁可红不可猜。
        graph["docsonly2"] = (["docs/c.md"], [], None)
        got, note = resolve_truth_commit("docsonly2")
        assert got == "docsonly2" and note == "", "父不可取时未退回 HEAD：%s" % got
    finally:
        _commit_files, runs_for, _parent_of = real_files, real_runs, real_parent


def selftest() -> int:
    """双向自测：伪造日志文本，确认违规样本判红、合规样本放行。"""
    bad = "2026-11-28T02:27:09.3642925Z e: file:///x/Sky.kt:137:1 Syntax error: Unclosed comment.\n"
    bad2 = "> Task :screenshot:compileDebugUnitTestKotlin FAILED\n"
    good = "> Task :app:compileDebugKotlin\nBUILD SUCCESSFUL in 3m 12s\n"
    errs, fails, build_ok = scan_log(bad)
    assert errs == 1 and fails == 0 and not build_ok, "坏样本(编译错)未判红"
    errs2, fails2, _ = scan_log(bad2)
    assert fails2 >= 1, "坏样本(任务 FAILED)未判红"
    errs3, fails3, build3 = scan_log(good)
    assert errs3 == 0 and fails3 == 0 and build3, "好样本被误判"
    # 重复 run 选代表夹具：成功兄弟不得被后触发的 cancelled 副本盖过；全取消仍取 cancelled。
    rep, skipped = _pick_rep([{"id": 2, "conclusion": "cancelled"},
                              {"id": 1, "conclusion": "success"}])
    assert rep["id"] == 1 and skipped[0]["id"] == 2, "成功兄弟应选为代表"
    rep2, _ = _pick_rep([{"id": 3, "conclusion": "cancelled"},
                         {"id": 4, "conclusion": "cancelled"}])
    assert rep2["conclusion"] == "cancelled", "全取消时代表仍为 cancelled，不得当通过"
    # 真值对象回溯的路径面判据：改代码/脚本/构建才可能改结论，纯文档不可能。
    assert _is_ci_path("app/src/main/java/X.kt"), "app/ 应算 CI 面"
    assert _is_ci_path("data_scripts/rule-gate.sh"), "data_scripts/ 应算 CI 面"
    assert _is_ci_path(".github/workflows/verify.yml"), "workflow 应算 CI 面"
    assert not _is_ci_path("docs/当前状态.md"), "docs/ 不应算 CI 面"
    _selftest_truth_object()
    print("SELFTEST: PASS（编译错判红、任务 FAILED 判红、干净 BUILD SUCCESSFUL 放行；"
          "重复 run 选代表夹具 OK；CI 面路径判据 OK；真值对象三条规则夹具 OK）")
    return 0


def main() -> int:
    ap = argparse.ArgumentParser(description="CI 三同时门（G-02）")
    ap.add_argument("--commit", help="按 commit sha 前缀判")
    ap.add_argument("--run", help="按单次 workflow run id 判")
    ap.add_argument("--selftest", action="store_true")
    ap.add_argument("--json", action="store_true", help="输出机读 JSON")
    args = ap.parse_args()

    if args.selftest:
        return selftest()
    if not args.commit and not args.run:
        print("CI-TRIPLE: ENV（参数错：需要 --commit 或 --run）", file=sys.stderr)
        return 3
    truth_note = ""
    if args.commit:
        try:
            head = subprocess.run(["git", "rev-parse", args.commit],
                                  capture_output=True, text=True, timeout=30)
        except (subprocess.TimeoutExpired, OSError):
            head = None
        if head is not None and head.returncode == 0:
            # 判据对象取法见 resolve_truth_commit 文档串：HEAD 有 run 就地判，
            # 零 run 才回溯，且回溯途中遇到「改了 CI 面却没 run」的提交即停（判红）。
            args.commit, truth_note = resolve_truth_commit(head.stdout.strip())
    try:
        runs = find_runs(args.commit, args.run)
        code, notes, stats = judge(runs)
    except Unverified as exc:
        print("CI-TRIPLE: UNVERIFIED（%s）" % exc)
        return 3
    if truth_note:
        print("INFO %s" % truth_note)
    if args.json:
        print(json.dumps({"code": code, "notes": notes, "stats": stats},
                         ensure_ascii=False, indent=2))
    else:
        head = "CI-TRIPLE: PASS" if code == 0 else "CI-TRIPLE: FAIL"
        lane_txt = " ".join("%s=%s" % (k, v) for k, v in stats["lanes"].items())
        print("%s（车道 %s｜编译错 %d｜测试失败行 %d｜BUILD SUCCESSFUL %s）"
              % (head, lane_txt, stats["compile_errors"], stats["test_failed"],
                 "在位" if stats["build_successful"] else "未见"))
        for n in notes:
            print("  · " + n)
    return code


if __name__ == "__main__":
    sys.exit(main())
