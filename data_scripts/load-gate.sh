#!/usr/bin/env bash
# 负载栅门 v4：两级判定 —— 先看机器现在忙不忙（负载），再看这条命令本身重不重（规则表）。
#
# 为什么是无状态的一次性检查而不是守护进程：常驻轮询本身就是负载。
# 2026-12-07 写过一个 45 秒一轮的全仓扫描守护，2 核被顶死，沙箱准入连 uptime 都拒绝，
# 三条在飞单 40 分钟零产出，机器最终重启。栅门必须跑完就退出。
#
# v4 相对 v3 的结构改动：拦截项从散落 if 变成一张表（RULES），并加 --selftest。
# 为什么：① 穷举只有一份，--list 与拦截不会漂；② 加一条重活＝加一行，不动判定逻辑；
# ③ 每条自带理由与替代写法，接手的人不必翻历史提交猜；④ 表能用样例命令自证没写错。
#
# 用法：
#   data_scripts/load-gate.sh --check              # 只看负载判定：0 可跑 / 3 禁止
#   data_scripts/load-gate.sh --list               # 打印穷举表
#   data_scripts/load-gate.sh --selftest           # 用样例命令验表与判定是否一致
#   data_scripts/load-gate.sh --sweep              # 一次性掐掉已经在跑的重活与高进程
#   data_scripts/load-gate.sh --hogs               # 只列超过单进程红线的进程（不掐）
#   data_scripts/load-gate.sh <命令> [参数...]      # 过门执行
#   LOAD_GATE_MAX=1.5 data_scripts/load-gate.sh …  # 临时改阈值
#   LOAD_GATE_HOG_CPU=40 …                         # 临时改单进程 CPU 红线（默认 60%）
#   ALLOW_LOCAL_COMPILE=1 …                        # 只给 CI 放行 R1/R2（本地永不许）

set -u

THRESHOLD="${LOAD_GATE_MAX:-2.0}"
REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

# ── 高进程红线 ───────────────────────────────────────────────────────────────
# 为什么单加这一层：负载判定只会说“忙”，说不清“谁忙”，于是 2026-12-10 那次 2 核被顶到
# 沙箱准入连 cat /proc/loadavg 都拒、最后整机重启，事后没有任何人能回答肇事的是哪个进程。
# load 是结果，杀不掉；进程是原因，能杀掉。所以：① 过门时先扫一眼单进程占用，
# 有超红线的直接拒（exit 4），并把它记进 hogs.log 以便事后追溯；② --sweep 顺手 SIGTERM；
# ③ 红线只看单进程瞬时 %CPU，不看平均值——短命重活（一次 read-tree 三十秒）平均值会被摊平。
HOG_CPU="${LOAD_GATE_HOG_CPU:-60}"
HOG_LOG="$REPO_ROOT/data_scripts/_load/hogs.log"
# 环境自带的桌面/代理/浏览器基座，正常波动也会占到十几二十个点，不是我们要找的重活。
# 只按命令行前缀匹配，宁可漏报也不误杀沙箱自己的服务。
HOG_SKIP="(^|/)(chrome|chromium|Xvnc|openbox|fcitx5|autocutsel|supervisord|python-server|mcp_vm_server|vm_runtime_hook|caddy|nginx|gost|start-origin-backend|dbus-daemon|pulseaudio)"

read -r load1 load5 _ runinfo _ < /proc/loadavg
# 即时排队长度（runnable/total 的分子）才是“现在有没有人排队等 CPU”；load1 是 1 分钟指数平均，
# 一波两秒的 read-tree 能让它在闸上挂一分钟——2026-12-10 实测过：机器已经空了，闸还在拒，
# 于是所有人都被逼着等一分钟，产能反而掉。所以主判据用 runnable，load1 只做长时高压兜底。
runnable="${runinfo%%/*}"
cores="$(nproc 2>/dev/null || echo 2)"
case "$runnable" in ''|*[!0-9]*) runnable=0 ;; esac
busy=0
[ "$runnable" -gt "$cores" ] && busy=1
awk -v l="$load1" -v t="$THRESHOLD" 'BEGIN { exit !(l >= t * 2) }' && busy=1
[ "$busy" = "1" ] && verdict=DENY || verdict=ALLOW

