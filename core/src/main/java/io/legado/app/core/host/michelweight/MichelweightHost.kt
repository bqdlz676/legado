package io.legado.app.core.host.michelweight

/**
 * 含笑纹压深称量宿主：编排模型判定与统计落账；纯 JVM，不触平台类、不取系统钟。
 *
 * 职责边界：Host 只做串接，判定口径全部在 [MichelweightModel]，累计口径全部在 [MichelweightStats]；
 * 包间互不 import，跨包取值由上层另行组装。
 */
class MichelweightHost {

    private val model = MichelweightModel()
    private val stats = MichelweightStats()

    /**
     * 入口：压深 + 纸厚 → 四态结论，并把结论计入统计。
     * @param pressDepth 压深
     * @param paperThickness 纸厚
     * @param nowMs 调用方时间戳，透传模型与统计
     */
    fun render(pressDepth: Int, paperThickness: Int, nowMs: Long): MichelweightState {
        val state = model.evaluate(pressDepth = pressDepth, paperThickness = paperThickness, nowMs = nowMs)
        stats.record(state = state, nowMs = nowMs)
        return state
    }

    /** 只读累计快照；无结论时返回初始空快照，不返回 null。 */
    fun stats(): MichelweightStatsSnapshot = stats.snapshot()
}
