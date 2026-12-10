package io.legado.app.ui.components

import kotlin.math.max

/**
 * WB282 · 页签条选中项滚动居中偏移解析器（纯函数状态机，零平台依赖、不持有可变状态、
 * 同输入幂等）。
 *
 * 为什么存在：把 [TabStripCenterState] 各终态之间的编排规则从接线层抽成可单测纯逻辑：
 * 入口按固定序拒绝视口非法 / 内边距间距非法 / 空条 / 负宽 / 索引越界；合法输入先判总宽是否
 * 一屏放得下，再按选中页签几何中心对到视口中心算理想偏移，越过两端则夹取到首端 / 末端。
 *
 * 确定性口径：同一输入两次调用逐字段一致；入参不被修改，输出快照不可变；不读时钟、不抛业务
 * 运行时异常；不 import `android.*` / `androidx.*`。宽度、内边距、间距全部由入参传入，
 * 本件不自持 dp / px 规格常量。
 */
object TabStripCenterResolver {

    /**
     * 判定入口：页签宽度 + 视口宽 + 选中索引（+ 内边距 / 间距）→ 判定终态。
     *
     * @param tabWidths 各页签宽（px）。
     * @param viewportWidth 视口宽（px）。
     * @param selectedIndex 选中页签索引。
     * @param leadingPadding 条带首端内边距（px），默认 0 为算术恒等默认，非规格取值。
     * @param trailingPadding 条带末端内边距（px），默认同上。
     * @param tabGap 相邻页签间距（px），默认同上。
     * @return [TabStripCenterState.Resolved] / [TabStripCenterState.Rejected] 之一。
     */
    fun resolve(
        tabWidths: List<Int>,
        viewportWidth: Int,
        selectedIndex: Int,
        leadingPadding: Int = 0,
        trailingPadding: Int = 0,
        tabGap: Int = 0,
    ): TabStripCenterState {
        // ① 视口几何非法：居中基准不存在，入口即拒，不按 1px 就近兜底。
        if (viewportWidth <= 0) {
            return TabStripCenterState.Rejected(
                TabStripCenterRejectReason.VIEWPORT_INVALID,
                "视口宽非法：$viewportWidth；须为正值，不就近夹取到 1px",
            )
        }
        // ② 内边距 / 间距非法：负边距会让几何坐标整体错位，入口即拒。
        if (leadingPadding < 0 || trailingPadding < 0 || tabGap < 0) {
            return TabStripCenterState.Rejected(
                TabStripCenterRejectReason.INSET_INVALID,
                "内边距或间距为负：首=$leadingPadding，末=$trailingPadding，间距=$tabGap；" +
                    "均须非负",
            )
        }
        // ③ 空条：无选中对象，不按空条静默出 0 偏移。
        if (tabWidths.isEmpty()) {
            return TabStripCenterState.Rejected(
                TabStripCenterRejectReason.EMPTY_TABS,
                "页签数为 0；须至少传入一个页签宽度",
            )
        }
        // ④ 负宽：几何宽度不可计算，不夹到 0。
        tabWidths.forEachIndexed { index, width ->
            if (width < 0) {
                return TabStripCenterState.Rejected(
                    TabStripCenterRejectReason.NEGATIVE_TAB_WIDTH,
                    "第 $index 个页签宽为负：$width；须非负",
                )
            }
        }
        // ⑤ 索引越界：索引侧不就近夹到首 / 末页签，显式拒绝。
        if (selectedIndex < 0 || selectedIndex >= tabWidths.size) {
            return TabStripCenterState.Rejected(
                TabStripCenterRejectReason.INDEX_OUT_OF_RANGE,
                "选中索引越界：$selectedIndex；页签数 ${tabWidths.size}，合法区间 " +
                    "0..${tabWidths.size - 1}",
            )
        }

        val contentWidth = contentWidth(tabWidths, leadingPadding, trailingPadding, tabGap)
        val maxOffset = max(0, contentWidth - viewportWidth)

        // ⑥ 总宽不足一屏：条带不滚动，偏移恒为 0（确定序，不因选中末签而产生偏移）。
        if (contentWidth <= viewportWidth) {
            val left = leftEdge(tabWidths, selectedIndex, leadingPadding, tabGap)
            val right = left + tabWidths[selectedIndex]
            return TabStripCenterState.Resolved(
                selectedIndex = selectedIndex,
                offset = 0,
                fit = TabStripFit.FITS_VIEWPORT,
                viewportWidth = viewportWidth,
                contentWidth = contentWidth,
                selectedLeft = left,
                selectedRight = right,
                maxOffset = 0,
            )
        }

        val left = leftEdge(tabWidths, selectedIndex, leadingPadding, tabGap)
        val right = left + tabWidths[selectedIndex]
        // 中心取整数除法（向下取整）；视口中心同口径，两次调用口径固定一致。
        val selectedCenter = left + tabWidths[selectedIndex] / 2
        val desired = selectedCenter - viewportWidth / 2

        val fit: TabStripFit
        val offset: Int
        when {
            desired <= 0 -> {
                fit = TabStripFit.EDGE_START
                offset = 0
            }
            desired >= maxOffset -> {
                fit = TabStripFit.EDGE_END
                offset = maxOffset
            }
            else -> {
                fit = TabStripFit.CENTERED
                offset = desired
            }
        }

        return TabStripCenterState.Resolved(
            selectedIndex = selectedIndex,
            offset = offset,
            fit = fit,
            viewportWidth = viewportWidth,
            contentWidth = contentWidth,
            selectedLeft = left,
            selectedRight = right,
            maxOffset = maxOffset,
        )
    }

    /**
     * 事件归约：本状态机无内存态，忽略上一态，按事件输入重算；非法输入落拒绝态。
     *
     * @param state 上一态（本件不读取，仅为对齐状态机归约口径保留形参）。
     * @param event 判定事件。
     */
    fun reduce(
        state: TabStripCenterState,
        event: TabStripCenterEvent.Select,
    ): TabStripCenterState = resolve(
        tabWidths = event.tabWidths,
        viewportWidth = event.viewportWidth,
        selectedIndex = event.selectedIndex,
        leadingPadding = event.leadingPadding,
        trailingPadding = event.trailingPadding,
        tabGap = event.tabGap,
    )

    /** 条带内容总宽：首内边距 + 各页签宽 + 相邻间距 + 末内边距。 */
    private fun contentWidth(
        tabWidths: List<Int>,
        leadingPadding: Int,
        trailingPadding: Int,
        tabGap: Int,
    ): Int = leadingPadding + trailingPadding +
        tabWidths.sum() + tabGap * (tabWidths.size - 1)

    /** 第 [index] 个页签左缘在内容坐标中的 px：首内边距 + 前缀页签宽 + 前缀间距。 */
    private fun leftEdge(
        tabWidths: List<Int>,
        index: Int,
        leadingPadding: Int,
        tabGap: Int,
    ): Int {
        val prefixWidth = tabWidths.subList(0, index).sum()
        return leadingPadding + prefixWidth + tabGap * index
    }
}
