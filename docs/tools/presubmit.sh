#!/usr/bin/env bash
# 预提交门（presubmit）：一条 Kotlin/Compose 改动进 main 之前的固定五道静态门。
#
# 为什么合并成一个脚本：2026-12-14 之前的实际做法是「记得哪道就跑哪道」，
# 结果是 kotlin_sanity 跑了、footgun-scan 没跑、体量门根本没跑，红一次多付 20~30 分钟云 CI。
# 把五道门收成一条命令后，子代理回报只需给一个 RC，调度侧不必逐条核对。
#
# 这五道门都不编译、不跑测试，纯静态、秒级~分钟级，符合「禁本地编译」的硬约束：
#   1. precheck2.py        非代码文件 / 空 diff 初筛（存在才跑）
#   2. kotlin_sanity.py    三类编译级错：包名、非 Composable 上下文、Compose 作用域
#   3. footgun-scan        语义级 K/Compose 踩坑形状（尾随 lambda 绑错参数、可空赋非空等）
#   4. cl_size_check.py    单批体量（Google eng-practices small-CL 规则）
#   5. commit_msg_lint.py  提交说明三要素（为什么 / 验证证据）
#
# 用法：
#   bash docs/tools/presubmit.sh --diff <BASE>..<HEAD>
# 退出码：0 全绿；1 任一门红（脚本会打印是哪一道）；2 环境错。
set -u

REPO_ROOT="$(git rev-parse --show-toplevel)"
cd "$REPO_ROOT" || exit 2

DIFF=""
while [ $# -gt 0 ]; do
  case "$1" in
    --diff) DIFF="$2"; shift 2 ;;
    *) echo "presubmit: 未知参数 $1" >&2; exit 2 ;;
  esac
done

if [ -z "$DIFF" ]; then
  echo "presubmit: 需要 --diff <BASE>..<HEAD>" >&2
  exit 2
fi

FAILED=""

run_gate() {
  local name="$1"; shift
  echo "--- [$name] $*"
  if "$@"; then
    echo "--- [$name] OK"
  else
    echo "--- [$name] RED" >&2
    FAILED="${FAILED}${name} "
  fi
}

# 1. precheck2：只在本仓 scratch/ 下存在时跑（它是工作区工具，不进仓库）
if [ -f scratch/precheck2.py ]; then
  run_gate precheck2 python3 scratch/precheck2.py --diff "$DIFF"
fi

# 2. kotlin_sanity：仓库自带，必跑
run_gate kotlin_sanity python3 docs/tools/kotlin_sanity.py --repo . --diff "$DIFF"

# 3. footgun-scan：装在各机器用户技能目录里，路径不固定，找不到就明确跳过（不假装通过）
FOOTGUN="$HOME/.doubao/agent_mode/workspace/.user_skills/kotlin-footguns/skills/footgun-scan/scripts/scan.py"
if [ -f "$FOOTGUN" ]; then
  # --fail 让任何 likely 命中即退 1；范围与该 diff 同一 BASE
  BASE_SHA="${DIFF%%..*}"
  run_gate footgun_scan python3 "$FOOTGUN" --base "$BASE_SHA"
else
  echo "--- [footgun_scan] SKIP：未安装 kotlin-footguns 技能（$FOOTGUN 不存在）"
fi

# 4. 体量门
run_gate cl_size python3 docs/tools/cl_size_check.py --diff "$DIFF"

# 5. 提交说明门：只检本 diff 区间内的提交
run_gate commit_msg python3 docs/tools/commit_msg_lint.py --range "$DIFF"

if [ -n "$FAILED" ]; then
  echo "presubmit: RED 门：$FAILED" >&2
  exit 1
fi

echo "presubmit: ALL GREEN ($DIFF)"
exit 0
