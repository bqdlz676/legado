package io.legado.app.core.articlediff.merge

/**
 * 正文合并结果：段落清单 + 冲突 / 留存计数 + 守恒校验标记。
 *
 * 为什么带守恒校验：合并最容易发生的事故是「某一侧段落被静默吞掉」；
 * [conserved] 校验两侧非空段落是否全部出现在段内对应字段，不守恒则交接线层复核。
 *
 * @property segments 合并后段落清单，顺序即阅读顺序。
 * @property conflictCount 冲突段条数（两侧同位不同文）。
 * @property retainedLeftCount 段内留存了左侧原文的条数。
 * @property retainedRightCount 段内留存了右侧原文的条数。
 * @property conserved 两侧非空段落是否全部留存（多重集合口径）。
 * @property nowMs 调用方传入的时间戳毫秒；本件不读系统钟，只留存。
 */
data class MergeResult(
    val segments: List<MergedSegment>,
    val conflictCount: Int,
    val retainedLeftCount: Int,
    val retainedRightCount: Int,
    val conserved: Boolean,
    val nowMs: Long,
)
