package io.legado.app.core.host.oiljarblank

/**
 * 兜底统计件：承载处理条数、恢复条数与六类情形各自命中次数。
 * 不可变 data class，字段可穷举、可直接断言。
 */
data class OiljarblankStats(
    val handledCount: Int,
    val recoveredCount: Int,
    val emptyTroughCount: Int,
    val zeroWedgeCount: Int,
    val negativeLayerCount: Int,
    val allNanCount: Int,
    val oversizedCount: Int,
    val tinyCount: Int,
    val lastCase: BlankCase?,
    val snapshotAtMs: Long
) {
    /** 产出当前快照本身：data class 不可变，snapshot 即自身。 */
    fun snapshot(): OiljarblankStats = this

    /** 六类命中合计：用于核对恢复条数是否对得上分情形计数。 */
    fun recoveredByCase(): Int = emptyTroughCount + zeroWedgeCount + negativeLayerCount +
        allNanCount + oversizedCount + tinyCount

    /** 恢复占比：兜底条数 / 总处理条数；总条数为零时取 0.0，避免除零。 */
    fun recoveredRatio(): Double {
        if (handledCount <= 0) return 0.0
        return recoveredCount.toDouble() / handledCount.toDouble()
    }

    companion object {
        /** 空统计：尚未处理入参时使用，计数全零、最近情形为空。 */
        val Empty: OiljarblankStats = OiljarblankStats(
            handledCount = 0,
            recoveredCount = 0,
            emptyTroughCount = 0,
            zeroWedgeCount = 0,
            negativeLayerCount = 0,
            allNanCount = 0,
            oversizedCount = 0,
            tinyCount = 0,
            lastCase = null,
            snapshotAtMs = 0L
        )
    }
}
