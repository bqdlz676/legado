package io.legado.app.core.readingdeepen.wrap

/**
 * 行内断点类别（纯 JVM 封闭枚举，无逃逸口）。
 *
 * 为什么分四类：断点来源决定上层能否复用——空格断点可在排版时收缩词距，词 / 数字单元
 * 受保护整团不动，硬切断点必须事后留痕提示；混记一类会让接线层分不清该不该二次处置。
 */
enum class BreakKind {

    /** CJK / 全角字后自然断点（已过避头尾校验）。 */
    CJK_CHAR,

    /** 空格后断点：英文词之间靠空格分隔，词内不切。 */
    WORD_SPACE,

    /** 数字 + 单位整团受保护，断点只能落在整团之外。 */
    NUMBER_UNIT_PROTECTED,

    /** 无合法断点被迫按字硬切；必须留痕交上层处置。 */
    HARD_CUT,
}
