package io.legado.app.core.a2.listmk2

/**
 * listmk2 统计画像只读快照：块数、条目数、有序 / 无序、松散 / 嵌套 / 混用计数与三态分桶。
 *
 * 为什么有序与无序、松散与嵌套分列：上层对账要分清「编号列表还是符号列表」
 * 「条目间是否断空行」「有没有子级」，四类信号各指不同的排版动作。
 *
 * @param rounds            入账轮次（每上报一个列表块记一轮）
 * @param blockCount       累计列表块数
 * @param itemCount        累计条目数
 * @param orderedCount      累计有序条目数
 * @param unorderedCount    累计无序条目数
 * @param looseCount        累计松散块数
 * @param nestedCount      累计嵌套条目数（层级 > 0）
 * @param mixedBulletCount  累计符号混用块数
 * @param assumedCount      推定态块数
 * @param clampedCount      钳制态块数
 * @param invalidCount      非法态块数
 */
data class List2Stats2(
    val rounds: Int,
    val blockCount: Int,
    val itemCount: Int,
    val orderedCount: Int,
    val unorderedCount: Int,
    val looseCount: Int,
    val nestedCount: Int,
    val mixedBulletCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: List2Stats2 = List2Stats2(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：列表块回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；标记识别 / 层级换算 / 松紧判定归 [ListKernel2]。
 */
class List2Stats2Recorder {

    private var rounds = 0
    private var blocks = 0
    private var items = 0
    private var ordered = 0
    private var unordered = 0
    private var loose = 0
    private var nested = 0
    private var mixed = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    private fun bump(mark: List2Mark2) {
        when (mark) {
            List2Mark2.ASSUMED -> assumed++
            List2Mark2.CLAMPED -> clamped++
            List2Mark2.INVALID -> invalid++
            List2Mark2.PLAIN -> Unit
        }
    }

    /** 上报一个列表块回执。 */
    fun record(block: ListBlock2) {
        rounds++
        blocks++
        items += block.items.size
        ordered += block.items.count { it.marker.kind == MarkerKind2.ORDERED }
        unordered += block.items.count { it.marker.kind == MarkerKind2.UNORDERED }
        if (block.tightness == Tightness2.LOOSE) loose++
        nested += block.items.count { it.marker.level > 0 }
        if (block.mixedBullets) mixed++
        bump(block.mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): List2Stats2 = List2Stats2(
        rounds = rounds,
        blockCount = blocks,
        itemCount = items,
        orderedCount = ordered,
        unorderedCount = unordered,
        looseCount = loose,
        nestedCount = nested,
        mixedBulletCount = mixed,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}
