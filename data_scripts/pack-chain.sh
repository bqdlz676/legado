#!/usr/bin/env bash
# FU-606 出包链总闸：顺序跑五道机检闸，任一非红即继续；全绿只打印后续命令模板，
# 本脚本不真的下载、不真的编译（取 artifact / 签名校验 / 出包由后续环节执行）。
#
# 闸门顺序（固定，不许调换；前面红了也继续跑完以便一次看清全部红项）：
#   1) FU-604  check-layer-boundary.py        层位边界闸
#   2) FU-605  check-dep-graph.py             依赖图无环
#   3) FU-501  check-apk-budget.py            包体积预算
#   4)         check-data-contract.py --legacy-flat  数据契约（平铺遗留降 WARN）
#   5)         data-manifest.py --check       清单双侧对账
#
# 退出码三态（与 pre-push-check.sh 同一口径；rc=3 ENV 聚合归 1）：
#   0 = 全部步骤真绿，允许进后续取包 / 交付环节；
#   1 = 有真红步骤（验过且不合规，或环境 / 输入错误验不了），就地修，不继续；
#   2 = 无真红但有 EMPTY 空集步骤（rc=2：待检对象为空，空集≠核验通过），
#       外层必须能把 2 与全绿 0 区分开；
#   注：子闸自身 rc=3（ENV）计入失败步骤并归聚合退出码 1，本脚本自身不 exit 3。
#
# 用法：
#   bash data_scripts/pack-chain.sh            # 正常跑五道闸
#   bash data_scripts/pack-chain.sh --selftest  # 造坏 / 好夹具样本自证判红与放行，夹具用完即删
#
# 纪律：子检查退出码显式取 $?，不经过 tail / 管道判码（管道尾命令永远 0，会吃掉真实码）；
# 不许 `cmd || true` 吞失败；红项必须带步骤名与原因，不许只翻终态。
set -uo pipefail
cd "$(dirname "$0")/.." || exit 2

SELFTEST=0
if [ "${1:-}" = "--selftest" ]; then
    SELFTEST=1
fi

FAILED=0
FAIL_STEPS=()
EMPTY_COUNT=0
EMPTY_STEPS=()

# run_step <步骤名> <命令...>
# 输出先落临时日志再回显尾行；判失败只认子进程退出码。
# rc=0 PASS；rc=2 EMPTY（空集，不记失败、不入 FAIL_STEPS）；其余非零记真红。
run_step() {
    local name="$1"
    shift
    local log
    log="$(mktemp /tmp/pack-chain-XXXXXX.log)"
    "$@" >"$log" 2>&1
    local rc=$?
    tail -n 5 "$log" 2>/dev/null || true
    case "$rc" in
        0)
            echo "PASS $name"
            ;;
        2)
            EMPTY_COUNT=$((EMPTY_COUNT + 1))
            EMPTY_STEPS+=("$name")
            echo "EMPTY $name —— 空集无待检对象（不记失败，继续后续步骤）"
            ;;
        *)
            FAILED=1
            local reason
            reason="$(grep -E 'FAIL|✗|ERROR|MISMATCH|ENV|NOT_ALLOWED' "$log" | head -3 | tr '\n' ' / ' | sed 's/[[:space:]]\+/ /g; s/ \/$//')"
            if [ -z "$reason" ]; then
                reason="子检查退出码 $rc（完整输出见 $log）"
            fi
            FAIL_STEPS+=("$name｜$reason")
            echo "FAIL $name —— $reason"
            ;;
    esac
    rm -f "$log"
}

if [ "$SELFTEST" -eq 1 ]; then
    # 自测：不碰真实仓库闸。造一个越界坏样本（core 直引 android）必须被判红；
    # 再造一个纯 JDK 好样本必须放行。夹具目录用完即删，不留残渣。
    st_root="$(mktemp -d /tmp/pack-chain-st-XXXXXX)"
    trap 'rm -rf "$st_root" /tmp/pack-chain-st-*.log' EXIT

    mkdir -p "$st_root/bad/core/src/main/java/io/legado/app/core/host"
    cat >"$st_root/bad/core/src/main/java/io/legado/app/core/host/Bad.kt" <<'EOF'
