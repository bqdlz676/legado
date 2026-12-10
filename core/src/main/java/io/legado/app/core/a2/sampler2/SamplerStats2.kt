package io.legado.app.core.a2.sampler2

/**
 * 采样分片画像只读快照：轮次 + 三类规划计数 + 落点 / 分片计数 + 三态分桶计数。
 *
 * 为什么用不可变快照：采样链路可能被上层反复调用，直接暴露可变字段会让下游读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次（每条回执计一轮）
 * @param equiCount 等距采样回执次数
 * @param stratifiedCount 分层采样回执次数
 * @param shardPlanCount 分片规划回执次数
 * @param slotCount 累计落点条数
 * @param shardCount 累计分片条数
 * @param assumedCount 推定态回执条数
 * @param clampedCount 钳制态回执条数
 * @param invalidCount 非法态回执条数
 */
data class SamplerStats2(
    val rounds: Int,
    val equiCount: Int,
    val stratifiedCount: Int,
    val shardPlanCount: Int,
    val slotCount: Int,
    val shardCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: SamplerStats2 = SamplerStats2(0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：运算回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；落点与边界规划归 [SamplerKernel2]。
 */
class SamplerStats2Recorder {

    private var rounds = 0
    private var equi = 0
    private var stratified = 0
    private var plans = 0
    private var slots = 0
    private var shards = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    private fun bump(mark: SampleMark2) {
        when (mark) {
            SampleMark2.ASSUMED -> assumed++
            SampleMark2.CLAMPED -> clamped++
            SampleMark2.INVALID -> invalid++
            SampleMark2.PLAIN -> Unit
        }
    }

    /** 上报一次等距采样回执。 */
    fun recordEqui(report: SampleReport2) {
        rounds++
        equi++
        slots += report.slots.size
        bump(report.mark)
    }

    /** 上报一次分层采样回执。 */
    fun recordStratified(report: SampleReport2) {
        rounds++
        stratified++
        slots += report.slots.size
        bump(report.mark)
    }

    /** 上报一次分片规划回执。 */
    fun recordShard(plan: ShardReport2) {
        rounds++
        plans++
        shards += plan.shards.size
        bump(plan.mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SamplerStats2 =
        SamplerStats2(
            rounds = rounds,
            equiCount = equi,
            stratifiedCount = stratified,
            shardPlanCount = plans,
            slotCount = slots,
            shardCount = shards,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
