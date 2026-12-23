package io.legado.app.core.articlediff.merge

/**
 * 冲突段合并偏好：两侧同位置文本不同时取哪一侧进结果稿。
 *
 * 为什么由调用方传偏好：合并取舍是用户 / 接线层口径，内核不替用户拍板；
 * 无论取哪一侧，另一侧原文都留存段内备查（见 [MergedSegment.rightText]），不丢弃。
 */
enum class MergePreference {
    /** 冲突段优先取左侧（基准稿）；右侧原文留存备查。 */
    LEFT_FIRST,

    /** 冲突段优先取右侧（待校稿）；左侧原文留存备查。 */
    RIGHT_FIRST,

    /** 冲突段两侧原文都留存，交人工定夺；不自动选边。 */
    BOTH,
}
