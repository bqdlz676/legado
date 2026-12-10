#!/usr/bin/env bash
# 负载栅门 v2：负载≥阈值直接拒跑；并把已知会压死这台机器的高负载命令写死拦下。
#
# 为什么是无状态的一次性检查而不是守护进程：常驻轮询本身就是负载。
# 2026-12-07 写过一个 45 秒一轮的全仓扫描守护，2 核被顶死，沙箱准入连 uptime 都拒绝，
# 三条在飞单 40 分钟零产出，机器最终重启。栅门必须跑完就退出。
#
# 用法：
#   data_scripts/load-gate.sh --check            # 只看负载判定：0 可跑 / 3 禁止
#   data_scripts/load-gate.sh --list             # 打印全部拦截项与理由
#   data_scripts/load-gate.sh <命令> [参数...]    # 过门执行
#   LOAD_GATE_MAX=1.5 data_scripts/load-gate.sh … # 临时改阈值
#
# 拦截分四类（R1–R4），理由都写在下面对应行，别删理由，删了下一个接手的人不知道为什么。

set -u

THRESHOLD="${LOAD_GATE_MAX:-2.0}"
REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

read -r load1 load5 _ runinfo _ < /proc/loadavg
# 即时排队长度（runnable/total 的分子）才是“现在有没有人排队等 CPU”；load1 是 1 分钟指数平均，
# 一波两秒的 read-tree 能让它在闸上挂一分钟——2026-12-10 实测过：机器已经空了，闸还在拒，
# 于是所有人都被逼着等一分钟，产能反而掉。所以主判据用 runnable，load1 只做长时高压兜底。
runnable="${runinfo%%/*}"
cores="$(nproc 2>/dev/null || echo 2)"
case "$runnable" in ''|*[!0-9]*) runnable=0 ;; esac
if [ "$runnable" -ge "$cores" ]; then
  verdict="DENY"
elif awk -v l="$load1" -v t="$THRESHOLD" 'BEGIN { exit !(l >= t * 2) }'; then
  # load1 高到阈值两倍：说明不是一波突发，是真有持续重活，仍然拦。
  verdict="DENY"
else
  verdict="ALLOW"
fi

deny() { printf 'LOAD_GATE: DENY（%s）\n' "$1" >&2; exit "$2"; }

print_list() {
  cat <<'EOF'
LOAD_GATE 拦截表（v3）
R1 本地编译工具链（exit 4，CI 内 ALLOW_LOCAL_COMPILE=1 才放行）
   gradle / gradlew / javac / kotlinc / kotlin / kotlin-daemon / java -jar *gradle*
   理由：本地编译吃满 2 核且与云端 CI 重复，铁律是编译只走 CI。
R2 Android 构建与打包工具（exit 4，同上）
   aapt2 compile / d8 / dx / apksigner / zipalign / adb install
   理由：一次打包数十秒到数分钟，会连带起 java 进程，必须留给 CI。
R3 全仓级 git 操作（exit 5，改带显式路径即可）
   git status（不带 -- 路径）/ git diff（不带路径）/ git log --stat|--patch
   git gc / repack / fsck / prune / filter-branch / clean -fdx
   理由：本仓 5.8 万条目，一次全量 status/gc 要几分钟，期间准入会拒掉所有人。
R4 全仓级文件系统扫描与拷贝（exit 5，改精确路径）
   find . | find /（无路径同罪）/ du -sh . / tar|zip -r 整仓 / cp -r . / rsync 整仓
   grep -r 或 rg 在仓库根且不给路径 / 对整仓的 xargs stat
   理由：这些会同时打满 IO 与 CPU，是最典型的「一个人跑死一个沙箱」。
R5 整树重写类 git（exit 5；这类不只是慢，还会吞掉别人未提交的改动）
   git reset --hard / git checkout . / git restore . / git clean -fdx
   理由：2026-12-10 实测一次 reset --hard 占 32% CPU 跑了近一分钟，工作树被重写期间全机卡在闸上；
   要回退就 git checkout -- <精确路径>，单文件回退不会碰到别人的活。
--sweep 一次性清扫：把已经在跑的 R5 与 R4（仓库根 rg/grep/find/du）进程掐掉。
   为什么是一次性而不是守护：常驻轮询自己就是负载（2026-12-07 已因此把 2 核顶死）。
   什么时候跑：发现 load1 掉不下来时手动跑一次，跑完即退。
R6 read-tree 错峰（exit 6，非禁用）
   load1 ≥ 1.5 时不许再起 git read-tree：它要读 5.8 万条目整树，实测两条并发即占满 2 核。
   被拒就等前一批提交完，或把本批合并成一个 commit（写码令 L8.1 本来就允许多单一提交）。
EOF
}

