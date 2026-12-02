#!/usr/bin/env bash
# 数据增量刷新编排链（D-00 地基；对应 `docs/派单队列.md` 第 1289 行「周更」条）。
#
# 职责：
#   - 串行串起各数据包生成脚本：支持 `--since` 的走增量，不支持的按全量跑；
#   - 每步前后跑 `data-manifest.py --check`；失败写入清单 lastFailure{step,reason,at}，
#     继续下一步，不阻断整链；
#   - 末尾重跑 `--update` 与 `--check`，末行打印 `REFRESH: DONE（步骤 N / 失败 K）`；
#   - 断网：读 `LEGADO_DATA_OFFLINE=1` 走快照分支，从 `data_scripts/_cache/` 既有快照重建。
#
# 用法（仓库根）：
#   bash data_scripts/refresh-data.sh              # 全链刷新（增量优先，缺则全量）
#   bash data_scripts/refresh-data.sh --check-only # 只跑清单核对，不执行任何生成脚本（CI 用）
#   LEGADO_DATA_OFFLINE=1 bash data_scripts/refresh-data.sh
#
# 口径：本脚本不编译、不回写任何既有数据文件内容；只调度既有生成脚本与清单核对。
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SCRIPTS="$ROOT/data_scripts"
MANIFEST="$ROOT/app/src/main/assets/data_manifest.json"
PYTHON="${PYTHON:-python3}"

CHECK_ONLY=0
for arg in "$@"; do
  case "$arg" in
    --check-only) CHECK_ONLY=1 ;;
  esac
done

OFFLINE=0
[ "${LEGADO_DATA_OFFLINE:-0}" = "1" ] && OFFLINE=1

failures=0
steps=0

# 写回清单 lastFailure（python3 内联，避免 shell 手改 JSON 破坏结构）。
mark_failure() {
  local step="$1" reason="$2" at
  at="$(date -Iseconds)"
  "$PYTHON" - "$MANIFEST" "$step" "$reason" "$at" <<'PY'
import json, sys
path, step, reason, at = sys.argv[1:5]
with open(path, encoding="utf-8") as f:
    m = json.load(f)
m["lastFailure"] = {"step": step, "reason": reason, "at": at}
with open(path, "w", encoding="utf-8") as f:
    json.dump(m, f, ensure_ascii=False, indent=2)
    f.write("\n")
PY
}

clear_failure() {
  "$PYTHON" - "$MANIFEST" <<'PY'
import json, sys
path = sys.argv[1]
with open(path, encoding="utf-8") as f:
    m = json.load(f)
m["lastFailure"] = None
with open(path, "w", encoding="utf-8") as f:
    json.dump(m, f, ensure_ascii=False, indent=2)
    f.write("\n")
PY
}

check_manifest() {
  # 步前/步后清单核对；返回码透传给调用方，不在这里阻断。
  "$PYTHON" "$SCRIPTS/data-manifest.py" --check
  return $?
}

# run_step <步骤名> <脚本> <是否支持--since> <离线附加参数...>
# 当前既有脚本均未实现 --since；预留：第三参为 yes 时按快照日期拼增量参数。
run_step() {
  local name="$1" script="$2" since="$3"; shift 3
  local extra=("$@")
  steps=$((steps + 1))

  echo "── [步骤 $steps] $name"
  check_manifest || true   # 步前基线核对，不阻断

  local rc=0
  if [ "$OFFLINE" = "1" ]; then
    # 快照分支：仅把既有离线参数传给脚本；联网拉取缺快照时由脚本自身兜底。
    echo "  离线分支（LEGADO_DATA_OFFLINE=1）：使用 _cache 快照，附加参数：${extra[*]:-（无）}"
    "$PYTHON" "$SCRIPTS/$script" ${extra[@]+"${extra[@]}"} || rc=$?
  else
    if [ "$since" = "yes" ]; then
      local snapshot_date
      snapshot_date="$(date -Iseconds)"
      echo "  增量模式：--since $snapshot_date"
      "$PYTHON" "$SCRIPTS/$script" --since "$snapshot_date" || rc=$?
    else
      echo "  全量模式：该脚本暂未实现 --since 增量（缺口登记于机制报告第三节）"
      "$PYTHON" "$SCRIPTS/$script" || rc=$?
    fi
  fi

  local post_rc=0
  check_manifest || post_rc=$?

  if [ "$rc" -ne 0 ] || [ "$post_rc" -ne 0 ]; then
    failures=$((failures + 1))
    local reason="生成退出码=$rc；清单核对退出码=$post_rc"
    echo "  ✗ $name 失败：$reason"
    mark_failure "$name" "$reason"
  else
    echo "  ✓ $name 通过"
  fi
}

if [ "$CHECK_ONLY" = "1" ]; then
  echo "── check-only：仅核对清单，不执行生成脚本"
  check_manifest
  rc=$?
  if [ "$rc" -ne 0 ]; then failures=1; fi
  echo "REFRESH: DONE（步骤 0 / 失败 $failures）"
  exit $rc
fi

# 步骤编排：地理 → 人物 → 词典 → 天文抓取 → 金字塔 → 星名锚点 → 星官成员 → 人物硬化派生。
# 离线附加参数：build_dict.py、build-person-l1.py 支持 --offline；其余沿用本地缓存。
# 仅离线分支传 --offline；"0" 不得被展开，故先显式组数组。
dict_offline=()
l1_offline=()
[ "$OFFLINE" = "1" ] && dict_offline=(--offline)
[ "$OFFLINE" = "1" ] && l1_offline=(--offline)

run_step "地理疆域（build_geo）"        "build_geo.py"           "no"
run_step "人物基础（build_people）"    "build_people.py"        "no"
run_step "人员分层（build-person-l1）" "build-person-l1.py"     "no" "${l1_offline[@]}"
run_step "词典字表（build_dict）"      "build_dict.py"          "no" "${dict_offline[@]}"
run_step "天文抓取（astro_fetch_tycho）" "astro_fetch_tycho.py"  "no"
run_step "天文金字塔（astro_build_pyramid）" "astro_build_pyramid.py" "no"
run_step "星名锚点（astro_build_names）" "astro_build_names.py"   "no"
run_step "星官成员（build_asterism_members）" "build_asterism_members.py" "no"
run_step "人物硬化派生（harden-people）" "harden-people.py"       "no"

# 末尾重跑清单登记与核对。
echo "── 末尾：重跑 manifest --update 与 --check"
"$PYTHON" "$SCRIPTS/data-manifest.py" --update
check_manifest
post_rc=$?

if [ "$failures" -eq 0 ] && [ "$post_rc" -eq 0 ]; then
  clear_failure
else
  failures=$((failures + 1))
  mark_failure "refresh-final-check" "末尾清单核对退出码=$post_rc"
fi

echo "REFRESH: DONE（步骤 $steps / 失败 $failures）"
exit $([ "$failures" -eq 0 ] && echo 0 || echo 1)
