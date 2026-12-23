package io.legado.app.core.articlediff.align

/**
 * 段落级对齐结果：配对清单 + 空段跳过 / 超长截断 / 规模封顶留痕。
 *
 * 为什么留痕计数：空段、截断、封顶都是「对输入做了取舍」，必须可回源核对，
 * 不能静默吞掉；接线层据此判断结果是否需要人工复核。
 *
 * @property pairs 对齐配对清单，顺序即两侧阅读顺序。
 * @property skippedEmptyLeft 左侧被跳过的空白段条数（纯空白不计入对齐）。
 * @property skippedEmptyRight 右侧被跳过的空白段条数。
 * @property truncatedCount 因超长截断保护被截短的段落条数。
 * @property capped 是否触发段落规模上限兜底（见 [ArticleAligner.MAX_PARAGRAPHS]）。
 * @property nowMs 调用方传入的时间戳毫秒；本件不读系统钟，只留存。
 */
data class AlignResult(
    val pairs: List<AlignPair>,
    val skippedEmptyLeft: Int,
    val skippedEmptyRight: Int,
    val truncatedCount: Int,
    val capped: Boolean,
    val nowMs: Long,
) {
    /** 两侧逐字相等的配对条数。 */
    val matchedCount: Int get() = pairs.count { it.matched }

    /** 左侧独有条数（右侧无对应段）。 */
    val leftOnlyCount: Int get() = pairs.count { it.rightIndex < 0 }

    /** 右侧独有条数（左侧无对应段）。 */
    val rightOnlyCount: Int get() = pairs.count { it.leftIndex < 0 }
}
