package io.legado.app.core.text.layout.orient

/**
 * 横竖切换保位置结果：新模式落点 + 钳制标记 + 切换前后页序差。
 *
 * [clamped] 为 true 表示旧坐标越界被钳到旧表末字，或新表容量不足把落点钳到新表末行末字；
 * 调用方不得再把钳制后的坐标当精确锚点回贴正文。[pageOrdinalDelta] 为新页序减旧页序，
 * 页序口径由注入的页序回调决定，本件只做差值，不定义分页边界。
 */
data class FlipResult(
    val coord: GlyphCoord,
    val clamped: Boolean,
    val pageOrdinalDelta: Int,
)

/**
 * 切换书写模式时保阅读位置：旧模式坐标 → 阅读序号 → 新模式坐标。
 *
 * 〔为什么走序号而不是镜像坐标〕横竖两套网格的行列方位互为镜像，直接镜像 x 会在行列
 * 长度不齐时错位；以扁平阅读序号为中转，「第 n 个字」在两种模式下不变，视线落点才对得上。
 * 本件不读平台状态、不做绘制，纯序号中转 + 边界钳制。
 */
object FlipKeep {

    /**
     * 保位置翻转。
     *
     * @param oldCoord 旧模式下的字坐标。
     * @param oldMode 旧书写模式。
     * @param newMode 新书写模式。
     * @param oldMap 旧模式阅读顺序表。
     * @param newMap 新模式阅读顺序表。
     * @param pageOf 坐标 → 页序回调；缺省两模式都记 0，页序口径由上层分页层注入。
     */
    fun flipPosition(
        oldCoord: GlyphCoord,
        oldMode: WritingMode,
        newMode: WritingMode,
        oldMap: OrderMap,
        newMap: OrderMap,
        pageOf: (GlyphCoord, WritingMode) -> Int = { _, _ -> 0 },
    ): FlipResult {
        // 旧坐标先归一：越界钳到旧表末字并置 clamped，避免以非法序号去中转。
        val oldRank = oldMap.readingRank(oldCoord, oldMode)
        var clamped = false
        val rank: Int
        val anchored: GlyphCoord
        if (oldRank != null) {
            rank = oldRank
            anchored = oldCoord
        } else {
            clamped = true
            rank = (oldMap.totalChars - 1).coerceAtLeast(0)
            anchored = oldMap.coordOfRank(rank, oldMode) ?: GlyphCoord(0, 0)
        }

        // 新表容量不足（行数 / 字数不够）时，序号钳到新表末行末字并置 clamped。
        val inNew = newMap.coordOfRank(rank, newMode)
        val newCoord: GlyphCoord
        if (inNew != null) {
            newCoord = inNew
        } else {
            clamped = true
            val tail = (newMap.totalChars - 1).coerceAtLeast(0)
            newCoord = newMap.coordOfRank(tail, newMode) ?: GlyphCoord(0, 0)
        }

        val oldPage = pageOf(anchored, oldMode)
        val newPage = pageOf(newCoord, newMode)
        return FlipResult(newCoord, clamped, newPage - oldPage)
    }
}
