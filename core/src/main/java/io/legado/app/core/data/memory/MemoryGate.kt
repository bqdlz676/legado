package io.legado.app.core.data.memory

/**
 * D24 架构层 · 内存峰值三档门禁（切片-21-架构层 §1.7「内存 · 三档判定」/ §1.8「峰值采集与 bench 接入」）。
 *
 * 口径回源：F-04 内存红线、冲突 9——旧 ≤180MB 红线全部作废，本件只认三档线：
 *   - 峰值 PSS ≤ 100MB：过；
 *   - 100MB < 峰值 PSS ≤ 120MB：注「待优化」，必须挂账优化项；
 *   - 峰值 PSS > 120MB：打回，不许放行。
 *
 * 职责边界：纯函数、零平台依赖，不读系统内存 API、不取时钟；峰值数字由采集层（bench / 真机
 * 探针）归一为 MB 后注入，本件只做档位裁决。阈值线集中在 [PASS_LIMIT_MB] / [REJECT_LIMIT_MB]，
 * CI bench 复跑时复用同一组线，不另立口径。
 */

/** 三档互斥结论；[label] 为可直接回源展示的档位文案。 */
enum class MemoryTier(val label: String) {

    /** 峰值 ≤100MB，放行。 */
    PASS("过"),

    /** 100–120MB，登记优化项后放行观察；中档必须挂账，不许空挂。 */
    OPTIMIZE("待优化"),

    /** >120MB，打回。 */
    REJECT("打回"),
}

/**
 * 一次峰值内存裁决结论。
 *
 * @param peakPssMb 归一后的双引擎峰值 PSS（MB）；负值已钳 0
 * @param tier 裁决档位
 * @param optimizationItems 中档挂账的优化项编号 / 描述清单；仅 [MemoryTier.OPTIMIZE] 保留，
 *   其余档位恒为空
 * @param reason 一句裁决说明，可直接进 CI 内存报告
 */
data class MemoryVerdict(
    val peakPssMb: Double,
    val tier: MemoryTier,
    val optimizationItems: List<String>,
    val reason: String,
) {
    /** 是否放行：打回档不放行；待优化档带优化项放行观察。 */
    val allowed: Boolean get() = tier != MemoryTier.REJECT
}

/**
 * 内存峰值三档裁决内核（纯函数）。
 *
 * 边界口径：100.0MB 整归过档；120.0MB 整归待优化档；越过 120.0MB 才打回。
 * 负峰值读数钳 0，不抛异常穿透；中档未挂优化项时仍判待优化，但结论文案标注「优化项缺失」，
 * 由上层装配 / CI 报告拦截空挂。
 */
object MemoryGate {

    /** 过 / 待优化分界：≤ 此值（MB）过档。 */
    const val PASS_LIMIT_MB: Double = 100.0

    /** 待优化 / 打回分界：> 此值（MB）打回。 */
    const val REJECT_LIMIT_MB: Double = 120.0

    /**
     * 按峰值 PSS 裁决档位。
     *
     * @param peakPssMb 峰值 PSS（MB）；负值按 0 处理
     * @param optimizationItems 中档挂账优化项；仅待优化档随结论带回
     */
    fun judge(peakPssMb: Double, optimizationItems: List<String> = emptyList()): MemoryVerdict {
        val peak = peakPssMb.coerceAtLeast(0.0)
        val items = optimizationItems.filter { it.isNotBlank() }

        val tier = when {
            peak <= PASS_LIMIT_MB -> MemoryTier.PASS
            peak <= REJECT_LIMIT_MB -> MemoryTier.OPTIMIZE
            else -> MemoryTier.REJECT
        }

        val reason = when (tier) {
            MemoryTier.PASS ->
                "峰值 PSS ${formatMb(peak)} ≤ ${formatMb(PASS_LIMIT_MB)}MB，过"
            MemoryTier.OPTIMIZE ->
                if (items.isEmpty()) {
                    "峰值 PSS ${formatMb(peak)} 落在 100–120MB 待优化区间，优化项缺失，须挂账后放行观察"
                } else {
                    "峰值 PSS ${formatMb(peak)} 落在 100–120MB 待优化区间，挂账 ${items.size} 项优化"
                }
            MemoryTier.REJECT ->
                "峰值 PSS ${formatMb(peak)} > ${formatMb(REJECT_LIMIT_MB)}MB，打回，不许放行"
        }

        return MemoryVerdict(
            peakPssMb = peak,
            tier = tier,
            optimizationItems = if (tier == MemoryTier.OPTIMIZE) items else emptyList(),
            reason = reason,
        )
    }

    /** 读数保留一位小数，避免浮点尾巴进报告文案。 */
    private fun formatMb(mb: Double): String = String.format("%.1f", mb)
}
