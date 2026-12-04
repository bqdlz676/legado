package io.legado.app.core.a2.thumb2

/**
 * 降级档序：从全尺寸一路压到空图占位；档序即降级先后，只许逐级下走、不回绕。
 *
 * 为什么档序单独枚举：选档、降级、留痕三处都要引用同一套档名，散用整数会出现
 * 「一边按 2 半档、一边按 4 四分档」的口径错位。
 */
enum class DowngradeTier {
    /** 不压尺寸，按原始规划出图。 */
    FULL,

    /** 采样率 2，轮廓优先于细节。 */
    HALF,

    /** 采样率 4，列表流里的轻量缩略图。 */
    QUARTER,

    /** 采样率 8，只留可辨识色块。 */
    TINY,

    /** 不出位图，只留占位；非法输入的兜底落点。 */
    EMPTY,
}

/**
 * 一条兜底降级计划：档级、固定采样率与给接线层的说明；不引用任何平台位图类型。
 *
 * @param tier 落在的档级
 * @param rate 该档固定采样率，接线层直接按此降采样
 * @param note 选档原因，留痕对账用，不参与判定
 */
data class TierPlan(
    val tier: DowngradeTier,
    val rate: Int,
    val note: String,
)

/**
 * 降级件（辅助支路）：内存不足或规划失败时按严重度选档、逐级下压；门面收口选档口径。
 *
 * 为什么选档独立成件：核心件只对单份请求出规划，降级要跨请求比较估算并逐级退档，
 * 两条职责分开，核心件保持纯规则，降级件只维护档序映射与阈值。
 */
object FallbackChooser {

    /** 各档固定采样率：与档序一一对应；档级不变时采样率不漂移。 */
    private val TIER_RATE: Map<DowngradeTier, Int> = mapOf(
        DowngradeTier.FULL to 1,
        DowngradeTier.HALF to 2,
        DowngradeTier.QUARTER to 4,
        DowngradeTier.TINY to 8,
        DowngradeTier.EMPTY to 16,
    )

    /** 非法输入兜底空档：不返回 null，接线层拿到 EMPTY 占位路径即可走轻量分支。 */
    fun empty(): TierPlan = TierPlan(
        tier = DowngradeTier.EMPTY,
        rate = requireRate(DowngradeTier.EMPTY),
        note = "输入非法，降级为空图占位。",
    )

    /**
     * 按严重度选档：0 全尺寸，1 半，2 四分，3 极小，其余空占位；越界严重度夹到端点。
     *
     * 为什么越界不抛错：严重度来自上游统计口径，脏值只能落端点档，不能把异常抛到接线层。
     */
    fun choose(severity: Int): TierPlan {
        val tier = when {
            severity <= 0 -> DowngradeTier.FULL
            severity == 1 -> DowngradeTier.HALF
            severity == 2 -> DowngradeTier.QUARTER
            severity == 3 -> DowngradeTier.TINY
            else -> DowngradeTier.EMPTY
        }
        return TierPlan(tier, requireRate(tier), "严重度 $severity 落档 $tier。")
    }

    /** 在当前档上逐级下压一档；已在 EMPTY 则停留，不越界回绕到 FULL。 */
    fun downgrade(current: TierPlan): TierPlan {
        val ordinal = current.tier.ordinal
        val last = DowngradeTier.values().size - 1
        val next = if (ordinal < last) ordinal + 1 else ordinal
        val tier = DowngradeTier.values()[next]
        return TierPlan(tier, requireRate(tier), "自 ${current.tier} 下压至 $tier。")
    }

    /**
     * 按估算字节与预算比选档：比值 ≤1 全尺寸；每超一档阈值下压一级；超 8 倍落空占位。
     *
     * 预算非正时直接 EMPTY：没有预算参照时不猜档，留待上游补预算口径。
     */
    fun tierForMemory(estBytes: Long, budgetBytes: Long): DowngradeTier {
        if (budgetBytes <= 0L) return DowngradeTier.EMPTY
        if (estBytes <= 0L) return DowngradeTier.FULL
        val ratio = estBytes.toDouble() / budgetBytes
        return when {
            ratio <= 1.0 -> DowngradeTier.FULL
            ratio <= 2.0 -> DowngradeTier.HALF
            ratio <= 4.0 -> DowngradeTier.QUARTER
            ratio <= 8.0 -> DowngradeTier.TINY
            else -> DowngradeTier.EMPTY
        }
    }

    /** 档级取固定采样率；表内档级必有所属率，缺省回 1 不抛错。 */
    private fun requireRate(tier: DowngradeTier): Int = TIER_RATE[tier] ?: 1
}
