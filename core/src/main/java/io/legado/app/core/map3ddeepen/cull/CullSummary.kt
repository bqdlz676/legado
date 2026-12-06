package io.legado.app.core.map3ddeepen.cull

/**
 * 裁剪摘要：可见 / 剔除 / 跨边界 / 失效四类计数 + 逐条裁决留痕（纯 JVM 不可变快照）。
 *
 * 为什么计数与逐条裁决分开：画面 HUD 只取汇总计数，回查才翻逐条原因；解耦后计数口径
 * 调整不会动到裁决明细。时间戳由调用方入参带入，本件不读系统时钟。
 *
 * @param visibleCount 可见条目数（INSIDE + STRADDLES_EDGE）。
 * @param culledCount 剔除条目数（OUTSIDE_VIEWPORT + INVALID_PROJECTION）。
 * @param straddleCount 跨边界计入可见的条目数；包含在 [visibleCount] 内，单列便于调参。
 * @param invalidCount 投影失效条目数；包含在 [culledCount] 内，单列便于排查上游投影。
 * @param verdicts 逐条裁决留痕，顺序与输入顺序一致。
 * @param recordedAtMs 摘要生成时间戳（毫秒）；不允许为负。
 */
data class CullSummary(
    val visibleCount: Int,
    val culledCount: Int,
    val straddleCount: Int,
    val invalidCount: Int,
    val verdicts: List<CullEngine.Verdict>,
    val recordedAtMs: Long,
) {
    init {
        require(recordedAtMs >= 0) { "时间戳不得为负: $recordedAtMs" }
        require(visibleCount >= 0 && culledCount >= 0 && straddleCount >= 0 && invalidCount >= 0) {
            "计数不得为负"
        }
    }

    /** 本轮参与裁决的条目总数；等于 [verdicts] 条数。 */
    val total: Int get() = verdicts.size

    companion object {

        /** 空基线：未裁决任何条目；时间戳由入参带入。 */
        fun empty(nowMs: Long): CullSummary =
            CullSummary(
                visibleCount = 0,
                culledCount = 0,
                straddleCount = 0,
                invalidCount = 0,
                verdicts = emptyList(),
                recordedAtMs = nowMs,
            )

        /** 从逐条裁决归集计数；可见 = INSIDE/STRADDLES_EDGE，其余剔除。 */
        fun from(verdicts: List<CullEngine.Verdict>, nowMs: Long): CullSummary {
            val visible = verdicts.count { it.visible }
            val culled = verdicts.size - visible
            val straddle = verdicts.count { it.reason == CullReason.STRADDLES_EDGE }
            val invalid = verdicts.count { it.reason == CullReason.INVALID_PROJECTION }
            return CullSummary(visible, culled, straddle, invalid, verdicts, nowMs)
        }
    }
}
