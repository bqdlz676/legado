package io.legado.app.core.text.layout.rebalance

/**
 * 一页的填充状态。
 *
 * 为什么只存摘要不存文本：重平衡层只动断页点，不重排字句；段号序列由 [RebalancePage]
 * 持有，本件供容量判定与孤行识别读摘要，避免每步翻全行表。
 *
 * @property linesUsed 本页已排行数；空页 0。
 * @property linesCapacity 本页容量（行）；<=0 视为无效页，下游跳过且不抛异常。
 * @property firstPara 首行段号；空页记 [EMPTY_PARA]。
 * @property lastPara 末行段号；空页记 [EMPTY_PARA]。
 */
data class PageFill(
    val linesUsed: Int,
    val linesCapacity: Int,
    val firstPara: Int,
    val lastPara: Int,
) {
    /** 无效页：容量不可信（<=0），不参与满页/余量/回拨裁决。 */
    val invalid: Boolean get() = linesCapacity <= 0

    /** 已满：有效页且占用达到容量；无效页不算满。 */
    val isFull: Boolean get() = !invalid && linesUsed >= linesCapacity

    /** 余量：还能再排几行；无效页记 0，超满页余量夹到 0。 */
    val spare: Int get() = if (invalid) 0 else (linesCapacity - linesUsed).coerceAtLeast(0)

    /** 本页是否只挂单段（非空且首尾同段）；回拨时据此判断源页能否拉出异段行。 */
    val singlePara: Boolean get() = linesUsed > 0 && firstPara == lastPara

    companion object {
        /** 空页段号哨兵：与真实段号（>=0）区分。 */
        const val EMPTY_PARA: Int = -1
    }
}

/**
 * 参与重平衡的一页：段号序列 + 容量。
 *
 * 为什么可变：回拨与均摊要在页间挪行，断页点随之移动；文本与行高由上层排好注入，
 * 本层只改段号在页间的归属，不生成、不改写任何字句。
 */
class RebalancePage(
    val capacity: Int,
    val paraIds: MutableList<Int> = mutableListOf(),
) {
    /** 摘要快照：每次读取现算，保证挪行后容量判定跟得上。 */
    val fill: PageFill
        get() = PageFill(
            linesUsed = paraIds.size,
            linesCapacity = capacity,
            firstPara = paraIds.firstOrNull() ?: PageFill.EMPTY_PARA,
            lastPara = paraIds.lastOrNull() ?: PageFill.EMPTY_PARA,
        )

    /** 页尾连续同段行数；空页 0。 */
    fun tailRun(): Int {
        if (paraIds.isEmpty()) return 0
        val tail = paraIds.last()
        var count = 0
        for (idx in paraIds.lastIndex downTo 0) {
            if (paraIds[idx] == tail) count += 1 else break
        }
        return count
    }
}