# ─────────────────────────────────────────────────────────────────────────────
# 规则表：唯一真源。字段用 | 分开，七个字段，字段内不许出现 |：
#   编号 | 退出码 | 程序名（多个用 , 隔开）| 命中方式 | 命中值（多个用 , 隔开）| 为什么 | 替代写法
# 命中方式：always＝这个程序一律拦；sub＝第一个参数等于命中值（子命令）；arg＝任一参数等于命中值。
# 退出码：4＝编译/打包，交 CI；5＝重活，改精确路径或换做法；6＝错峰，等一会儿再跑。
# 加规则只加行；删规则必须同时写明为什么删，否则下一个人会把它加回来。
RULES=$(cat <<'RULES_EOF'
R1|4|gradle,gradlew,javac,kotlinc,kotlin,kotlin-daemon|always||本地编译吃满 2 核，与云端 CI 完全重复，本地产物与 CI 不一致等于白跑|push 后看 CI 结论
R1|4|mvn,mvnw,ant,bazel,ninja,ndk-build|always||这些构建系统都会起 JVM 多进程，一台 2 核机器上只可能有一个赢|交 CI
R1|4|make,gmake,cmake,cc,gcc,g++,clang,clang++,ld|always||本仓 native 依赖全靠 CI 预编，本地编一次要几分钟且必与 CI 产物不一致|交 CI
R1|4|rustc,cargo,tsc,dotnet,msbuild,webpack,vite,rollup,esbuild|always||跨语言构建都不在本地做，术语不同但重活性质一样|交 CI
R1|4|npm,yarn,pnpm,npx,bun|arg|install,ci,run,exec,build,add||装包会写 node_modules 并连起网络与编译链，还会改 lock 文件污染提交|交 CI 或别做
R1|4|java|arg|GradleWrapperMain,gradle-launcher,K2JVMCompiler,kotlin-compiler||java 起编译器的唯一用途就是本地构建；只放行 java -version|查版本用 java -version
R2|4|aapt,aapt2,d8,dx,apksigner,zipalign,bundletool,apktool|always||打包链会起 java 并写数十 MB，一次几十秒起|出包只在 CI
R2|4|jadx,dex2jar,dexdump,apkanalyzer|always||反编译大 dex 极慢，且与本仓任务无关|要看产物用 CI artifact
R2|4|adb|arg|install,push,pull,sideload,backup||adb 传大目录会同时卡住设备与主机两端|单文件 adb push 也要先报
R2|4|emulator,avdmanager,sdkmanager,qemu-system-x86_64|always||模拟器独占一个核并吃 2GB 内存，这机器一共 4GB|真机验，或 CI 里跑
R3|5|git|sub|gc,repack,fsck,prune,filter-branch,filter-repo,archive,bundle,reflog,commit-graph,update-server-info,count-objects|5.8 万条目仓一次全量维护要几分钟，期间准入会把所有人拒掉|维护交 CI 或维护窗口
R3|5|git|arg|-A,--all,-u||整树 add 要把 5.8 万条目全部重新 hash，是提交卡顿的头号来源|git add <精确路径>
R3|5|git|arg|update,--init,--recursive||submodule update 会递归 checkout 整树，等于把整个仓库重写一遍|git submodule status 只读
R3|5|git|sub|clone||克隆这仓要几分钟，吃满网络与磁盘，还和工作树抢 IO|已有工作树，别 clone
R3|5|git|sub|worktree||worktree add 会 checkout 5.8 万条目；要隔离工作区必须错峰且一次只开一个|git worktree list 只读
R3|5|git|sub|rev-list,cat-file,verify-pack,diff-tree,ls-tree|遍历全历史或全对象库，几十秒到几分钟|git show <sha> 只读单个提交
R3|5|git|arg|--mirror||push/fetch 全 refs 会重打包并覆盖别人分支|推单分支 HEAD:refs/heads/<你的分支>
R4|5|updatedb,locate|always||重建全盘索引，几十秒 IO 打满，与仓库无关|find <精确目录> -name
R4|5|tree|always||不给深度就会遍历整树并输出几十万行|tree -L 2 <子目录>
R4|5|ncdu,iotop,powertop|always||交互式全盘/全机遍历，挂上就不退|du -sh <子目录>
R4|5|ls|arg|-R,--recursive||整树递归列目录，输出能把终端打死|ls <子目录>
R4|5|watch|always||watch 默认 2 秒一轮，本身就是持续负载，且很容易被忘了关|跑一次，或 sleep 10 后再跑
R4|5|tail|arg|-f,--follow||长挂 tail 持续占进程与 IO，日志大时还会拖慢写入方|tail -n 200 <文件>
R4|5|inotifywait,entr,fswatch,fsnotify|always||文件监听器与常驻守护同理，是 12-07 顶死机器的同一类东西|一次性检查
R4|5|journalctl|arg|-f,--follow||同上|journalctl -n 200
R5|5|git|arg|--hard||reset --hard 重写整树并吞掉别人未提交的改动；2026-12-10 实测占 32% CPU 跑了近一分钟|git checkout -- <精确路径>
R5|5|git|arg|-fdx,-fd,--force||clean 会删掉别人未跟踪的源码，删了没法回源|git checkout -- <精确路径>
R5|5|git|arg|-a,--all||commit -a 会把整树已跟踪文件重新 hash；stash -a 会连未跟踪文件一起装箱|git add <精确路径>
R7|5|fio,badblocks,smartctl,hdparm|always||直接压盘或改盘状态，一次能把整机 IO 锁死|不要碰
R7|5|swapoff,mkswap,swapon,sysctl,mount,umount|always||改内存/交换/挂载会立刻改变整机行为，出事不可回退|不要碰
R7|5|pip,pip3,conda,poetry|sub|install,add,update||装包会下载并可能本地编译大 wheel，几分钟起|用系统已有 python3 与标准库
R7|5|apt,apt-get,yum,dnf,brew|arg|install,upgrade,update,dist-upgrade||系统包升级不可回退且吃满 IO + 网络|不要碰
R7|5|docker,podman|arg|pull,build,run,compose||镜像构建/拉取数十秒起，且与工作树抢磁盘|不要碰
R7|5|go|sub|get,install,build,mod||Go 构建起多进程编译，2 核上会把闸顶穿|不要碰
R8|5|wget|arg|-r,-m,--recursive,--mirror||递归下载连续拉满网络，还会写满磁盘|wget <单个 URL>
R8|5|curl|arg|-O,-T,--upload-file||整文件下载/上传同上；只想看内容用不带 -O 的 curl|curl -s <URL> | head
RULES_EOF
)

