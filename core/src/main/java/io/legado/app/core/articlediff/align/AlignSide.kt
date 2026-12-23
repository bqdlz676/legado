package io.legado.app.core.articlediff.align

/**
 * 比对两侧标识。
 *
 * 为什么单列枚举：对齐 / 差异 / 合并三件都要反复引用「这一段来自哪一侧」，
 * 用枚举比裸字符串稳，避免左右写反后无法回源；侧别只标来源，不代表优劣。
 */
enum class AlignSide {
    /** 基准稿（通常为本地旧稿）。 */
    LEFT,

    /** 待校稿（通常为远端 / 新导入稿）。 */
    RIGHT,
}
