package io.legado.app.core.articlediff.merge

/**
 * 合并结果单段：采纳来源、两侧原文与冲突标记。
 *
 * 为什么冲突段仍留存两侧原文：合并不许静默丢段；即使偏好选了一侧，
 * 另一侧原文也留在对应字段里可回源核对，结果守恒口径见 [ArticleMerger]。
 *
 * @property source 本段采纳来源，见 [Source]。
 * @property leftText 左侧原文；本段无左侧内容时为空串。
 * @property rightText 右侧原文；本段无右侧内容时为空串。
 * @property conflict 是否为两侧同位不同文的冲突段。
 */
data class MergedSegment(
    val source: Source,
    val leftText: String,
    val rightText: String,
    val conflict: Boolean,
) {
    /** 段采纳来源。 */
    enum class Source {
        /** 仅左侧。 */
        LEFT,

        /** 仅右侧。 */
        RIGHT,

        /** 两侧共有（一致）或两侧并存待裁（冲突 + BOTH 偏好）。 */
        BOTH,
    }
}