# ── 路径敏感规则：为什么单独写在代码里而不是表里 ──
# 因为“重不重”取决于有没有给具体路径，要看非选项参数的个数与位置，正则表表达不了。
# R4 全仓扫描/拷贝（exit 5）：这些程序自带“不给路径就从当前目录开始”的语义，
# 在仓库根不给路径＝扫 5.8 万条目，是“一个人跑死一个沙箱”的典型。
SCAN_BINS="find,du,tar,zip,unzip,7z,cp,rsync,scp,grep,rg,ag,ack,fd,xargs,wc,stat,md5sum,sha256sum,split,dd"

DENY_CODE=0
DENY_TEXT=""

deny() { DENY_CODE="$1"; DENY_TEXT="$2"; }

# 表判定。命中返回 0（拒绝），未命中返回 1。
judge_table() {
  local bin="$1"; shift
  local id code bins mode value why alt bre a b hit
  while IFS='|' read -r id code bins mode value why alt; do
    [ -z "${id:-}" ] && continue
    # CI 里允许本地编译（runner 就是干这个的）；本地永不许。
    [ "${ALLOW_LOCAL_COMPILE:-0}" = "1" ] && [ "$code" = "4" ] && continue
    bre="${bins//,/|}"
    [[ "$bin" =~ ^($bre)$ ]] || continue
    hit=0
    case "$mode" in
      always) hit=1 ;;
      sub)    if [ $# -gt 0 ]; then for b in ${value//,/ }; do [ "$1" = "$b" ] && { hit=1; break; }; done; fi ;;
      arg)    for a in "$@"; do for b in ${value//,/ }; do [ "$a" = "$b" ] && { hit=1; break 2; }; done; done ;;
    esac
    [ "$hit" = "1" ] || continue
    deny "$code" "$id $bin：$why ｜ 改法：$alt"
    return 0
  done <<< "$RULES"
  return 1
}

