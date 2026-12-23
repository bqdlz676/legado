#!/usr/bin/env python3
"""
fetch_apk.py — 从 GitHub Actions 取目标 HEAD 最近一次成功的 Package Debug APK 产物。

为什么存在：
  出包链原靠人肉翻 Actions 页面：容易把上一个旧提交的绿包当成当前 HEAD 的包，
  也容易在红 / 没跑 / 被取消时误取历史产物。本脚本只认目标 HEAD 上的成功 run，
  取不到就明确报错退出，绝不静默回退到旧 run。

口径（与 .github/workflows/package.yml 对齐）：
  - 仓库默认 bqdlz676/legado；workflow name "Package Debug APK"；artifact 名
    "legado-debug-apk"（见 .github/actions/build-apks/action.yml 的 Upload debug APK）。
  - token 从 ~/.git-credentials 抓 ghp_ 前缀（沿用 data_scripts/release.sh 既有写法）；
    token 只放进 Authorization header，不写进日志、不打进命令行回显。
  - 一次性查询：不轮询、不等待在飞 run；目标 HEAD 没有已 completed 且 success 的
    Package run 即报错退出。
  - 依赖：Python 3 标准库（urllib / zipfile / json 等）；不引入第三方包，不接 CI。

用法：
  python3 docs/tools/fetch_apk.py [--branch main] [--sha <full-sha>]
      [--repo bqdlz676/legado] [--workflow "Package Debug APK"]
      [--artifact-name legado-debug-apk] [--out-dir dist] [--timeout 20]

退出码：
  0  成功：stdout 打印 APK 绝对路径 / RUN_ID / HEAD_SHA / ARTIFACT 四行 key=value。
  2  环境 / 网络 / 鉴权错误：无 token、token 失效（401/403）、API 不可达、参数非法。
  3  目标 HEAD 没有成功的 Package Debug APK run（红 / 没跑 / 取消）；stderr 附该 HEAD
     最近三次 run 的 name / status / conclusion 诊断。
  4  成功 run 上没有匹配 artifact，或 artifact 解压后找不到 .apk。
"""

import argparse
import io
import json
import re
import socket
import sys
import urllib.error
import urllib.request
import zipfile
from pathlib import Path

API_BASE = "https://api.github.com"
TOKEN_RE = re.compile(r"ghp_[A-Za-z0-9]+")


class FetchEnvError(Exception):
    """环境 / 网络 / 鉴权错误，退出码 2。"""


class NoSuccessRunError(Exception):
    """目标 HEAD 无成功 run，退出码 3。"""


class NoArtifactError(Exception):
    """成功 run 无产物或产物内无 APK，退出码 4。"""


def load_token():
    """从 ~/.git-credentials 读 ghp_ 前缀 token；读不到返回 None。

    沿用仓里既有做法：grep -o 'ghp_[A-Za-z0-9]*' ~/.git-credentials | head -1。
    """
    cred = Path.home() / ".git-credentials"
    try:
        text = cred.read_text(encoding="utf-8", errors="replace")
    except OSError:
        return None
    m = TOKEN_RE.search(text)
    return m.group(0) if m else None


def api_get(path, token, timeout):
    """GET GitHub API，返回解析后的 JSON dict/list。

    网络不可达 / 401 / 403 统一抛 FetchEnvError，附带可读原因，不让脚本 hang。
    """
    req = urllib.request.Request(
        API_BASE + path,
        headers={
            "Authorization": "token " + token,
            "Accept": "application/vnd.github+json",
            "X-GitHub-Api-Version": "2022-11-28",
        },
    )
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            body = resp.read()
    except urllib.error.HTTPError as e:
        if e.code in (401, 403):
            raise FetchEnvError("鉴权失败 HTTP %s：token 无效或无权限，核对 ~/.git-credentials" % e.code)
        raise FetchEnvError("GitHub API 返回 HTTP %s：%s" % (e.code, e.reason))
    except urllib.error.URLError as e:
        raise FetchEnvError("网络不可达，无法访问 GitHub API：%s" % e.reason)
    except socket.timeout:
        raise FetchEnvError("请求 GitHub API 超时（%ss），网络不可达或被限流" % timeout)
    try:
        return json.loads(body.decode("utf-8"))
    except json.JSONDecodeError as e:
        raise FetchEnvError("GitHub API 返回非 JSON：%s" % e)


def resolve_head_sha(repo, branch, sha, token, timeout):
    """--sha 直给则用它；否则按分支 ref 解析 HEAD 全量 SHA。"""
    if sha:
        return sha
    data = api_get("/repos/%s/git/ref/heads/%s" % (repo, branch), token, timeout)
    obj = data.get("object") or {}
    head = obj.get("sha")
    if not head:
        raise FetchEnvError("分支 %s 的 ref 解析不到 head_sha" % branch)
    return head


def list_head_runs(repo, branch, head_sha, token, timeout):
    """列出该分支上的 run，返回与 head_sha 精确匹配的子集（API 已按新到旧排序）。"""
    data = api_get("/repos/%s/actions/runs?branch=%s&per_page=30" % (repo, branch), token, timeout)
    runs = data.get("workflow_runs") or []
    return [r for r in runs if r.get("head_sha") == head_sha]


def pick_success_run(head_runs, workflow_name):
    """从目标 HEAD 的 run 里找最近一次 completed + success 的目标 workflow run。"""
    pkg = [r for r in head_runs if r.get("name") == workflow_name]
    ok = [r for r in pkg if r.get("status") == "completed" and r.get("conclusion") == "success"]
    return ok[0] if ok else None


