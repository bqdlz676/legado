package io.legado.app.core.annotfold.foldmark

/**
 * 折叠徽标：同一页内多处折叠标记聚合后的单点展示单元（不可变纯数据）。
 *
 * 为什么一页一徽标：阅读页边角只放一枚折叠入口，页内多条折叠标记不再各自占落点；
 * 徽标保留计数与原始落点清单，供上层展开面板逐一定位。
 *
 * @param chapterIndex 徽标所属章节序号
 * @param pageIndex 徽标所属页序号
 * @param count 本徽标收纳的标记条数（= markIds.size，兜底恒等）
 * @param firstOffset 组内首个落点字位；徽标在页内的吸附位置取它，确定性可复核
 * @param markIds 收纳的标记 id 清单，保持入参先后顺序（不排序，保身份溯源）
 * @param offsets 与 markIds 一一对应的落点字位清单
 */
data class FoldBadge(
    val chapterIndex: Int,
    val pageIndex: Int,
    val count: Int,
    val firstOffset: Int,
    val markIds: List<String>,
    val offsets: List<Int>,
) {
    /** 计数与清单长度是否一致；不一致说明聚合过程丢身份，属内部不变量被破坏。 */
    val countMatches: Boolean get() = count == markIds.size && count == offsets.size
}