# 路径敏感判定：R4 扫描拷贝、R3 status/diff、R5 整树回滚、R6 错峰。
judge_paths() {
  local bin="$1"; shift
  local a nonopt=0 whole=0 at_root=0
  [ "$PWD" = "$REPO_ROOT" ] && at_root=1

  for a in "$@"; do
    case "$a" in
      # 整树标记：. / ./ / 单独一个 / 以及任何以 /. 结尾的写法
      .|./|/|*/.|*/./) whole=1; continue ;;
      -*) continue ;;
      *) nonopt=$((nonopt + 1)) ;;
    esac
  done

  case ",$SCAN_BINS," in
    *",$bin,"*)
      # grep/rg 的第一个非选项是模式、第二个才是路径；其余程序第一个非选项就是路径。
      case "$bin" in
        grep|rg|ag|ack)
          if [ "$whole" = "1" ] || { [ "$at_root" = "1" ] && [ "$nonopt" -le 1 ]; }; then
            deny 5 "R4 全仓级 $bin 扫描会打满 IO 与 CPU：改 $bin -n <模式> <子目录>"
            return 0
          fi
          ;;
        *)
          if [ "$whole" = "1" ] || { [ "$at_root" = "1" ] && [ "$nonopt" -eq 0 ]; }; then
            deny 5 "R4 全仓级 $bin 扫描/拷贝会打满 IO 与 CPU：改 $bin … <子目录>"
            return 0
          fi
          ;;
      esac
      ;;
  esac

  [ "$bin" = "git" ] || return 1
  [ $# -gt 0 ] || return 1
  local sub="$1"; shift
  case "$sub" in
    status|diff)
      [ $# -gt 0 ] || { deny 5 "R3 git $sub 全仓扫描在 5.8 万条目仓里要几分钟：改 git $sub -- <精确路径>"; return 0; }
      ;;
    checkout|restore)
      # 整树形态只有三种：不给路径、给 . 、给 /。带具体路径的单文件回滚是安全的，必须放行。
      if [ $# -eq 0 ] || [ "$whole" = "1" ]; then
        deny 5 "R5 git $sub 整树回滚会吞掉别人未提交的改动：改 git $sub -- <精确路径>"
        return 0
      fi
      ;;
    read-tree)
      if [ "$busy" = "1" ]; then
        deny 6 "R6 git read-tree 整树读取正忙（runnable=$runnable/$cores，load1=$load1）：等前一批提交完，或把本批合成一个 commit"
        return 0
      fi
      ;;
  esac
  return 1
}

decide() { judge_table "$@" || judge_paths "$@"; }

print_list() {
  printf 'LOAD_GATE 穷举表（v4）＝拦截清单；--list 与拦截读同一份\n'
  printf '格式：编号 [退出码] 程序 命中方式(命中值) —— 理由 ｜ 改法\n\n'
  printf '%s\n' "$RULES" | while IFS='|' read -r id code bins mode value why alt; do
    [ -z "${id:-}" ] && continue
    case "$mode" in
      always) printf '%s [%s] %s —— %s ｜ 改法：%s\n' "$id" "$code" "$bins" "$why" "$alt" ;;
      *)      printf '%s [%s] %s %s(%s) —— %s ｜ 改法：%s\n' "$id" "$code" "$bins" "$mode" "$value" "$why" "$alt" ;;
    esac
  done
  cat <<EOF

