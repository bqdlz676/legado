package io.legado.app.core.host.weftweight

/** 宿主动作：双权重排序 / 复位统计。宿主只出 State 与 HostAction，不对外暴露打分细节。 */
sealed interface WeftWeightHostAction {
    object Rank : WeftWeightHostAction
    object Reset : WeftWeightHostAction
}

/**
 * 排序宿主：串起校验、加权排名、TopK 截取与统计。
 * 幂等约定：同一候选表、同一方案、同一 K 重复 rank 得到同样的 State；计数按调用次数累加。
 * 时间一律 nowMs 入参，宿主内部不读系统钟，保证纯 JVM 可测。
 */
class WeftWeightHost(private var stats: WeftWeightStats = WeftWeightStats.Empty) {

    /** 当前最近一次排序状态；初始为空态，未排序前不出默认名次。 */
    var lastState: WeftWeightState = WeftWeightState.Empty
        private set

    /** 主入口：先校验 K 与候选表，再加权排名，按四态封装，失败不抛异常。 */
    fun rank(
        candidates: List<WeftCandidate>,
        scheme: WeightScheme,
        topK: Int,
        nowMs: Long
    ): WeftWeightState {
        val next: WeftWeightState = when {
            topK < 0 -> WeftWeightState.Failed(
                WeightErrorCode.ERR_BAD_K,
                WeftWeightMath.describeFailure(WeightErrorCode.ERR_BAD_K)
            )
            else -> {
                val code = WeftWeightMath.validate(candidates)
                when (code) {
                    WeightErrorCode.ERR_EMPTY -> WeftWeightState.Empty
                    WeightErrorCode.OK -> {
                        val result = WeftWeightMath.rank(candidates, scheme, topK)
                        if (topK == 0) {
                            WeftWeightState.Degraded("TopK 为零，只出全量排名未截取", result)
                        } else {
                            WeftWeightState.Ready(result)
                        }
                    }
                    else -> WeftWeightState.Failed(code, WeftWeightMath.describeFailure(code))
                }
            }
        }
        lastState = next
        stats = stats.record(next, nowMs)
        return next
    }

    /** 单条贡献分解透传：两段占比加总分，供选型记录引用。 */
    fun explain(item: RankedCandidate): List<String> = WeftWeightMath.explain(item)

    /** 方案权重透传：返回容纬与顺滑两段权重；口径收口在 Math，Host 不另存一份权重表。 */
    fun weights(scheme: WeightScheme): Pair<Double, Double> = WeftWeightMath.weights(scheme)

    /** 方案标签清单透传：供方案切换表渲染。 */
    fun schemeLabels(): List<String> = WeftWeightMath.schemeLabels()

    /** 方案描述透传：权重口径写成一句可读文案；措辞随 Math 收口，避免两处文案分叉。 */
    fun describeScheme(scheme: WeightScheme): String = WeftWeightMath.describeScheme(scheme)

    /** 结果概览透传：方案口径加榜首名单。 */
    fun explainResult(result: WeftWeightResult): List<String> = WeftWeightMath.explainResult(result)

    /** 名次差距透传：两条记录的总分差。 */
    fun scoreGap(a: RankedCandidate, b: RankedCandidate): Double = WeftWeightMath.scoreGap(a, b)

    /** 候选规模透传：待排序梭次数量；空表由宿主走 Empty 态，此处不判空。 */
    fun candidateCount(candidates: List<WeftCandidate>): Int = WeftWeightMath.candidateCount(candidates)

    /** 榜首透传：TopK 首条，空表返回 null。 */
    fun firstOf(result: WeftWeightResult): RankedCandidate? = WeftWeightMath.firstOf(result)

    /** 按 id 查记录透传：找不到返回 null。 */
    fun findById(result: WeftWeightResult, id: String): RankedCandidate? = WeftWeightMath.findById(result, id)

    /** 名次 id 清单透传：按排名顺序输出。 */
    fun rankIds(result: WeftWeightResult): List<String> = WeftWeightMath.rankIds(result)

    /** 平均总分透传：空表返回零。 */
    fun averageScore(result: WeftWeightResult): Double = WeftWeightMath.averageScore(result)

    /** 取当前统计快照：只读副本。 */
    fun snapshot(): WeftWeightStats = stats

    /** 复位统计与状态；回到空态基线，时间戳用入参 nowMs。 */
    fun reset(nowMs: Long) {
        lastState = WeftWeightState.Empty
        stats = WeftWeightStats.Empty.withUpdate(nowMs)
    }
}
