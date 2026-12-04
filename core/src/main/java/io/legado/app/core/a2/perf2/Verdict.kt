package io.legado.app.core.a2.perf2

/**
 * 单次判定回执：本帧是否掉帧、是否触发降级、降级建议文案。
 *
 * 为什么建议文案随回执给出而不是事后查表：判定那一刻上下文最完整，
 * 连续超预算的档口直接把建议递到上层，避免上层再跑一遍 streak 逻辑去猜该降什么。
 */
data class VerdictResult(
    val dropped: Boolean,
    val degrade: Boolean,
    val suggestion: String?,
)

/**
 * 掉帧判定：单帧超预算计 dropped；连续超预算达到阈值标 degrade 并给降级建议。
 *
 * 预算 ≤0 判 invalid：判定不成立，帧不进采样窗口，请求照常计帧留痕。
 *
 * 为什么要「连续」阈值而不是见一帧超预算就喊降级：单帧毛刺（GC、调度抖动）
 * 很常见，见毛刺就降画质会来回横跳；连续超预算才说明渲染链路真的扛不住。
 */
class Verdict(
    private val budgetMs: Long,
    private val degradeThreshold: Int = 3,
    window: Int = 60,
) {

    /** 预算闸是否失效：≤0 不构成合法帧预算。 */
    val invalid: Boolean = budgetMs <= 0

    private val sampler = FrameSampler(if (window <= 0) 60 else window)

    private var frames = 0L
    private var dropped = 0L
    private var degrade = 0L
    private var invalidCalls = 0L
    private var streak = 0
    private var currentSuggestion: String? = null

    /**
     * 记一帧并出判定。
     * 超预算：连续段 +1，首次达到阈值记一次 degrade 并给建议；
     * 回落到预算内：连续段清零，建议收回。
     */
    fun record(frameMs: Long): VerdictResult {
        frames++
        if (invalid) {
            invalidCalls++
            return VerdictResult(dropped = false, degrade = false, suggestion = null)
        }
        sampler.sample(frameMs)
        val over = frameMs > budgetMs
        if (over) {
            dropped++
            streak++
            if (streak == degradeThreshold) {
                degrade++ // 只在首次触阈值时记一次episode，连续加重不重复计数
                currentSuggestion = suggestionFor(streak)
            } else if (streak > degradeThreshold) {
                currentSuggestion = suggestionFor(streak)
            }
        } else {
            streak = 0
            currentSuggestion = null
        }
        return VerdictResult(
            dropped = over,
            degrade = streak >= degradeThreshold,
            suggestion = currentSuggestion,
        )
    }

    /**
     * 按连续超预算档位给建议：刚触阈值先收动效与模糊；持续加重再停后台预取。
     * 为什么分两档：一上来就停预取代价大，应先动便宜的画质支路，压不住再退后台支路。
     */
    private fun suggestionFor(streak: Int): String =
        if (streak >= degradeThreshold + 2) {
            "暂停非当前章节的预取与后台渲染，收拢同屏图层"
        } else {
            "降低同屏动效密度，暂停实时模糊与粒子爆发"
        }

    /** 取当前性能画像只读快照；分位取自采样窗口，稀疏时为 null。 */
    fun snapshot(): PerfStats = PerfStats(
        frames = frames,
        dropped = dropped,
        degrade = degrade,
        sparse = sampler.sparseCount(),
        p50 = sampler.p50(),
        p90 = sampler.p90(),
        p99 = sampler.p99(),
        avgMs = sampler.average() ?: 0.0,
    )
}