路径敏感规则（写在代码里，因为要看参数个数，正则表表达不了）：
R3 [5] git status / git diff 不带 -- <路径> —— 全仓扫描几分钟，期间准入拒所有人 ｜ 改法：git status -- <路径>
R5 [5] git checkout / git restore 不带 -- <路径> 或带 . —— 整树回滚吞掉别人未提交改动 ｜ 改法：git checkout -- <路径>
R6 [6] git read-tree 在 runnable≥$cores 或 load1≥$(awk -v t="$THRESHOLD" 'BEGIN{print t*2}') 时拒绝 —— 整树 5.8 万条目，两条并发即占满 2 核 ｜ 改法：等前一批，或合并成一个 commit
R4 [5] 在仓库根不给路径的 ${SCAN_BINS//,/ /} —— 扫/拷整仓打满 IO ｜ 改法：给具体子目录

--sweep：一次性掐掉已经在跑的 R4/R5/守护类重活，掐完即退（不做守护，守护自己就是负载）。
--hogs：只列不掐。高进程红线＝任一进程 %CPU ≥ 60（LOAD_GATE_HOG_CPU 可改）；--
        过门时一旦有进程越线，一切命令都拒（exit 4），并把 pid/占用/命令行追加进
        data_scripts/_load/hogs.log；--sweep 会对越线进程发 SIGTERM。
        为什么单立这一条：load 只说明"忙"，说明不了"谁忙"，事后无法回源到肇事进程。
EOF
}

# 一次性清扫：只认命令行、不认进程名，避免误杀编辑器与语言服务器。命中即 SIGTERM（让它收尾），不 SIGKILL。
sweep() {
  local pid cmd killed=0 first rest
  while read -r pid cmd; do
    [ -z "${pid:-}" ] && continue
    [ "$pid" = "$$" ] && continue
    case "$cmd" in *load-gate.sh*|*"ps -eo"*|*"/ps "*) continue ;; esac
    first="${cmd%% *}"
    first="$(basename -- "$first" 2>/dev/null)"
    rest="${cmd#* }"
    [ "$rest" = "$cmd" ] && rest=""
    DENY_CODE=0
    # shellcheck disable=SC2086
    if decide "$first" $rest; then
      if kill -TERM "$pid" 2>/dev/null; then
        printf 'SWEEP: 掐 %s  %s\n' "$pid" "$cmd"
        killed=$((killed + 1))
      fi
    fi
  done < <(ps -eo pid=,args= 2>/dev/null)

  # 第二段：单进程红线。与上面按命令判重活不同，这里只认占用，不认命令行——
  # 一个没人认识的脚本把核吃满，也是重活。SIGTERM 先礼后兵，不 SIGKILL。
  local hp hcpu hcmd
  while IFS=$'\t' read -r hp hcpu hcmd; do
    [ -z "${hp:-}" ] && continue
    if kill -TERM "$hp" 2>/dev/null; then
      printf 'HOG: 掐 %s  %s%%  %s\n' "$hp" "$hcpu" "$hcmd"
      killed=$((killed + 1))
    fi
  done < <(scan_hogs)

  printf 'SWEEP: 共掐 %s 个；当前 load1=%s\n' "$killed" "$load1"
  clean_stale_lock
}

# 掐完重活必须顺手清僵死锁。2026-12-10 实测：--sweep 掐掉一个 `git reset --hard`，
# 它在 .git/index.lock 上留了锁，两小时后主控提交被拒（Another git process seems to be running），
# 而机器上一个 git 进程都没有。锁是 SIGTERM 的副作用，不清就等于自己给自己上闸。
# 只在「没有任何 git 进程存活」且「锁文件超过 120 秒」时才删，避免删掉正在写锁的 git。
clean_stale_lock() {
  local lock="$REPO_ROOT/.git/index.lock" age live
  [ -f "$lock" ] || return 0
  age=$(( $(date +%s) - $(stat -c %Y "$lock" 2>/dev/null || echo 0) ))
  live=$(ps -eo args= 2>/dev/null | awk '$1 ~ /(^|\/)git$/ { n++ } END { print n + 0 }')
  if [ "$live" -eq 0 ] && [ "$age" -gt 120 ]; then
    rm -f "$lock" && printf 'SWEEP: 清僵死锁 .git/index.lock（%s 秒无 git 存活，锁龄 %s 秒）\n' "$live" "$age"
  fi
}

