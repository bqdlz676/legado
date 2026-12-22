package io.legado.app.core.data.memory

/**
 * D24 架构层 · 内存峰值红线裁决（总规格 §4.1「双引擎峰值 ≤180MB 硬红线」）。
 *
 * 口径回源：F-04 内存红线——测量口径为 `dumpsys meminfo <pkg>` / Profiler 的 PSS 总值，
 * 不含 GL 显存；场景固定为 启动→书架→开书翻页→入景 3D 沙盘 四段各 30s 稳定态取峰值。
 * 〔口径冲突留痕〕旧 ≤100MB / 100–120MB 待优化 / >120MB 打回 三档已由总规格 20261218
 * 定稿取代：本件只认 180MB PSS 单条硬红线，不再保留中档挂账口径。
 *
 * 职责边界：纯函数、零平台依赖，不读系统内存 API、不取时钟；峰值数字由采集层（bench / 真机
 * 探针）归一为 MB 后注入，本件只做红线裁决。阈值线集中在 [PASS_LIMIT_MB]，
 * CI bench 复跑时复用同一组线，不另立口径。
 */

/** 两档互斥结论；[label] 为可直接回源展示的档位文案。 */
enum class MemoryTier {

    /** 峰值 PSS ≤180MB，放行。 */
    PASS,

    /** 峰值 PSS >180MB，打回，不许放行。 */
    REJECT,
}

/**
 * 一次峰值内存裁决结论。
 *
 * @param peakPssMb 归一后的双引擎峰值 PSS（MB）；负值已钳 0
 * @param tier 裁决档位
 * @param reason 一句裁决说明，可直接进 CI 内存报告
 */
data class MemoryVerdict(
    val peakPssMb: Double,
    val tier: MemoryTier,
    val reason: String,
) {
    /** 是否放行：打回档不放行。 */
    val allowed: Boolean get() = tier != MemoryTier.REJECT
}

/**
 * 内存峰值红线裁决内核（纯函数）。
 *
 * 边界口径：180.0MB 整归过档；越过 180.0MB 才打回。负峰值读数钳 0，不抛异常穿透。
 */
object MemoryGate {

    /** 过 / 打回分界：峰值 PSS 超过此值（MB）即打回。 */
    const val PASS_LIMIT_MB: Double = 180.0

    /**
     * 按峰值 PSS 裁决档位。
     *
     * @param peakPssMb 峰值 PSS（MB）；负值按 0 处理
     */
    fun judge(peakPssMb: Double): MemoryVerdict {
        val peak = peakPssMb.coerceAtLeast(0.0)

        val tier = if (peak <= PASS_LIMIT_MB) MemoryTier.PASS else MemoryTier.REJECT

        val reason = when (tier) {
            MemoryTier.PASS ->
                "峰值 PSS ${formatMb(peak)} ≤ ${formatMb(PASS_LIMIT_MB)}MB 红线，过"
            MemoryTier.REJECT ->
                "峰值 PSS ${formatMb(peak)} > ${formatMb(PASS_LIMIT_MB)}MB 红线，打回，不许放行"
        }

        return MemoryVerdict(
            peakPssMb = peak,
            tier = tier,
            reason = reason,
        )
    }

    /** 读数保留一位小数，避免浮点尾巴进报告文案。 */
    private fun formatMb(mb: Double): String = String.format("%.1f", mb)
}
