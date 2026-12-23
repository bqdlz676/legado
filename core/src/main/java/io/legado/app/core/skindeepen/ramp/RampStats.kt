package io.legado.app.core.skindeepen.ramp

/**
 * 色阶派生统计画像：跨轮累计的只读快照，与单次派生回执解耦，不污染 [RampPalette]。
 *
 * 〔口径〕`rounds` 为派生轮次；`derivedCount` 为存活 token 总数；
 * `duplicateCount` 为去重淘汰的重名数；`droppedRoleCount` 为空白角色剔除数。
 */
data class RampStats(
    val rounds: Int,
    val derivedCount: Int,
    val duplicateCount: Int,
    val droppedRoleCount: Int,
) {

    companion object {
        /** 空画像：未记录任何一轮时的基线，字段全 0。 */
        val Empty: RampStats = RampStats(0, 0, 0, 0)

        /** 由各累计分量直接拼快照；分量不做二次归一，调用方负责口径一致。 */
        fun snapshot(
            rounds: Int,
            derivedCount: Int,
            duplicateCount: Int,
            droppedRoleCount: Int,
        ): RampStats = RampStats(rounds, derivedCount, duplicateCount, droppedRoleCount)
    }
}

/**
 * 派生画像累计器：逐轮 [record] 喂入色阶表，[snapshot] 出只读快照。
 * 纯内存、纯 JVM；不记日志、不读时钟、不持线程，累计状态私有于本实例。
 */
class RampStatsRecorder {

    private var rounds: Int = 0
    private var derivedCount: Int = 0
    private var duplicateCount: Int = 0
    private var droppedRoleCount: Int = 0

    /** 记录一轮派生结论；空表也计入轮次，不丢轮次口径。 */
    fun record(palette: RampPalette) {
        rounds += 1
        derivedCount += palette.tokens.size
        duplicateCount += palette.duplicates.size
        droppedRoleCount += palette.droppedRoles.size
    }

    /** 出当前快照；快照为不可变值，后续累计不再回写本快照。 */
    fun snapshot(): RampStats = RampStats.snapshot(
        rounds = rounds,
        derivedCount = derivedCount,
        duplicateCount = duplicateCount,
        droppedRoleCount = droppedRoleCount,
    )
}