package io.legado.app.core.host

import android.os.Bundle

class Bad
EOF

    mkdir -p "$st_root/good/core/src/main/java/io/legado/app/core/host"
    cat >"$st_root/good/core/src/main/java/io/legado/app/core/host/Good.kt" <<'EOF'
package io.legado.app.core.host

import java.util.regex.Pattern

class Good
EOF

    run_step "FU-604 坏样本（应判红）" python3 data_scripts/check-layer-boundary.py --root "$st_root/bad"
    run_step "FU-604 好样本（应放行）" python3 data_scripts/check-layer-boundary.py --root "$st_root/good"

    if [ "$FAILED" -ne 0 ] && [ "${#FAIL_STEPS[@]}" -gt 0 ]; then
        echo "[selftest] 坏样本已被聚合判红 OK"
    else
        echo "[selftest] ✗ 坏样本未被判红，自测不通过"
        exit 1
    fi
    if printf '%s\n' "${FAIL_STEPS[@]}" | grep -q "好样本"; then
        echo "[selftest] ✗ 好样本被误判红，自测不通过"
        exit 1
    fi

    echo "SELFTEST: PASS（坏样本判红 / 好样本放行；夹具已自删，三态口径成立）"
    exit 0
fi

# 1) FU-604 层位边界闸：core 禁 android. / ui / help；app model 禁直引 ui；同层跨包环点名。
run_step "FU-604 层位边界" python3 data_scripts/check-layer-boundary.py

# 2) FU-605 依赖图无环：core 包级图拓扑排序，有环打印环路径。
run_step "FU-605 依赖图无环" python3 data_scripts/check-dep-graph.py

# 3) FU-501 包体积预算：assets 总字节 / 单文件 >8MB / 上限比对；无 APK 入参时空集 rc=2。
run_step "FU-501 包体积预算" python3 data_scripts/check-apk-budget.py

# 4) 数据契约：--legacy-flat 平铺遗留降 WARN；strict 落位不符仍判 FAIL。
run_step "数据契约 legacy-flat" python3 data_scripts/check-data-contract.py --legacy-flat

# 5) 清单双侧对账：磁盘实况与 manifest 逐文件 / 逐行比对。
run_step "数据清单对账" python3 data_scripts/data-manifest.py --check

echo
if [ "$FAILED" -ne 0 ]; then
    echo "PACK-CHAIN: FAIL（红项 ${#FAIL_STEPS[@]}）—— 失败清单："
    for item in "${FAIL_STEPS[@]}"; do
        echo "  ✗ $item"
    done
    echo "逐条补齐后重跑 bash data_scripts/pack-chain.sh；本脚本不代跑下载 / 编译。"
    exit 1
fi

if [ "$EMPTY_COUNT" -gt 0 ]; then
    echo "PACK-CHAIN: PASS-EMPTY（空集 ${EMPTY_COUNT} 步：${EMPTY_STEPS[*]}；空集≠核验通过，待检对象出现后须重跑）"
    exit 2
fi

# 全绿：只打印后续出包命令模板；本脚本不执行下载、不执行编译、不取 artifact。
echo "PACK-CHAIN: PASS（可出包）"
echo "后续命令模板（由后续环节人工 / 流水线执行，本脚本不代跑）："
echo "  # 1) 取 CI artifact：bash data_scripts/fetch-apk.sh <build-id>"
echo "  # 2) 校验签名与资源：python3 data_scripts/verify-artifact-seed.py <apk>"
echo "  # 3) 全部验收通过后一次性交付完整包（不接受不完善 APK）"
exit 0
