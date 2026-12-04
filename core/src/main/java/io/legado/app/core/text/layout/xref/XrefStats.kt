package io.legado.app.core.text.layout.xref

/**
 * 引文锚全链路统计：锚数、去重丢弃数、各降级/异常标记次数、平均 excerpt 长。
 *
 * 〔口径〕计数随建立、解析、重建现场同步累加，事后不回扫锚表反推；快照只读，不回写索引。
 * [clampedCount] 同时收解析钳制与重建窗口回落两类；[emptyCount] 统计被登记的空索引批次数。
 *
 * @property anchorCount 登记锚条数（含 invalid / weak，去重前口径）。
 * @property dupDropped 同位置去重丢弃条数。
 * @property invalidCount 坐标越界锚条数。
 * @property weakCount 缺稳定键的弱锚条数。
 * @property emptyCount 空索引批次次数。
 * @property clampedCount 解析钳制 + 重建窗口回落次数。
 * @property noPagingCount 分页表缺失次数。
 * @property fallbackHeadCount 重建降级章首次数。
 * @property ambiguousCount 多处命中就近取舍次数。
 * @property avgExcerptLength 登记锚 excerpt 平均长度；无锚为 0.0。
 */
data class XrefStats(
    val anchorCount: Int,
    val dupDropped: Int,
    val invalidCount: Int,
    val weakCount: Int,
    val emptyCount: Int,
    val clampedCount: Int,
    val noPagingCount: Int,
    val fallbackHeadCount: Int,
    val ambiguousCount: Int,
    val avgExcerptLength: Double,
) {

    companion object {
        /** 空统计：全零、平均长 0.0，不抛空指针。 */
        val Empty: XrefStats = XrefStats(0, 0, 0, 0, 0, 0, 0, 0, 0, 0.0)
    }
}

/**
 * 统计累加器：建立锚、登记索引、解析落点、章内重建各记一笔，收尾一次 [build] 出快照。
 * 为什么单独成器：降级标记必须随现场同步落账，事后再扫结果串反推会漏掉未命中的分支。
 */
class XrefStatsBuilder {

    private var anchorCount = 0
    private var excerptSum = 0
    private var dupDropped = 0
    private var invalidCount = 0
    private var weakCount = 0
    private var emptyCount = 0
    private var clampedCount = 0
    private var noPagingCount = 0
    private var fallbackHeadCount = 0
    private var ambiguousCount = 0

    /** 登记一条锚：记总数、excerpt 总长与 invalid / weak 分类。 */
    fun record(anchor: XrefAnchor) {
        anchorCount += 1
        excerptSum += anchor.excerpt.length
        if (anchor.invalid) invalidCount += 1 else if (anchor.weak) weakCount += 1
    }

    /** 登记一批索引：记去重丢弃数与空表标记。 */
    fun recordIndex(index: AnchorIndex) {
        dupDropped += index.dupDropped
        if (index.empty) emptyCount += 1
    }

    /** 记一次解析结果：钳制与无分页表次数。 */
    fun recordResolve(result: ResolveResult) {
        if (result.clamped) clampedCount += 1
        if (result.noPaging) noPagingCount += 1
    }

    /** 记一次重建结果：窗口回落、降级章首、多处命中次数。 */
    fun recordRebuild(result: RebuildResult) {
        if (result.clamped) clampedCount += 1
        if (result.fallbackHead) fallbackHeadCount += 1
        if (result.ambiguous) ambiguousCount += 1
    }

    /** 出只读快照；平均 excerpt 长 = 总长 / 锚数，无锚记 0.0。 */
    fun build(): XrefStats = XrefStats(
        anchorCount = anchorCount,
        dupDropped = dupDropped,
        invalidCount = invalidCount,
        weakCount = weakCount,
        emptyCount = emptyCount,
        clampedCount = clampedCount,
        noPagingCount = noPagingCount,
        fallbackHeadCount = fallbackHeadCount,
        ambiguousCount = ambiguousCount,
        avgExcerptLength = if (anchorCount == 0) 0.0 else excerptSum.toDouble() / anchorCount,
    )
}
