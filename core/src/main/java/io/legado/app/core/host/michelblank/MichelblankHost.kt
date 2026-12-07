package io.legado.app.core.host.michelblank

/**
 * 含笑纹空态兜底宿主：编排模型判定与统计落账；纯 JVM，不触平台类、不取系统钟。
 *
 * 职责边界：Host 只做串接，判定口径全部在 [MichelblankModel]，累计口径全部在 [MichelblankStats]；
 * 包间互不 import，跨包取值由上层另行组装。
 */
class MichelblankHost {

    private val model = MichelblankModel()
    private val stats = MichelblankStats()

    /**
     * 入口：瓣数 + 花径 + 花数 → 四态结论，并把结论计入统计。
     * @param petalCount 瓣数
     * @param flowerDiameter 花径
     * @param flowerCount 花数
     * @param nowMs 调用方时间戳，透传模型与统计
     */
    fun render(
        petalCount: Int,
        flowerDiameter: Int,
        flowerCount: Int,
        nowMs: Long,
    ): MichelblankState {
        val state = model.evaluate(
            petalCount = petalCount,
            flowerDiameter = flowerDiameter,
            nowMs = nowMs,
            flowerCount = flowerCount,
        )
        stats.record(state = state, nowMs = nowMs)
        return state
    }

    /** 只读累计快照；无结论时返回初始空快照，不返回 null。 */
    fun stats(): MichelblankStatsSnapshot = stats.snapshot()
}
