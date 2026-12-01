#!/usr/bin/env bash
# 带退避的 git 提交包装：满槽编制（3 写 + 1 验收 + 1 监察）下，子代理跑门禁会频繁执行
# `git status --porcelain`，而 status 也要拿 .git/index.lock。主控提交撞锁就成了常态。
#
# 为什么用退避而不是删锁：锁是活的（另一个 git 正在跑），删锁会写坏索引——
# 2026-12-01 曾因删锁风险专门做过三采样判定。只有"锁 0 字节 + 无 git 进程 + 时间戳陈旧"
# 三样全静才可删，这里只做等待重试，不做删除。
#
# 适用条件：多代理并行时主控的所有 add/commit。用法：
#   bash data_scripts/git-commit-safe.sh "提交信息" 路径1 [路径2 ...]
set -u
cd "$(dirname "$0")/.." || exit 1

MSG="${1:-}"; shift || true
if [ -z "$MSG" ] || [ $# -eq 0 ]; then
  echo "用法: bash data_scripts/git-commit-safe.sh \"提交信息\" 路径1 [路径2 ...]" >&2
  exit 2
fi

# 逐路径 add：禁用 -A 与目录级 add（铁律，防把在途产物混进提交）
# add 阶段同样会撞锁（index 写入），一并做退避重试
add_ok=0
for i in $(seq 1 40); do
  if git add -- "$@" 2>/tmp/git-add-err.$$; then add_ok=1; break; fi
  if grep -q "index.lock" /tmp/git-add-err.$$; then sleep $(( i < 5 ? 1 : 2 )); continue; fi
  cat /tmp/git-add-err.$$ >&2; break
done
rm -f /tmp/git-add-err.$$
if [ "$add_ok" -ne 1 ]; then
  echo "GIT-COMMIT-SAFE: FAIL add 阶段失败（退避后仍撞锁或其它错误）" >&2
  exit 1
fi

waited=0
for i in $(seq 1 40); do
  if git commit -q -m "$MSG" 2>/tmp/git-commit-err.$$; then
  rm -f /tmp/git-commit-err.$$
  echo "GIT-COMMIT-SAFE: PASS waited=${waited}s HEAD=$(git rev-parse --short HEAD)"
  exit 0
  fi
  if grep -q "index.lock" /tmp/git-commit-err.$$; then
  # 锁被别的 git 占着，指数退避等它释放（最长约 60 秒）
  sleep $(( i < 5 ? 1 : 2 ))
  waited=$(( waited + (i < 5 ? 1 : 2) ))
  continue
  fi
  cat /tmp/git-commit-err.$$ >&2
  rm -f /tmp/git-commit-err.$$
  echo "GIT-COMMIT-SAFE: FAIL（非锁原因）" >&2
  exit 1
done
rm -f /tmp/git-commit-err.$$
echo "GIT-COMMIT-SAFE: FAIL 退避 ${waited}s 仍撞锁，先查 ps aux | grep git 再决定" >&2
exit 1
