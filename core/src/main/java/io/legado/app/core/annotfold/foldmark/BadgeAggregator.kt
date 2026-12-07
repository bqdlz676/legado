package io.legado.app.core.annotfold.foldmark

/**
 * 徽标聚合产出：页级徽标清单 + 统计留痕。
 *
 * @param badges 输出徽标，按章序、页序、首落点、首 id 升序（确定性排序）
 * @param report 处置统计与留痕
 */
data class BadgeOutcome(
    val badges: List<FoldBadge>,
    val report: BadgeReport,
)

/**
 * 折叠标记 → 页级徽标聚合纯规则内核（纯 JVM，零平台依赖）。
 *
 * 为什么归 core：一页多处折叠在展示层只落一枚徽标，「哪些标记并到一枚、计数多少、
 * 哪些脏标记剔除」是给定落位清单后的纯规则计算；不读时钟、不读全局状态、不持视图。
 *
 * 〔口径冻结〕
 * - 分组键 = (chapterIndex, pageIndex)：跨章不并、同章不同页不并。
 * - 脏标记剔除留痕：章序 < 0、页序 < 0、落点 < 0、markId 空白，一律不进聚合。
 * - 重复 markId：首现保留，后续同 id 判重剔除留痕，避免同一批注在徽标里双计。
 * - 徽标内清单保持入参先后；徽标间按章序、页序、首落点、首 id 稳定排序。
 */
object BadgeAggregator {

    /**
     * 聚合入口：脏标记剔除 → 按章页分组 → 组内保序 → 组间确定性排序。
     *
     * @param marks 入参标记清单；空表出空结果，不抛运行时异常
     */
    fun aggregate(marks: List<FoldMark>): BadgeOutcome {
        val traces = mutableListOf<MarkTrace>()
        var invalid = 0
        val seenIds = mutableSetOf<String>()
        val valid = mutableListOf<FoldMark>()

        for (mark in marks) {
            // 脏章序：章节序号 < 0 无对应正文，剔除留痕。
            if (mark.chapterIndex < 0) {
                invalid++
                traces += MarkTrace(mark.chapterIndex, mark.pageIndex, mark.markId, "章节序号越界（<0），剔除留痕")
                continue
            }
            // 脏页号：页序号 < 0 无对应版面，剔除留痕。
            if (mark.pageIndex < 0) {
                invalid++
                traces += MarkTrace(mark.chapterIndex, mark.pageIndex, mark.markId, "页序号越界（<0），剔除留痕")
                continue
            }
            // 脏落点：字位 < 0 不吸附任何字，剔除留痕。
            if (mark.anchorOffset < 0) {
                invalid++
                traces += MarkTrace(mark.chapterIndex, mark.pageIndex, mark.markId, "落点下标为负，剔除留痕")
                continue
            }
            // 空身份：markId 空白无法回显批注身份，剔除留痕。
            if (mark.markId.isBlank()) {
                invalid++
                traces += MarkTrace(mark.chapterIndex, mark.pageIndex, mark.markId, "标记 id 空白，剔除留痕")
                continue
            }
            // 重复 id：同一批注重复落位只留首现，后续判重剔除。
            if (!seenIds.add(mark.markId)) {
                invalid++
                traces += MarkTrace(mark.chapterIndex, mark.pageIndex, mark.markId, "重复 markId，保留首现")
                continue
            }
            valid += mark
        }

        // 分组键 = 章 + 页；跨章、跨页绝不并枚徽标。
        val grouped = valid.groupBy { it.chapterIndex to it.pageIndex }
        val badges = grouped.map { (key, group) ->
            val (chapter, page) = key
            FoldBadge(
                chapterIndex = chapter,
                pageIndex = page,
                count = group.size,
                firstOffset = group.first().anchorOffset,
                markIds = group.map { it.markId },
                offsets = group.map { it.anchorOffset },
            )
        }.sortedWith(
            compareBy({ it.chapterIndex }, { it.pageIndex }, { it.firstOffset }, { it.markIds.firstOrNull() ?: "" }),
        )

        val report = BadgeReport(
            inputCount = marks.size,
            badgeCount = badges.size,
            collapsedMarks = valid.size - badges.size,
            invalidDropped = invalid,
            traces = traces,
        )
        return BadgeOutcome(badges, report)
    }
}
