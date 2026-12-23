package io.legado.app.core.compute.card

/**
 * 为什么需要它：导出图必须先定像素尺寸，超长摘录还需要一份可落卡的兜底裁切策略；本件给出
 * 三档预设的实际像素宽高（整数，按基准宽推算），并把超长段落序列截到可容纳段数、末段补
 * 省略号。纯数据策略，不碰文件系统、不读屏幕密度、不做位图缩放。
 */

/** 段落裁切结果（不可变）。 */
data class ClampedText(
    /** 裁切后段落序列；未超限时与入参同序同内容。 */
    val paragraphs: List<String>,
    /** 是否发生裁切；`true` 时末段已追加省略号。 */
    val clamped: Boolean,
)

/** 预设尺寸推算与超长段落裁切入口。 */
object CardCrop {

    /** 截断省略号：与 host 摘录卡口径一致，单字符。 */
    const val ELLIPSIS: String = "…"

    /**
     * 按基准宽（px）推算预设像素尺寸。
     * @param preset 宽高比预设。
     * @param baseWidthPx 基准卡宽（px）；非正当量按 1 兜底，避免除零与负尺寸。
     * @return `(宽, 高)`，整数 px。
     */
    fun sizeOf(preset: CardPreset, baseWidthPx: Int): Pair<Int, Int> {
        val w = baseWidthPx.coerceAtLeast(1)
        return when (preset) {
            CardPreset.Square1x1 -> w to w
            CardPreset.Portrait3x4 -> w to w * 4 / 3
            CardPreset.Long1x2 -> w to w * 2
        }
    }

    /**
     * 超长段落裁切：保留前 [maxParagraphs] 段；超出则末段追加省略号标记。
     * 入参不被改写；空表原样返回空表。
     * @param paragraphs 原段落序列（按出现顺序）。
     * @param maxParagraphs 单卡可容纳段数；非正当量按 1 兜底。
     */
    fun clampParagraphs(paragraphs: List<String>, maxParagraphs: Int): ClampedText {
        val limit = maxParagraphs.coerceAtLeast(1)
        if (paragraphs.size <= limit) return ClampedText(paragraphs, false)
        val kept = paragraphs.take(limit).toMutableList()
        kept[limit - 1] = kept.last() + ELLIPSIS
        return ClampedText(kept, true)
    }
}