def print_diagnostics(head_runs, head_sha, workflow_name, stream):
    """把目标 HEAD 上最近三次 run 的状态打印出来，让人一眼看出是红还是没跑。"""
    print("诊断：HEAD %s 在目标分支上的最近 run（最多 3 条）：" % head_sha, file=stream)
    if not head_runs:
        print("  - 无任何 run 记录（该提交可能还没推送 / 没触发 CI）", file=stream)
        return
    for r in head_runs[:3]:
        print(
            "  - run_id=%s | name=%s | status=%s | conclusion=%s | created=%s"
            % (
                r.get("id"),
                r.get("name"),
                r.get("status"),
                r.get("conclusion"),
                r.get("created_at"),
            ),
            file=stream,
        )
    print("  目标 workflow：%s（只认 status=completed 且 conclusion=success 的 run）" % workflow_name, file=stream)


def fetch_artifact(repo, run_id, artifact_name, token, timeout):
    """取成功 run 的 artifact 列表，返回 (artifact 元数据, zip 字节)。"""
    data = api_get("/repos/%s/actions/runs/%s/artifacts" % (repo, run_id), token, timeout)
    artifacts = data.get("artifacts") or []
    matched = [a for a in artifacts if a.get("name") == artifact_name]
    if not matched:
        # 兜底：artifact 名对不上时，退而找名字带 apk 的；仍找不到才报错。
        matched = [a for a in artifacts if "apk" in (a.get("name") or "").lower()]
    if not matched:
        names = ", ".join(a.get("name") or "?" for a in artifacts) or "（空）"
        raise NoArtifactError("run %s 没有名为 %s 的 artifact；现有：%s" % (run_id, artifact_name, names))
    art = matched[0]
    aid = art.get("id")
    req = urllib.request.Request(
        API_BASE + "/repos/%s/actions/artifacts/%s/zip" % (repo, aid),
        headers={"Authorization": "token " + token, "Accept": "application/vnd.github+json"},
    )
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            body = resp.read()
    except urllib.error.HTTPError as e:
        raise FetchEnvError("下载 artifact zip 返回 HTTP %s：%s" % (e.code, e.reason))
    except urllib.error.URLError as e:
        raise FetchEnvError("下载 artifact zip 网络不可达：%s" % e.reason)
    except socket.timeout:
        raise FetchEnvError("下载 artifact zip 超时（%ss）" % timeout)
    return art, body


def extract_apk(body, out_dir):
    """解压 artifact zip，挑出里面的 .apk；多包时取解压后体积最大的那个。"""
    try:
        zf = zipfile.ZipFile(io.BytesIO(body))
    except zipfile.BadZipFile:
        raise NoArtifactError("artifact 不是合法 zip，无法解压")
    out_dir.mkdir(parents=True, exist_ok=True)
    zf.extractall(out_dir)
    apks = [info for info in zf.infolist() if info.filename.lower().endswith(".apk")]
    if not apks:
        raise NoArtifactError("artifact 解压后找不到 .apk")
    apks.sort(key=lambda i: i.file_size, reverse=True)
    chosen = apks[0]
    apk_path = out_dir / chosen.filename
    alternatives = [i.filename for i in apks[1:]]
    return apk_path, alternatives


def main(argv=None):
    ap = argparse.ArgumentParser(description="取目标 HEAD 成功的 Package Debug APK 产物")
    ap.add_argument("--repo", default="bqdlz676/legado", help="owner/仓库，默认 bqdlz676/legado")
    ap.add_argument("--branch", default="main", help="目标分支，默认 main")
    ap.add_argument("--sha", default=None, help="直给目标 HEAD 全量 SHA（覆盖 --branch 解析）")
    ap.add_argument("--workflow", default="Package Debug APK", help="目标 workflow name")
    ap.add_argument("--artifact-name", default="legado-debug-apk", help="artifact 名")
    ap.add_argument("--out-dir", default="dist", help="APK 解压输出目录，默认 dist")
    ap.add_argument("--timeout", type=float, default=20.0, help="单次请求超时秒数，默认 20")
    args = ap.parse_args(argv)

    token = load_token()
    if not token:
        print("✗ 未在 ~/.git-credentials 找到 ghp_ 前缀 token", file=sys.stderr)
        return 2

    try:
        head_sha = resolve_head_sha(args.repo, args.branch, args.sha, token, args.timeout)
        head_runs = list_head_runs(args.repo, args.branch, head_sha, token, args.timeout)
        run = pick_success_run(head_runs, args.workflow)
        if run is None:
            print_diagnostics(head_runs, head_sha, args.workflow, sys.stderr)
            raise NoSuccessRunError("HEAD %s 没有成功的 %s run" % (head_sha, args.workflow))
        art, body = fetch_artifact(args.repo, run["id"], args.artifact_name, token, args.timeout)
        apk_path, alternatives = extract_apk(body, Path(args.out_dir))
    except FetchEnvError as e:
        print("✗ 环境 / 网络 / 鉴权：%s" % e, file=sys.stderr)
        return 2
    except NoSuccessRunError as e:
        print("✗ %s（不回退旧 run，先修红 / 等 CI）" % e, file=sys.stderr)
        return 3
    except NoArtifactError as e:
        print("✗ 产物问题：%s" % e, file=sys.stderr)
        return 4

    # stdout 只出机器可读四行；诊断与备选包信息走 stderr，不污染管道。
    print("APK=%s" % apk_path.resolve())
    print("RUN_ID=%s" % run["id"])
    print("HEAD_SHA=%s" % head_sha)
    print("ARTIFACT=%s" % art.get("name"))
    if alternatives:
        print("备注：artifact 内另有 %d 个 APK，已取体积最大者：%s"
              % (len(alternatives), ", ".join(alternatives)), file=sys.stderr)
    return 0


if __name__ == "__main__":
    sys.exit(main())
