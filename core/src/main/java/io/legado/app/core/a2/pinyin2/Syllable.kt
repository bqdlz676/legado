package io.legado.app.core.a2.pinyin2

/**
 * 拼音音节组合校验。
 *
 * 为什么内附一套声母/韵母兼容表而不引外部拼音库：core 层要求零平台、零外部依赖、
 * 可被纯 JVM 复用；全量音节与异读归上层数据包。本层只钉死「声母能否与该韵母拼合」
 * 这条硬口径，拼不上的组合一律标 invalid，绝不猜一个读音兜底。
 */

/** 声母全集；空串代表零声母（韵母自成音节，如 a、en）。 */
private val ONSETS: Set<String> = setOf(
    "b", "p", "m", "f", "d", "t", "n", "l", "g", "k", "h",
    "j", "q", "x", "zh", "ch", "sh", "r", "z", "c", "s", "y", "w",
)

/** 韵母全集；ü 在输入侧可写作 u 之外的独立韵母位。 */
private val FINALS: Set<String> = setOf(
    "a", "o", "e", "i", "u", "ü",
    "ai", "ei", "ui", "ao", "ou", "iu", "ie", "üe", "er",
    "an", "en", "in", "un", "ün", "ang", "eng", "ing", "ong",
    "ia", "iao", "ian", "iang", "iong",
    "ua", "uo", "uai", "uan", "uang", "ueng", "üan",
)

/**
 * 声母 → 可拼韵母白名单。
 *
 * 为什么按声母分组而不是逐音节列死：拼音拼合有系统性规则（j/q/x 只接齐齿呼与撮口呼，
 * g/k/h 不接 i 韵），分组白名单能表达规则本身；补新音节时改这张表即可，不必逐条凑组合。
 */
private val COMPATIBLE: Map<String, Set<String>> = mapOf(
    "b" to setOf("a", "o", "i", "u", "ai", "ei", "ao", "ou", "an", "en", "ang", "eng"),
    "p" to setOf("a", "o", "i", "u", "ai", "ei", "ao", "ou", "an", "en", "ang", "eng"),
    "m" to setOf("a", "o", "i", "u", "ai", "ei", "ao", "ou", "an", "en", "ang", "eng"),
    "f" to setOf("a", "o", "ou", "an", "ang"),
    "d" to setOf("a", "e", "i", "u", "uo", "ai", "ei", "ao", "ou", "iu", "ie", "an", "en", "ang", "eng", "ing"),
    "t" to setOf("a", "e", "i", "u", "uo", "ai", "ei", "ao", "ou", "ie", "an", "en", "ang", "eng", "ing"),
    "n" to setOf("a", "e", "i", "u", "ü", "üe", "uo", "ai", "ei", "ao", "ou", "iu", "ie", "an", "en", "in", "un", "ang", "eng", "ing"),
    "l" to setOf("a", "e", "i", "u", "ü", "üe", "uo", "ai", "ei", "ao", "ou", "iu", "ie", "an", "en", "in", "un", "ang", "eng", "ing"),
    "g" to setOf("a", "e", "ai", "ei", "ao", "ou", "an", "en", "ang", "eng", "ong", "u", "uo", "uai", "ui", "uan", "uang", "ueng"),
    "k" to setOf("a", "e", "ai", "ei", "ao", "ou", "an", "en", "ang", "eng", "ong", "u", "uo", "uai", "ui", "uan", "uang", "ueng"),
    "h" to setOf("a", "e", "ai", "ei", "ao", "ou", "an", "en", "ang", "eng", "ong", "u", "uo", "uai", "ui", "uan", "uang", "ueng"),
    "j" to setOf("i", "ia", "ie", "iao", "iu", "ian", "in", "iang", "ing", "iong", "ü", "üe", "üan", "ün"),
    "q" to setOf("i", "ia", "ie", "iao", "iu", "ian", "in", "iang", "ing", "iong", "ü", "üe", "üan", "ün"),
    "x" to setOf("i", "ia", "ie", "iao", "iu", "ian", "in", "iang", "ing", "iong", "ü", "üe", "üan", "ün"),
    "zh" to setOf("a", "e", "i", "ai", "ei", "ao", "ou", "an", "en", "ang", "eng", "ong", "u", "uo", "uai", "ui", "uan", "uang"),
    "ch" to setOf("a", "e", "i", "ai", "ei", "ao", "ou", "an", "en", "ang", "eng", "ong", "u", "uo", "uai", "ui", "uan", "uang"),
    "sh" to setOf("a", "e", "i", "ai", "ei", "ao", "ou", "an", "en", "ang", "eng", "ong", "u", "uo", "uai", "ui", "uan", "uang"),
    "r" to setOf("a", "e", "i", "ai", "ei", "ao", "ou", "an", "en", "ang", "eng", "ong", "u", "uo", "uai", "ui", "uan", "uang"),
    "z" to setOf("a", "e", "i", "ai", "ei", "ao", "ou", "an", "en", "ang", "eng", "ong", "u", "uo", "uai", "ui", "uan", "uang"),
    "c" to setOf("a", "e", "i", "ai", "ei", "ao", "ou", "an", "en", "ang", "eng", "ong", "u", "uo", "uai", "ui", "uan", "uang"),
    "s" to setOf("a", "e", "i", "ai", "ei", "ao", "ou", "an", "en", "ang", "eng", "ong", "u", "uo", "uai", "ui", "uan", "uang"),
    "y" to setOf("i", "ia", "ie", "iao", "iu", "ian", "in", "iang", "ing", "iong", "ü", "üe", "üan", "ün"),
    "w" to setOf("u", "ua", "uo", "uai", "ui", "uan", "uang", "ueng", "ei", "en"),
)

