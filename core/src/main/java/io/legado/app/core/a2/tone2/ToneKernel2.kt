package io.legado.app.core.a2.tone2

/**
 * 声调标注内核：四声 / 轻声、数字 ↔ 符号互转、变调标注、缺失声调推定。
 *
 * 职责边界：本层不做汉字读音反查、不切分连写音节（切分归 phon2）、不做注音符号对照
 * （归 zhuyin2）。变调只标注三条确定性规则：上声 + 上声首字变二声；「一」遇四声变
 * 二声、遇其余声调变四声；「不」遇四声变二声。规则外的口语变调不替上游猜。
 */
object ToneKernel2 {

    /** 声调合法区间；0 表轻声。 */
    private const val TONE_MIN = 0
    private const val TONE_MAX = 4

    /**
     * 标注整串（空白分隔音节）。
     *
     * @param raw 数字标法或符号标法音节串
     * @return 逐音节回执与统计口径；空串返空结果，不抛异常
     */
    fun annotate(raw: String): ToneResult2 {
        val tokens = raw.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) {
            return ToneResult2(emptyList(), 0, 0, 0, 0)
        }
        val readings = tokens.map { parseToken(it) }.toMutableList()
        applySandhi(readings)

        return ToneResult2(
            readings = readings,
            readingCount = readings.size,
            invalidCount = readings.count { it.mark == ToneMark2.INVALID },
            assumedCount = readings.count { it.mark == ToneMark2.ASSUMED },
            sandhiCount = readings.count { it.sandhi },
        )
    }

    /** 解析单个音节：先认调号，再认尾调数字，最后落缺失 / 非法口径。 */
    private fun parseToken(token: String): ToneReading2 {
        val decoded = Transcriptor2.decodeDiacritic(token)
        var base: String
        var tone: Int
        var clamped = false

        if (decoded != null) {
            base = decoded.first.lowercase()
            tone = decoded.second
        } else {
            var body = token
            val last = body.lastOrNull()
            if (last != null && last.isDigit()) {
                tone = last.digitToInt()
                body = body.dropLast(1)
                when {
                    tone > TONE_MAX -> { tone = TONE_MAX; clamped = true }
                    tone < TONE_MIN -> { tone = TONE_MIN; clamped = true }
                }
            } else {
                tone = -1
            }
            base = body.lowercase()
        }

        val invalid = base.any { !isPinyinLetter(it) }
        val mark = when {
            invalid -> ToneMark2.INVALID
            clamped -> ToneMark2.CLAMPED
            tone == -1 -> ToneMark2.ASSUMED
            else -> ToneMark2.PLAIN
        }
        val note = when (mark) {
            ToneMark2.INVALID -> "字母体含非拼音字符"
            ToneMark2.CLAMPED -> "声调越界钳到边界值"
            ToneMark2.ASSUMED -> "未带声调，按缺失推定"
            ToneMark2.PLAIN -> "声调按表内口径命中"
        }

        return ToneReading2(
            base = base,
            originalTone = tone,
            tone = tone,
            digitForm = Transcriptor2.digitForm(base, tone),
            diacriticForm = Transcriptor2.placeMark(base, tone),
            sandhi = false,
            mark = mark,
            note = note,
        )
    }

    /** 二遍扫描写实变调：只动 PLAIN 且实调 1..4 的相邻音节。 */
    private fun applySandhi(readings: MutableList<ToneReading2>) {
        for (i in readings.indices) {
            val cur = readings[i]
            if (cur.mark != ToneMark2.PLAIN || cur.tone !in 1..4) continue
            val nxt = readings.getOrNull(i + 1) ?: continue
            if (nxt.mark != ToneMark2.PLAIN || nxt.tone !in 1..4) continue

            var newTone = cur.tone
            var hit = false
            when {
                cur.tone == 3 && nxt.tone == 3 -> { newTone = 2; hit = true }
                cur.base == "yi" && nxt.tone == 4 -> { newTone = 2; hit = true }
                cur.base == "yi" -> { newTone = 4; hit = true }
                cur.base == "bu" && nxt.tone == 4 -> { newTone = 2; hit = true }
            }

            if (hit) {
                readings[i] = cur.copy(
                    tone = newTone,
                    sandhi = true,
                    digitForm = Transcriptor2.digitForm(cur.base, newTone),
                    diacriticForm = Transcriptor2.placeMark(cur.base, newTone),
                    note = "变调标注",
                )
            }
        }
    }

    /** 允许的拼音字母：拉丁字母、ü、v 代写；其余字符判非法。 */
    private fun isPinyinLetter(c: Char): Boolean =
        c in 'a'..'z' || c == 'ü' || c == 'v'
}
