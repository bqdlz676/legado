package io.legado.app.core.host.skinbreakblank

/**
 * 兜底宿主统计快照：处理与恢复条数、拒绝数、六类分桶计数与最近类别名。
 * data class 自带 copy/equals/hashCode，统计件不手写。
 */
data class SkinBreakBlankStats(
    val handled: Int,          // 进入解析的规格数（含正常）
    val recovered: Int,       // 兜底恢复为可用值的条数
    val rejected: Int,        // 落 Empty 或 Failed 的条数
    val emptyBody: Int,       // 空鼓身桶
    val zeroFace: Int,        // 零鼓面径桶
    val negativeLength: Int,  // 负鼓长桶
    val allNan: Int,          // 全 NaN 桶
    val oversized: Int,       // 极巨桶
    val undersized: Int,      // 极微桶
    val lastKind: String      // 最近类别中文名，无记录记空串
) {
    /** 快照即自身：外部读到的就是宿主当前值。 */
    fun snapshot(): SkinBreakBlankStats = this

    /** 六桶合计；可用于自检分桶有无漏记。 */
    fun bucketTotal(): Int = emptyBody + zeroFace + negativeLength + allNan + oversized + undersized

    /** 兜底恢复率：恢复条数占已收口条数之比；无记录记零，不除零。 */
    fun recoveryRate(): Double {
        val total = handled + rejected
        return if (total == 0) 0.0 else recovered.toDouble() / total.toDouble()
    }

    /** 破损率：六桶合计占已收口条数之比；无记录记零。 */
    fun brokenRate(): Double {
        val total = handled + rejected
        return if (total == 0) 0.0 else bucketTotal().toDouble() / total.toDouble()
    }

    /** 计数最多的破损类别名；六桶全空记空串，不返回 null。 */
    fun maxBucketLabel(): String {
        val pairs = listOf(
            emptyBody to BrokenKind.EMPTY_BODY.label,
            zeroFace to BrokenKind.ZERO_FACE.label,
            negativeLength to BrokenKind.NEGATIVE_LENGTH.label,
            allNan to BrokenKind.ALL_NAN.label,
            oversized to BrokenKind.OVERSIZED.label,
            undersized to BrokenKind.UNDERSIZED.label
        )
        return pairs.maxByOrNull { it.first }?.second ?: ""
    }

    /** 空桶数量：计数为零的破损类别桶数，供面板判断覆盖是否齐全。 */
    fun emptyBucketCount(): Int = listOf(
        emptyBody, zeroFace, negativeLength, allNan, oversized, undersized
    ).count { it == 0 }

    companion object {
        /** 空态：计数全零，类别名空串，不用 null 占位。 */
        val Empty = SkinBreakBlankStats(0, 0, 0, 0, 0, 0, 0, 0, 0, "")
    }
}
