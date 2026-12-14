#!/usr/bin/env bash
# land.sh —— 把一条单并进 main 的唯一收口路径。
#
# 为什么需要它：2026-12-14 一天里，main 被多个槽同时推进，手工「read-tree → apply → commit-tree → push」
# 撞了三次 non-fast-forward，每次都要人工重来一遍。这段逻辑本来就该是一条命令。
#
# 用法：
#   docs/tools/land.sh <子单 sha> <它的 BASE sha> <提交信息文件> [-- paths...]
#
# 行为：
#   1. 取 origin/main 最新；2. 只把 <子单 sha> 相对 <BASE> 的 diff 重放到最新树上；
#   3. 非快进就重新取 base 重建（最多 5 轮），绝不 force push；
#   4. 成功后打印落到 main 的 commit sha，失败打印原因并退非 0。
#
# 边界：这是调度层的收口工具，子代理不许用（子代理只推 wip/<单名>）。
set -uo pipefail

if [ $# -lt 3 ]; then
  echo "用法: $0 <src_sha> <base_sha> <msg_file> [-- <path> ...]" >&2
  exit 2
fi

SRC="$1"; BASE="$2"; MSG="$3"; shift 3
PATHS=()
if [ "${1:-}" = "--" ]; then
  shift
  PATHS=("$@")
fi

[ -f "$MSG" ] || { echo "提交信息文件不存在: $MSG" >&2; exit 2; }

REPO="$(git rev-parse --show-toplevel)"
cd "$REPO" || exit 1

PATCH="$(mktemp)"
if [ ${#PATHS[@]} -gt 0 ]; then
  git diff "$BASE" "$SRC" -- "${PATHS[@]}" > "$PATCH" || { echo "取 diff 失败" >&2; exit 1; }
else
  git diff "$BASE" "$SRC" > "$PATCH" || { echo "取 diff 失败" >&2; exit 1; }
fi

if [ ! -s "$PATCH" ]; then
  echo "diff 为空：$BASE..$SRC，无可并入内容" >&2
  exit 1
fi

IDX="$(mktemp -u)"
for i in 1 2 3 4 5; do
  git fetch origin main -q || { echo "fetch 失败" >&2; exit 1; }
  NEWBASE="$(git rev-parse origin/main)"
  export GIT_INDEX_FILE="$IDX"
  rm -f "$IDX"
  if ! git read-tree "$NEWBASE"; then unset GIT_INDEX_FILE; continue; fi
  if ! git apply --cached --whitespace=nowarn "$PATCH"; then
    # 已经不在了（别处先并过）就视为成功，避免重复提交同一改动
    if git diff --quiet "$NEWBASE" "$SRC" -- "${PATHS[@]:-}"; then
      echo "SKIP: 目标树与子单一致（可能已并入），base=$NEWBASE"
      unset GIT_INDEX_FILE
      exit 0
    fi
    echo "APPLY FAIL @ $NEWBASE：需人工看冲突（patch 保留在 $PATCH）" >&2
    unset GIT_INDEX_FILE
    exit 1
  fi
  TREE="$(git write-tree)"
  C="$(git commit-tree "$TREE" -p "$NEWBASE" -F "$MSG")"
  unset GIT_INDEX_FILE
  OUT="$(git push origin "$C:main" 2>&1 | tail -1)"
  echo "try$i base=$NEWBASE -> $OUT"
  if echo "$OUT" | grep -q -- "-> main"; then
    echo "LANDED $C (base $NEWBASE)"
    rm -f "$PATCH"
    exit 0
  fi
done

echo "5 轮仍非快进，main 推进太快，稍后重试（patch 保留在 $PATCH）" >&2
exit 1