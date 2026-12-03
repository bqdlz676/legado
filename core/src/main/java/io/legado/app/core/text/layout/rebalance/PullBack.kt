package io.legado.app.core.text.layout.rebalance

/** 回拨处置结果状态。 */
enum class PullStatus {
    /** 按需求足额拉回。 */
    FILLED,

    /** 源页可拉量不足，只拉到上限，标 partial。 */
    PARTIAL,

    /** 无源页 / 源页仅挂该段 / 无可拉行，不动。 */
    STUCK,
}

/**
 * 单条回拨决策与实际挪行结果。
 *
 * @property targetPage 被补的孤行页序号。
 * @property sourcePage 供行的下一页序号；无源记 -1。
 * @property linesPulled 实际从源页首挪到目标页尾的行数。
 * @property status 处置状态。
 * @property paraId 涉及段号。
 */
data class PullResult(
    val targetPage: Int,
    val sourcePage: Int,
    val linesPulled: Int,
    val status: PullStatus,
    val paraId: Int,
)

/**
 * 回拨：从下一页首位往前拉同段行，填补上一页的孤行尾。
 *
 * 口径：
 *  - 只拉源页首部与目标段同段的行，遇异段即止，不跨段切。
 *  - 源页至少保留 [KEEP_MIN_LINES] 行；需求超过可拉量时只拉一部分，标 [PullStatus.PARTIAL]。
 *  - 源页仅挂该段（拉走就空页/割裂）标 [PullStatus.STUCK]，一行不动。
 *  - 挪行直接改两页段号序列；入参页序与段号序不改。
 */
object PullBack {

    /** 源页最小保留行数：回拨不许把下一页抽成空页。 */
    const val KEEP_MIN_LINES: Int = 1

    fun pullBack(
        pages: List<RebalancePage>,
        probes: List<OrphanHit>,
        maxPullLines: Int,
    ): List<PullResult> {
        val results = mutableListOf<PullResult>()
        probes.forEach { hit ->
            results += pullOne(pages, hit, maxPullLines)
        }
        return results
    }

    private fun pullOne(pages: List<RebalancePage>, hit: OrphanHit, maxPullLines: Int): PullResult {
        val target = pages.getOrNull(hit.pageIndex)
            ?: return PullResult(hit.pageIndex, -1, 0, PullStatus.STUCK, hit.paraId)
        val source = pages.getOrNull(hit.pageIndex + 1)
            ?: return PullResult(hit.pageIndex, -1, 0, PullStatus.STUCK, hit.paraId)

        val targetFill = target.fill
        val sourceFill = source.fill
        if (targetFill.invalid || sourceFill.invalid) {
            return PullResult(hit.pageIndex, hit.pageIndex + 1, 0, PullStatus.STUCK, hit.paraId)
        }
        // 源页只剩该段：拉走即空页或割裂，stuck 不动。
        if (sourceFill.singlePara && sourceFill.firstPara == hit.paraId) {
            return PullResult(hit.pageIndex, hit.pageIndex + 1, 0, PullStatus.STUCK, hit.paraId)
        }

        // 需求：补到满或上限；目标已满则无可补。
        val demand = minOf(maxPullLines.coerceAtLeast(0), targetFill.spare)
        if (demand == 0) {
            return PullResult(hit.pageIndex, hit.pageIndex + 1, 0, PullStatus.STUCK, hit.paraId)
        }

        // 源页首部同段连续行；遇异段即止，不跨段切。
        var headSame = 0
        while (headSame < source.paraIds.size && source.paraIds[headSame] == hit.paraId) headSame += 1
        val spareFromSource = (sourceFill.linesUsed - KEEP_MIN_LINES).coerceAtLeast(0)
        val pullable = minOf(headSame, spareFromSource)
        if (pullable <= 0) {
            return PullResult(hit.pageIndex, hit.pageIndex + 1, 0, PullStatus.STUCK, hit.paraId)
        }

        val pulled = minOf(demand, pullable)
        repeat(pulled) {
            target.paraIds += source.paraIds.removeAt(0)
        }
        val status = if (pulled < demand) PullStatus.PARTIAL else PullStatus.FILLED
        return PullResult(hit.pageIndex, hit.pageIndex + 1, pulled, status, hit.paraId)
    }
}
