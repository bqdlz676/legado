#!/usr/bin/env bash
# 铁律自检门禁（用户 2026-11-24 令：保证全程绝不违规）
# 为什么：铁律靠"记得"就会漂，能机械判的必须机械判；判不了的在派单台账里靠人工勾选+验收代理复核。
# 适用：每次 commit / push / 派单前跑一遍；任何一项 FAIL 不许继续下一步。
cd "$(dirname "$0")/.." || exit 1
FAIL=0
FAIL_ITEMS=()
SKIP_LEGACY=()
OUT=/tmp/.gate_cur
MANIFEST=/tmp/.gate_failures
: > "$MANIFEST"
exec > >(tee "$OUT")
say() { printf '%-42s %s\n' "$1" "$2"; }
# bad() 同时登记失败清单（控制台 + /tmp/.gate_failures 机读清单），终结行逐条回列；
# 消息里的换行压成空格，避免续行脱离步骤号、在 tail 截断后变成无主信息。
bad() {
  FAIL=1
  local flat=${2//$'\n'/ / }
  flat=$(printf '%s' "$flat" | sed 's/[[:space:]]\+/ /g')
  # 前缀幂等剥离（仅表现层；不改门禁判定条件、级别、退出码语义）：子闸消息体本身已带
  # FAIL 前缀（半角冒号 / 全角冒号 / 空格分隔）时不再二次拼接，避免失单清单与控制台出现
  # `FAIL  FAIL: ...` 双前缀；循环最多剥三层兜底嵌套，每层剥完清一次前导空白。
  local _pass=0
  while [ "$_pass" -lt 3 ]; do
    case "$flat" in
      FAIL:*|FAIL：*) flat="${flat#FAIL:}"; flat="${flat#FAIL：}" ;;
      FAIL\ *) flat="${flat#FAIL }" ;;
      *) break ;;
    esac
    flat="${flat#"${flat%%[![:space:]]*}"}"
    _pass=$((_pass+1))
  done
  FAIL_ITEMS+=("$1｜$flat")
  printf '%s｜%s\n' "$1" "$flat" >> "$MANIFEST"
  say "$1" "FAIL  $flat"
}
ok()  { say "$1" "ok    $2"; }

# ---- Q-271 门禁分级（--blocking-only 过滤层）----
# 为什么：历史文档欠账 / 别单在飞队列抖动 / 历史混合提交等非本单红长期造成报警疲劳；
# 分级表 data_scripts/gate-levels.json 逐条定级（blocking/audit），每条 audit 写明降级补偿。
# 约束：本块只加开关与过滤层，不改既有门禁编号、名称与脚本调用；不带参数时行为与全量一致。
BLOCKING_ONLY=0
# ---- 档位开关（--fast / --full，2026-11-30 全量超时治理）----
# 为什么：实测全量串行 1035s 超 900s 超时被杀，重闸（源码静态扫描 / 全量 docs 锚点扫描 /
#   轨迹扫描）与轻闸（台账/队列/env/内联判定）必须分组：fast 档只跑轻闸，供 CI Static gate
#   与提交前快查；full 档（默认）跑全部，结论才是「门禁全量 PASS」。
# 适用条件：tier 字段来自分级表；未标注的闸 fail-safe 归 full（新闸默认进全量，不许静默进快档）。
FAST_ONLY=0
for arg in "$@"; do
  case "$arg" in
    --blocking-only) BLOCKING_ONLY=1 ;;
    --fast) FAST_ONLY=1 ;;
    --full) FAST_ONLY=0 ;;
  esac
done

# ---- Q-286 复核 C-1/C-2：补偿渠道在册校验（--check-compensation）----
# 为什么独立成开关：分级表自身可信度必须有在岗检查——audit 补偿引用仓内不存在的渠道
# （旧文案「夜间 job / 巡检对账」在 .github/workflows 无 cron、无 check-*.py 调用）
# 等于报警器被拆。本模式只校验 JSON 结构与渠道在册，不跑各门禁脚本；--selftest 跑负样本夹具。
if [ "${1:-}" = "--check-compensation" ]; then
  shift
  exec python3 - data_scripts/gate-levels.json "$@" <<'PY'
import json, pathlib, sys


def validate(doc, root):
    """返回错误串列表；空列表即通过。判据：渠道在册、证据文件存在、blocking 补偿为 null、
    audit 补偿 channels 非空且键全部注册、note 非空。"""
    errors = []
    channels = doc.get('compensation_channels')
    if not isinstance(channels, dict) or not channels:
        errors.append('顶层缺 compensation_channels 字典（仓内真实渠道清单）')
        return errors
    for cid, ch in channels.items():
        if not isinstance(ch, dict):
            errors.append('渠道 %s 不是对象' % cid)
            continue
        for field in ('description', 'evidence', 'command'):
            if not ch.get(field):
                errors.append('渠道 %s 缺 %s' % (cid, field))
        for ev in ch.get('evidence') or []:
            # 证据若是仓内路径，必须真实存在；命令串不做路径解析。
            if isinstance(ev, str) and ev.startswith(('data_scripts/', '.github/', 'docs/', 'app/')):
                if not (root / ev).exists():
                    errors.append('渠道 %s 证据文件不存在：%s' % (cid, ev))
    for g in doc.get('gates', []):
        gid, lvl, comp = g.get('id'), g.get('level'), g.get('compensation')
        if lvl == 'blocking':
            if comp is not None:
                errors.append('%s blocking 补偿必须为 null（阻断项不允许降级补偿）' % gid)
        elif lvl == 'audit':
            if not isinstance(comp, dict):
                errors.append('%s audit 补偿必须为对象 {channels,note}' % gid)
                continue
            chans = comp.get('channels') or []
            if not chans:
                errors.append('%s audit 补偿 channels 为空' % gid)
            for k in chans:
                if k not in channels:
                    errors.append('%s 引用未注册渠道：%s' % (gid, k))
            if not (comp.get('note') or '').strip():
                errors.append('%s 补偿 note 为空' % gid)
        else:
            errors.append('%s level 未知：%s' % (gid, lvl))
    return errors


def _minimal_doc():
    return {
        'compensation_channels': {
            'full_gate_round': {'description': 'd', 'evidence': ['data_scripts/rule-gate.sh'],
                                'command': 'bash data_scripts/rule-gate.sh'}
        },
        'gates': [
            {'id': 'gX', 'level': 'audit', 'compensation':
                {'channels': ['full_gate_round'], 'note': 'n'}},
            {'id': 'gY', 'level': 'blocking', 'compensation': None},
        ],
    }


def _selftest():
    # 校验器经 `python3 -` 从 stdin 读入，无 __file__；rule-gate.sh 开场已 cd 到仓根，
    # 故 selftest 一律以 cwd 为仓根，避免把 <stdin> 当路径解析出错误上级目录。
    root = pathlib.Path('.').resolve()
    failures = []
    good = _minimal_doc()
    if validate(good, root):
        failures.append('合法最小文档被误判：%s' % validate(good, root))
    # 负样本 1：audit 引用未注册渠道，必须被抓出
    bad1 = _minimal_doc()
    bad1['gates'][0]['compensation']['channels'] = ['nightly-job-ghost']
    if not any('引用未注册渠道：nightly-job-ghost' in e for e in validate(bad1, root)):
        failures.append('未注册渠道未被抓出')
    # 负样本 2：blocking 带补偿，必须被抓出
    bad2 = _minimal_doc()
    bad2['gates'][1]['compensation'] = {'channels': ['full_gate_round'], 'note': 'x'}
    if not any('blocking 补偿必须为 null' in e for e in validate(bad2, root)):
        failures.append('blocking 非 null 补偿未被抓出')
    # 负样本 3：audit channels 为空，必须被抓出
    bad3 = _minimal_doc()
    bad3['gates'][0]['compensation']['channels'] = []
    if not any('channels 为空' in e for e in validate(bad3, root)):
        failures.append('空 channels 未被抓出')
    if failures:
        print('GATE-COMPENSATION SELFTEST FAIL:')
        for f in failures:
            print('  -', f)
        return 1
    print('GATE-COMPENSATION SELFTEST: PASS（未注册渠道 / blocking 带补偿 / 空 channels 三负样本均判红）')
    return 0


def main():
    args = [a for a in sys.argv[1:] if a != '--selftest']
    if '--selftest' in sys.argv[1:]:
        return _selftest()
    path = pathlib.Path(args[0]) if args else pathlib.Path('data_scripts/gate-levels.json')
    root = path.resolve().parent.parent
    doc = json.loads(path.read_text(encoding='utf-8'))
    errs = validate(doc, root)
    n_audit = sum(1 for g in doc['gates'] if g['level'] == 'audit')
    n_block = sum(1 for g in doc['gates'] if g['level'] == 'blocking')
    if errs:
        print('GATE-COMPENSATION: FAIL —— %d 项：' % len(errs))
        for e in errs:
            print('  ✗', e)
        return 1
    print('GATE-COMPENSATION: PASS（audit %d 条渠道全部在册，blocking %d 条补偿为 null，'
          '渠道字典 %d 个）' % (n_audit, n_block, len(doc['compensation_channels'])))
    return 0


sys.exit(main())
PY
fi

declare -A GATE_LEVEL
declare -A GATE_TIER
if [ -f data_scripts/gate-levels.json ]; then
  while IFS=$'\t' read -r gid lvl tier; do
    GATE_LEVEL[$gid]="$lvl"; GATE_TIER[$gid]="$tier"
  done < <(
    python3 -c '
import json,pathlib
d=json.loads(pathlib.Path("data_scripts/gate-levels.json").read_text(encoding="utf-8"))
for g in d["gates"]:
    print(g["id"]+"\t"+g["level"]+"\t"+g.get("tier","full"))
'
  )
fi
gate_active() {
  # 未知 id 默认 blocking（fail-safe：新门禁未分级前不允许被静默跳过）。
  [ "$BLOCKING_ONLY" -eq 0 ] || [ "${GATE_LEVEL[$1]:-blocking}" != "audit" ] || return 1
  # 档位过滤：--fast 下 tier=full 的重闸跳过；未知 tier 归 full（fail-safe，同分级口径）。
  [ "$FAST_ONLY" -eq 0 ] && return 0
  [ "${GATE_TIER[$1]:-full}" = "full" ] && return 1
  return 0
}
skip_audit() { say "$1" "SKIP(audit：--blocking-only 跳过，分级与补偿见 data_scripts/gate-levels.json)"; }
skip_full() { say "$1" "SKIP(fast 档：重闸留待 --full 全量，档位见 data_scripts/gate-levels.json)"; }

