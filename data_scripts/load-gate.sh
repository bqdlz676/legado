#!/usr/bin/env bash
# 负载栅门：负载达到阈值时直接拒绝执行，不让高负载命令起来。
#
# 为什么是「每次调用读一次 /proc/loadavg」而不是守护进程：
# 常驻轮询本身就是负载。2026-12-07 写过一个 45 秒一轮的全仓扫描守护，
# 2 核被顶死，沙箱准入连 uptime 都拒绝，三条在飞单 40 分钟零产出，机器最终重启。
# 所以栅门必须是无状态的、一次性的、跑完就退出的。
#
# 用法：
#   data_scripts/load-gate.sh --check              # 只看当前负载与判定，返回 0 可跑 / 3 禁止
#   data_scripts/load-gate.sh <命令> [参数...]      # 负载允许则执行该命令，否则拒绝
#   LOAD_GATE_MAX=1.5 data_scripts/load-gate.sh …  # 临时改阈值
#
# 另按「禁本地编译」铁律，gradle/gradlew/javac/kotlinc 一律在栅门里硬拦，
# 只有 CI 里显式 ALLOW_LOCAL_COMPILE=1 才放行（本地永远不放）。

set -u

THRESHOLD="${LOAD_GATE_MAX:-2.0}"

read -r load1 _ < /proc/loadavg

# 浮点比较交给 awk：bash 的整数运算处理不了 1.99 这种值。
if awk -v l="$load1" -v t="$THRESHOLD" 'BEGIN { exit !(l < t) }'; then
  verdict="ALLOW"
else
  verdict="DENY"
fi

if [ "${1:-}" = "--check" ]; then
  printf 'LOAD_GATE: %s（load1=%s，阈值=%s）\n' "$verdict" "$load1" "$THRESHOLD"
  [ "$verdict" = "ALLOW" ] && exit 0 || exit 3
fi

if [ "$verdict" = "DENY" ]; then
  printf 'LOAD_GATE: DENY（load1=%s ≥ 阈值 %s）——先停止执行，改成纯思考或等负载回落。\n' "$load1" "$THRESHOLD" >&2
  exit 3
fi

if [ "$#" -eq 0 ]; then
  printf 'LOAD_GATE: %s（load1=%s，阈值=%s）；没有给命令，只做判定。\n' "$verdict" "$load1" "$THRESHOLD"
  exit 0
fi

# 禁本地编译：无论负载多低都不放行，编译只走云端 CI。
case "$(basename -- "$1")" in
  gradle|gradlew|javac|kotlinc)
    if [ "${ALLOW_LOCAL_COMPILE:-0}" != "1" ]; then
      printf 'LOAD_GATE: DENY（%s 本地编译禁用，编译只走云端 CI；CI 内可设 ALLOW_LOCAL_COMPILE=1）\n' "$1" >&2
      exit 4
    fi
    ;;
esac

# 已知会压死这台机器的慢命令：本仓 5.8 万条目，git status -uall 一次要几分钟，
# 期间沙箱准入会拒掉所有人的命令。要么带显式路径，要么别跑。
if [ "$(basename -- "$1")" = "git" ]; then
  for arg in "$@"; do
    if [ "$arg" = "-uall" ]; then
      printf 'LOAD_GATE: DENY（git status -uall 在 5.8 万条目仓里会跑几分钟，压死准入；改成 git status -- <精确路径>）\n' >&2
      exit 5
    fi
  done
fi

exec "$@"
