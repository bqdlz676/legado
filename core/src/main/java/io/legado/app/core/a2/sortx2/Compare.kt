package io.legado.app.core.a2.sortx2

/**
 * 中文串比较模式。
 *
 * 为什么分两模式：拼音序按读音排，适合按字头检索；笔画序按字形排，适合字典部首
 * 口径。两套序口径不同，不能共用一个比较函数，故先钉死模式再逐字下钻。
 */
enum class CompareMode { PINYIN, STROKE }

/** 一次字符串比较的回执：比较结果 + 命中的回落标记。 */
data class CompareOutcome(
    val comparison: Int,
    /** 拼音模式下有字查不到拼音，已回落码点序。 */
    val noPinyin: Boolean,
)

/**
 * 不可传递性校验报告。
 *
 * @param unstable 样本集上比较关系出现环（a<b、b<c 却不 a<c）即判不可传递
 * @param samples 违例三元组：命中环的三条样本原值，供上层回查比较器实现
 */
data class StabilityReport(
    val unstable: Boolean,
    val samples: List<Triple<String, String, String>>,
)

/**
 * 中文字符串比较：拼音序 / 笔画序两模式，缺字典回落码点序。
 *
 * 为什么内置精简字典而不引外部拼音库：core 层要求零平台、零外部依赖、可被纯 JVM
 * 复用；全量拼音/笔画表属数据资产，应由上层数据包挂接。这里只内附一小撮常用字做
 * 口径演示，表外字一律回落码点序并打标，回落后结果仍是确定可复现的。
 */
object ChineseCompare {

    /** 拼音首字母精简表（小写）。表外字查不到即 noPinyin。 */
    private val PINYIN_INITIAL = mapOf(
        '阿' to 'a', '白' to 'b', '北' to 'b', '才' to 'c', '大' to 'd',
        '发' to 'f', '高' to 'g', '海' to 'h', '机' to 'j', '开' to 'k',
        '来' to 'l', '马' to 'm', '南' to 'n', '盘' to 'p', '七' to 'q',
        '人' to 'r', '三' to 's', '天' to 't', '外' to 'w', '西' to 'x',
        '言' to 'y', '早' to 'z',
    )

    /** 笔画数精简表。表外字查不到笔画数，回落码点序。 */
    private val STROKE_COUNT = mapOf(
        '一' to 1, '二' to 2, '十' to 2, '人' to 2, '八' to 2, '入' to 2,
        '三' to 3, '大' to 3, '小' to 3, '山' to 3, '土' to 3, '口' to 3, '马' to 3,
        '木' to 4, '水' to 4, '火' to 4, '日' to 4, '月' to 4, '中' to 4, '天' to 4,
        '心' to 4, '文' to 4, '方' to 4, '手' to 4, '开' to 4, '王' to 4,
        '石' to 5, '田' to 5, '白' to 5, '目' to 5, '四' to 5, '生' to 5,
        '禾' to 5, '北' to 5, '汉' to 5, '半' to 5, '永' to 5, '出' to 5, '外' to 5,
        '林' to 8, '国' to 8, '金' to 8, '鱼' to 8,
        '高' to 10, '海' to 10,
    )

    /**
     * 比较两条串。
     *
     * @param mode 拼音序或笔画序；逐字下钻，首字分出大小即返回
     */
    fun compare(a: String, b: String, mode: CompareMode): CompareOutcome {
        var noPinyin = false
        val minLen = if (a.length <= b.length) a.length else b.length
        for (i in 0 until minLen) {
            val ca = a[i]
            val cb = b[i]
            val (cmp, miss) = compareChar(ca, cb, mode)
            if (miss) noPinyin = true
            if (cmp != 0) return CompareOutcome(cmp, noPinyin)
        }
        // 前缀相同：短的在前；长度差本身按码点口径不产生回落标记。
        val tail = a.length.compareTo(b.length)
        return CompareOutcome(tail, noPinyin)
    }

    /** 单字比较；返回 (结果, 是否命中回落)。 */
    private fun compareChar(a: Char, b: Char, mode: CompareMode): Pair<Int, Boolean> {
        when (mode) {
            CompareMode.PINYIN -> {
                val pa = PINYIN_INITIAL[a]
                val pb = PINYIN_INITIAL[b]
                if (pa == null || pb == null) {
                    // 任一字缺拼音：不拿首字母硬比，整字回落码点序，并打 noPinyin。
                    return a.code.compareTo(b.code) to true
                }
                val initialCmp = pa.compareTo(pb)
                if (initialCmp != 0) return initialCmp to false
                // 首字母相同仍按码点收口，避免同音字堆成随机次序。
                return a.code.compareTo(b.code) to false
            }
            CompareMode.STROKE -> {
                val sa = STROKE_COUNT[a]
                val sb = STROKE_COUNT[b]
                if (sa == null || sb == null) return a.code.compareTo(b.code) to false
                val strokeCmp = sa.compareTo(sb)
                if (strokeCmp != 0) return strokeCmp to false
                return a.code.compareTo(b.code) to false
            }
        }
    }

    /**
     * 校验一个比较器在样本集上是否可传递。
     *
     * 为什么要主动验传递性：阅读排序会把比较结果缓存、再分块并行比对；一旦比较器
     * 不可传递（存在环），缓存与分块都会得出互相矛盾的次序，且只在大批量时才暴露。
     * 提交排序前先在样本上跑三元组闭环检查，坏比较器提前拦在入口。
     *
     * @param samples 参与校验的样本；少于 3 条构不成三元组，直接判稳定
     * @param comparator 待校验比较器；默认走内置字典序（天然可传递）
     */
    fun checkTransitive(
        samples: List<String>,
        comparator: Comparator<String> = Comparator { x, y -> x.compareTo(y) },
    ): StabilityReport {
        if (samples.size < 3) return StabilityReport(false, emptyList())
        val violations = mutableListOf<Triple<String, String, String>>()
        val n = samples.size
        for (i in 0 until n) {
            for (j in 0 until n) {
                if (i == j) continue
                for (k in 0 until n) {
                    if (k == i || k == j) continue
                    val ij = comparator.compare(samples[i], samples[j])
                    val jk = comparator.compare(samples[j], samples[k])
                    val ik = comparator.compare(samples[i], samples[k])
                    // 传递性要求：i<j 且 j<k 必须 i<k；反例即环。
                    if (ij < 0 && jk < 0 && ik >= 0) {
                        violations.add(Triple(samples[i], samples[j], samples[k]))
                    }
                }
            }
        }
        return StabilityReport(violations.isNotEmpty(), violations.toList())
    }
}
