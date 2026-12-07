package io.legado.app.core.host.michelform

/**
 * 含笑纹瓣位配比宿主：编排模型判定与统计落账；纯 JVM，不触平台类、不取系统钟。
 *
 * 职责边界：Host 只做串接，判定口径全部在 [MichelformModel]，累计口径全部在 [MichelformStats]；
 * 包间互不 import，跨包取值由上层另行组装。
 */
class MichelformHost {

    private val model = MichelformModel()
    private val stats = MichelformStats()

    /**
     * 入口：瓣数 + 花径 → 四态结论，并把结论计入统计。
     * @param petalCount 瓣数
     * @param flowerDiameter 花径
     * @param nowMs 调用方时间戳，透传模型与统计
     */
    fun render(petalCount: Int, flowerDiameter: Int, nowMs: Long): MichelformState {
        val state = model.evaluate(petalCount = petalCount, flowerDiameter = flowerDiameter, nowMs = nowMs)
        stats.record(state = state, nowMs = nowMs)
        return state
    }

    /** 只读累计快照；无结论时返回初始空快照，不返回 null。 */
    fun stats(): MichelformStatsSnapshot = stats.snapshot()
}
