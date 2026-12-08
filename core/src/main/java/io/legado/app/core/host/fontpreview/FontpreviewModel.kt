package io.legado.app.core.host.fontpreview

/**
 * 预览行装配域模型（纯 JVM 整数）。
 * 按当前字号与行距折算一屏几行几字，并给出示例文本截断点；不触平台度量与系统时钟。
 */

/** 宿主四态：Ready 装配完成；Degraded 出现过越界回落；Empty 尚未拿到版面；Failed 不变量被破坏。 */
enum class FontpreviewStage { Ready, Degraded, Empty, Failed }

/** 最近一次事件处置标记。 */
enum class FontpreviewMark { PLAIN, INVALID,

    /** 预留，尚未接线：字号/倍数越界回落默认当前只累加 fallbackCount，未置本标记。 */
    FALLBACK, REJECTED, TRUNCATED, EMPTY_TEXT
}

/** 预览装配常量与折算单一源。 */
object FontpreviewSpec {
    const val MIN_SIZE_X10: Int = 100
    const val MAX_SIZE_X10: Int = 320
    const val DEFAULT_SIZE_X10: Int = 180
    const val MIN_RATIO_X100: Int = 100
    const val MAX_RATIO_X100: Int = 240
    const val DEFAULT_RATIO_X100: Int = 170

    /** 每行字数：widthPx*10/sizeX10，整数截断。 */
    fun charsPerLine(sizeX10: Int, widthPx: Int): Int = widthPx * 10 / sizeX10

    /** 行高像素：字号 sp × 倍数 / 100，整数截断。 */
    fun lineHeightPx(sizeX10: Int, ratioX100: Int): Int {
        val sizeSp = sizeX10 / 10
        return sizeSp * ratioX100 / 100
    }

    /** 一屏行数：pageHeightPx / 行高，整数截断。 */
    fun linesPerPage(pageHeightPx: Int, lineHeightPx: Int): Int = pageHeightPx / lineHeightPx

    /** 截断点：容量与文本长度取小。 */
    fun cutIndex(textLength: Int, capacityChars: Int): Int =
        if (textLength < capacityChars) textLength else capacityChars
}

/**
 * 预览快照（不可变，外部只读）。
 * @property sizeX10 生效字号 x10。
 * @property ratioX100 生效行距倍数 x100。
 * @property charsPerLine 每行字数。
 * @property linesPerPage 一屏行数。
 * @property capacityChars 一屏可容总字数。
 * @property cutIndex 示例文本截断点（含）。
 * @property previewText 截断后的预览文本。
 */
data class FontpreviewState(
    val sizeX10: Int,
    val ratioX100: Int,
    val charsPerLine: Int,
    val linesPerPage: Int,
    val capacityChars: Int,
    val cutIndex: Int,
    val previewText: String,
)

/** 事件封闭集合：迁移规则收口在 [FontpreviewHost]。 */
sealed interface FontpreviewEvent {
    /** 一次装配：字号、倍数、版面宽高与示例文本一并由入参携带。 */
    data class Assemble(
        val sizeX10: Int,
        val ratioX100: Int,
        val pageWidthPx: Int,
        val pageHeightPx: Int,
        val text: String,
    ) : FontpreviewEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : FontpreviewEvent
}
