package io.legado.app.core.annotate.ranges.clip

/**
 * 裁切产出：存活旧段（保留原注 id）+ 全被覆盖留痕 + 统计。
 *
 * @param survivors 未被新高亮覆盖的旧段残余；跨章段互不相交，同章求差集后按序排列
 * @param covered 全被覆盖的旧段快照，留痕备查不静默丢弃
 * @param report 处置统计与留痕
 */
data class ClipResult(
    val survivors: List<ClipSegment>,
    val covered: List<ClipSegment>,
    val report: ClipReport,
)
