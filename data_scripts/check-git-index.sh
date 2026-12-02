#!/usr/bin/env bash
# 共享索引自检：本仓 .git/index 曾两次被写成「已 staged 删除」（工作区文件都在，blob 与 HEAD 相同），
# 任何一次 git commit -a 都会把 books/entity/dict 四千余件从仓库删掉。所以每轮开工与每次提交前必须跑这一条。
# 为什么用 --cached --diff-filter=D 而不是 git status：status 会被未跟踪文件噪声淹没，这一条只抓「删除」这一个致命信号。
set -u
cd "$(dirname "$0")/.." || exit 2
n=$(git diff --cached --diff-filter=D --name-only HEAD | wc -l)
if [ "$n" -ne 0 ]; then
  echo "INDEX-DELETION-DANGER: $n 条路径被标记为已 staged 删除，先回填再干活："
  echo "  git diff --cached --diff-filter=D --name-only -z HEAD | python3 -c \"import sys,os;d=sys.stdin.buffer.read().split(b'\\\\0');k=[p for p in d if p and os.path.exists(p.decode('utf-8','surrogateescape'))];sys.stdout.buffer.write(b'\\\\0'.join(k)+b'\\\\0')\" | git update-index --add -z --stdin"
  exit 1
fi
echo "INDEX-OK: 无 staged 删除"
