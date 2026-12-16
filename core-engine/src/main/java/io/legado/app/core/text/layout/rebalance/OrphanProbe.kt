package io.legado.app.core.text.layout.rebalance

/**
 * 孤行命中：某页页尾挂着一段的不足阈值行。
 *
 * @property pageIndex 命中页序号（入参序，不重排）。
 * @property paraId 页尾所属段号。
 * @property tailLines 页尾连续同段行数。
 * @property minTailLines 生效阈值；输入被回落时为默认值。
 * @property clamped 输入阈值 <1，已回落 [OrphanProbe.DEFAULT_MIN_TAIL]。
 */
data class OrphanHit(
    val pageIndex: Int,
    val paraId: Int,
    val tailLines: Int,
    val minTailLines: Int,
    val clamped: Boolean,
)

/**
 * 孤行探针：只「报告」不改动。
 *
 * 口径：页尾连续同段行数落在 [1, minTailLines) 即记一条；阈值非法（<1）回落默认 2 并
 * 标 [OrphanHit.clamped]，不抛。无效页、空页跳过；末页过薄归 [EvenTail] 管，探针不拦。
 */
object OrphanProbe {

    /** 阈值回落默认值：一段至少在页尾留两行，单挂一行才判孤。 */
    const val DEFAULT_MIN_TAIL: Int = 2

    fun probe(pages: List<RebalancePage>, minTailLines: Int): List<OrphanHit> {
        val clamped = minTailLines < 1
        val threshold = if (clamped) DEFAULT_MIN_TAIL else minTailLines
        val hits = mutableListOf<OrphanHit>()
        pages.forEachIndexed { index, page ->
            val fill = page.fill
            if (fill.invalid || fill.linesUsed == 0) return@forEachIndexed
            val tail = page.tailRun()
            if (tail in 1 until threshold) {
                hits += OrphanHit(
                    pageIndex = index,
                    paraId = fill.lastPara,
                    tailLines = tail,
                    minTailLines = threshold,
                    clamped = clamped,
                )
            }
        }
        return hits
    }
}
