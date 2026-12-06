package io.legado.app.core.annotate.ranges.palette

/**
 * 高亮类型语义常量（色阶选择键，不是颜色值）。
 *
 * 为什么只存类型键：色值随主题 / 深色模式变化，core 层只约定「这是哪一类高亮」，
 * 具体 RGB 由接线层按 token 名解析；本层不碰 android 色值、不写死颜色。
 */
object HighlightKind {
    /** 重点划线：正文关键句。 */
    const val MARK: String = "mark"

    /** 下划线：次要标记。 */
    const val UNDERLINE: String = "underline"

    /** 荧光笔：整段涂划。 */
    const val PENCIL: String = "pencil"

    /** 存疑：待核对的段落。 */
    const val QUESTION: String = "question"

    /** 待办：后续要处理。 */
    const val TODO: String = "todo"

    /** 旁注：配合批注使用的标记。 */
    const val NOTE: String = "note"

    /** 兜底：未知 / 空类型统一落此键。 */
    const val FALLBACK: String = "fallback"

    /** 全部已知类型键（确定性顺序，供枚举 / 校验遍历）。 */
    val KNOWN: List<String> = listOf(MARK, UNDERLINE, PENCIL, QUESTION, TODO, NOTE)
}
