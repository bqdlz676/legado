package io.legado.app.core.a2.zhuyin2

/**
 * 注音 ↔ 拼音映射内核。
 *
 * 职责边界：本层只做双向查表与调号位置落位；不做汉字读音反查、不做切分连写
 * （归 phon2）、不判变调（归 tone2）。表外组合落 INVALID 占位，不猜读音兜底；
 * 声调缺失挂 ASSUMED，越界数字钳到边界并标 CLAMPED。
 */
object ZhuMapper2 {

    /** 声调合法区间；-1 表缺失，0 表轻声。 */
    private const val TONE_MIN = 0
    private const val TONE_MAX = 4

    /**
     * 拼音 → 注音单条映射。
     *
     * @param pinyinToken 拼音字母体（可带尾调数字，解析后归 tone）
     * @param tone 声调：-1 缺失，0 轻声，1..4
     */
    fun toZhuyin(pinyinToken: String, tone: Int): ZhuPair2 {
        val base = pinyinToken.trim().lowercase()
        val clampedTone = clampTone(tone)
        val zhuyin = ZhuTable2.zhuyinOf(base)

        val mark = when {
            zhuyin == null -> ZhuMark2.INVALID
            clampedTone.clamped -> ZhuMark2.CLAMPED
            clampedTone.value == -1 -> ZhuMark2.ASSUMED
            else -> ZhuMark2.PLAIN
        }
        val mapped = if (zhuyin != null) zhuyin + ZhuTable2.toneSymbol(clampedTone.value) else base

        return ZhuPair2(
            source = pinyinToken,
            mapped = mapped,
            pinyin = base,
            zhuyin = zhuyin ?: "",
            tone = clampedTone.value,
            mark = mark,
            note = when (mark) {
                ZhuMark2.INVALID -> "拼音组合不在注音表内"
                ZhuMark2.CLAMPED -> "声调越界钳到边界值"
                ZhuMark2.ASSUMED -> "声调缺失，按缺失挂接"
                ZhuMark2.PLAIN -> "双向表内命中"
            },
        )
    }

    /**
     * 注音 → 拼音单条映射；token 可缀注音调号，反解后回写尾调数字。
     */
    fun toPinyin(zhuyinToken: String): ZhuPair2 {
        val trimmed = zhuyinToken.trim()
        var body = trimmed
        var tone = -1
        val last = trimmed.lastOrNull()
        if (last != null) {
            val decoded = ZhuTable2.toneOfMark(last)
            if (decoded != null) {
                tone = decoded
                body = trimmed.substring(0, trimmed.length - 1)
            }
        }

        val pinyin = ZhuTable2.pinyinOf(body)
        val mark = when {
            pinyin == null -> ZhuMark2.INVALID
            tone == -1 -> ZhuMark2.ASSUMED
            else -> ZhuMark2.PLAIN
        }
        val digitSuffix = when (tone) {
            in 1..4 -> tone.toString()
            0 -> "0"
            else -> ""
        }
        val mapped = if (pinyin != null) pinyin + digitSuffix else body

        return ZhuPair2(
            source = zhuyinToken,
            mapped = mapped,
            pinyin = pinyin ?: "",
            zhuyin = body,
            tone = tone,
            mark = mark,
            note = when (mark) {
                ZhuMark2.INVALID -> "注音组合不在拼音表内"
                ZhuMark2.ASSUMED -> "声调缺失，按缺失挂接"
                ZhuMark2.CLAMPED -> "声调越界钳到边界值"
                ZhuMark2.PLAIN -> "双向表内命中"
            },
        )
    }

    /**
     * 整串映射：空白分隔音节。
     *
     * @param toZhuyin true 走拼音 → 注音；false 走注音 → 拼音
     */
    fun mapSentence(raw: String, toZhuyin: Boolean): ZhuMapResult2 {
        val tokens = raw.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return ZhuMapResult2(emptyList(), 0, 0, 0)

        val pairs = tokens.map { token ->
            if (toZhuyin) {
                val (base, tone) = splitTrailingDigit(token)
                toZhuyin(base, tone)
            } else {
                toPinyin(token)
            }
        }

        return ZhuMapResult2(
            pairs = pairs,
            pairCount = pairs.size,
            invalidCount = pairs.count { it.mark == ZhuMark2.INVALID },
            assumedCount = pairs.count { it.mark == ZhuMark2.ASSUMED },
        )
    }

    /** 拆出尾调数字；无数字记缺失 -1。 */
    private fun splitTrailingDigit(token: String): Pair<String, Int> {
        val last = token.lastOrNull()
        if (last != null && last.isDigit()) {
            return token.dropLast(1) to last.digitToInt()
        }
        return token to -1
    }

    /** 声调钳制：>4 钳 4，<-1 钳 0；-1 缺失保留。 */
    private fun clampTone(tone: Int): ClampedTone {
        if (tone == -1) return ClampedTone(-1, clamped = false)
        return when {
            tone > TONE_MAX -> ClampedTone(TONE_MAX, clamped = true)
            tone < TONE_MIN -> ClampedTone(TONE_MIN, clamped = true)
            else -> ClampedTone(tone, clamped = false)
        }
    }

    /** 钳制回执：取值与是否越界。 */
    private data class ClampedTone(val value: Int, val clamped: Boolean)
}
