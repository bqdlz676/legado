package io.legado.app.core.a2.rubyx2

/**
 * 注音排版：正文与注音上下两行，注音宽超正文标 overflow 收窄；无注音标 plain。
 *
 * 为什么宽度按码元数估而不是取字体度量：纯 JVM 内核拿不到渲染层字宽表，CJK 全角、
 * 拉丁半角与拼音调号在此层都无法精确测量；这里只钉死「注音是否宽过本字列」的骨架
 * 判据，真实字宽表挂接后只替换 [rubyWidth] 一处口径，两行排版逻辑不动。
 */

/**
 * 待排版的单字槽位。
 *
 * @param base 正文字
 * @param ruby 注音；null 表示该字无注音（plain），空串与 null 同按无注音处理
 */
data class RubySlot(val base: Char, val ruby: String?)

/**
 * 排版后的单字行回执。
 *
 * @param base 正文字
 * @param ruby 收窄后留在行上的注音；plain 位为空串
 * @param overflow 注音宽过本字列，需收窄处理
 * @param plain 该字无注音
 */
data class RubyRow(
    val base: Char,
    val ruby: String,
    val overflow: Boolean,
    val plain: Boolean,
)

/**
 * 整段注音排版结果。
 *
 * @param rows 逐字排版回执，顺序与入参一致
 * @param baseLine 正文行串
 * @param rubyLine 注音行串；plain 位留空占位
 * @param overflowCount 超宽需收窄的槽位数
 * @param plainCount 无注音的槽位数
 */
data class RubyLayoutResult(
    val rows: List<RubyRow>,
    val baseLine: String,
    val rubyLine: String,
    val overflowCount: Int,
    val plainCount: Int,
)

/**
 * 注音排版器：逐字判 plain / overflow，凑出正文行与注音行。
 *
 * 为什么超宽只标记不在本层截断注音：收窄字号、压缩调号属于渲染层决策，内核层截断
 * 会丢掉原始注音；留 overflow 标记交上层按字宽表收窄，原文仍在回执里可回查。
 */
object RubyLayout {

    /** 本字列宽：一个汉字占一列 em 位。 */
    private const val BASE_COLUMN = 1

    /**
     * 排版一组槽位；空入参返空结果，不产占位行。
     */
    fun compose(slots: List<RubySlot>): RubyLayoutResult {
        val rows = slots.map { slot -> rowOf(slot) }
        return RubyLayoutResult(
            rows = rows,
            baseLine = rows.joinToString("") { it.base.toString() },
            rubyLine = rows.joinToString(" ") { it.ruby },
            overflowCount = rows.count { it.overflow },
            plainCount = rows.count { it.plain },
        )
    }

    /** 单字分流：无注音 plain；有注音再判是否超本字列宽。 */
    private fun rowOf(slot: RubySlot): RubyRow {
        val ruby = slot.ruby?.trim()
        if (ruby.isNullOrEmpty()) {
            return RubyRow(slot.base, ruby = "", overflow = false, plain = true)
        }
        val overflow = rubyWidth(ruby) > BASE_COLUMN
        return RubyRow(slot.base, ruby, overflow = overflow, plain = false)
    }

    /** 注音显示宽口径：码元长度；接字体宽度表时只改这一处。 */
    private fun rubyWidth(ruby: String): Int = ruby.length
}
