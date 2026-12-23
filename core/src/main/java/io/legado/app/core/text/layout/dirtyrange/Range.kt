package io.legado.app.core.text.layout.dirtyrange

/**
 * 单次编辑的受影响页区间：含两端的页索引 [startPage, endPage]。
 *
 * 〔空段〕startPage < 0 表示无受影响页（空表 / 容量不可信），[span] 与 [pageIndices]
 * 均为空，不参与下游合并与作废。
 */
data class AffectedRange(
    val startPage: Int,
    val endPage: Int,
    val spillNext: Boolean = false,
    val allPages: Boolean = false,
    val noPages: Boolean = false,
    val assumed: Boolean = false,
    val invalid: Boolean = false,
) {

    /** 受影响页数；空段为 0。 */
    val span: Int
        get() = if (startPage < 0 || endPage < startPage) 0 else endPage - startPage + 1

    /** 受影响页索引；空段返空区间。 */
    val pageIndices: IntRange
        get() = if (span == 0) IntRange.EMPTY else startPage..endPage
}

/**
 * 受影响页定位：已知每页首字符偏移，编辑落在某段字符区间时，算出哪几页必须重排。
 *
 * 〔定位口径〕fromChar 所在页为起点、toChar 所在页为终点；增删字会让其后页文字整体
 * 位移，故终点后一页也要算，标 [AffectedRange.spillNext]。
 * 〔兜底口径〕起终点跨出全部页数（脏表定位跑偏）时干脆全排，标 [AffectedRange.allPages]，
 * 避免算错漏排；页表为空标 [AffectedRange.noPages]；页容量 ≤0 判不可信、回落 0 标
 * [AffectedRange.assumed]。
 */
object Range {

    /**
     * @param pages 分页表；[Page.invalid] 跳过，[Page.emptyPage] 不承接字符。
     * @param edit 归一化后的编辑。
     * @param pageCapacity 单页字符容量；≤0 视为容量事实缺失。
     * @param stats 可选计数句柄；各口径在此记账。
     */
    fun pages(
        pages: List<Page>,
        edit: Edit,
        pageCapacity: Int,
        stats: DirtyStats? = null,
    ): AffectedRange {
        stats?.recordEdit()

        if (pageCapacity <= 0) {
            // 容量事实缺失：区间算不出，返空段；不拿猜测容量硬推。
            stats?.recordAssumed()
            return AffectedRange(-1, -1, assumed = true, invalid = true)
        }

        val valid = pages.filterNot { it.invalid }
        if (pages.isEmpty() || valid.isEmpty()) {
            stats?.recordNoPages()
            return AffectedRange(-1, -1, noPages = true)
        }

        if (edit.invalid) stats?.recordInvalid()
        if (edit.clamped) stats?.recordClamped()
        if (edit.reversed) stats?.recordReversed()
        if (edit.inPlace) stats?.recordInPlace()

        // 字符跨度折算的页数超出全表：编辑区间宽过整本书，表与改动必有一坏，全排兜底。
        val charSpanPages = ((edit.toChar - edit.fromChar) / pageCapacity) + 1
        if (charSpanPages > pages.size) {
            stats?.recordAllPages()
            val whole = AffectedRange(0, pages.lastIndex, allPages = true)
            stats?.recordRangeSpan(whole.span)
            return whole
        }

        var start = locate(pages, edit.fromChar)
        var end = locate(pages, edit.toChar)
        if (end < start) {
            val swap = start
            start = end
            end = swap
        }

        val last = pages.lastIndex
        var spill = false
        if (end + 1 <= last) {
            // 后页随位移漂移：把终点后一页一并纳入，否则那页文字挤爆却不重排。
            end += 1
            spill = true
            stats?.recordSpillNext()
        }

        if (end - start + 1 > pages.size) {
            // 定位跨出全表：脏表跑偏，全排兜底，不靠局部区间猜。
            stats?.recordAllPages()
            val whole = AffectedRange(0, last, allPages = true)
            stats?.recordRangeSpan(whole.span)
            return whole
        }

        val range = AffectedRange(start, end, spillNext = spill)
        stats?.recordRangeSpan(range.span)
        return range
    }

    /**
     * 字符落在哪一页：先按包含关系查；落空钳到首 / 尾有效页，不越表、不返回 -1。
     * 无效页在本函数内跳过，回填的是原分页表口径的页索引。
     */
    private fun locate(pages: List<Page>, char: Int): Int {
        var firstValid = -1
        var lastValid = -1
        pages.forEachIndexed { i, p ->
            if (p.invalid) return@forEachIndexed
            if (firstValid < 0) firstValid = i
            lastValid = i
            if (p.contains(char)) return i
        }
        return when {
            firstValid < 0 -> -1
            char < pages[firstValid].startChar -> firstValid
            else -> lastValid
        }
    }
}
