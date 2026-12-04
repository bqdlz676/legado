package io.legado.app.core.text.layout.xrefit

/**
 * 交叉引目标类别：脚注 / 页内引 / 章内引 / 类别不明。
 *
 * [UNKNOWN] 不是一种真实类别，而是录入串解析不出来时的兜底归位；归位后仍挂条目，
 * 由上层按章序就近试跳，不静默丢目标。
 */
enum class TargetKind { NOTE, PAGE, CHAPTER, UNKNOWN }

/**
 * 引用目标：一条可被注号 / 交叉引命中的落点，带类别与章页坐标。
 *
 * 〔口径〕坐标只记章 + 页；字级定位归注号自身的字偏移。类别串解析不出来时归
 * [TargetKind.UNKNOWN] 并标 [assumed]，不抛异常、不丢条目。
 */
data class Target(
    val targetId: String,
    val kind: TargetKind,
    val chapterIndex: Int,
    val pageIndex: Int,
    /** 类别串解析不出，兜底归 UNKNOWN；属录入数据待修，连线时仍按 id 参与命中。 */
    val assumed: Boolean,
    /** 只有章序、缺页序：只能退到章，落不到具体页。 */
    val chapterOnly: Boolean,
) {

    /** 无效目标：类别不明（UNKNOWN）；坐标缺页单独由 [chapterOnly] 记账。 */
    val invalid: Boolean get() = kind == TargetKind.UNKNOWN

    companion object {

        /**
         * 解析一条目标。
         *
         * @param targetId 目标反查键，与注号 noteId 对齐。
         * @param rawKind 原始类别串；大小写不敏感，识别不出归 UNKNOWN 并标 [assumed]。
         * @param chapterIndex 落点章序号（0 起）。
         * @param pageIndex 落点章内页序（0 起）；<0 且章序 ≥0 时标 [chapterOnly]。
         */
        fun parse(
            targetId: String,
            rawKind: String,
            chapterIndex: Int,
            pageIndex: Int,
        ): Target {
            val normalized = rawKind.trim().uppercase()
            val kind = when (normalized) {
                "NOTE" -> TargetKind.NOTE
                "PAGE" -> TargetKind.PAGE
                "CHAPTER" -> TargetKind.CHAPTER
                else -> TargetKind.UNKNOWN
            }
            val assumed = kind == TargetKind.UNKNOWN
            val chapterOnly = pageIndex < 0 && chapterIndex >= 0
            return Target(
                targetId = targetId,
                kind = kind,
                chapterIndex = chapterIndex,
                pageIndex = pageIndex,
                assumed = assumed,
                chapterOnly = chapterOnly,
            )
        }
    }
}
