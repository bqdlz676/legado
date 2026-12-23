package io.legado.app.core.host.michelstep

/**
 * 含笑纹花层排布宿主：编排模型判定与统计落账；纯 JVM，不触平台类、不取系统钟。
 *
 * 职责边界：Host 只做串接，判定口径全部在 [MichelstepModel]，累计口径全部在 [MichelstepStats]；
 * 包间互不 import，跨包取值由上层另行组装。
 */
class MichelstepHost {

    private val model = MichelstepModel()
    private val stats = MichelstepStats()

    /**
     * 入口：花数 + 叶间距 + 枝长 + 花径 → 四态结论，并把结论计入统计。
     * @param flowerCount 花数
     * @param leafGap 叶间距
     * @param stemLength 枝长
     * @param flowerDiameter 花径
     * @param nowMs 调用方时间戳，透传模型与统计
     */
    fun render(
        flowerCount: Int,
        leafGap: Int,
        stemLength: Int,
        flowerDiameter: Int,
        nowMs: Long,
    ): MichelstepState {
        val state = model.evaluate(
            flowerCount = flowerCount,
            leafGap = leafGap,
            stemLength = stemLength,
            flowerDiameter = flowerDiameter,
            nowMs = nowMs,
        )
        stats.record(state = state, nowMs = nowMs)
        return state
    }

    /** 只读累计快照；无结论时返回初始空快照，不返回 null。 */
    fun stats(): MichelstepStatsSnapshot = stats.snapshot()
}
