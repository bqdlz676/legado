package io.legado.app.core.a2.sort2

/**
 * 排序域三态判定。
 *
 * 为什么独立成 sealed：每次排序都要区分「键序有效采用」「缺失键按兜底位置落位」「比较器
 * 组合非法原样返回」，上层按分支处理；封成 sealed 后穷举编译期可查。
 */
sealed interface Sort2Verdict {

    /** 键序有效，排序结果按比较器落位。 */
    object Assumed : Sort2Verdict

    /** 存在缺失键，已按 missingLast 兜底位置落位。 */
    object Clamped : Sort2Verdict

    /** 键序组合非法（空键表 / 重名键），原序返回，口径不可信。 */
    object Invalid : Sort2Verdict
}

/**
 * 一条排序键。
 *
 * @param name 行内字段名，对应行 Map 的键
 * @param descending 是否降序；false 为升序
 * @param missingLast 缺失键是否排到末尾；false 排到开头
 */
data class SortKey(
    val name: String,
    val descending: Boolean,
    val missingLast: Boolean,
)

/**
 * 一次多键排序结果。
 *
 * @param rows 排序后的行序列（保持稳定排序语义）
 * @param comparisons 比较器实际触发的比较次数
 * @param missingSlots 缺失键槽位数（行 × 键中取值空白的次数）
 * @param verdict 三态判定
 */
data class SortOutcome(
    val rows: List<Map<String, String>>,
    val comparisons: Int,
    val missingSlots: Int,
    val verdict: Sort2Verdict,
)

/**
 * 多键稳定排序器：按键序逐键比较，缺失键走兜底位置，中文按 Unicode 码点序确定比较。
 *
 * 为什么不引拼音 / 笔画字典：core 层要求零平台零外部依赖，读音与字形序属数据资产，应由
 * 上层数据包挂接；本件只保证码点序确定可复现，不承诺字典序口径。
 */
object MultiKeySorter {

    /**
     * 对 [rows] 按 [keys] 排序。
     *
     * @param rows 待排序行，每行是字段名到文本的映射
     * @param keys 排序键序列，优先级按序列从前到后
     */
    fun sort(rows: List<Map<String, String>>, keys: List<SortKey>): SortOutcome {
        val resolved = OrderResolver.resolve(keys)
        if (!resolved.valid) {
            return SortOutcome(
                rows = rows,
                comparisons = 0,
                missingSlots = 0,
                verdict = Sort2Verdict.Invalid,
            )
        }

        var comparisons = 0
        var missingSlots = 0
        var sawMissing = false

        val comparator = Comparator { a: Map<String, String>, b: Map<String, String> ->
            for (key in resolved.keys) {
                val va = a[key.name]
                val vb = b[key.name]
                val aMissing = va == null || va.isBlank()
                val bMissing = vb == null || vb.isBlank()
                comparisons++

                if (aMissing) missingSlots++
                if (bMissing) missingSlots++

                when {
                    aMissing && bMissing -> continue
                    aMissing -> {
                        sawMissing = true
                        return@Comparator if (key.missingLast) 1 else -1
                    }
                    bMissing -> {
                        sawMissing = true
                        return@Comparator if (key.missingLast) -1 else 1
                    }
                    else -> {
                        val cmp = va!!.compareTo(vb!!)
                        if (cmp != 0) {
                            return@Comparator if (key.descending) -cmp else cmp
                        }
                    }
                }
            }
            0
        }

        val sorted = rows.sortedWith(comparator)
        val verdict = when {
            sawMissing -> Sort2Verdict.Clamped
            else -> Sort2Verdict.Assumed
        }
        return SortOutcome(
            rows = sorted,
            comparisons = comparisons,
            missingSlots = missingSlots,
            verdict = verdict,
        )
    }
}
