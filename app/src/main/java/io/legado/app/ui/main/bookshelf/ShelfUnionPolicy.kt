package io.legado.app.ui.main.bookshelf

import io.legado.app.ui.motion.contract.GlyphFrame

/**
 * 书架并集策略：把 198（尺寸 / 减少动效）与 219（皮肤 / 间距）两侧并存的裁决收成纯 JVM 函数，
 * 不持有 Compose / Context / Dispatcher，可在纯 JVM 单测里直接断言。
 *
 * 口径：
 * - 网格列数沿用宿主桥推导出的 [gridSpanCount]（219 侧保留），不再退回 198 的硬编码两列；
 * - 动效三闸（前倾 / 散字 / 墨滴）任一被系统 reduce-motion 关掉即整层恒等；
 * - 书名只有一条渲染路径：逐字按帧偏移 / 透明度归位；帧缺失处帧值即恒等（与 198 原件
 *   `glyphFrames.getOrElse(index) { GlyphFrame.Identity }` 逐字同源），因此不存在"第二条降级路径"。
 */
object ShelfUnionPolicy {

    /** 物理下限：0 列渲染不出任何书，故最少 1 列；**不设上限**，宽屏该显示多少列就显示多少列。 */
    const val MIN_COLUMNS = 1

    /**
     * 网格有效列数：原样采用宿主桥推导出的列数（219 侧 `GridCells.Fixed(gridSpanCount)` 同义），
     * 仅把非正数顶到 [MIN_COLUMNS] 这一物理下限——**不做上限截断**，避免宽屏被压成 8 列。
     */
    fun effectiveGridColumns(gridSpanCount: Int): Int =
        gridSpanCount.coerceAtLeast(MIN_COLUMNS)

    /**
     * 某一动效层是否启用：系统 reduce-motion 打开（[reduceMotion] = true）时整层恒等，
     * 单闸 [gateEnabled] 关闭时同样停用；两者都放行才启用。
     */
    fun motionEnabled(reduceMotion: Boolean, gateEnabled: Boolean): Boolean =
        !reduceMotion && gateEnabled

    /**
     * 取第 [index] 字的散字帧：帧表为空 / 越界时取 [GlyphFrame.Identity]（恒等归位）。
     *
     * 这不是降级路径：198 原件副本书名即 `glyphFrames.getOrElse(index) { GlyphFrame.Identity }`，
     * 恒等帧（offset 0 / alpha 1）与"不套帧"在视觉与语义上完全等价，故全仓只保留这一条渲染路径。
     */
    fun titleFrame(index: Int, glyphFrames: List<GlyphFrame>): GlyphFrame =
        glyphFrames.getOrElse(index) { GlyphFrame.Identity }
}