# 扫单进程红线。ps 按 %CPU 降序，一旦某行低于红线就可以整段停——后面的只会更小。
# 输出三列：pid \t cpu \t 命令行。不返回状态码，调用方看输出是否为空。
scan_hogs() {
  ps -eo pid=,pcpu=,args= --sort=-pcpu 2>/dev/null | awk -v t="$HOG_CPU" -v skip="$HOG_SKIP" -v me="$$" '
    $1 == me { next }
    {
      if ($2 + 0 < t + 0) exit
      cmd = $0
      sub(/^[ \t]*[0-9]+[ \t]+[0-9.]+[ \t]+/, "", cmd)
      if (cmd ~ skip) next
      if (cmd ~ /load-gate\.sh/) next
      print $1 "\t" $2 "\t" cmd
    }'
}

# 记肇事者。只在真的抓到高进程时写，平时零 IO；日志按追加，一条一行，事后可直接回源。
log_hogs() {
  [ -n "${1:-}" ] || return 0
  mkdir -p "$(dirname "$HOG_LOG")" 2>/dev/null || return 0
  { printf '# %s load1=%s runnable=%s/%s\n' "$(date '+%F %T')" "$load1" "$runnable" "$cores"
    printf '%s\n' "$1" | sed 's/^/  /'
  } >> "$HOG_LOG" 2>/dev/null || true
}

# 自测：用样例命令验“表 + 路径判定”是否与预期一致，不执行任何命令。
selftest() {
  local pass=0 fail=0 want cmdtxt bin got
  while IFS='|' read -r want cmdtxt; do
    [ -z "${want:-}" ] && continue
    # shellcheck disable=SC2086
    set -- $cmdtxt
    bin="$(basename -- "$1")"
    shift
    DENY_CODE=0; DENY_TEXT=""
    decide "$bin" "$@"
    got="$DENY_CODE"; if [ "$got" = "0" ]; then got=ALLOW; else got=DENY; fi
    if [ "$got" = "$want" ]; then
      pass=$((pass + 1)); printf '  ok   %-6s %s\n' "$got" "$cmdtxt"
    else
      fail=$((fail + 1)); printf '  FAIL want=%s got=%s  %s\n' "$want" "$got" "$cmdtxt"
    fi
  done <<'CASES_EOF'
ALLOW|git status -- app/src/main
ALLOW|git diff -- data_scripts
ALLOW|git log --oneline -5
ALLOW|git show 20bb3128f --stat
ALLOW|git add app/src/main/java/x.kt
ALLOW|git commit -F /tmp/msg.txt
ALLOW|git push origin HEAD:refs/heads/wip/mech-20261207
ALLOW|git ls-remote --heads origin
ALLOW|git read-tree HEAD
ALLOW|git rev-parse HEAD
ALLOW|git checkout -- app/src/main/java/x.kt
ALLOW|rg -n CosmoLayer app/src/main
ALLOW|grep -rn Cosmo app/src/main/java
ALLOW|find app/src -name '*.kt'
ALLOW|du -sh app/src
ALLOW|ls app/src
ALLOW|cat /proc/loadavg
ALLOW|ps -eo pid,args
ALLOW|java -version
ALLOW|python3 data_scripts/collect-wins.py
ALLOW|bash data_scripts/load-gate.sh --check
DENY|gradle assembleDebug
DENY|./gradlew build
DENY|javac Foo.java
DENY|java -cp gradle/wrapper/gradle-wrapper.jar GradleWrapperMain
DENY|aapt2 compile res
DENY|adb install app.apk
DENY|adb push app/src /sdcard/x
DENY|emulator -avd test
DENY|git status
DENY|git diff
DENY|git gc
DENY|git repack -ad
DENY|git add -A
DENY|git add -u
DENY|git submodule update --init
DENY|git worktree add ../other
DENY|git rev-list --objects --all
DENY|git push --mirror
DENY|git reset --hard
DENY|git clean -fdx
DENY|git checkout .
DENY|git restore .
DENY|rg Cosmo
DENY|grep -rn Cosmo
DENY|find . -name '*.kt'
DENY|du -sh .
DENY|tar -czf x.tar .
DENY|cp -r . /tmp/x
DENY|zip -r x.zip .
DENY|tree
DENY|ls -R
DENY|wc -l
ALLOW|md5sum app/src/main/java/x.kt
DENY|updatedb
DENY|watch -n1 uptime
DENY|tail -f build.log
DENY|npm install
DENY|npm run build
DENY|wget -r http://example.com
DENY|pip3 install foo
DENY|apt-get install foo
DENY|docker build .
DENY|fio --name=x
DENY|swapoff -a
DENY|sysctl -w vm.swappiness=10
CASES_EOF
  printf 'SELFTEST: %s 通过 / %s 失败（共 %s 条）\n' "$pass" "$fail" "$((pass + fail))"
  [ "$fail" = "0" ] || return 1
}