# ---- 每闸耗时上报（2026-11-30 全量超时治理）----
# 为什么：旧版只回显 ok/FAIL，「谁在拖时间」不可见；本次超时复盘证明没有逐闸耗时就定位不到重闸。
# 适用条件：每闸 begin/end 成对；机读表落 /tmp/.gate_timing.tsv（gid\t毫秒\t退出码\t名称），
#   末行汇总表按耗时降序，与既有 /tmp/.gate_failures 清单同目录口径。
TIMING_TSV=/tmp/.gate_timing.tsv
: > "$TIMING_TSV"
declare -A T_BEGIN T_MS T_RC T_NAME T_FAIL0
now_ms() { date +%s%3N; }
WALL_START=$(now_ms)
tick_begin() { T_BEGIN[$1]=$(now_ms); T_FAIL0[$1]=${#FAIL_ITEMS[@]}; }
tick_end() {
  # $4 可选：池内闸纯执行毫秒（子 shell 自计时）；缺省按 begin→end 墙钟算（顺序闸口径）。
  local gid="$1" name="$2" rc="${3:-NA}" ms="${4:-}"
  if [ -z "$ms" ]; then ms=$(( $(now_ms) - ${T_BEGIN[$gid]:-$(now_ms)} )); fi
  # 顺序内联闸未显式传 rc：以 FAIL_ITEMS 增量定 0/1（bad() 才追加条目，ok/say 不追加），
  # 避免汇总表里全是 NA 看不出哪条红；池内闸 rc 由子进程 .rc 文件给出，不重算。
  if [ "$rc" = "NA" ]; then
    [ "${#FAIL_ITEMS[@]}" -gt "${T_FAIL0[$gid]:-0}" ] && rc=1 || rc=0
  fi
  T_MS[$gid]=$ms; T_NAME[$gid]=$name; T_RC[$gid]=$rc
  printf '%s\t%s\t%s\t%s\n' "$gid" "$ms" "$rc" "$name" >> "$TIMING_TSV"
}

# ---- 只读重闸并行池（2026-11-30 全量超时治理）----
# 为什么：重闸之间互不写仓、互不读对方产物（已逐脚本核实写操作均在 --selftest 夹具内），
#   串行 871s 的重闸在 2 vCPU 上两并发可砍半；内联闸 / 网络闸 / 改动态报告清单的闸不进池。
# 适用条件：池内命令必须是单条只读脚本；每闸 stdout/rc 落独立文件，父进程回收后再按原序分类，
#   不共享 shell 变量，避免并发写 FAIL_ITEMS/MANIFEST 竞态。
# 并发度：本机 2 vCPU（docs/落文-规矩总纲 资源清查），CPU 密集静态扫描超 2 并发只会互相抢核；
#   GATE_JOBS 环境变量仅在核数更多的容器里显式调大，默认 2。
RUN_DIR=/tmp/.gate_run_$$
mkdir -p "$RUN_DIR"
POOL_MAX="${GATE_JOBS:-2}"
# 为什么上限 2：本机 2 vCPU（实测 nproc=2），超过 2 个只读 Python 闸只会互相抢 CPU/磁盘 I/O，
# 并行收益被上下文切换吃掉；GATE_JOBS 环境变量可在多核 CI 上调大。
declare -A POOL_PIDS POOL_NAME POOL_CMD POOL_DONE
POOL_ORDER=() POOL_QUEUE=()
pool_reg() { # $1=gid $2=名称 $3=命令（单条只读，bash -c 执行）
  POOL_CMD[$1]="$3"; POOL_NAME[$1]="$2"; POOL_ORDER+=("$1"); POOL_DONE[$1]=0
}
pool_enqueue() { # 只登记进队列，不立即启动：登记循环不能阻塞，否则顺序闸永远排不上队。
  POOL_QUEUE+=("$1")
}
_queue_remove() { # 从队列剔除指定 gid（重建数组；按整串相等比较，避免子串误删 g17/g170 类）。
  local g="$1" out=() x
  for x in "${POOL_QUEUE[@]}"; do [ "$x" != "$g" ] && out+=("$x"); done
  POOL_QUEUE=("${out[@]}")
}
pool_launch_next() {
  local gid pid
  # 补位：队列非空且存活数未达上限才启动；调用方不 wait，不阻塞顺序闸并发推进。
  while [ "${#POOL_QUEUE[@]}" -gt 0 ] && [ "${#POOL_PIDS[@]}" -lt "$POOL_MAX" ]; do
    gid="${POOL_QUEUE[0]}"; POOL_QUEUE=("${POOL_QUEUE[@]:1}")
    tick_begin "$gid"
    # 子 shell 自计时：.ms 记纯执行时长（不含池内排队等待），.rc 记退出码，.out/.err 隔离落盘。
    ( t0=$(now_ms)
      bash -c "${POOL_CMD[$gid]}" >"$RUN_DIR/$gid.out" 2>"$RUN_DIR/$gid.err"
      rc=$?
      t1=$(now_ms)
      echo "$rc" >"$RUN_DIR/$gid.rc"
      echo "$((t1-t0))" >"$RUN_DIR/$gid.ms"
    ) &
    POOL_PIDS[$gid]=$!
  done
}
pool_wait_slot() { # 池满则等任一存活结束腾槽；先清死掉的僵 pid，避免误判槽位占用。
  local k
  while [ "${#POOL_PIDS[@]}" -ge "$POOL_MAX" ]; do
    for k in "${!POOL_PIDS[@]}"; do
      kill -0 "${POOL_PIDS[$k]}" 2>/dev/null || unset 'POOL_PIDS[$k]'
    done
    [ "${#POOL_PIDS[@]}" -lt "$POOL_MAX" ] && break
    sleep 0.2
  done
}
pool_wait_all() {
  local pid
  # 收尾先把剩余队列排空入池，再逐个 wait；避免收尾阶段池内空转。
  pool_launch_next
  for pid in "${POOL_PIDS[@]}"; do wait "$pid" 2>/dev/null; done
}
pool_reap() {
  # 单闸回收。关键不变量：被回收的 gid 必须真的起跑过，禁止读空 .rc/.ms 默认值当成 PASS。
  # 队列顺序按登记序、正文回收顺序按闸号序，二者不一致；目标闸若仍在队列未启动，
  # 先提到队首、等槽位、补位启动，再 wait 它结束。已回收过的 gid 直接返回，不重复起跑。
  local gid="$1" pid
  if [ "${POOL_DONE[$gid]:-0}" -eq 0 ]; then
    if [ -z "${POOL_PIDS[$gid]:-}" ]; then
      _queue_remove "$gid"; POOL_QUEUE=("$gid" "${POOL_QUEUE[@]}")
      pool_wait_slot; pool_launch_next
    fi
    pid="${POOL_PIDS[$gid]:-}"
    [ -n "$pid" ] && wait "$pid" 2>/dev/null
    unset 'POOL_PIDS[$gid]'; POOL_DONE[$gid]=1
    pool_launch_next
  fi
}
pool_read() { # $1=gid；读出 stdout 到全局 PG_OUT、退出码到 PG_RC、纯执行毫秒到 PG_MS
  PG_OUT=$(cat "$RUN_DIR/$1.out" 2>/dev/null)
  PG_RC=$(cat "$RUN_DIR/$1.rc" 2>/dev/null)
  PG_MS=$(cat "$RUN_DIR/$1.ms" 2>/dev/null)
  [ -z "$PG_RC" ] && PG_RC=0
  [ -z "$PG_MS" ] && PG_MS=0
}
# 台账/档位/规格路径在分级过滤前先定义，避免跳过对应步骤后后续引用到空变量。
LEDGER=docs/派单台账.md
TIER=docs/并发档位.md
SPEC=docs/口径冻结-2026-11-24-15点后.md

# 存量留痕豁免判据（2026-11-26 追加）：⑲/⑭/⑮ 只判"本轮新报告 / 改了正文的存量件"。
# 为什么：230 份历史报告批量补回执留痕行（纯头部插入），拿新规回头逐份判等于逼人伪造证据。
# 两条同时成立才跳过：① HEAD 中已存在（存量件，非本轮新文件）；
# ② 本轮 diff 所有新增行（排除 +++ 头）都命中头部留痕标记之一。
# 跳过不静默：打 SKIP-LEGACY 行并计入末行 GATE 摘要，保证可审计。
LEGACY_MARKERS='回执补录|证据三件套留档|锚点卡：|F-73 退回设计段声明|留档豁免'
# 回归夹具是测试资产，不与真报告混命名空间，⑲/⑭/⑮ 一律跳过（2026-11-26 追加）。
is_fixture() { case "$1" in data_scripts/fixtures/*|*.fixture) return 0;; *) return 1;; esac; }
is_legacy_header_only() {
  local path="$1" diff added body_changes
  git cat-file -e "HEAD:$path" 2>/dev/null || return 1
  diff=$(git diff -U0 -- "$path" 2>/dev/null)
  [ -z "$diff" ] && diff=$(git diff -U0 --cached -- "$path" 2>/dev/null)
  # 去掉行首 + 号与纯空行：Markdown 头部留痕常夹带空行/分隔线，空行不算正文改动。
  added=$(printf '%s\n' "$diff" | grep '^+' | grep -v '^+++' | sed 's/^+//' | grep -v '^[[:space:]]*$' || true)
  [ -z "$added" ] && return 1
  body_changes=$(printf '%s\n' "$added" | grep -Ev "$LEGACY_MARKERS" || true)
  [ -z "$body_changes" ] && return 0
  # 位置判据兜底：新增行全部落在文件前 60 行（头部区块）也算纯头部留痕。
  # 为什么：回执块会夹 E1/E2 证据行与指纹行，逐行命中五标记会误杀合规留痕。
  python3 data_scripts/is-legacy-headonly.py "$path" >/dev/null 2>&1
}

# ---- 重闸并行预登记（2026-11-30 全量超时治理）----
# 为什么：下面这些闸都是单条只读脚本、主流程不写仓（写操作仅存在于各自 --selftest 夹具），
#   彼此不读对方产物，可在池内两并发跑；命令串与下方各执行块逐字一致，不自创参数。
# 不进池的闸：内联 shell 判定、网络闸（g02/g69/g71 含 ls-remote/fetch/Actions API）、
#   依赖本轮动态报告清单的改文件闸（g14/g20/g21）、env/产物盘点闸（g15/g33/g85）。
# 2026-12-01 用户令撤监察机制，M1~M13 随之停用：`data_scripts/check-mechanism-audit.py`
#   未在本编排器登记/执行（历史即未接线，见 docs/修复-接线roster-diff进rule-gate.md §7），
#   脚本本体留档于 data_scripts/，勿再接线；此处不再保留其 pool_reg 登记与执行块。
pool_reg g16 "规格完整性"   "bash data_scripts/spec-check.sh"
pool_reg g17 "规格流入巡检" "python3 data_scripts/check-spec-flow.py"
pool_reg g18 "扩展import"   "python3 data_scripts/check-ext-imports.py app/src/main/java"
pool_reg g19 "测试源码陷阱" "python3 data_scripts/check-test-source.py app/src core/src"
pool_reg g22 "缝合怪"       "python3 data_scripts/check-frankenstein.py"
pool_reg g24 "规则总账"     "python3 data_scripts/check-rule-ledger.py --check ledger"
pool_reg g25 "缺项台账"     "python3 data_scripts/check-rule-ledger.py --check gap"
pool_reg g27 "子代理存活"   "python3 data_scripts/check-agent-liveness.py"
pool_reg g28 "测试函数名"   "python3 data_scripts/check-test-fun-names.py"
pool_reg g32 "FloatDouble混算" "python3 data_scripts/check-float-double-mix.py"
pool_reg g34 "Gradle语法"   "python3 data_scripts/check-gradle-syntax.py"
pool_reg g37 "验收字样"     "python3 data_scripts/check-accept-claim.py"
pool_reg g42 "清单状态词"   "python3 data_scripts/check-ledger-status.py"
pool_reg g44 "调度执行合规" "python3 data_scripts/check-dispatch-compliance.py"
pool_reg g47 "豁免身份化"   "python3 data_scripts/check-exempt-identity.py"
# Q-870 重接 ㊽：退役期间 changed_reports() 只走 git status --porcelain，已提交未推送(committed-unpushed)
#   的报告逃过回执核查——「先 git commit 不 push」即合法绕过。本闸补回 committed-unpushed 面：
#   候选集 = origin/<当前分支>..HEAD（拿不到才退 origin/main）∪ 工作区。初期定 audit 级（分级表 g48），
#   存量回执债 10/26（Q-873 在清）清完后再升 blocking；判据口径不改，不为变绿放过真违规。
pool_reg g48 "未推送报告回执" "python3 data_scripts/check-unpushed-reports.py"
pool_reg g49 "空集不判PASS" "python3 data_scripts/check-vacuous-pass.py"
pool_reg g50 "无等待条款"   "python3 data_scripts/check-no-wait-rule.py"
pool_reg g51 "自测覆盖"     "python3 data_scripts/check-selftest-coverage.py"
pool_reg g53 "workflow契约" "python3 data_scripts/check-workflow-contracts.py"
pool_reg g54 "门禁接线"     "python3 data_scripts/check-gate-wiring.py"
pool_reg g55 "永远找问题"   "python3 data_scripts/check-problem-finding.py"
pool_reg g56 "锁口径"       "python3 data_scripts/check-lock-rule.py"
pool_reg g58 "人工节"       "python3 data_scripts/check-manual-section.py"
pool_reg g59 "提交来源"     "python3 data_scripts/check-commit-provenance.py"
pool_reg g61 "Compose陷阱"  "python3 data_scripts/check-compose-pitfalls.py app/src screenshot/src"
pool_reg g62 "锚点行号"     "python3 data_scripts/check-line-anchors.py"
pool_reg g63 "符号存在配平" "python3 data_scripts/check-symbol-existence.py"
pool_reg g64 "单测判据真值" "python3 data_scripts/check-test-assert-truth.py --changed"
pool_reg g65 "消费方反查"   "python3 data_scripts/check-member-consumers.py --changed"
pool_reg g66 "实现成员override" "python3 data_scripts/check-member-override.py --changed"
pool_reg g67 "语料断言诚实性" "python3 data_scripts/check-test-corpus-honesty.py --changed"
pool_reg g68 "孤儿公开入口" "python3 data_scripts/check-orphan-entries.py"
pool_reg g70 "空转盘点"     "python3 data_scripts/check-idle-scan.py"
pool_reg g72 "计数漂移"     "python3 data_scripts/check-count-drift.py"
pool_reg g73 "层属错置"     "python3 data_scripts/check-layer-misreference.py"
pool_reg g74 "锚点规范化"   "python3 data_scripts/check-anchor-normalize.py"
pool_reg g75 "提交域纯度"   "python3 data_scripts/check-commit-scope.py"
pool_reg g76 "成员级孤儿"   "python3 data_scripts/check-orphan-members.py"
pool_reg g77 "文件域互斥"   "python3 data_scripts/check-file-domain-conflict.py"
pool_reg g78 "判据证据对齐" "python3 data_scripts/check-verdict-evidence.py"
pool_reg g80 "事故台账自洽" "python3 data_scripts/check-incident-ledger.py"
pool_reg g81 "g64计划覆盖"  "python3 data_scripts/check-g64-plan-coverage.py"
pool_reg g82 "视觉与运作分离" "python3 data_scripts/check-visual-separation.py"
pool_reg g83 "视觉设计规格包" "python3 data_scripts/check-visual-spec.py"
# Q-864 反向差集闸（2026-12-01 接线）：只读，扫近窗活跃 s_ 代理与队列/台账在册集求差集；
# 写操作仅存在于 --selftest 临时夹具，主流程不写 docs、不碰 git，可入并行池。
pool_reg g86 "在册反向差集" "python3 data_scripts/check-agent-roster-diff.py"
# RETIRED 2026-12-01 判据与 check-onboarding 守则回执重复，聚合面只留单份判据: pool_reg g84 "报告守则回执" "python3 data_scripts/check-report-receipt.py"
# 按分级/档位过滤后入队；gate_active 为假的闸不占 job，下方执行块走 SKIP 分支。
# 先全部入队再补位启动：登记阶段零阻塞，顺序闸与池内闸从第一刻起并行推进。
for gid in "${POOL_ORDER[@]}"; do
  gate_active "$gid" && pool_enqueue "$gid"
done
pool_launch_next

# ① 铁律55附①：commit 前工作区自盘（不许有未提交改动被漏提）
if gate_active g01; then
tick_begin g01
if [ -z "$(git status --porcelain)" ]; then ok "①工作区自盘" "干净"; else say "①工作区自盘" "有未提交改动（提交前须逐条判断是否漏提）"; fi
tick_end g01 "①工作区自盘"
else skip_audit "①工作区自盘"; fi

# ② 铁律55附②：push 前判远端同步 + 外来提交（另一 AI 同仓并行提交时先检出再 push）
if gate_active g02; then
tick_begin g02
REMOTE_URL="https://bqdlz676:$(grep -o 'ghp_[A-Za-z0-9]*' ~/.git-credentials|head -1)@github.com/bqdlz676/legado.git"
REMOTE=$(git ls-remote "$REMOTE_URL" refs/heads/main 2>/dev/null | cut -f1)
LOCAL=$(git rev-parse HEAD)
if [ -z "$REMOTE" ]; then bad "②远端同步" "无法访问远端"
elif [ "$REMOTE" = "$LOCAL" ]; then ok "②远端同步" "${LOCAL:0:7}"
else
  git fetch -q "$REMOTE_URL" main 2>/dev/null
  if git merge-base --is-ancestor "$REMOTE" "$LOCAL" 2>/dev/null; then
    say "②远端同步" "本地领先远端（待 push）"
  elif git merge-base --is-ancestor "$LOCAL" "$REMOTE" 2>/dev/null; then
    bad "②远端同步" "远端有外来提交（另一 AI 已推 ${REMOTE:0:7}），先 pull --rebase 再 push"
  else
    bad "②远端同步" "本地/远端分叉，先合并再 push"
  fi
fi
tick_end g02 "②远端同步"
else skip_audit "②远端同步"; fi

# ③ 铁律54：当日对话流水文件存在且非空
if gate_active g03; then
tick_begin g03
TODAY=$(date +%F)
LOG="docs/落文-对话流水-$TODAY.md"
if [ -s "$LOG" ]; then ok "③当日流水" "$LOG"; else bad "③当日流水" "缺 $LOG（铁律54 违反）"; fi
tick_end g03 "③当日流水"
else skip_audit "③当日流水"; fi

# ④ 铁律51：规矩总纲与契约索引含最新口令（整合版后以"反思文件交接 + 并发上限2"为最新标记）
if gate_active g04; then
tick_begin g04
if grep -q "D8 反思文件交接" docs/落文-规矩总纲.md; then ok "④规矩随口令" "反思交接+并发动态 在册"; else bad "④规矩随口令" "D8 缺失（规矩未随口令更新）"; fi
tick_end g04 "④规矩随口令"
else skip_audit "④规矩随口令"; fi
# ④ 索引版本≥阈值：阈值是"本轮至少升到"，索引可能被并行单多升几版（v2.37 属超额完成），
#    故按语义比较大小而非字符串精确匹配——否则超额升版反被判 FAIL（2026-11-26 实踩）
if gate_active g05; then
tick_begin g05
IDX_VER=$(grep -o '版本：v[0-9.]*' docs/落文-模块契约索引.md | head -1 | sed 's/版本：v//')
VER_OK=0
if [ -n "$IDX_VER" ]; then
  VER_OK=$(python3 -c "
import sys
cur=tuple(int(x) for x in '$IDX_VER'.split('.'))
base=tuple(int(x) for x in '2.36'.split('.'))
print(1 if cur>=base else 0)
")
fi
if [ "$VER_OK" = "1" ]; then ok "④索引版本" "v$IDX_VER≥v2.36"; else bad "④索引版本" "未升版（当前 v$IDX_VER，期望≥v2.36）"; fi
tick_end g05 "④索引版本"
else skip_audit "④索引版本"; fi

# ⑤ 铁律57：派单台账每行只能一个缺陷号（>1 即打包违规）
if gate_active g06; then
tick_begin g06
if [ -f "$LEDGER" ]; then
  # 判据：单行内出现 ≥2 个**不同**缺陷号即打包违规（同一号重复出现（如"B3 ... B3 交付后")不算）
  # 判据收窄（2026-11-28）：只看「标题列」（第 2 单元格）。旧口径扫整行，把状态列里
  #   「旧债 D30/D31」「续号 D37–D48」这类旁述也当成打包，产生 3 条误判；打包违规的
  #   实质是「一条派单同时背两个缺陷」，那只出现在标题列。范围写法 D37–D48 视为一个。
  MULTI=$(python3 - "$LEDGER" <<'PY2'
import re,sys
n=0
for line in open(sys.argv[1],encoding='utf-8'):
    if not line.startswith('|'): continue
    cells=line.split('|')
    if len(cells)<3: continue
    title=re.sub(r'[A-Za-z]\d[0-9A-Za-z]*–[A-Za-z]\d[0-9A-Za-z]*','RANGE',cells[2])
    ids=set(re.findall(r'(?<![A-Za-z0-9])(B|C|D|E|F|N)(\d+R?\d*)(?![0-9])', title))
    if len({a+b for a,b in ids})>=2: n+=1
print(n)
PY2
)
  if [ "$MULTI" -eq 0 ]; then ok "⑤一问题一代理" "台账无打包行"; else bad "⑤一问题一代理" "$MULTI 行含多缺陷号"; fi
else bad "⑤一问题一代理" "缺 $LEDGER"; fi
tick_end g06 "⑤一问题一代理"
else skip_audit "⑤一问题一代理"; fi

# ⑥ 铁律45/55：每个在册缺陷必须有独立验收产物或在飞标记
#    O1：计数改用 queue_stats 单一事实源（旧版抓台账「在飞」行，与 ⑱/㉚ 数值互斥，见 C1）
if gate_active g07; then
tick_begin g07
if [ -f "$LEDGER" ]; then
  OPEN=$(python3 data_scripts/queue_stats.py | grep -oE 'RUNNING=[0-9]+' | cut -d= -f2)
  ok "⑥在飞计数" "RUNNING $OPEN 条（每条须有独立验收代理，禁同一代理验收多条）"
fi
tick_end g07 "⑥在飞计数"
else skip_audit "⑥在飞计数"; fi

# ⑦ 铁律82：禁拿 L0 当验收 —— 报告里不许出现"验收通过"而级别只有 L0
if gate_active g08; then
tick_begin g08
HIT=$(grep -rl "验收通过" docs/ 2>/dev/null | wc -l)
say "⑦级别自报(人工+验收代理)" "docs 含'验收通过'的文件 $HIT 个，交付前须逐个核级别"
tick_end g08 "⑦级别自报(人工+验收代理)"
else skip_audit "⑦级别自报(人工+验收代理)"; fi

# ⑧ 铁律79：图标资产哈希未变（防误改）
if gate_active g09; then
tick_begin g09
if [ -f docs/.icon_freeze.sha256 ]; then
  if sha256sum -c docs/.icon_freeze.sha256 >/dev/null 2>&1; then ok "⑧图标冻结" "哈希一致"; else bad "⑧图标冻结" "图标被改动"; fi
else say "⑧图标冻结" "无冻结哈希文件（首次需生成）"; fi
tick_end g09 "⑧图标冻结"
else skip_audit "⑧图标冻结"; fi

# ⑨ 铁律E9 / F-82（2026-11-24 终版）：并发档位表在册，档位与配比读 docs/并发档位.md（唯一事实源）。
#    档1 5=4写+1查；档2 6=4写+2查；档3 8=5写+3查（硬顶）。load1 ≥1.5 饱和降到档1写槽减半（2写1查，总数3）。
#    台账暂无"写/查"分列，本项先判总数 ≤ 档位总数；写查分判待台账补列（见复盘报告注明）。
if gate_active g10; then
tick_begin g10
if [ -f "$LEDGER" ] && [ -f "$TIER" ]; then
  OPEN=$(python3 data_scripts/queue_stats.py | grep -oE 'RUNNING=[0-9]+' | cut -d= -f2)
  PEND=$(python3 data_scripts/queue_stats.py | grep -oE 'PENDING=[0-9]+' | cut -d= -f2)
  TIER_LINE=$(grep -E '当前档位：' "$TIER" | head -1)
  TIER_HEAD=${TIER_LINE%%；*}
  TIER_N=$(echo "$TIER_HEAD" | grep -oE '档位：[0-9]' | grep -oE '[0-9]')
  TOTAL=$(echo "$TIER_HEAD" | grep -oE '写 [0-9] \+ 查 [0-9]' | awk '{print $2+$5}')
  LOAD1=$(awk '{print $1}' /proc/loadavg 2>/dev/null || echo 0)
  if awk "BEGIN{exit !($LOAD1 >= 1.5)}"; then CAP=3; BAND="饱和(档1减半 2写1查)"; else CAP="$TOTAL"; BAND="档位$TIER_N"; fi
  if [ -z "$TOTAL" ]; then bad "⑨并发上限" "档位文件配比解析失败";
  elif [ "$OPEN" -gt "$CAP" ]; then bad "⑨并发上限" "负载 $LOAD1($BAND) 上限 $CAP，在飞 $OPEN 超限，禁再派单";
  else ok "⑨并发上限" "负载 $LOAD1($BAND) 上限 $CAP，RUNNING $OPEN / PENDING $PEND（分槽建议 写3验2）"; fi
else bad "⑨并发上限" "缺 $LEDGER 或 $TIER"; fi
tick_end g10 "⑨并发上限"
else skip_audit "⑨并发上限"; fi

# ⑯ 台账新鲜度（F-79/F-80）：在飞超硬上限 FAIL；新鲜度 FAIL 按 2026-11-26 追加口径豁免——
#    台账文件本轮在工作区被改过，或 HEAD 提交本身含台账路径，即视为台账已随本轮推进登记，
#    不再用 mtime 差值逼人去改一个没内容可写的台账；在飞超限仍是硬 FAIL，不豁免。
# 输出纪律（M-10 收口）：结论行只保留一处 ok/FAIL 与最终 PASS 判据串；脚本内部 ok 不再回显，
# WARN 单独成行并标注「不影响 GATE 结论」，不与 ok 混排。
if gate_active g11; then
tick_begin g11
LED16=$(python3 data_scripts/check-dispatch-ledger.py 2>&1)
LED16_RC=$?
FRESH_FAIL=$(printf '%s\n' "$LED16" | grep 'HEAD 比台账新' || true)
CAP_FAIL=$(printf '%s\n' "$LED16" | grep '超硬上限' || true)
LEDGER_DIRTY=$(git status --porcelain -- "$LEDGER" | head -1)
LEDGER_IN_HEAD=$(git show --stat --format= HEAD -- "$LEDGER" | head -1)
if [ -n "$CAP_FAIL" ]; then
  bad "⑯台账新鲜度" "$CAP_FAIL"
elif [ -n "$FRESH_FAIL" ] && { [ -n "$LEDGER_DIRTY" ] || [ -n "$LEDGER_IN_HEAD" ]; }; then
  ok "⑯台账新鲜度" "台账本轮在改/HEAD 已含台账提交，新鲜度豁免（$(printf '%s' "$FRESH_FAIL" | sed 's/^FAIL  *//')）"
elif [ "$LED16_RC" -eq 0 ]; then
  ok "⑯台账新鲜度" "$(printf '%s\n' "$LED16" | grep -E 'PASS' | tail -1)"
else
  bad "⑯台账新鲜度" "$(printf '%s\n' "$LED16" | grep 'FAIL' | head -3 | tr '\n' ' ')"
fi
printf '%s\n' "$LED16" | grep 'WARN' | while read -r w; do say "⑯台账新鲜度(提示)" "$w（不影响 GATE 结论）"; done
tick_end g11 "⑯台账新鲜度"
else skip_audit "⑯台账新鲜度"; fi

# ⑰ 并发档位表在册（F-82）：口径冻结必须含三档串，并发档位.md 必须存在且含"当前档位："行；
#    防"只落最低档、后两档被摘要吞掉"（2026-11-24 漏改事故：口令被压缩时未落地部分被当成已完结）。
if gate_active g12; then
tick_begin g12
TIER_OK=1
for T in "5 = 4 写 + 1 查" "6 = 4 写 + 2 查" "8 = 5 写 + 3 查"; do
  grep -qF "$T" "$SPEC" 2>/dev/null || TIER_OK=0
done
if [ -f "$TIER" ] && grep -q '当前档位：' "$TIER"; then TIER_OK2=1; else TIER_OK2=0; fi
if [ "$TIER_OK" -eq 1 ] && [ "$TIER_OK2" -eq 1 ]; then ok "⑰档位表在册" "三档串与档位文件齐全"; else bad "⑰档位表在册" "三档串/档位文件缺失（F-82 未落地）"; fi
tick_end g12 "⑰档位表在册"
else skip_audit "⑰档位表在册"; fi

# ⑱ 队列与满槽（F-84）：队列在册；PENDING 不超时丢单；不空槽空转；有积压不空转。
# 输出纪律（M-10）：结论行只回显最终 PASS 判据串；WARN 单列并标注不影响 GATE 结论。
if gate_active g13; then
tick_begin g13
QUE18=$(python3 data_scripts/check-dispatch-queue.py 2>&1)
if [ $? -eq 0 ]; then ok "⑱队列满槽" "$(echo "$QUE18" | grep -E 'PASS' | tail -1)"; else bad "⑱队列满槽" "$(echo "$QUE18" | grep 'FAIL' | head -3 | tr '\n' ' ')"; fi
echo "$QUE18" | grep 'WARN' | while read -r w; do say "⑱队列满槽(提示)" "$w（不影响 GATE 结论）"; done
tick_end g13 "⑱队列满槽"
else skip_audit "⑱队列满槽"; fi

# ⑲ 锚点卡（F-85 + M-08 编号↔卡反查）：写码回执须带存在的锚点卡；验收报告须逐字对照锚点卡；
#    M-08 扩展：写码报告主对象缺陷号必须能在 docs/锚点/ 按前缀编号反查到卡（否则 FAIL）；
#    次要提及缺卡仅 WARN；孤儿卡仅 WARN（新卡先落卡后写单，不判红）。
#    机械改动 / F-73 退回设计 / 验收-选型（F-73 第二段，候选规格即锚点）豁免。
#    边界同 ⑭/⑮：只校验本次 git status 新增/修改的写码/验收报告，历史留档不追改。
if gate_active g14; then
tick_begin g14
CHANGED_ANCHOR=$(git -c core.quotepath=false status --porcelain docs 2>/dev/null | awk '{
  if ($0 ~ /->/) { sub(/^.*-> /, ""); } else { $1=""; }
  gsub(/^ +/, ""); gsub(/^"/, ""); gsub(/"$/, "");
  if ($0 ~ /(修复|实现|验收)-.*\.md$/) print $0
}')
JUDGE19=()
if [ -z "$CHANGED_ANCHOR" ]; then
  ok "⑲锚点卡" "本次改动无新增/修改的写码/验收报告"
else
  while IFS= read -r p; do
    [ -z "$p" ] && continue
    if is_fixture "$p"; then continue; fi
    if is_legacy_header_only "$p"; then
      SKIP_LEGACY+=("$p")
      echo "SKIP-LEGACY $p（存量件，仅头部留痕）"
    else
      JUDGE19+=("$p")
    fi
  done <<< "$CHANGED_ANCHOR"
  if [ ${#JUDGE19[@]} -eq 0 ]; then
    ok "⑲锚点卡" "${#SKIP_LEGACY[@]} 份存量留痕跳过，无待判报告"
  else
    ANC19=$(python3 data_scripts/check-anchor-card.py --strict "${JUDGE19[@]}" 2>&1)
    if [ $? -eq 0 ]; then ok "⑲锚点卡" "${#JUDGE19[@]} 份报告锚点齐全"; else bad "⑲锚点卡" "$(echo "$ANC19" | grep '→ FAIL' | head -3)"; fi
  fi
fi
# M-08 R3：仓库级孤儿卡扫描（WARN 不判红）；引用来源＝报告 + 派单队列 + 派单台账。
ORPH19=$(python3 data_scripts/check-anchor-card.py --orphan 2>&1)
echo "$ORPH19" | grep '^WARN' | while read -r w; do say "⑲锚点卡(孤儿提示)" "$w（不影响 GATE 结论）"; done
tick_end g14 "⑲锚点卡"
else skip_audit "⑲锚点卡"; fi

# ⑩ 铁律30/88（本地禁编译）：本地构建能力必须=0
if gate_active g15; then
tick_begin g15
BUILD_CAP=0
# ⑩ 判据修正（2026-11-30）：`command -v gradle` 会命中 F-107 的拦截 shim（~/.local/bin/gradle），
#    而 shim 恰恰证明「不能编译」，把它当能力会造成装了闸反而判红的假阳性。
#    故只认「不是 shim 的真身」——真身存在才叫有本地构建能力。
GRADLE_BIN=$(command -v gradle 2>/dev/null || true)
if [ -n "$GRADLE_BIN" ] && ! grep -q 'F-107 本地禁止编译' "$GRADLE_BIN" 2>/dev/null; then BUILD_CAP=1; fi
# ⑩ JDK 目录也是能力：~/tools/jdk17|jdk21 曾被用来试编译（2026-11-29 限流事故），有即算能力
if ls -d "$HOME"/tools/jdk1* "$HOME"/tools/jdk-* 2>/dev/null | grep -q .; then BUILD_CAP=1; fi
if [ -n "$ANDROID_HOME$ANDROID_SDK_ROOT" ]; then BUILD_CAP=1; fi
if ls "$HOME/.gradle/jdks" 2>/dev/null | grep -qv 'CACHEDIR.TAG'; then BUILD_CAP=1; fi
# ⑩ 进程探测用「不会自匹配」的模式：旧写法 pgrep -f 'gradle|kotlinc|assemble' 会把
#    检查命令自身的命令行（含这些词）当成命中，造成每次跑门禁必 FAIL 的假阳性。
#    故只匹配真实构建守护进程的特征串。
# 只匹配 comm=java 的行：任何 shell 包装器的 argv 都可能含下面这些字面量，整行匹配会自匹配
BUILD_PROCS=$(ps -eo comm=,args= 2>/dev/null | awk '$1 ~ /^java/ && /GradleDaemon|KotlinCompileDaemon|org\.gradle\.launcher\.daemon/ {print $0}')
if [ -n "$BUILD_PROCS" ]; then BUILD_CAP=1; fi
if [ "$BUILD_CAP" -eq 0 ]; then ok "⑩本地构建能力" "已封死（无gradle/SDK/JDK21，无构建进程）"; else bad "⑩本地构建能力" "检测到本地构建能力/进程，禁提交禁派单"; fi
tick_end g15 "⑩本地构建能力"
else skip_audit "⑩本地构建能力"; fi

# ⑪ 规格完整性（用户令：不断查完整性；单一实现=spec-check.sh，不重复逻辑）
if gate_active g16; then
pool_reap g16; pool_read g16
SPECRES="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "⑪规格完整性" "$(echo "$SPECRES" | grep -E '共|连续' | tail -3 | tr '\n' ' ')"; else bad "⑪规格完整性" "$(echo "$SPECRES" | grep '✗' | head -1)"; fi
tick_end g16 "规格完整性" "$PG_RC" "$PG_MS"
else skip_audit "⑪规格完整性"; fi

# ㉒ 规格流入巡检（F-88）：切片↔登记册 / 登记册↔清单 / 登记册↔索引 / 登记册↔派单踪迹 四向双向对齐；
#    任一断裂 FAIL。为什么：用户会持续贴新规格，漏登一片则后续写码/验收无锚点可回源；旧 spec-check.sh
#    不反向校验切片↔登记册，切片 21~25 漏登长期未被发现。适用：commit/push/派单前随门禁跑一遍。
if gate_active g17; then
pool_reap g17; pool_read g17
FLOW22="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "㉒规格流入巡检" "$(echo "$FLOW22" | grep 'SPEC-FLOW: PASS')"; else bad "㉒规格流入巡检" "$(echo "$FLOW22" | grep 'FAIL' | head -4)"; fi
tick_end g17 "规格流入巡检" "$PG_RC" "$PG_MS"
else skip_audit "㉒规格流入巡检"; fi

# ⑫ 扩展函数 import 守卫（来源：2026-11-24 CI 连红两次均为 Compose 扩展函数漏 import：
#    CardBase.animateFloat / TopicCard.clip。语法合法、IDE 无感，只有 CI 才报，故做机械门禁。
#    为什么单独成项：编译类问题在沙箱无法本地复现，只能靠静态检查兜住。
if gate_active g18; then
pool_reap g18; pool_read g18
EXT="$PG_OUT"
EXT_RC="$PG_RC"
if [ "$EXT_RC" -eq 0 ]; then ok "⑫扩展import" "齐全"; else bad "⑫扩展import" "$(echo "$EXT" | grep -F -- '->' | wc -l | tr -d ' ') 处缺失"; fi
tick_end g18 "扩展import" "$PG_RC" "$PG_MS"
else skip_audit "⑫扩展import"; fi

# ⑬ 测试/主源编译陷阱静态守卫（来源：2026-11-24 CI 连红 9 次，一批错误可机械检出：
#    R1 反引号名非法字符 / R2 静态调实例方法 = ERROR 计入失败；R3 尾随 lambda 绑错形参 /
#    R4 可空 map 键 / R5 泛型无法推断 = WARN 仅提示。脚本退出码只由 ERROR 决定。）
if gate_active g19; then
pool_reap g19; pool_read g19
TSTSRC="$PG_OUT"
TSTSRC_RC="$PG_RC"
if [ "$TSTSRC_RC" -eq 0 ]; then ok "⑬测试源码陷阱" "$(echo "$TSTSRC" | grep -F 'ERROR=')"; else bad "⑬测试源码陷阱" "$(echo "$TSTSRC" | grep -E 'R1|R2' | head -3)"; fi
tick_end g19 "测试源码陷阱" "$PG_RC" "$PG_MS"
else skip_audit "⑬测试源码陷阱"; fi

# 61 Compose 手写陷阱（2026-11-27 编译面三连红复盘）：A scope 成员扩展顶层 import /
# B 非 Composable 事件 lambda 内调 Composable / C 动画工厂裸类型参。三类均 kotlinc ERROR，
# 文本层合法、既有语法 lint 看不见，沙箱无编译链，故在 push 前静态拦；扫描域含 screenshot 模块。
if gate_active g61; then
pool_reap g61; pool_read g61
CP61="$PG_OUT"
CP61_RC="$PG_RC"
if [ "$CP61_RC" -eq 0 ]; then ok "61Compose陷阱" "$(echo "$CP61" | grep 'COMPOSE-PITFALLS: PASS')"; else bad "61Compose陷阱" "$(echo "$CP61" | grep -E '\[A\]|\[B\]|\[C\]' | head -3 | tr '\n' ' ')"; fi
tick_end g61 "Compose陷阱" "$PG_RC" "$PG_MS"
else skip_audit "61Compose陷阱"; fi

# 62 锚点行号漂移守卫（2026-11-27 本轮 5 份验收返工同根因）：报告 文件:行 锚点指向死文件/越界行
#    判 FAIL，落点空白/纯花括号/注释分隔线仅 WARN；白名单豁免须带理由与登记单，缺理由 BADALLOW。
#    全量 docs 存量漂移走 audit 补偿，不挡 push；本轮新报告回源由 ⑭/㊽ 证据闸兜住。
if gate_active g62; then
pool_reap g62; pool_read g62
LA62="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "62锚点行号" "$(echo "$LA62" | grep 'LINE-ANCHORS: PASS')"; else bad "62锚点行号" "$(echo "$LA62" | grep -E 'DEADFILE|OUTOFRANGE|BADALLOW' | head -3 | tr '\n' ' ')"; fi
echo "$LA62" | grep 'SUSPECT' | while read -r w; do say "62锚点行号(提示)" "$w（不影响 GATE 结论）"; done
tick_end g62 "锚点行号" "$PG_RC" "$PG_MS"
else skip_audit "62锚点行号"; fi

# 63 符号存在性与重载配平（2026-11-27 CI 红根因 87c7e0d：matchesB3Query 一参扩展被四参调用）。
#    NODEF：自有 import 符号仓内反查不到 fun/构造定义；ARITY：可核对重载无一容纳实参个数；
#    PACKAGE：名字仓内有但包不对（import 指向别包同名声明 / 通配符包不存在）→ kotlinc Unresolved reference。
#    生成符号/外部库/标准库/接收者类型未知者按计数跳过，不硬判；与 ⑫/⑬/㉜/61 同属编译硬判据。
if gate_active g63; then
pool_reap g63; pool_read g63
SE63="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "63符号存在配平" "$(echo "$SE63" | grep 'SYMBOL-EXISTENCE: PASS')"; else bad "63符号存在配平" "$(echo "$SE63" | grep -E 'NODEF|ARITY|PACKAGE' | head -3 | tr '\n' ' ')"; fi
tick_end g63 "符号存在配平" "$PG_RC" "$PG_MS"
else skip_audit "63符号存在配平"; fi

# 64 单测判据真值（2026-11-27 CI 三红根因：反射取成员抛 KotlinReflectionNotSupportedError /
#    整份源文件 contains 把 KDoc 自证成红 / assertTrue(true) 空断言）。只判相对 origin/main 的改动面，
#    全仓历史债务走台账，不拿存量当门禁。
if gate_active g64; then
pool_reap g64; pool_read g64
ATT64="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "64单测判据真值" "$(echo "$ATT64" | grep 'TEST-ASSERT-TRUTH: PASS')"; else bad "64单测判据真值" "$(echo "$ATT64" | grep '^FAIL' | head -3 | tr '\n' ' ')"; fi
tick_end g64 "单测判据真值" "$PG_RC" "$PG_MS"
else skip_audit "64单测判据真值"; fi

# 65 消费方反查（2026-11-27 复盘-B6-04：DiscoverRegion 枚举删前未 grep 消费方；
#    InkReadController 跨包 import 是真红）。删除面：enum entry / sealed 子类 / 伴生常量
#    删掉后全仓 token 边界反查残留（import、when 分支、类型引用、字符串 handler 映射）；
#    新增面 when 缺 else 只 WARN 点名不硬红；改名面旧名残留即红。全仓存量走 audit 不挡 push。
if gate_active g65; then
pool_reap g65; pool_read g65
MC65="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "65消费方反查" "$(echo "$MC65" | grep 'MEMBER-CONSUMERS: PASS')"; else bad "65消费方反查" "$(echo "$MC65" | grep -E 'FAIL|MEMBER-CONSUMERS' | head -3 | tr '\n' ' ')"; fi
tick_end g65 "消费方反查" "$PG_RC" "$PG_MS"
else skip_audit "65消费方反查"; fi

# 66 同签名实现成员缺 override（2026-11-27 CI 红 0c9fd30：InkReadController.kt:141/:149
#    两重写方法缺 override，kotlinc hides member of supertype；g63/g64/g65 当时全绿无人拦）。
#    接口/抽象类成员表（名字+参数个数+类型串归一）→ 实现方同签名声明缺 override 判
#    MEMBER-OVERRIDE；private / 扩展接收者 / 类型串异签名 / 局部函数 / 伴生 / 顶层同名放行。
#    间接实现沿父类型链 BFS 追表；默认只判改动面（--changed），全仓存量走 audit 不挡 push。
if gate_active g66; then
pool_reap g66; pool_read g66
MO66="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "66实现成员override" "$(echo "$MO66" | grep 'MEMBER-OVERRIDE: PASS')"; else bad "66实现成员override" "$(echo "$MO66" | grep -E 'MEMBER-OVERRIDE|FAIL' | head -3 | tr '\n' ' ')"; fi
tick_end g66 "实现成员override" "$PG_RC" "$PG_MS"
else skip_audit "66实现成员override"; fi

# 67 语料断言诚实性（2026-11-27 CI 红 run 45946032048 / HEAD 259482c2 根因）：单测断言把
#    「语料种子恰好收录/未收录某词」当成代码层固定事实，期望值随 WORD_TSV/CHAR_TSV 漂移；
#    g64 只管空断言/整文件 contains/反射，管不到期望值来自语料数据。四类：LITERAL-ENTRY
#    断言字面量命中种子条目 / LITERAL-TSV 制表符语料行形态 / API-EXPECTED 语料 API 返回值
#    当 expected / CORPUS-WORDING 必须命中未收录字样且同文件引语料常量。※非汉字、输入回显、
#    输出自洽对比、结构完整性、纯不变量五类放行。默认只判改动面，全仓存量走 audit 清单；
#    空集 rc=2 按 EMPTY 记提示不记失败（同 pre-push-check 三态口径，空集≠核验通过）。
if gate_active g67; then
pool_reap g67; pool_read g67
CH67="$PG_OUT"
RC67="$PG_RC"
if [ "$RC67" -eq 0 ]; then ok "67语料断言诚实性" "$(echo "$CH67" | grep 'TEST-CORPUS-HONESTY: PASS')"
elif [ "$RC67" -eq 2 ]; then say "67语料断言诚实性" "EMPTY：本轮改动面无待检测试文件（空集不判 PASS，不记失败）"
else bad "67语料断言诚实性" "$(echo "$CH67" | grep -E 'FAIL|LITERAL|API-EXPECTED|CORPUS-WORDING' | head -3 | tr '\n' ' ')"; fi
tick_end g67 "语料断言诚实性" "$PG_RC" "$PG_MS"
else skip_audit "67语料断言诚实性"; fi

# 68 孤儿公开入口（2026-11-28 §14 事故七：星空天象层 enterSky/setSkyBlend/draw(store) 编译与单测全绿、
#    CI 三绿，但全仓零生产调用方，scene.sky 恒 null、渲染器首行 return，8920 颗星一颗不显示）。
#    为什么立这条：编译/单测/CI 只证明"代码能跑"，证明不了"有人调它"；这种死链路只有静态引用计数能抓，
#    沙箱无编译链、真机后置，故 push 前用文本引用计数拦。
#    边界：只扫指定根（globe/astro/、host/Sky*、render/Field*），不扫全仓 UI——反射/序列化/Compose
#    预览入口不在这些根内，避免被误判红；val/var 默认不查（噪声大）；本闸只证"存在外部引用"，
#    不证"调用链路可达"，可达性仍归验收单（真机/CI）；白名单键 相对路径::符号名，必须写理由
#    （谁在用/为什么静态扫不到），自报无条目仍判 FAIL。
if gate_active g68; then
pool_reap g68; pool_read g68
OE68="$PG_OUT"
RC68="$PG_RC"
if [ "$RC68" -eq 0 ]; then ok "68孤儿公开入口" "$(echo "$OE68" | grep 'ORPHAN-ENTRIES: PASS')"; else bad "68孤儿公开入口" "$(echo "$OE68" | grep -E 'FAIL|ORPHAN-ENTRIES' | head -3 | tr '\n' ' ')"; fi
tick_end g68 "孤儿公开入口" "$PG_RC" "$PG_MS"
else skip_audit "68孤儿公开入口"; fi

# 69 CI三同时（2026-11-28 G-02 补齐）：conclusion=success 只说明 workflow 没崩，说明不了
# 「BUILD SUCCESSFUL / e: 零条 / tests failed 零条」三件事同时成立；一次被跳过或被取消的测试
# 任务仍可给 success，L2 验收会拿错证据。故对 HEAD 所在 CI 机械判三同时。
# 边界：只读 Actions 结论与日志关键字，不重跑不编译；网络/凭据不可用判 UNVERIFIED（退出码 3，
# 不是通过）；cancelled 一律不算绿；判不到「测试被 skip 但没打印失败」，那仍需人看 job 步骤表。
if gate_active g69; then
tick_begin g69
CG69=$(python3 data_scripts/check-ci-green.py --commit "$(git rev-parse HEAD)" 2>&1)
RC69=$?
if [ "$RC69" -eq 0 ]; then ok "69CI三同时" "$(echo "$CG69" | grep 'CI-TRIPLE: PASS' | head -1)"; elif [ "$RC69" -eq 3 ]; then skip_audit "69CI三同时(UNVERIFIED)"; else bad "69CI三同时" "$(echo "$CG69" | grep -E 'CI-TRIPLE|FAIL' | head -3 | tr '\n' ' ')"; fi
tick_end g69 "69CI三同时"
else skip_audit "69CI三同时"; fi

# 70 空转盘点（2026-11-28 G-01/F-72 补齐）：㉗ 只扫当前会话首轮零工具调用、⑭ 只查回执
#    证据条数；本闸补三类机判——连续零工具调用段、报告声称产物路径 ls 不到、承诺/拒答句
#    同句无缺陷号或台账条目。边界：只判本轮改动与未推送报告；轨迹目录不可用 rc=3 不判通过。
if gate_active g70; then
pool_reap g70; pool_read g70
IS70="$PG_OUT"
RC70="$PG_RC"
if [ "$RC70" -eq 0 ]; then ok "70空转盘点" "$(echo "$IS70" | grep 'IDLE-SCAN: PASS')"; elif [ "$RC70" -eq 3 ]; then skip_audit "70空转盘点(UNVERIFIED)"; else bad "70空转盘点" "$(echo "$IS70" | grep -E 'IDLE-SCAN|①|②|③' | head -4 | tr '\n' ' ')"; fi
tick_end g70 "空转盘点" "$PG_RC" "$PG_MS"
else skip_audit "70空转盘点"; fi

# 71 CI红窗停发（2026-11-28 G-07/E5 补齐）：CI 红窗内新增 RUNNING 派单判 FAIL；网络/凭据
#    不可用 rc=3 记 UNVERIFIED 不算通过。边界：只点红窗内新增在飞单，单型合法性归调度层人核。
if gate_active g71; then
tick_begin g71
CD71=$(python3 data_scripts/check-ci-gate-dispatch.py 2>&1)
RC71=$?
if [ "$RC71" -eq 0 ]; then ok "71CI红窗停发" "$(echo "$CD71" | grep 'CI-DISPATCH: PASS')"; elif [ "$RC71" -eq 3 ]; then skip_audit "71CI红窗停发(UNVERIFIED)"; else bad "71CI红窗停发" "$(echo "$CD71" | grep -E 'CI-DISPATCH|红窗' | head -4 | tr '\n' ' ')"; fi
tick_end g71 "71CI红窗停发"
else skip_audit "71CI红窗停发"; fi

# 72 计数漂移（2026-11-28 G-10/F-118 补齐）：四处计数抽数对账，权威层算术与派生 F 累计
#    实算不符判红；只读不写，禁止自动改数修平。
if gate_active g72; then
pool_reap g72; pool_read g72
CD72="$PG_OUT"
RC72="$PG_RC"
if [ "$RC72" -eq 0 ]; then ok "72计数漂移" "$(echo "$CD72" | grep 'COUNT-DRIFT: PASS')"; else bad "72计数漂移" "$(echo "$CD72" | grep -E 'COUNT-DRIFT|✗' | head -4 | tr '\n' ' ')"; fi
tick_end g72 "计数漂移" "$PG_RC" "$PG_MS"
else skip_audit "72计数漂移"; fi

# 73 层属错置（2026-11-28 G-11/F-119 补齐）：按总账 §10.1/§10.3 登记清单扫消费方对草案层
#    文件的引用；清单来源是台账条目，本闸不自拍板。
if gate_active g73; then
pool_reap g73; pool_read g73
LM73="$PG_OUT"
RC73="$PG_RC"
if [ "$RC73" -eq 0 ]; then ok "73层属错置" "$(echo "$LM73" | grep 'LAYER-MISREF: PASS')"; elif [ "$RC73" -eq 3 ]; then skip_audit "73层属错置(UNVERIFIED)"; else bad "73层属错置" "$(echo "$LM73" | grep -E 'LAYER-MISREF|✗' | head -4 | tr '\n' ' ')"; fi
tick_end g73 "层属错置" "$PG_RC" "$PG_MS"
else skip_audit "73层属错置"; fi

# 74 锚点规范化（2026-11-28 G-12/M-32 补齐）：判裸 :NN 行号与裸基名 文件:行 未全路径化；
#    回源有效性（死文件/越界/落点空白）归 g62，本闸只判书写形态，不重复判定。
if gate_active g74; then
pool_reap g74; pool_read g74
AN74="$PG_OUT"
RC74="$PG_RC"
if [ "$RC74" -eq 0 ]; then ok "74锚点规范化" "$(echo "$AN74" | grep 'ANCHOR-NORM: PASS')"; elif [ "$RC74" -eq 3 ]; then skip_audit "74锚点规范化(UNVERIFIED)"; else bad "74锚点规范化" "$(echo "$AN74" | grep -E 'ANCHOR-NORM|✗' | head -4 | tr '\n' ' ')"; fi
tick_end g74 "锚点规范化" "$PG_RC" "$PG_MS"
else skip_audit "74锚点规范化"; fi

# 75 提交域纯度（2026-11-28 G-13 补齐）：所有代理共用同一个 .git/index，一条提交会把别单
#    已暂存内容一起带走（d42514c 即一例）。本闸只判「提交信息声明的域」与「实际改动集合」
#    是否一致；历史基线 see data_scripts/commit-scope-baseline.json，基线前不追改。
if gate_active g75; then
pool_reap g75; pool_read g75
CS75="$PG_OUT"
RC75="$PG_RC"
if [ "$RC75" -eq 0 ]; then ok "75提交域纯度" "$(echo "$CS75" | grep 'COMMIT-SCOPE: PASS')"; elif [ "$RC75" -eq 3 ]; then skip_audit "75提交域纯度(UNVERIFIED)"; else bad "75提交域纯度" "$(echo "$CS75" | grep -E 'COMMIT-SCOPE|✗' | head -4 | tr '\n' ' ')"; fi
tick_end g75 "提交域纯度" "$PG_RC" "$PG_MS"
else skip_audit "75提交域纯度"; fi

# 76 成员级孤儿（2026-11-28 自建，g68 补充口径）：g68 只收顶层 fun/class/object，抓不到类里的
#    公开成员函数，于是 Q-497 的 evaluatePyramidDemand、Q-498 的 codeOfStar 全仓零生产调用而
#    g68 报孤儿 0——单测绿、CI 绿、功能不生效。本闸扫 astro/ 与 host/Sky*.kt 的缩进成员 fun，
#    生产引用数 0 判红；当前 28 条存量在 docs/台账-死链清单.md 登记、待 Q-503 接线，故本闸
#    先按 audit 起步（compensation=full_gate_round），Q-503 落库后升 blocking。
if gate_active g76; then
pool_reap g76; pool_read g76
OM76="$PG_OUT"
RC76="$PG_RC"
if [ "$RC76" -eq 0 ]; then ok "76成员级孤儿" "$(echo "$OM76" | grep 'ORPHAN-MEMBERS: PASS')"; elif [ "$RC76" -eq 3 ]; then skip_audit "76成员级孤儿(UNVERIFIED)"; else bad "76成员级孤儿" "$(echo "$OM76" | grep -E 'ORPHAN-MEMBERS|✗' | head -4 | tr '\n' ' ')"; fi
tick_end g76 "成员级孤儿" "$PG_RC" "$PG_MS"
else skip_audit "76成员级孤儿"; fi

# 77 文件域互斥（2026-11-28 从 W/V 卡表抽出的「文件域独占」能力，挂台账 `文件域` 列）：
#    共享 index 五次污染复盘（d42514c/15f9917/ef687fb/a11b9de/62bf516）——两条在飞单声明域
#    相同或父子目录重叠即判红；audit 起步，存量白名单 verdict-gate-allow.txt 按内容哈希身份豁免。
if gate_active g77; then
pool_reap g77; pool_read g77
FD77="$PG_OUT"
RC77="$PG_RC"
if [ "$RC77" -eq 0 ]; then ok "77文件域互斥" "$(echo "$FD77" | grep 'FILE-DOMAIN-CONFLICT: PASS')"; elif [ "$RC77" -eq 3 ]; then skip_audit "77文件域互斥(UNVERIFIED)"; else bad "77文件域互斥" "$(echo "$FD77" | grep -E 'FILE-DOMAIN-CONFLICT|✗' | head -4 | tr '\n' ' ')"; fi
tick_end g77 "文件域互斥" "$PG_RC" "$PG_MS"
else skip_audit "77文件域互斥"; fi

# 78 判据证据对齐（2026-11-28 从 W/V 卡表抽出的「配对验收·过必带证据」能力，挂台账
#    `独立验收代理`/`验收产物` 列）：已验收行分人、产物存在、判据↔证据一一对齐、锚点不越界；
#    audit 起步，存量白名单 verdict-gate-allow.txt 按内容哈希身份豁免。
if gate_active g78; then
pool_reap g78; pool_read g78
VE78="$PG_OUT"
RC78="$PG_RC"
if [ "$RC78" -eq 0 ]; then ok "78判据证据对齐" "$(echo "$VE78" | grep 'VERDICT-EVIDENCE: PASS')"; elif [ "$RC78" -eq 3 ]; then skip_audit "78判据证据对齐(UNVERIFIED)"; else bad "78判据证据对齐" "$(echo "$VE78" | grep -E 'VERDICT-EVIDENCE|✗' | head -4 | tr '\n' ' ')"; fi
tick_end g78 "判据证据对齐" "$PG_RC" "$PG_MS"
else skip_audit "78判据证据对齐"; fi

# ⑭ 回执证据守卫（2026-11-24 事故复盘）：子代理零工具调用、四句空话当回执，旧结构检查拦不住；
#    由 check-evidence.py 机械判 E1 命令证据 / E2 文件:行 定位 / E3 实测结论标记，三条同时成立才 PASS。
#    边界：历史报告必然有缺证据的（体检留档 39 PASS / 68 FAIL），故门禁只校验**本次改动**
#    新增/修改的修复/验收报告；不拿全量历史文档当门禁，否则一上来就红。
# core.quotepath=false：中文文件名默认被 git 转成八进制转义，不放开就匹配不到「修复-/验收-」前缀
if gate_active g20; then
tick_begin g20
CHANGED_RPTS=$(git -c core.quotepath=false status --porcelain docs 2>/dev/null | awk '{
  if ($0 ~ /->/) { sub(/^.*-> /, ""); } else { $1=""; }
  gsub(/^ +/, ""); gsub(/^"/, ""); gsub(/"$/, "");
  if ($0 ~ /(修复|验收)-.*\.md$/) print $0
}')
JUDGE14=()
if [ -z "$CHANGED_RPTS" ]; then
  ok "⑭回执证据" "本次改动无新增/修改报告"
else
  while IFS= read -r p; do
    [ -z "$p" ] && continue
    if is_fixture "$p"; then continue; fi
    if is_legacy_header_only "$p"; then
      SKIP_LEGACY+=("$p")
      echo "SKIP-LEGACY $p（存量件，仅头部留痕）"
    else
      JUDGE14+=("$p")
    fi
  done <<< "$CHANGED_RPTS"
  if [ ${#JUDGE14[@]} -eq 0 ]; then
    ok "⑭回执证据" "${#SKIP_LEGACY[@]} 份存量留痕跳过，无待判报告"
  else
    EV14=$(python3 data_scripts/check-evidence.py --strict "${JUDGE14[@]}" 2>&1)
    if [ $? -eq 0 ]; then ok "⑭回执证据" "${#JUDGE14[@]} 份报告回证齐全"; else bad "⑭回执证据" "$(echo "$EV14" | grep '→ FAIL' | head -3)"; fi
  fi
fi
tick_end g20 "⑭回执证据"
else skip_audit "⑭回执证据"; fi

# ⑮ 三段流水线锚点守卫（F-78）：无规格功能必须走 设计规格→独立选型→（全部判低双换回炉）→写码；
#    实现/交付类报告首行须含三锚点 `规格：`/`选型：`/`验收：`，缺一即 FAIL；
#    选型文档须有明确"选中第 N 份 + 判低份数与理由"，无选型结论的 FAIL；
#    选型文档"全部判低"时须能查到下一轮 v2 规格候选与 v2 选型报告，否则 FAIL。
#    例外：报告显式写明"无规格→已按 F-73 退回设计"可免 `规格：` 锚点；既无锚点又无退回声明的 FAIL 并提示退回第①段。
#    边界：只校验本次 git status 新增/修改的目标报告；历史留档不追改（同 ⑭ 口径，否则一上来就红）。
if gate_active g21; then
tick_begin g21
CHANGED_TRIPLE=$(git -c core.quotepath=false status --porcelain docs 2>/dev/null | awk '{
  if ($0 ~ /->/) { sub(/^.*-> /, ""); } else { $1=""; }
  gsub(/^ +/, ""); gsub(/^"/, ""); gsub(/"$/, "");
  if ($0 ~ /(实现|交付)-.*\.md$/ || $0 ~ /卡片-.*\.md$/ || $0 ~ /图标单卡\/.*\.md$/) print $0
}')
JUDGE15=()
if [ -z "$CHANGED_TRIPLE" ]; then
  ok "⑮三段锚点" "本次改动无新增/修改的实现/交付报告"
else
  while IFS= read -r p; do
    [ -z "$p" ] && continue
    if is_fixture "$p"; then continue; fi
    if is_legacy_header_only "$p"; then
      SKIP_LEGACY+=("$p")
      echo "SKIP-LEGACY $p（存量件，仅头部留痕）"
    else
      JUDGE15+=("$p")
    fi
  done <<< "$CHANGED_TRIPLE"
  if [ ${#JUDGE15[@]} -eq 0 ]; then
    ok "⑮三段锚点" "${#SKIP_LEGACY[@]} 份存量留痕跳过，无待判报告"
  else
    TRI15=$(python3 data_scripts/check-triple-anchor.py "${JUDGE15[@]}" 2>&1)
    if [ $? -eq 0 ]; then ok "⑮三段锚点" "${#JUDGE15[@]} 份报告三锚点齐全"; else bad "⑮三段锚点" "$(echo "$TRI15" | grep '→ FAIL' | head -3)"; fi
  fi
fi
tick_end g21 "⑮三段锚点"
else skip_audit "⑮三段锚点"; fi

# ⑳ 缝合怪清理（F-86）：扫双轨/兼容层/超大文件/废弃调用/wip 半成品分支；
#    命中须在 docs/台账-缝合怪.md 在册，未在册判 FAIL；留档豁免必须能回查到台账条目，防自报豁免。
if gate_active g22; then
pool_reap g22; pool_read g22
FRANK="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "⑳缝合怪" "$(echo "$FRANK" | grep -E 'FRANKENSTEIN: PASS')"; else bad "⑳缝合怪" "$(echo "$FRANK" | grep 'FRANKENSTEIN: FAIL')"; fi
tick_end g22 "缝合怪" "$PG_RC" "$PG_MS"
else skip_audit "⑳缝合怪"; fi

# ㉖ 接手链守卫（F-91）：钥匙可解析 / 快照新鲜度 / 棒次六段齐全 / 接力棒只增不改 / 当日流水非空；
#    接手链＝总账(入口+接力棒)+门禁(本项)+溯源(快照与棒次行)；跨轮次长跑项目每棒收口必刷快照与棒次行。
if gate_active g23; then
tick_begin g23
HAND26=$(python3 data_scripts/check-handover.py 2>&1)
if [ $? -eq 0 ]; then ok "㉖接手链" "$(echo "$HAND26" | grep 'HANDOVER: PASS')"; else bad "㉖接手链" "$(echo "$HAND26" | grep 'FAIL' | head -4)"; fi
tick_end g23 "㉖接手链"
else skip_audit "㉖接手链"; fi

# ㉓ 规则总账（F-89/F-90）：总账结构 / F 编号覆盖 / 冲突裁决与替代指向 / 否决串裸奔扫描；
#    为什么：规则靠记忆维持必然漏，总账是唯一事实源，门禁机械判账在册、冲突已裁、旧口径不裸奔。
if gate_active g24; then
pool_reap g24; pool_read g24
LED23="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "㉓规则总账" "$(echo "$LED23" | grep 'RULE-LEDGER: PASS')"; else bad "㉓规则总账" "$(echo "$LED23" | grep -E '·|FAIL' | head -5)"; fi
tick_end g24 "规则总账" "$PG_RC" "$PG_MS"
else skip_audit "㉓规则总账"; fi

# ㉔ 三件缺项台账（F-89 §3）：缺项在册且无超期；补齐前限权，逾期升级阻断。
if gate_active g25; then
pool_reap g25; pool_read g25
GAP24="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "㉔缺项台账" "$(echo "$GAP24" | grep 'RULE-LEDGER: PASS')"; else bad "㉔缺项台账" "$(echo "$GAP24" | grep -E '·|FAIL' | head -5)"; fi
tick_end g25 "缺项台账" "$PG_RC" "$PG_MS"
else skip_audit "㉔缺项台账"; fi

# ㉑ 组合验收金字塔（F-92）：矩阵强制入册 / 关键对 100% 覆盖 / 缺陷落层归因 / 禁跳级；
#    本项只许 FAIL 不许 WARN；待验/未落地是在册明确状态，必须带验收代理与锚点。
if gate_active g26; then
tick_begin g26
COMBO21=$(python3 data_scripts/check-combo-coverage.py 2>&1)
if [ $? -eq 0 ]; then ok "㉑组合验收覆盖" "$(echo "$COMBO21" | grep 'COMBO-COV: PASS')"; else bad "㉑组合验收覆盖" "$(echo "$COMBO21" | grep '·' | head -5)"; fi
tick_end g26 "㉑组合验收覆盖"
else skip_audit "㉑组合验收覆盖"; fi

# ㉗ 子代理存活/锚点回执/跑题守卫（F-93~F-97）：
#    实证 2026-11-25：两个子代理首轮零工具调用、产出与本单无关的通用文案（小红书/寒暄），
#    而派单原文确实已到达（轨迹首行可查）——事故在"首轮没有强制机械动作"，所以守卫必须机械：
#    近一轮动过的代理里，凡零工具调用且未登记 docs/台账-子代理存活.md 者判 FAIL。
if gate_active g27; then
pool_reap g27; pool_read g27
LIVE27="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "㉗子代理存活" "$(echo "$LIVE27" | grep 'AGENT-LIVENESS: PASS')"; else bad "㉗子代理存活" "$(echo "$LIVE27" | grep -E 'FAIL' | head -4 | tr '\n' ' ')"; fi
tick_end g27 "子代理存活" "$PG_RC" "$PG_MS"
else skip_audit "㉗子代理存活"; fi

# ㉘ 测试函数名合法性（F-100）：Kotlin 反引号函数名含 `. : [ ] / ; < >` 会让
#    `compileAppDebugUnitTestKotlin` 直接 FAIL（run 45453607335 冒号 / 45465010171 点号），
#    而这属于"代码看着没问题却红"，只能在 CI 花 15 分钟证实——所以在本地先机械拦住。
if gate_active g28; then
pool_reap g28; pool_read g28
TFN28="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "㉘测试函数名合法性" "$(echo "$TFN28" | grep 'TEST-FUN-NAME: PASS')"; else bad "㉘测试函数名合法性" "$(echo "$TFN28" | grep -E '非法字符|FAIL' | head -4 | tr '\n' ' ')"; fi
tick_end g28 "测试函数名" "$PG_RC" "$PG_MS"
else skip_audit "㉘测试函数名合法性"; fi

# ㉙ 停工守卫（F-103）：用户要求"没有我的指令中途不许停工"。用外部事实判定——
#    HEAD 超 IDLE_ALLOW_MINUTES(默认 120) 分钟未动、而队列仍有 PENDING/RUNNING，就是空转。
if gate_active g29; then
tick_begin g29
IDLE29=$(python3 data_scripts/check-no-idle.py 2>&1)
if [ $? -eq 0 ]; then ok "㉙停工守卫" "$(echo "$IDLE29" | grep 'NO-IDLE: PASS')"; else bad "㉙停工守卫" "$(echo "$IDLE29" | grep -E 'FAIL' | head -2 | tr '\n' ' ')"; fi
tick_end g29 "㉙停工守卫"
else skip_audit "㉙停工守卫"; fi

# ㉚ 队首推进（F-104）：㉙ 只能发现"HEAD 不动"，但事故还有另一种形态——HEAD 在动、
#    队列却有 PENDING 而 RUNNING=0（调度层在跑却没派单）。这条专门守那种并行空转。
if gate_active g30; then
tick_begin g30
QR30=$(python3 data_scripts/check-queue-running.py 2>&1)
if [ $? -eq 0 ]; then ok "㉚队首推进" "$(echo "$QR30" | grep 'QUEUE-RUNNING: PASS')"; else bad "㉚队首推进" "$(echo "$QR30" | grep -E 'FAIL' | head -2 | tr '\n' ' ')"; fi
tick_end g30 "㉚队首推进"
else skip_audit "㉚队首推进"; fi

# ㉛ 事故清单完整性（F-105）：事故散落在复盘/CI归因/存活台账里，"发生过什么"只能靠人翻，
#    一旦漏登记下一棒就会重犯。这条强制"凡事故必须进 docs/事故清单.md"。
if gate_active g31; then
tick_begin g31
IR31=$(python3 data_scripts/check-incident-register.py 2>&1)
if [ $? -eq 0 ]; then ok "㉛事故清单完整性" "$(echo "$IR31" | grep 'INCIDENT-REG: PASS')"; else bad "㉛事故清单完整性" "$(echo "$IR31" | grep -E '未登记|FAIL' | head -4 | tr '\n' ' ')"; fi
tick_end g31 "㉛事故清单完整性"
else skip_audit "㉛事故清单完整性"; fi

# ㉜ Float/Double 混算（K-16 机制化）：float * double 会被推成 Double，
#    return 声明 Float 或不带 toFloat() 就编译红。这条把这些行机械抓出来。
if gate_active g32; then
pool_reap g32; pool_read g32
FD32="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "㉜FloatDouble混算" "$(echo "$FD32" | grep 'FLOAT-DOUBLE-MIX: PASS')"; else bad "㉜FloatDouble混算" "$(echo "$FD32" | grep -E 'FAIL|:' | head -3 | tr '\n' ' ')"; fi
tick_end g32 "FloatDouble混算" "$PG_RC" "$PG_MS"
else skip_audit "㉜FloatDouble混算"; fi

# ㉝ 本地禁止编译（F-107，用户原话"本地禁止编译"）：沙箱无 JDK21/SDK，本地跑 gradle
#    只会产出假绿假红并留下 GradleDaemon 常驻；唯一可信编译验证是 CI。
if gate_active g33; then
tick_begin g33
NBL=$(python3 data_scripts/check-no-local-build.py 2>&1)
if [ $? -eq 0 ]; then ok "㉝本地禁止编译" "$(echo "$NBL" | grep 'NO-LOCAL-BUILD: PASS')"; else bad "㉝本地禁止编译" "$(echo "$NBL" | grep -E 'FAIL|Gradle|gradle|build' | head -3 | tr '\n' ' ')"; fi
tick_end g33 "㉝本地禁止编译"
else skip_audit "㉝本地禁止编译"; fi

# ㉞ Gradle 语法（K-19 机制化）：settings.gradle/*.gradle 是 Groovy，行首 # 不是注释，
#    一红连 Task 都进不去（run 45525688582 实证）。这条把这类假注释机械抓出来。
if gate_active g34; then
pool_reap g34; pool_read g34
GS34="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "㉞Gradle语法" "$(echo "$GS34" | grep 'GRADLE-SYNTAX: PASS')"; else bad "㉞Gradle语法" "$(echo "$GS34" | grep -E ':' | head -3 | tr '\n' ' ')"; fi
tick_end g34 "Gradle语法" "$PG_RC" "$PG_MS"
else skip_audit "㉞Gradle语法"; fi

# ㉟ 推送窗口提示（O3/K-20，F-111 降为提示型）：只展示在飞 run 与建议，退出码恒 0，不 bad；
#    节拍攒批由 pre-push.sh 的 15 分钟时间戳守卫，本项不阻断门禁。
if gate_active g35; then
tick_begin g35
PW35=$(python3 data_scripts/check-push-window.py 2>&1)
say "㉟推送窗口" "$(echo "$PW35" | head -1)"
tick_end g35 "㉟推送窗口"
else skip_audit "㉟推送窗口"; fi

# ㊱ 处置锚点防洗白（O4/C7）：锚点=一次处置，之后不许再冒违规；多锚点即掩盖历史。
if gate_active g36; then
tick_begin g36
AI36=$(python3 data_scripts/check-anchor-integrity.py 2>&1)
if [ $? -eq 0 ]; then ok "㊱锚点防洗白" "$(echo "$AI36" | grep -E 'PASS|WARN')"; else bad "㊱锚点防洗白" "$(echo "$AI36" | grep 'FAIL' | head -3 | tr '\n' ' ')"; fi
tick_end g36 "㊱锚点防洗白"
else skip_audit "㊱锚点防洗白"; fi

# ㊲ 验收字样（O6/C4）：含「验收通过」的文件必须带判据锚，禁空口自称通过。
if gate_active g37; then
pool_reap g37; pool_read g37
AC37="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "㊲验收字样" "$(echo "$AC37" | grep 'ACCEPT-CLAIM')"; else bad "㊲验收字样" "$(echo "$AC37" | grep 'FAIL' | head -2 | tr '\n' ' ')"; fi
tick_end g37 "验收字样" "$PG_RC" "$PG_MS"
else skip_audit "㊲验收字样"; fi

# ㉕ 子代理超时熔断/工具预算：不设独立实现块。该职能已并入 ㊳ check-agent-timeout.py
#    （Q-22 结单落 ㊳：>15min WARN / >60min FAIL）。保留㉕号仅作历史归档，避免同一职能双号
#    重复判据；原三处文档引用的㉕号已统一改指 ㊳。
# ㊳ 子代理熔断（Q-22 结单，用户原话「不能超过15分钟」）：RUNNING 行 >15min 提示、>60min 判失败。
#    为什么是时长而非"无产物"：队列只有登记时间，产物有无由 ㉚/⑳ 各自覆盖。
if gate_active g38; then
tick_begin g38
AT38=$(python3 data_scripts/check-agent-timeout.py 2>&1)
if [ $? -eq 0 ]; then ok "㊳子代理熔断" "$(echo "$AT38" | grep -E 'PASS|WARN' | head -2 | tr '\n' ' ')"; else bad "㊳子代理熔断" "$(echo "$AT38" | grep 'FAIL' | head -2 | tr '\n' ' ')"; fi
tick_end g38 "㊳子代理熔断"
else skip_audit "㊳子代理熔断"; fi

# ㊴ 提交认证书尾（F-111，WARN 型）：Verified-by/Wip/Docs-only trailer 仅供事后追溯；
#    缺 trailer 只提示补登，不 FAIL——验收没过的 commit 也要能上云保槽，硬阻断会顶掉保槽铁律。
if gate_active g39; then
tick_begin g39
TR39=$(python3 data_scripts/check-commit-trailer.py 2>&1)
say "㊴认证书尾" "$(echo "$TR39" | grep -E 'PASS|WARN' | head -1)"
tick_end g39 "㊴认证书尾"
else skip_audit "㊴认证书尾"; fi

# ㊵ 提交路径分离（F-112）：结单/台账/文档 commit 与代码 commit 必须逐路径分开；
#    同一 commit 同时含 docs/ 与 app/src/ 即 FAIL（事故 E-05：`git add -A` 把在飞代码扫进
#    结单 commit，commit 与单号无法回源）。扫最近 5 条 commit，纯标准库 git diff-tree 判据。
if gate_active g40; then
tick_begin g40
SPLIT40=$(python3 data_scripts/check-commit-split.py 2>&1)
if [ $? -eq 0 ]; then ok "㊵提交路径分离" "$(echo "$SPLIT40" | grep 'COMMIT-SPLIT: PASS')"; else bad "㊵提交路径分离" "$(echo "$SPLIT40" | grep -E 'FAIL|混合' | head -3 | tr '\n' ' ')"; fi
tick_end g40 "㊵提交路径分离"
else skip_audit "㊵提交路径分离"; fi

# ㊶ 队列↔台账结构与状态一致（M-01/M-02/M-04，Q-68）：主表列数与表头一致 / 状态白名单 /
#    RUNNING 四要素（agent id、起始时间、文件域、判据锚）/ 队列与台账同 Q-xx 状态不矛盾。
#    为什么：行结构漂移会让按列解析失真；僵尸 RUNNING 曾靠人工提交擦过；双事实源两处手写必漂。
if gate_active g41; then
tick_begin g41
QL41=$(python3 data_scripts/check-queue-ledger.py 2>&1)
if [ $? -eq 0 ]; then ok "㊶队列台账一致" "$(echo "$QL41" | grep 'QUEUE-LEDGER: PASS')"; else bad "㊶队列台账一致" "$(echo "$QL41" | grep 'FAIL' | head -4 | tr '\n' ' ')"; fi
tick_end g41 "㊶队列台账一致"
else skip_audit "㊶队列台账一致"; fi

# ㊷ 清单状态↔修复报告一致 + 状态词白名单（M-03/M-07，Q-68）：有修复/验收报告仍标 🔴 脱钩 FAIL；
#    状态词不在五态白名单 FAIL。为什么：报告落盘没人回写清单，103 个 🔴 无法机械区分僵尸。
if gate_active g42; then
pool_reap g42; pool_read g42
LS42="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "㊷清单状态词" "$(echo "$LS42" | grep 'LEDGER-STATUS: PASS')"; else bad "㊷清单状态词" "$(echo "$LS42" | grep 'FAIL' | head -6 | tr '\n' ' ')"; fi
tick_end g42 "清单状态词" "$PG_RC" "$PG_MS"
else skip_audit "㊷清单状态词"; fi

# ㊸ 验收积压深度（M-09）：统计"已修·待验证 / 已判·待验证"积压行数与最老一条时长，
#    双阈值（>10 条 或 最老 >48h）判红，逼调度层先清验收再发新写码单；
#    待 CI 阻塞单单列不计入积压；阈值理由见 docs/台账-机制缺陷.md M-09 行。
if gate_active g43; then
tick_begin g43
BL43=$(python3 data_scripts/check-backlog-depth.py 2>&1)
if [ $? -eq 0 ]; then ok "㊸验收积压深度" "$(echo "$BL43" | grep 'BACKLOG-DEPTH: PASS')"; else bad "㊸验收积压深度" "$(echo "$BL43" | grep 'FAIL' | head -3 | tr '\n' ' ')"; fi
echo "$BL43" | grep -E '^(INFO|WARN)' | while read -r w; do say "㊸验收积压深度(提示)" "$w（不影响 GATE 结论）"; done
tick_end g43 "㊸验收积压深度"
else skip_audit "㊸验收积压深度"; fi

# ㊹ 调度执行合规（本棒实测失效过的三条约束全部改机检：负样本残留 / 僵尸 RUNNING / 熔断超时）。
#   为什么：写在派单文字里的"熔断 15 分钟""存活校验""样本只许 /tmp"全部靠自觉，实测无一生效。
if gate_active g44; then
pool_reap g44; pool_read g44
DC44="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "㊹调度执行合规" "$(echo "$DC44" | grep 'DISPATCH-COMPLIANCE: PASS')"; else bad "㊹调度执行合规" "$(echo "$DC44" | grep -E 'FAIL' | head -3 | tr '\n' ' ')"; fi
echo "$DC44" | grep 'DISPATCH-C: PASS（INFO' | while read -r w; do say "㊹调度执行合规(提示)" "$w（不影响 GATE 结论）"; done
tick_end g44 "调度执行合规" "$PG_RC" "$PG_MS"
else skip_audit "㊹调度执行合规"; fi

# ㊺ 铁律全量同步（用户 2026-11-26 口令「把铁律所有东西加入进规则与总控必读文件」「两份文件都要有铁律」）。
#   为什么：铁律只在总纲一处时，主控读必读就会缺条；一旦照录到两处，又必然漂移，所以照录+逐条机检成对出现。
if gate_active g45; then
tick_begin g45
IR45=$(python3 data_scripts/sync-ironrules.py --check 2>&1)
if [ $? -eq 0 ]; then ok "㊺铁律全量同步" "$(echo "$IR45" | grep 'IRONRULES: PASS')"; else bad "㊺铁律全量同步" "$(echo "$IR45" | grep -E 'FAIL|  - ' | head -3 | tr '\n' ' ')"; fi
tick_end g45 "㊺铁律全量同步"
else skip_audit "㊺铁律全量同步"; fi

# ㊻ 第一读顺序合规（用户 2026-11-26 口令「把总控必读定为以后第一读」）。
#   为什么：阅读顺序靠人自觉就会漂——本轮以前是"总纲第一读、必读补读"，实证漏调度口径；顺序必须机检锁死。
if gate_active g46; then
tick_begin g46
FR46=$(python3 data_scripts/check-first-read.py 2>&1)
if [ $? -eq 0 ]; then ok "㊻第一读顺序" "$(echo "$FR46" | grep 'FIRST-READ: PASS')"; else bad "㊻第一读顺序" "$(echo "$FR46" | grep -E 'FAIL|  - ' | head -3 | tr '\n' ' ')"; fi
tick_end g46 "㊻第一读顺序"
else skip_audit "㊻第一读顺序"; fi

# ㊼ 豁免身份化（F-122，用户 2026-11-26 质问「怎么会又改名蒙过的情况」第三次复发）。
#   为什么：位置型豁免（按路径子串/文件名前缀跳过）用"放在哪"代替"是什么"，改名即可蒙过；
#   身份（git 跟踪/内容哈希）不可伪造。
if gate_active g47; then
pool_reap g47; pool_read g47
EX47="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "㊼豁免身份化" "$(echo "$EX47" | grep 'EXEMPT-IDENTITY: PASS')"; else bad "㊼豁免身份化" "$(echo "$EX47" | grep -E 'FAIL|  - ' | head -3 | tr '\n' ' ')"; fi
tick_end g47 "豁免身份化" "$PG_RC" "$PG_MS"
else skip_audit "㊼豁免身份化"; fi

# ㊽ 未推送报告也须过回执（F-123，用户 2026-11-26「继续找机制的问题」）。
#   为什么：⑭/第 3 步的"本轮"= git status 工作区，正常流程是「写→commit→push」，
#   于是先提交就永远不进判据（Q-209 报告就是这样混过去的）。判据改为 origin/main..HEAD ∪ 工作区。
if gate_active g48; then
pool_reap g48; pool_read g48
UR48="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "㊽未推送报告回执" "$(echo "$UR48" | grep 'UNPUSHED-REPORTS: PASS')"; else bad "㊽未推送报告回执" "$(echo "$UR48" | grep -E 'FAIL|  - ' | head -3 | tr '\n' ' ')"; fi
tick_end g48 "未推送报告回执" "$PG_RC" "$PG_MS"
else skip_audit "㊽未推送报告回执"; fi

# ㊾ 空集即 PASS（M-43，用户 2026-11-26「继续找机制的问题」第二类假绿）。
#   为什么：`if not files: return 0` 把"没有检查对象"表述成"合规"，删报告/漏传参数即可绿。
#   判据：扫 data_scripts/check-*.py 的空集分支，出现 PASS 字样即红；WARN/INFO 分支入豁免清单。
if gate_active g49; then
pool_reap g49; pool_read g49
VC49="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "㊾空集不判PASS" "$(echo "$VC49" | grep 'VACUOUS-PASS: PASS')"; else bad "㊾空集不判PASS" "$(echo "$VC49" | grep -E 'FAIL|  - ' | head -3 | tr '\n' ' ')"; fi
tick_end g49 "空集不判PASS" "$PG_RC" "$PG_MS"
else skip_audit "㊾空集不判PASS"; fi

# ㊿ 规则文本不许再教人挂起（F-124，用户 2026-11-26「把wait agent删了」）。
#   为什么：文本里留着"用 wait_agent 阻塞"的条款，主控照着做就是空等；文本必须与口令同源。
if gate_active g50; then
pool_reap g50; pool_read g50
NW50="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "㊿无等待条款" "$(echo "$NW50" | grep 'NO-WAIT-RULE: PASS')"; else bad "㊿无等待条款" "$(echo "$NW50" | grep -E 'FAIL|  - ' | head -3 | tr '\n' ' ')"; fi
tick_end g50 "无等待条款" "$PG_RC" "$PG_MS"
else skip_audit "㊿无等待条款"; fi

# 51 自测覆盖（M-48，2026-11-26 穷举审计）：43 个门禁里 27 个没有 --selftest，判据从未被负样本打红。
#   历史欠账走只许缩小的基线；新增门禁必须自带 --selftest，否则本条红。
if gate_active g51; then
pool_reap g51; pool_read g51
SC51="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "51自测覆盖" "$(echo "$SC51" | grep 'SELFTEST-COVERAGE: PASS')"; else bad "51自测覆盖" "$(echo "$SC51" | grep -E 'FAIL|  - ' | head -3 | tr '\n' ' ')"; fi
tick_end g51 "自测覆盖" "$PG_RC" "$PG_MS"
else skip_audit "51自测覆盖"; fi

# 52 视觉基线（存量孤儿门禁，2026-11-26 穷举审计发现：脚本存在但从未被任何编排器调用＝假绿）：
#   为什么：判据写了不跑，等于没写；P0 截图基建未建时按 WARN 级别计入末行，不静默。
if gate_active g52; then
tick_begin g52
VB52=$(python3 data_scripts/check-visual-baseline.py 2>&1); RC52=$?
if [ $RC52 -eq 0 ] && echo "$VB52" | grep -q 'PASS'; then ok "52视觉基线" "$(echo "$VB52" | grep -E 'PASS' | head -1)"; elif [ $RC52 -eq 0 ]; then ok "52视觉基线" "WARN：$(echo "$VB52" | grep 'WARN' | head -1)"; else bad "52视觉基线" "$(echo "$VB52" | grep -E 'FAIL|WARN' | head -2 | tr '\n' ' ')"; fi
tick_end g52 "52视觉基线"
else skip_audit "52视觉基线"; fi

# 53 workflow 契约（同上：check-workflow-contracts.py 存在但未接线，CI 结构改动无人机检）。
if gate_active g53; then
pool_reap g53; pool_read g53
WC53="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "53workflow契约" "$(echo "$WC53" | grep 'CI-CONTRACT: PASS' | head -1)"; else bad "53workflow契约" "$(echo "$WC53" | grep -E 'FAIL|  - ' | head -3 | tr '\n' ' ')"; fi
tick_end g53 "workflow契约" "$PG_RC" "$PG_MS"
else skip_audit "53workflow契约"; fi

# 54 门禁接线（2026-11-26 穷举审计：判据写了不跑＝假绿；52/53 就是孤儿被当场抓出）。
#   为什么：脚本目录里有"为什么需要它"，编排器里没有调用行，人眼审计靠偶然。
#   口径：孤儿进 data_scripts/wiring-baseline.json，基线只许缩小；新增门禁必须当轮接线。
if gate_active g54; then
pool_reap g54; pool_read g54
GW54="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "54门禁接线" "$(echo "$GW54" | grep 'GATE-WIRING: PASS' | head -1)"; else bad "54门禁接线" "$(echo "$GW54" | grep -E 'FAIL|  - ' | head -3 | tr '\n' ' ')"; fi
tick_end g54 "门禁接线" "$PG_RC" "$PG_MS"
else skip_audit "54门禁接线"; fi

echo

# 55 永远找问题（F8，2026-11-26 用户口令「永远找问题解决问题提出问题呢」）。
#   为什么：只汇报"已完成"会把审计停在自己手里；报告里没有"新发现问题"节＝本轮零发现，必须红。
if gate_active g55; then
pool_reap g55; pool_read g55
PF55="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "55永远找问题" "$(echo "$PF55" | grep 'PROBLEM-FINDING: PASS' | head -1)"; else bad "55永远找问题" "$(echo "$PF55" | grep -E 'FAIL|  - ' | head -3 | tr '\n' ' ')"; fi
tick_end g55 "永远找问题" "$PG_RC" "$PG_MS"
else skip_audit "55永远找问题"; fi

# 56 锁口径反向扫描（Q-221 新增；撞锁条文此前无任何机检，属 F8 交出的新问题）。
#   为什么：规则文本里"禁删锁"与门禁第1步"僵尸锁可删"冲突，人眼扫才被发现，必须机检。
if gate_active g56; then
pool_reap g56; pool_read g56
LK56="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "56锁口径" "$(echo "$LK56" | grep 'LOCK-RULE: PASS' | head -1)"; else bad "56锁口径" "$(echo "$LK56" | grep -E 'FAIL|  - ' | head -3 | tr '\n' ' ')"; fi
tick_end g56 "锁口径" "$PG_RC" "$PG_MS"
else skip_audit "56锁口径"; fi

# 57 空槽即红（2026-11-26 用户质问「怎么每次都要我说满槽位」：槽空着却等用户喊才派单）。
#   为什么：队列有 PENDING 而 RUNNING 不满 5，就等于让机器闲着；靠自觉必然复发，必须机检。
if gate_active g57; then
tick_begin g57
SF57=$(python3 data_scripts/check-slot-full.py 2>&1)
if [ $? -eq 0 ]; then ok "57空槽即红" "$(echo "$SF57" | grep 'SLOT-FULL: PASS' | head -1)"; else bad "57空槽即红" "$(echo "$SF57" | grep -E 'FAIL|  ' | head -3 | tr '\n' ' ')"; fi
tick_end g57 "57空槽即红"
else skip_audit "57空槽即红"; fi

# 58 人工节保留（M-56 根治：索引生成器 --write 只写 GEN 区间，人工节必须存在且在区间外）。
#   为什么：手写门禁表/风险行被整文件重写静默覆盖＝知识丢失；只改生成器不够，还要机检人工节没被挪进区间。
if gate_active g58; then
pool_reap g58; pool_read g58
MS58="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "58人工节" "$(echo "$MS58" | grep 'MANUAL-SECTION: PASS' | head -1)"; else bad "58人工节" "$(echo "$MS58" | grep -E 'FAIL|  - ' | head -3 | tr '\n' ' ')"; fi
tick_end g58 "人工节" "$PG_RC" "$PG_MS"
else skip_audit "58人工节"; fi

# 59 提交来源回源（M-57/F-126 根治：目录级 add 把未验收在飞产物扫进提交；源码文件须有 docs 报告文件级回源）。
#   为什么：㊵ 只判同 commit 是否混合 docs 与代码，判不到"代码提了但报告/验收未落盘"；目录名提及不算回源。
if gate_active g59; then
pool_reap g59; pool_read g59
PR59="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "59提交来源" "$(echo "$PR59" | grep 'COMMIT-PROVENANCE: PASS' | head -1)"; else bad "59提交来源" "$(echo "$PR59" | grep -E 'FAIL|  - ' | head -3 | tr '\n' ' ')"; fi
tick_end g59 "提交来源" "$PG_RC" "$PG_MS"
else skip_audit "59提交来源"; fi

# 60 主AI空等守卫（2026-11-27 机制门禁，规格 docs/待做-主AI空等门禁.md）：四条判据——
# PENDING 悬挂 30 分钟 / 槽未满且 30 分钟无新派单或提交 / 主控轨迹单次挂起等待 >60s /
# 任一输入空集判红。边界：不重复 ㊹ 在飞轨迹一致性、57 槽满、㉙ HEAD 停滞、㊳ 单飞熔断、㊾ 空集假绿。
if gate_active g60; then
tick_begin g60
IE60=$(python3 data_scripts/check-idle-empty.py 2>&1)
if [ $? -eq 0 ]; then ok "60主AI空等" "$(echo "$IE60" | grep 'IDLE-EMPTY: PASS' | head -1)"; else bad "60主AI空等" "$(echo "$IE60" | grep -E 'FAIL|  - ' | head -3 | tr '\n' ' ')"; fi
tick_end g60 "60主AI空等"
else skip_audit "60主AI空等"; fi

# 79 队列存活（2026-11-30 补齐：沙箱重建后 5 条 RUNNING 死单仍被 ⑨/⑯ 计为在飞，报「在飞 9 超限」假饱和）。
#   为什么：⑨ 并发上限与 ⑯ 台账新鲜度都只数队列里的 RUNNING 行，判不到「这一行的子代理是否还存在」；
#   死单一挂，门禁就把死单当在飞——既不敢派新单，又查不出谁在跑（本次真事故：Q-618/620/621/622/623）。
#   判据只有一条、故意做窄：RUNNING 行必须解析出子代理 id，且该 id 的轨迹目录存在；无 id 与全组 id 已死都判红。
#   audit 理由：.sessions 只在调度沙箱存在，CI 容器里判不了；定位不到 agents_root 一律 SKIP 不判红，避免造噪声；
#   补偿走 dispatch_realtime（调度层派单前实时核对）。
if gate_active g79; then
tick_begin g79
QL79=$(python3 data_scripts/check-queue-liveness.py 2>&1)
if [ $? -eq 0 ]; then ok "79队列存活" "$(echo "$QL79" | grep 'QUEUE-LIVENESS' | head -1)"; else bad "79队列存活" "$(echo "$QL79" | grep -E 'FAIL|QUEUE-LIVENESS: FAIL' | head -3 | tr '\n' ' ')"; fi
tick_end g79 "79队列存活"
else skip_audit "79队列存活"; fi

if gate_active g80; then
pool_reap g80; pool_read g80
IL80="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "80事故台账自洽" "$(echo "$IL80" | grep 'INCIDENT-LEDGER: PASS' | head -1)"; else bad "80事故台账自洽" "$(echo "$IL80" | grep -E '✗|INCIDENT-LEDGER: FAIL' | head -4 | tr '\n' ' ')"; fi
tick_end g80 "事故台账自洽" "$PG_RC" "$PG_MS"
else skip_audit "80事故台账自洽"; fi

if gate_active g81; then
pool_reap g81; pool_read g81
PC81="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "81g64计划覆盖" "$(echo "$PC81" | grep 'G64-PLAN-COVERAGE: PASS' | head -1)"; else bad "81g64计划覆盖" "$(echo "$PC81" | grep -E '✗|G64-PLAN-COVERAGE: FAIL' | head -4 | tr '\n' ' ')"; fi
tick_end g81 "g64计划覆盖" "$PG_RC" "$PG_MS"
else skip_audit "81g64计划覆盖"; fi
if gate_active g82; then
pool_reap g82; pool_read g82
VS82="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "82视觉与运作代码分离" "$(echo "$VS82" | grep 'VISUAL-SEP: PASS' | head -1)"; else bad "82视觉与运作代码分离" "$(echo "$VS82" | grep -E 'FAIL' | head -3 | tr '\n' ' ')"; fi
tick_end g82 "视觉与运作分离" "$PG_RC" "$PG_MS"
else skip_audit "82视觉与运作代码分离"; fi

if gate_active g83; then
pool_reap g83; pool_read g83
VSP83="$PG_OUT"
if [ "$PG_RC" -eq 0 ]; then ok "83视觉设计规格包自检" "$(echo "$VSP83" | grep 'VISUAL-SPEC: PASS' | head -1)"; else bad "83视觉设计规格包自检" "$(echo "$VSP83" | grep -E 'FAIL' | head -3 | tr '\n' ' ')"; fi
tick_end g83 "视觉设计规格包" "$PG_RC" "$PG_MS"
else skip_audit "83视觉设计规格包自检"; fi

# 84 报告守则回执块存在性（2026-11-30 登记；回执层机器化第一条，脚本本体见 docs/实现-回执门禁第一条-2026-11-30.md）。
#   为什么：报告说做完了但正文没有回执痕迹，既有脚本都不拦；本闸只验「块在 + 至少一处可回查痕迹」，
#   痕迹真伪（指纹现行/引用回源/条款）归 check-onboarding.py 细判域。四态：0 PASS / 1 FAIL / 2 EMPTY / 3 ENV。
if gate_active g84; then
pool_reap g84; pool_read g84
RR84="$PG_OUT"
RC84="$PG_RC"
if [ "$RC84" -eq 0 ]; then ok "84报告守则回执" "$(echo "$RR84" | grep 'REPORT-RECEIPT: PASS' | head -1)"
elif [ "$RC84" -eq 2 ]; then say "84报告守则回执" "EMPTY：本轮无新增/改动报告（空集不判 PASS，不记失败）"
elif [ "$RC84" -eq 3 ]; then skip_audit "84报告守则回执(UNVERIFIED)"
else bad "84报告守则回执" "$(echo "$RR84" | grep -E 'FAIL|REPORT-RECEIPT: FAIL' | head -3 | tr '\n' ' ')"; fi
tick_end g84 "报告守则回执" "$PG_RC" "$PG_MS"
else skip_audit "84报告守则回执"; fi

# 85 APK 包体预算（2026-11-30 登记；D24/F-05，160 MiB 硬上限〔2026-12-16 用户口令放宽〕，audit 只报告不阻断；脚本本体 data_scripts/check-apk-budget.py）。
#   为什么：P-04 要求超出必须列明细；本闸把出包 APK 真实字节数纳入全量 gate 报告。四态：0 PASS / 1 FAIL / 2 EMPTY / 3 ENV。
#   口径：产物目录对齐 package.yml 的 find app/build/outputs/apk；无产物时按 EMPTY 空集处置，不记失败；
#   文件缺失/非文件由脚本按 rc=3 ENV 交 skip_audit(UNVERIFIED)，不当 FAIL。
if gate_active g85; then
tick_begin g85
  APKS85=$(find app/build/outputs/apk -name '*.apk' -type f 2>/dev/null)
  if [ -z "$APKS85" ]; then
    say "85APK包体预算" "EMPTY：未检出 APK 产物（app/build/outputs/apk 无 .apk；空集不判 PASS，不记失败）"
  else
    AB85=$(python3 data_scripts/check-apk-budget.py $APKS85 2>&1)
    RC85=$?
    if [ "$RC85" -eq 0 ]; then ok "85APK包体预算" "$(echo "$AB85" | grep 'APK-BUDGET: PASS' | head -1)"
    elif [ "$RC85" -eq 2 ]; then say "85APK包体预算" "EMPTY：未提供 APK 路径（空集不判 PASS）"
    elif [ "$RC85" -eq 3 ]; then skip_audit "85APK包体预算(UNVERIFIED)"
    else bad "85APK包体预算" "$(echo "$AB85" | grep -E 'FAIL|OVER_BUDGET|APK-BUDGET: FAIL' | head -3 | tr '\n' ' ')"; fi
  fi
tick_end g85 "85APK包体预算"
else skip_audit "85APK包体预算"; fi

# 86 在册↔活跃反向差集（Q-864，2026-12-01 接线；脚本本体 data_scripts/check-agent-roster-diff.py）。
#   为什么补这条：㊹ 调度合规 / ㉗ 子代理存活 / 79 队列存活都只做正向——在册 DONE/RUNNING → 轨迹
#   目录存活，零工具调用 → 存活台账留档；缺反向方向：某代理工具调用活跃，却既没进队列 RUNNING、
#   也没进台账在飞，并发计数与在册对账都看不见它。本闸求差集：活跃 s_ 代理 − 在册 id（主控由 glob 排除；无常驻豁免位）。
#   口径：差集内 tools>0 逐个 FAIL 点名；tools=0 空轨迹归 ㉗ 跑题守卫，本闸不点名；无 agents 目录
#   或队列/台账缺失判 SKIP rc=0，不报噪声红。定 audit：活工作区兄弟代理与刚收口未出 30 分钟窗的
#   代理属调度运行态抖动，与 ㊹/79 同口径，不挡代码 push；补偿走 dispatch_realtime 与 full_gate_round。
if gate_active g86; then
pool_reap g86; pool_read g86
RD86="$PG_OUT"
RC86="$PG_RC"
if [ "$RC86" -eq 0 ]; then ok "86在册反向差集" "$(echo "$RD86" | grep -E 'ROSTER-DIFF: PASS|ROSTER-DIFF: SKIP' | head -1)"
else bad "86在册反向差集" "$(echo "$RD86" | grep -E 'FAIL|ROSTER-DIFF: FAIL' | head -4 | tr '\n' ' ')"; fi
tick_end g86 "在册反向差集" "$PG_RC" "$PG_MS"
else skip_audit "86在册反向差集"; fi


# 存量留痕跳过清单进末行摘要：跳过必须可审计，不许静默豁免。
if [ ${#SKIP_LEGACY[@]} -gt 0 ]; then
  echo "SKIP-LEGACY 合计 ${#SKIP_LEGACY[@]} 份（存量件仅头部留痕，⑲/⑭/⑮ 豁免）："
  for p in "${SKIP_LEGACY[@]}"; do echo "  · $p"; done
fi

# ---- 每闸耗时汇总（2026-11-30 全量超时治理）----
# 为什么：兜底回收尚未 reap 的池内 job，再出耗时表；纯闸耗时合计与墙钟并列，
#   墙钟＞合计即说明并行池在生效（重闸重叠执行）。机读表落 /tmp/.gate_timing.tsv 供复盘对账。
pool_wait_all
WALL_END=$(now_ms)
echo
echo "== 门禁耗时汇总（按闸降序；机读表 $TIMING_TSV） =="
python3 - "$TIMING_TSV" "$((WALL_END-WALL_START))" <<'PY'
import sys
rows = []
for line in open(sys.argv[1], encoding='utf-8'):
    g, ms, rc, name = line.rstrip('\n').split('\t')
    rows.append((g, int(ms), rc, name))
rows.sort(key=lambda r: -r[1])
tot = sum(r[1] for r in rows)
print('闸数 %d｜纯闸耗时合计 %.1fs｜墙钟 %.1fs' % (len(rows), tot / 1000, int(sys.argv[2]) / 1000))
for g, ms, rc, name in rows:
    print('  %-5s %7.2fs rc=%-3s %s' % (g, ms / 1000, rc, name))
PY

MODE_NOTE="全量"
[ "$FAST_ONLY" -eq 1 ] && MODE_NOTE="fast 档（轻闸；重闸留待 --full 全量）"
[ "$BLOCKING_ONLY" -eq 1 ] && MODE_NOTE="$MODE_NOTE（blocking-only：audit 项已跳过，分级与补偿见 data_scripts/gate-levels.json）"
if [ "$FAIL" -eq 0 ]; then
  echo "GATE: PASS（$MODE_NOTE；可继续下一步；存量留痕跳过 ${#SKIP_LEGACY[@]} 份）"
  exit 0
fi
echo "GATE: FAIL —— 失败步骤清单（${#FAIL_ITEMS[@]} 项；$MODE_NOTE）："
for item in "${FAIL_ITEMS[@]}"; do echo "  ✗ $item"; done
echo "（逐条补齐后重跑 bash data_scripts/rule-gate.sh；完整输出见 $OUT）"
exit 1