# 一次性清扫：掐掉已经在跑的重活。只认命令行，不认进程名，避免误杀编辑器 / 语言服务器。
# 判定口径与 R4/R5 一致：仓库根整树扫描、整树重写。命中即 SIGTERM（给它自己收尾的机会），不 SIGKILL。
heavy_cmd() {
  local c="$1"
  case "$c" in
    *"git reset --hard"*|*"git checkout ."*|*"git restore ."*|*"git clean -fdx"*) return 0 ;;
  esac

  # 非选项参数个数：用来看“有没有给路径”。第一个参数是程序名本身，先减掉。
  local n=0 a first=1
  for a in $c; do
    [ "$first" = "1" ] && { first=0; continue; }
    case "$a" in -*) ;; *) n=$((n + 1)) ;; esac
  done

  case "$c" in
    *"rg "*|*"rg"|*"/rg "*)
      # rg：模式之外还给了一个实参才算有路径（rg 没有“模式 + 路径”以外的必填位）。
      case "$c" in *" ."|*" ./"|*" /") return 0 ;; esac
      [ "$n" -le 1 ] && return 0
      ;;
    *"grep -r"*|*"grep -rn"*)
      # grep：第一个非选项是模式、第二个才是路径；只有一个非选项＝仓库根全扫。
      case "$c" in *" ."|*" ./"|*" /") return 0 ;; esac
      [ "$n" -le 1 ] && return 0
      ;;
    *"find ."*|*"/find ."*|*"du -sh ."*|*"/du -sh ."*)
      # find/du 以 . 或 / 为目标，等于整仓。
      return 0
      ;;
  esac
  return 1
}

sweep() {
  local pid cmd killed=0
  while read -r pid cmd; do
    [ -z "${pid:-}" ] && continue
    [ "$pid" = "$$" ] && continue
    case "$cmd" in *load-gate.sh*|*" ps -eo"*|*ps\ -eo*) continue ;; esac
    if heavy_cmd "$cmd"; then
      if kill -TERM "$pid" 2>/dev/null; then
        printf 'SWEEP: 掐 %s  %s\n' "$pid" "$cmd"
        killed=$((killed + 1))
      fi
    fi
  done < <(ps -eo pid=,args= 2>/dev/null)
  printf 'SWEEP: 共掐 %s 个；当前 load1=%s\n' "$killed" "$load1"
}

case "${1:-}" in
  --list) print_list; exit 0 ;;
  --sweep) sweep; exit 0 ;;
  --check)
    printf 'LOAD_GATE: %s（load1=%s，阈值=%s）\n' "$verdict" "$load1" "$THRESHOLD"
    [ "$verdict" = "ALLOW" ] && exit 0 || exit 3
    ;;
esac

if [ "$verdict" = "DENY" ]; then
  printf 'LOAD_GATE: DENY（load1=%s ≥ 阈值 %s）——停手转纯思考，等负载回落。\n' "$load1" "$THRESHOLD" >&2
  exit 3
fi

if [ "$#" -eq 0 ]; then
  printf 'LOAD_GATE: %s（load1=%s，阈值=%s）；未给命令，只做判定。\n' "$verdict" "$load1" "$THRESHOLD"
  exit 0
fi

cmd="$1"
bin="$(basename -- "$1")"
shift

# 参数里出现过指定模式即命中。为什么先 shift：needle 本身也在 "$@" 里，不跳过会让每个判定恒真，
# 把任意 git 子命令都误判成 R3（2026-12-10 二十路开工时踩到，全仓无人能提交）。
has_arg() { local needle="$1"; shift; local a; for a in "$@"; do [ "$a" = "$needle" ] && return 0; done; return 1; }
has_substr() { local needle="$1"; shift; local a; for a in "$@"; do case "$a" in *"$needle"*) return 0 ;; esac; done; return 1; }

# R1 本地编译工具链
case "$bin" in
  gradle|gradlew|javac|kotlinc|kotlin|kotlin-daemon)
    [ "${ALLOW_LOCAL_COMPILE:-0}" = "1" ] || deny "R1 本地编译禁用：$bin，编译只走云端 CI" 4 ;;
  java)
    if has_substr "GradleWrapperMain" "$@" || has_substr "gradle-launcher" "$@"; then
      [ "${ALLOW_LOCAL_COMPILE:-0}" = "1" ] || deny "R1 本地编译禁用：java 起 Gradle 包装器，编译只走云端 CI" 4
    fi
    ;;
