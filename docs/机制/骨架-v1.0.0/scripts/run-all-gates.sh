#!/usr/bin/env bash
# 全量门禁轮跑：一键跑完本机制自带的全部门禁，给出汇总与统一退出码。
#
# 为什么要有它：分级表把「全量轮跑」登记成补偿渠道，渠道命令如果指向一个不存在的
# 脚本，这条补偿就是空的——校验器只看渠道是否在册，不看它的命令能不能跑。所以这个
# 文件必须真实存在，且必须保证任一门禁失败会让整体失败。
#
# 退出码：
#   0  全部通过，或只有合法空集（EMPTY 不计通过但不算失败）
#   1  至少一个门禁判 1（不合格）
#   3  至少一个门禁判 3（环境错误）——环境坏了，本轮结论全部不可信
#
# 档位：
#   --tier fast   每单必跑（分钟级）：副本同源 + 台账（+ 提交范围，若给了 --declared）
#   --tier full   收口轮全量（默认）：全部件，含回执闸
#
# 用法：bash scripts/run-all-gates.sh [--tier fast|full] [--repo <仓库路径>] [--declared <声明文件或逗号清单>]
set -u
cd "$(dirname "$0")/.." || exit 3
ROOT=$(pwd)
REPO="$ROOT"
DECLARED=""
TIER="full"

while [ $# -gt 0 ]; do
  case "$1" in
    --repo) REPO="$2"; shift 2 ;;
    --declared) DECLARED="$2"; shift 2 ;;
    --tier) TIER="$2"; shift 2 ;;
    *) echo "GATES: ENV 未知参数 $1"; exit 3 ;;
  esac
done

rc_bad=0
rc_env=0
declare -a SUMMARY

run_one() {
  local label="$1"; shift
  local out rc
  out=$("$@" 2>&1); rc=$?
  SUMMARY+=("$(printf '%-26s rc=%d' "$label" "$rc")")
  echo "---- $label"
  echo "$out"
  case "$rc" in
    0|2) : ;;
    1) rc_bad=1 ;;
    *) rc_env=1 ;;
  esac
}

case "$TIER" in
  fast)
    run_one "sync-rules --check" python3 scripts/sync-rules.py --check
    run_one "check-ledger"       python3 scripts/check-ledger.py --ledger demo/ledger.md
    SUMMARY+=("$(printf '%-26s %s' 'check-receipt' 'skipped(fast 档不跑)')")
    SUMMARY+=("$(printf '%-26s %s' 'check-levels' 'skipped(fast 档不跑)')")
    ;;
  full)
    run_one "sync-rules --check"  python3 scripts/sync-rules.py --check
    run_one "check-levels"        python3 scripts/check-levels.py
    run_one "check-receipt(目录)" python3 scripts/check-receipt.py
    run_one "check-ledger"        python3 scripts/check-ledger.py --ledger demo/ledger.md
    ;;
  *) echo "GATES: ENV 未知档位 $TIER"; exit 3 ;;
esac
if [ -n "$DECLARED" ]; then
  run_one "check-commit-scope" python3 scripts/check-commit-scope.py --declared "$DECLARED" --repo "$REPO"
else
  SUMMARY+=("$(printf '%-26s %s' 'check-commit-scope' 'skipped(未给 --declared)')")
fi

echo "================ 汇总（tier=$TIER）================"
for s in "${SUMMARY[@]}"; do echo "$s"; done

if [ "$rc_env" -eq 1 ]; then
  echo "GATES: ENV 存在环境错误，本轮结论不可信"
  exit 3
fi
if [ "$rc_bad" -eq 1 ]; then
  echo "GATES: FAIL 存在不合格门禁"
  exit 1
fi
echo "GATES: PASS 全量门禁通过"
exit 0
