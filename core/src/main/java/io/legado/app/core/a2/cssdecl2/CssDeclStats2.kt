package io.legado.app.core.a2.cssdecl2

/**
 * 声明块画像只读快照。
 *
 * 为什么按形态分项计数：上层要对账「合法几条、空值推定几条、被覆盖几条、
 * 受保护分号几个、注释几条」，混在一个总数里无法定位解析支路。
 *
 * @param rounds 解析轮次
 * @param declCount 声明段总数（含非法段）
 * @param invalidCount 非法段条数
 * @param assumedCount 推定段条数（空值保留 / 注释未闭合）
 * @param clampedCount 钳制段条数（被后值覆盖的早先声明）
 * @param duplicateCount 重复属性覆盖次数
 * @param commentCount 剥离的完整注释条数
 * @param protectedSemicolonCount 括号 / 引号内未切段的分号个数
 */
data class CssDeclStats2(
    val rounds: Int,
    val declCount: Int,
    val invalidCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val duplicateCount: Int,
    val commentCount: Int,
    val protectedSemicolonCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: CssDeclStats2 = CssDeclStats2(0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            declCount: Int,
            invalidCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            duplicateCount: Int,
            commentCount: Int,
            protectedSemicolonCount: Int,
        ): CssDeclStats2 = CssDeclStats2(
            rounds = rounds,
            declCount = declCount,
            invalidCount = invalidCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            duplicateCount = duplicateCount,
            commentCount = commentCount,
            protectedSemicolonCount = protectedSemicolonCount,
        )
    }
}

/**
 * 可变累加器：块回执就地递增，取 [snapshot] 冻结一帧上报。
 * 累加器为实例私有字段，不构成全局可变状态。
 */
class CssDeclStats2Recorder {

    private var rounds = 0
    private var declCount = 0
    private var invalidCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var duplicateCount = 0
    private var commentCount = 0
    private var protectedSemicolonCount = 0

    /** 上报一篇声明块回执。 */
    fun recordDoc(doc: CssBlock2) {
        rounds++
        declCount += doc.declarations.size
        invalidCount += doc.declarations.count { it.mark == CssMark2.INVALID }
        assumedCount += doc.declarations.count { it.mark == CssMark2.ASSUMED }
        clampedCount += doc.declarations.count { it.mark == CssMark2.CLAMPED }
        duplicateCount += doc.duplicateCount
        commentCount += doc.commentCount
        protectedSemicolonCount += doc.protectedSemicolonCount
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): CssDeclStats2 = CssDeclStats2.snapshot(
        rounds = rounds,
        declCount = declCount,
        invalidCount = invalidCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        duplicateCount = duplicateCount,
        commentCount = commentCount,
        protectedSemicolonCount = protectedSemicolonCount,
    )
}