/** 零声母可自成音节的韵母集合；其余韵母必须挂 y/w 或声母。 */
private val ZERO_ONSET: Set<String> = setOf(
    "a", "o", "e", "i", "u", "ü",
    "ai", "ei", "ui", "ao", "ou", "iu", "ie", "üe", "er",
    "an", "en", "in", "un", "ün", "ang", "eng", "ing", "ong",
)

/**
 * 一次音节校验回执。
 *
 * @param tone 校验后保留的声调；越界已钳回 [0, 4]
 * @param valid 声母韵母组合在本表口径下合法
 * @param invalid 组合非法（声母/韵母越表，或拼合规则不兼容）
 * @param clamped 原始声调越出 [0, 4]，已被钳到边界值
 */
data class SyllableOutcome(
    val tone: Int,
    val valid: Boolean,
    val invalid: Boolean,
    val clamped: Boolean,
)

/**
 * 音节校验器：拼合合法性 + 声调钳制。
 *
 * 声调口径：普通话声调只取 0（轻声）到 4；越界不判非法，而是钳到最近边界并标
 * clamped——声调是数值位，越界多半是上游传参脏值，钳制后仍能参与排序与展示。
 */
object SyllableValidator {

    /** 声调合法区间；0 表轻声。 */
    private const val TONE_MIN = 0
    private const val TONE_MAX = 4

    /**
     * 校验「声母 + 韵母 + 声调」三段。
     *
     * @param onset 声母，空串表零声母
     * @param final 韵母
     * @param tone 声调，允许越界，越界钳回并标 clamped
     */
    fun validate(onset: String, final: String, tone: Int): SyllableOutcome {
        val clamped = tone < TONE_MIN || tone > TONE_MAX
        val clampedTone = when {
            tone < TONE_MIN -> TONE_MIN
            tone > TONE_MAX -> TONE_MAX
            else -> tone
        }
        val onsetKnown = onset.isEmpty() || onset in ONSETS
        val finalKnown = final in FINALS
        val comboValid = when {
            !onsetKnown || !finalKnown -> false
            onset.isEmpty() -> final in ZERO_ONSET
            else -> final in (COMPATIBLE[onset] ?: emptySet())
        }
        return SyllableOutcome(
            tone = clampedTone,
            valid = comboValid,
            invalid = !comboValid,
            clamped = clamped,
        )
    }

    /**
     * 解析无调号拼音串（可带尾部声调数字），如 "zhong1"、"zhuang4"、"a"。
     *
     * 为什么先按最长声母前缀切分：zh/ch/sh 与 z/c/s 首字母相同，短匹配会把
     * "zhang" 误切成声母 z、韵母 hang；先吃最长声母，余下再交韵母白名单判。
     */
    fun parse(raw: String): SyllableOutcome {
        if (raw.isEmpty()) {
            return SyllableOutcome(TONE_MIN, valid = false, invalid = true, clamped = false)
        }
        var body = raw
        var tone = TONE_MIN
        val last = body[body.length - 1]
        if (last.isDigit()) {
            tone = last.digitToIntOrNull() ?: TONE_MIN
            body = body.substring(0, body.length - 1)
        }
        val onset = longestOnsetPrefix(body)
        val finalPart = body.substring(onset.length)
        return validate(onset, finalPart, tone)
    }

    /** 取能匹配到的最长声母前缀；无匹配返回空串。 */
    private fun longestOnsetPrefix(body: String): String {
        var best = ""
        for (onset in ONSETS) {
            if (body.startsWith(onset) && onset.length > best.length) {
                best = onset
            }
        }
        return best
    }
}
