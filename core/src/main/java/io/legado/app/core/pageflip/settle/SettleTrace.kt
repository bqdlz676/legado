package io.legado.app.core.pageflip.settle

/**
 * 收敛留痕记录：到位结论、所用步数、是否触顶兜底、末帧相位、注入时间戳。
 *
 * @property arrived 是否按到位处理：自然静止与步数触顶都记为已到位
 * @property steps 实际推进步数；非法结论记 0
 * @property capped 是否触顶兜底：步数超上限按已到位处理，并在此留痕供上层回查
 * @property lastX 末帧位移
 * @property lastV 末帧速度
 * @property atMs 记录时刻毫秒戳，由调用方注入；本件不读系统钟、不造时间
 *
 * 〔为什么需要本件〕触顶兜底与自然静止必须可区分：上层据此决定是否补一帧吸附，
 * 留痕字段把「硬收口」暴露出来，而不是混同为平稳落幅。
 */
data class SettleTrace(
    val arrived: Boolean,
    val steps: Int,
    val capped: Boolean,
    val lastX: Double,
    val lastV: Double,
    val atMs: Long,
) {

    companion object {

        /**
         * 由判据结论生成留痕：CAPPED 一律按已到位处理并标 [SettleTrace.capped]；
         * INVALID 不记步数、不算到位。
         */
        fun record(
            verdict: ArrivalRule.Verdict,
            phase: SettlePhase,
            steps: Int,
            nowMs: Long,
        ): SettleTrace = when (verdict) {
            ArrivalRule.Verdict.RESTED -> SettleTrace(
                arrived = true, steps = steps, capped = false,
                lastX = phase.x, lastV = phase.v, atMs = nowMs,
            )
            ArrivalRule.Verdict.CAPPED -> SettleTrace(
                arrived = true, steps = steps, capped = true,
                lastX = phase.x, lastV = phase.v, atMs = nowMs,
            )
            ArrivalRule.Verdict.ACTIVE -> SettleTrace(
                arrived = false, steps = steps, capped = false,
                lastX = phase.x, lastV = phase.v, atMs = nowMs,
            )
            ArrivalRule.Verdict.INVALID -> SettleTrace(
                arrived = false, steps = 0, capped = false,
                lastX = phase.x, lastV = phase.v, atMs = nowMs,
            )
        }
    }
}
