package io.legado.app.core.ruby.pinyin

/**
 * 多音字取音 · 兜底 / 非法闸与候选去重（纯 JVM，确定性）。
 *
 * 兜底口径：无候选、候选去重后为空、词频全零，一律回落原字（注音位保留字形）并留痕；
 * 非汉字 / 空白落 INVALID，不猜读音。为什么不抛异常：阅读排版链路上任何单字都不能中断，
 * 边界情形必须有回执占位，交上层渲染时按留痕降级展示。
 */
object PinyinFallback {

    /** CJK 统一表意文字基本区下界。 */
    private const val CJK_BASIC_MIN: Int = 0x4E00

    /** CJK 统一表意文字基本区上界。 */
    private const val CJK_BASIC_MAX: Int = 0x9FFF

    /** CJK 扩展 A 区下界。 */
    private const val CJK_EXT_A_MIN: Int = 0x3400

    /** CJK 扩展 A 区上界。 */
    private const val CJK_EXT_A_MAX: Int = 0x4DBF

    /**
     * 判定是否为可参与取音的汉字（基本区 + 扩展 A）。
     * 为什么显式判区间：拉丁字母 / 数字 / 标点 / 空白没有多音字读音，进打分只会产噪音。
     */
    fun isHanChar(c: Char): Boolean {
        val code = c.code
        return (code in CJK_BASIC_MIN..CJK_BASIC_MAX) || (code in CJK_EXT_A_MIN..CJK_EXT_A_MAX)
    }

    /**
     * 非法回执：输入非汉字或空白；reading 留空串，mark=[PinyinMark.INVALID]。
     * @param recordedAtMs 上层注入的时间戳；本件不读系统钟。
     */
    fun invalid(char: Char, reason: String, recordedAtMs: Long): PinyinChoice =
        PinyinChoice(
            char = char,
            reading = "",
            mark = PinyinMark.INVALID,
            score = 0.0,
            contextHits = 0,
            reason = reason,
            recordedAtMs = recordedAtMs,
        )

    /**
     * 兜底回执：无有效候选时回落原字；reading 回写原字串，注音位由上层按字形兜底展示。
     * @param recordedAtMs 上层注入的时间戳；本件不读系统钟。
     */
    fun fallback(char: Char, reason: String, recordedAtMs: Long): PinyinChoice =
        PinyinChoice(
            char = char,
            reading = char.toString(),
            mark = PinyinMark.FALLBACK,
            score = 0.0,
            contextHits = 0,
            reason = reason,
            recordedAtMs = recordedAtMs,
        )

    /**
     * 同读音候选去重合并：同一读音只留一条，权重取大者、首现位次取小者，搭配词取并集。
     * 为什么必须去重：重复候选会在打分时虚增出现次数、扭曲择优；去重在打分前收口。
     */
    fun dedupe(candidates: List<PinyinCandidate>): List<PinyinCandidate> {
        if (candidates.isEmpty()) return emptyList()
        val byReading = LinkedHashMap<String, PinyinCandidate>()
        candidates.forEach { candidate ->
            val existing = byReading[candidate.reading]
            byReading[candidate.reading] = when {
                existing == null -> candidate
                // 权重高者留；权重并列留首现位次小者；搭配词并集去空。
                candidate.weight > existing.weight -> candidate.copy(
                    collocations = (existing.collocations + candidate.collocations).distinct(),
                )
                candidate.weight == existing.weight &&
                    candidate.firstSeenIndex < existing.firstSeenIndex -> candidate.copy(
                        collocations = (existing.collocations + candidate.collocations).distinct(),
                    )
                else -> existing.copy(
                    collocations = (existing.collocations + candidate.collocations).distinct(),
                )
            }
        }
        return byReading.values.toList()
    }
}