case "${1:-}" in
  --list) print_list; exit 0 ;;
  --selftest) selftest; exit $? ;;
  --sweep) sweep; exit 0 ;;
  --hogs)
    hogs="$(scan_hogs)"
    if [ -z "$hogs" ]; then printf 'HOGS: 无（红线 %s%%）\n' "$HOG_CPU"; exit 0; fi
    printf 'HOGS: 超过红线 %s%% 的进程：\n%s\n' "$HOG_CPU" "$hogs"
    exit 4
    ;;
  --check)
    hogs="$(scan_hogs)"
    printf 'LOAD_GATE: %s（load1=%s，runnable=%s/%s，阈值=%s，单进程红线=%s%%）\n' "$verdict" "$load1" "$runnable" "$cores" "$THRESHOLD" "$HOG_CPU"
    if [ -n "$hogs" ]; then
      printf 'LOAD_GATE: DENY 抓到高进程，先 --sweep 掐掉再干活：\n%s\n' "$hogs" >&2
      log_hogs "$hogs"
      exit 4
    fi
    [ "$verdict" = "ALLOW" ] && exit 0 || exit 3
    ;;
esac

# 轻命令白名单：机器忙的时候仍然必须能做控制面的动作（查 CI、看状态、读日志尾部、读单文件）。
# 为什么需要它：负载判定原来是"忙就拒一切"，2026-12-10 实测在别人压到 runnable 4/2 时，
# 连一条读 CI 状态的 curl 都被拒，主控彻底停摆——而这条 curl 只花几毫秒 CPU，它根本不是负载来源。
# 栅门该拦的是"会让 2 核更忙的重活"，不是"所有活"。重活规则（R1–R9）照旧，与负载无关。
LIGHT_BINS=",curl,wget,git,ps,cat,head,tail,sed,awk,jq,ls,mkdir,cp,mv,rm,date,sleep,chmod,stat,wc,grep,rg,unzip,zip,"

if [ "$verdict" = "DENY" ]; then
  case "$LIGHT_BINS" in
    *",$(basename -- "${1:-}"),"*) : ;;
    *)
      printf 'LOAD_GATE: DENY（load1=%s，runnable=%s/%s）——停手转纯思考，等负载回落；轻命令（curl/ps/cat/git 只读）不受此限。\n' "$load1" "$runnable" "$cores" >&2
      exit 3
      ;;
  esac
fi

if [ "$#" -eq 0 ]; then
  printf 'LOAD_GATE: %s（load1=%s，runnable=%s/%s，阈值=%s）；未给命令，只做判定。\n' "$verdict" "$load1" "$runnable" "$cores" "$THRESHOLD"
  exit 0
fi

cmd_bin="$(basename -- "$1")"
shift

# 高进程是不分命令的禁令：机器上有一个进程在吃红线，就不许再叠新活，
# 哪怕新命令本身很轻——两个轻活叠在一个满核上，结果还是慢，而慢会诱发更多重试。
hogs="$(scan_hogs)"
if [ -n "$hogs" ]; then
  printf 'LOAD_GATE: DENY 有进程超过单进程红线 %s%%，先跑 data_scripts/load-gate.sh --sweep：\n%s\n' "$HOG_CPU" "$hogs" >&2
  log_hogs "$hogs"
  exit 4
fi

if decide "$cmd_bin" "$@"; then
  printf 'LOAD_GATE: DENY %s\n' "$DENY_TEXT" >&2
  exit "$DENY_CODE"
fi

exec "$cmd_bin" "$@"