esac

# R2 Android 构建与打包
case "$bin" in
  aapt2|d8|dx|apksigner|zipalign)
    [ "${ALLOW_LOCAL_COMPILE:-0}" = "1" ] || deny "R2 Android 构建/打包工具禁用：$bin，出包只走 CI" 4 ;;
  adb)
    if has_arg "install" "$@"; then
      deny "R2 adb install 需要构建产物，出包只走 CI" 4
    fi
    ;;
esac

# R3 全仓级 git
if [ "$bin" = "git" ]; then
  if [ $# -gt 0 ]; then
    case "$1" in
      status)
        # 只有给了 `--` 或路径才算「带路径」，否则全仓扫描。
        [ $# -gt 1 ] || deny "R3 git status 全仓扫描太慢：改 git status -- <精确路径>" 5
        ;;
      diff)
        [ $# -gt 1 ] || deny "R3 git diff 全仓太慢：改 git diff -- <精确路径>" 5
        ;;
      log)
        if has_arg "--stat" "$@" || has_arg "--patch" "$@"; then
          deny "R3 git log --stat/--patch 会拉全历史差异：改 git show <sha> --stat" 5
        fi
        ;;
      gc|repack|fsck|prune|filter-branch)
        deny "R3 git $1 属全仓重活：交给维护窗口或 CI，不在开发时跑" 5 ;;
      clean)
        if has_arg "-fdx" "$@"; then
          deny "R3 git clean -fdx 会清掉未跟踪源码：禁在共享仓跑" 5
        fi
        ;;
      reset)
        if has_arg "--hard" "$@"; then
          deny "R5 git reset --hard 会重写整树并吞掉别人未提交的改动：改 git checkout -- <精确路径>" 5
        fi
        ;;
      read-tree)
        # R6 错峰：read-tree 要读 5.8 万条目的整棵树，实测几条并发就能把 2 核占满。
        # 判据与主判定同口径（即时排队 runnable ≥ 核数 或 load1 ≥ 阈值两倍），
        # 不用固定的 1.5：load1 是 1 分钟均值，一波两秒的 read-tree 会把闸挂一分钟，逼所有人白等。
        if [ "$runnable" -ge "$cores" ] || awk -v l="$load1" -v t="$THRESHOLD" 'BEGIN { exit !(l >= t * 2) }'; then
          deny "R6 git read-tree 整树读取正忙（runnable=$runnable/$cores，load1=$load1）：等前一批提交完再来，或把本批合并成一个 commit" 6
        fi
        ;;
      checkout|restore)
        # 只有“整树”形态危险：路径是 . 或压根没给路径。
        if [ $# -eq 1 ] || has_arg "." "$@"; then
          deny "R5 git $1 整树回滚会吞掉别人未提交的改动：改 git $1 -- <精确路径>" 5
        fi
        ;;
      *)
        has_arg "-uall" "$@" && deny "R3 git -uall 在 5.8 万条目仓里要跑几分钟：改带显式路径" 5
        ;;
    esac
  fi
fi

# R4 全仓级扫描与拷贝；只在仓库根、且没给具体路径时判命中，避免误伤目录内正常用法。
at_root=0
[ "$PWD" = "$REPO_ROOT" ] && at_root=1
no_path_target=1
nonopt=0
if [ $# -gt 0 ]; then
  for a in "$@"; do
    case "$a" in
      -*|.|/|./*) continue ;;   # 选项与整仓标记不算「具体路径」
      *) nonopt=$((nonopt + 1)) ;;
    esac
  done
  case "$bin" in
    grep|rg)
      # grep 的第一个非选项是模式，第二个才是路径。
      [ "$nonopt" -ge 2 ] && no_path_target=0
      ;;
    find|du|tar|zip|cp|rsync|scp)
      [ "$nonopt" -ge 1 ] && no_path_target=0
      ;;
    *)
      no_path_target=0
      ;;
  esac
fi

if [ "$at_root" = "1" ] && [ "$no_path_target" = "1" ]; then
  case "$bin" in
    find|du|tar|zip|cp|rsync|scp|grep|rg)
      deny "R4 全仓级 $bin 扫描/拷贝会打满 IO：改精确路径，例如 $bin <子目录>" 5 ;;
  esac
fi

exec "$cmd" "$@"
