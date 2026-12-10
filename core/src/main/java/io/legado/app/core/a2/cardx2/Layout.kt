package io.legado.app.core.a2.cardx2

/**
 * 卡片四区高度：标题 / 正文 / 署名 / 页脚。
 *
 * @param title 标题区高度
 * @param body 正文区高度
 * @param byline 署名区高度
 * @param footer 页脚区高度
 */
data class ZoneHeights(
    val title: Int,
    val body: Int,
    val byline: Int,
    val footer: Int,
)

/**
 * 布局求解结果。
 *
 * @param zones 分配后的四区高度；invalid 时归零
 * @param totalHeight 卡片可用总高
 * @param minFeasibleHeight 四区需求之和；overflow 时上层须把卡片撑到该高
 * @param overflow 总高不足以容纳四区需求
 * @param invalid 任一区高为负；布局不可用
 */
data class LayoutResult(
    val zones: ZoneHeights,
    val totalHeight: Int,
    val minFeasibleHeight: Int,
    val overflow: Boolean,
    val invalid: Boolean,
)

/**
 * 卡片布局求解器：只做高度分配与容量闸，不碰测量与绘制。
 *
 * 为什么把最小可行高单独带出：总高不足时，压缩哪一区属于展示层决策；
 * 本层只如实报告「四区需求之和」，由上层选择撑高卡片或降级正文区。
 */
object Layout {

    /**
     * 求解四区高度分配。
     *
     * @param titleH 标题区需求高
     * @param bodyH 正文区需求高
     * @param bylineH 署名区需求高
     * @param footerH 页脚区需求高
     * @param totalHeight 卡片可用总高
     */
    fun solve(
        titleH: Int,
        bodyH: Int,
        bylineH: Int,
        footerH: Int,
        totalHeight: Int,
    ): LayoutResult {
        // 区高为负属于测量链路脏数据：负高会让合计失真，直接判 invalid 不参与分配。
        if (titleH < 0 || bodyH < 0 || bylineH < 0 || footerH < 0 || totalHeight < 0) {
            return LayoutResult(
                zones = ZoneHeights(0, 0, 0, 0),
                totalHeight = totalHeight.coerceAtLeast(0),
                minFeasibleHeight = 0,
                overflow = false,
                invalid = true,
            )
        }

        val minFeasible = titleH + bodyH + bylineH + footerH
        val overflow = totalHeight < minFeasible
        return LayoutResult(
            zones = ZoneHeights(titleH, bodyH, bylineH, footerH),
            totalHeight = totalHeight,
            minFeasibleHeight = minFeasible,
            overflow = overflow,
            invalid = false,
        )
    }
}
