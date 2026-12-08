package io.legado.app.core.host.bmkdrag

/**
 * 一次拖拽输入：from 为被拖动项原索引，to 为手指当前覆盖到的索引，size 为列表长度。
 * 为什么把 size 也传进来：越界判定必须知道边界，不能靠调用方自己夹紧，否则每处口径不一。
 */
data class BmkdragInput(
    val from: Int,
    val to: Int,
    val size: Int
)

/**
 * 拖拽落位结果四态，禁 null。
 * Ready 给出目标插入位与被挤开区间；Degraded 越界夹紧；Empty 列表不足两项；Failed 非法。
 */
sealed class BmkdragResult {
    data class Ready(
        val insertAt: Int,
        val shiftedFrom: Int,
        val shiftedTo: Int,
        val noop: Boolean
    ) : BmkdragResult()

    data class Degraded(
        val insertAt: Int,
        val clampedBy: Int
    ) : BmkdragResult()

    data class Empty(
        val reasonKey: String
    ) : BmkdragResult()

    data class Failed(
        val code: Int,
        val reasonKey: String
    ) : BmkdragResult()
}

/** 指示线几何：落在哪两项之间、线在哪个坐标、是否需为让位滚动。 */
data class BmkdragIndicator(
    val gapIndex: Int,
    val lineY: Int,
    val needScroll: Boolean,
    val scrollBy: Int
)
