package io.legado.app.core.articlediff.merge

/**
 * 正文合并纯 JVM 内核件：按侧优先归并、冲突段留存两侧、结果守恒校验。
 *
 * 为什么归 core：给定两侧段落与偏好后，「结果稿每段取哪边、冲突怎么留」是纯规则计算；
 * 本件不读网络 / 存储、不起线程、不读系统钟（时间只从入参 [nowMs] 来），
 * 不做段落对齐与差异区间识别（归 align / hunk 子包）。
 *
 * 〔守恒口径〕空白段不进合并；其余段落无论选边与否，原文都留在段内对应字段：
 * 一致段两侧同文各存一份；独有段存本侧；冲突段两侧原文并存。[MergeResult.conserved]
 * 用多重集合口径校验两侧段落无一被静默吞掉。
 */
object ArticleMerger {

    /**
     * 合并主入口。纯函数：不改入参；同入参两次调用段落逐字段一致。
     *
     * @param left 左侧（基准稿）段落清单；空清单合法。
     * @param right 右侧（待校稿）段落清单。
     * @param preference 冲突段选边偏好；`null` 按 [MergePreference.BOTH] 兜底
     * （最不破坏口径：两侧都留存，交人工定夺，不替用户默认选边）。
     * @param nowMs 调用方传入的时间戳毫秒；本件只留存，不自行取钟。
     */
    fun merge(
        left: List<String>,
        right: List<String>,
        preference: MergePreference?,
        nowMs: Long,
    ): MergeResult {
        val leftClean = clean(left)
        val rightClean = clean(right)
        val pref = preference ?: MergePreference.BOTH

        val segments = mutableListOf<MergedSegment>()
        val n = maxOf(leftClean.size, rightClean.size)
        for (i in 0 until n) {
            val l = leftClean.getOrNull(i)
            val r = rightClean.getOrNull(i)
            segments += when {
                l != null && r != null && l == r -> common(l)
                l != null && r == null -> leftOnly(l)
                l == null && r != null -> rightOnly(r)
                else -> conflict(requireNotNull(l), requireNotNull(r), pref)
            }
        }

        val conserved = checkConserved(leftClean, rightClean, segments)
        return MergeResult(
            segments = segments,
            conflictCount = segments.count { it.conflict },
            retainedLeftCount = segments.count { it.leftText.isNotBlank() },
            retainedRightCount = segments.count { it.rightText.isNotBlank() },
            conserved = conserved,
            nowMs = nowMs,
        )
    }

    /** 清洗：空白段剔除（不承载正文语义），其余按 trim 后文本参与合并。 */
    private fun clean(input: List<String>): List<String> =
        input.map { it.trim() }.filter { it.isNotEmpty() }

    /** 一致段：两侧同文，来源记 BOTH，无冲突。 */
    private fun common(text: String) = MergedSegment(
        source = MergedSegment.Source.BOTH,
        leftText = text,
        rightText = text,
        conflict = false,
    )

    /** 左侧独有段：只存左侧原文。 */
    private fun leftOnly(text: String) = MergedSegment(
        source = MergedSegment.Source.LEFT,
        leftText = text,
        rightText = "",
        conflict = false,
    )

    /** 右侧独有段：只存右侧原文。 */
    private fun rightOnly(text: String) = MergedSegment(
        source = MergedSegment.Source.RIGHT,
        leftText = "",
        rightText = text,
        conflict = false,
    )

    /**
     * 冲突段：按偏好定采纳来源；两侧原文都留存，冲突标记恒为 true。
     * 为什么冲突段必存两侧：选边只决定来源标记，不删除另一侧原文，守恒校验才成立。
     */
    private fun conflict(l: String, r: String, pref: MergePreference): MergedSegment {
        val source = when (pref) {
            MergePreference.LEFT_FIRST -> MergedSegment.Source.LEFT
            MergePreference.RIGHT_FIRST -> MergedSegment.Source.RIGHT
            MergePreference.BOTH -> MergedSegment.Source.BOTH
        }
        return MergedSegment(source = source, leftText = l, rightText = r, conflict = true)
    }

    /**
     * 守恒校验：两侧清洗后段落的多重集合，须分别等于段内左 / 右字段留存的多重集合。
     * 用计数映射而非集合：重复段落按条数核对，避免重复段被去重后漏检。
     */
    private fun checkConserved(
        left: List<String>,
        right: List<String>,
        segments: List<MergedSegment>,
    ): Boolean {
        val leftBag = left.groupingBy { it }.eachCount()
        val rightBag = right.groupingBy { it }.eachCount()
        val segLeftBag = segments.mapNotNull { it.leftText.takeIf(String::isNotBlank) }
            .groupingBy { it }.eachCount()
        val segRightBag = segments.mapNotNull { it.rightText.takeIf(String::isNotBlank) }
            .groupingBy { it }.eachCount()
        return leftBag == segLeftBag && rightBag == segRightBag
    }
}
