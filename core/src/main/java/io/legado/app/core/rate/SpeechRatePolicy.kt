package io.legado.app.core.rate

import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * 朗读语速档位与片段时长估算纯 JVM 内核（core 侧只出倍率决策与时长数据，不起线程、不读时钟、不引平台 API）。
 *
 * 〔分工划界〕给定用户请求倍率、片段体裁（标题 / 注释 / 正文）、文本片段与每字基准时长，
 * 产出：生效倍率、档位序号、片段估算朗读时长（毫秒）、标点停顿合计、超长提示、重新切句建议。
 * 实际语音合成、播放控制、高亮与进度条归后置接线层；本件不出音频、不出坐标、不读皮肤。
 *
 * 〔估算公式〕估算时长（毫秒）= ⌊朗读字数 × 每字基准时长 ÷ 生效倍率⌋ + 标点停顿合计；
 * 生效倍率 = 档位（或连续）倍率 × 体裁减速系数。字数按 Unicode 码点计，标点与空白不计入朗读字数，
 * 但标点各自贡献停顿时长。中文以字为单位；按词计需引入分词器，纯内核不接，故不按词。
 *
 * 〔档位口径〕默认离散档 [DEFAULT_LEVELS]；离散模式下最近档吸附（等距取低档，稳定序）；
 * 连续模式保留连续值并钳到档位表上下界。倍率 ≤ 0 / 非有限、基准时长 ≤ 0、档位表为空、
 * 空文本 / 纯空白 / 纯标点、估算溢出各落 sealed 互斥分支，禁 `null`、禁静默降级、禁空白态。
 *
 * 〔确定性〕纯函数：同输入两次结果逐字段一致；不读时区、不读时钟、不读 Locale、不读外部配置。
 */
object SpeechRatePolicy {

    /**
     * 默认离散档位表（倍率；1.0 = 基准语速）。
     * 依据：规格切片未给语速档表，按常见阅读节奏（慢读 → 速读七档）自主兜底，待 B 段对齐。
     */
    val DEFAULT_LEVELS: List<Double> = listOf(0.5, 0.75, 1.0, 1.25, 1.5, 2.0, 3.0)

    /** 连续模式兜底钳制下界（倍率）：低于 0.25 朗读近乎停滞，无实用意义；档位表非空时以表界为准。 */
    const val MIN_CONTINUOUS_RATE: Double = 0.25

    /** 连续模式兜底钳制上界（倍率）：高于 4.0 音节不可辨，仅作上限兜底；档位表非空时以表界为准。 */
    const val MAX_CONTINUOUS_RATE: Double = 4.0

    /** 逗号类停顿（，、, ；;）：句中次级停顿；规格未给停顿时长，按中文朗读节奏兜底 120ms。 */
    const val PAUSE_COMMA_MS: Long = 120

    /** 句末停顿（。！？.!?）：一句完足后的换气；规格未给，兜底 260ms。 */
    const val PAUSE_PERIOD_MS: Long = 260

    /** 破折号停顿（— – ―）：语义延展转折；规格未给，兜底 320ms。 */
    const val PAUSE_DASH_MS: Long = 320

    /** 省略号停顿（…）：留悬 / 未尽；规格未给，兜底 400ms。 */
    const val PAUSE_ELLIPSIS_MS: Long = 400

    /** 超长提示字数阈值（朗读字数）：单片段超过此数提示「过长」；兜底 400 字（约一段散文篇幅）。 */
    const val OVER_LENGTH_CHARS: Int = 400

    /** 重新切句建议字数阈值：与 `core/voice/SpeechChunkPlanner.DEFAULT_MAX_CHARS`（120）同口径，超出建议上层再切。 */
    const val RESPLIT_CHARS: Int = 120

    /** 估算时长安全上界（毫秒）：超过此值判 [SpeechRateResult.EstimateOverflow]，防止按 Int 口径估算溢出。 */
    const val ESTIMATE_CAP_MS: Long = Int.MAX_VALUE.toLong()

    /** 吸附距离容差（倍率）：小于此差视为等距，等距取低档，保证稳定序。 */
    private const val SNAP_TIE_EPSILON: Double = 1e-12

    private val COMMA_PAUSES: Set<Char> = setOf('，', '、', ',', '；', ';')
    private val PERIOD_PAUSES: Set<Char> = setOf('。', '！', '？', '.', '!', '?')
    private val DASH_PAUSES: Set<Char> = setOf('—', '–', '―')
    private val ELLIPSIS_PAUSES: Set<Char> = setOf('…')

    /**
     * 估算入口：对一个文本片段出倍率决策与时长估算。
     *
     * 校验顺序：基准时长闸 → 档位表闸 → 倍率合法闸 → 空文本闸 → 纯空白闸 → 计数与停顿 → 估算溢出闸。
     * 任一非法维度落封闭 sealed 分支，不拿默认值静默收口。
     *
     * @param text 片段原文；空串落 [SpeechRateResult.EmptyText]，全空白落 [SpeechRateResult.BlankText]。
     * @param kind 片段体裁：标题 / 注释 / 正文，决定相对减速系数。
     * @param requestedRate 用户请求倍率；≤ 0、NaN、无穷落 [SpeechRateResult.InvalidRate]。
     * @param perCharMs 每字基准朗读时长（毫秒，> 0）；≤ 0 落 [SpeechRateResult.InvalidBaseline]。
     * @param snapToPreset true = 离散吸附到最近档；false = 保留连续值并钳到档位表界内。
     * @param levels 离散档位表；为空落 [SpeechRateResult.EmptyLevelTable]。
     */
    fun evaluate(
        text: String,
        kind: FragmentKind = FragmentKind.BODY,
        requestedRate: Double,
        perCharMs: Long,
        snapToPreset: Boolean = true,
        levels: List<Double> = DEFAULT_LEVELS,
    ): SpeechRateResult {
        // 基准时长闸：≤ 0 会让字数时长归零或负时长，属配置非法，不按默认值静默收口。
        if (perCharMs <= 0L) {
            return SpeechRateResult.InvalidBaseline(
                reason = "每字基准时长非法：$perCharMs ms（须 > 0）",
                perCharMs = perCharMs,
            )
        }
        // 档位表闸：空表无档可吸附，也无界可钳，须上层回传有效档位表。
        if (levels.isEmpty()) {
            return SpeechRateResult.EmptyLevelTable("档位表为空：无档位可吸附，须上层回传有效档位表")
        }
        // 倍率合法闸：0 / 负数 / NaN / 无穷都会让时长除法无定义，直接封闭留痕，不猜默认倍率。
        if (requestedRate <= 0.0 || requestedRate.isNaN() || requestedRate.isInfinite()) {
            return SpeechRateResult.InvalidRate(
                reason = "请求倍率非法：$requestedRate（须为有限正数）",
                requestedRate = requestedRate,
            )
        }
        if (text.isEmpty()) {
            return SpeechRateResult.EmptyText("片段为空串：无字符可估算，须上层回传片段文本")
        }
        if (text.isBlank()) {
            return SpeechRateResult.BlankText("片段为纯空白：无朗读字符，不拿空 Ready 冒充就绪")
        }

        val punctuation = countPunctuation(text)
        val totalCodePoints = text.codePointCount(0, text.length)
        val whitespaceCount = text.count { it.isWhitespace() }
        val spokenChars = totalCodePoints - whitespaceCount - punctuation.total

        val resolved = resolveRate(requestedRate, levels, snapToPreset)
        val effectiveRate = resolved.rate * kind.slowdownFactor

        // 纯标点：无朗读字数，估算只含标点停顿；单独成态，不混入正文 Ready。
        if (spokenChars == 0) {
            return SpeechRateResult.PurePunctuation(
                reason = "片段仅含标点（${punctuation.total} 个）：无朗读字数，估算为纯停顿合计",
                kind = kind,
                resolvedRate = resolved.rate,
                effectiveRate = effectiveRate,
                levelIndex = resolved.levelIndex,
                snapped = resolved.snapped,
                clamped = resolved.clamped,
                punctuationCount = punctuation.total,
                pauseTotalMs = punctuation.pauseTotalMs,
                estimatedMs = punctuation.pauseTotalMs,
            )
        }

        val spokenMs = safeSpokenTime(spokenChars, perCharMs, effectiveRate)
            ?: return SpeechRateResult.EstimateOverflow(
                reason = "朗读字数 $spokenChars × 基准 ${perCharMs}ms 在倍率 $effectiveRate 下超出估算安全上界 " +
                    "${ESTIMATE_CAP_MS}ms，拒绝静默截断",
                spokenChars = spokenChars,
                perCharMs = perCharMs,
            )
        val estimatedMs = spokenMs + punctuation.pauseTotalMs
        if (estimatedMs > ESTIMATE_CAP_MS) {
            return SpeechRateResult.EstimateOverflow(
                reason = "估算合计 ${estimatedMs}ms 超出安全上界 ${ESTIMATE_CAP_MS}ms" +
                    "（字数 $spokenChars，停顿 ${punctuation.pauseTotalMs}ms）",
                spokenChars = spokenChars,
                perCharMs = perCharMs,
            )
        }

        return SpeechRateResult.Ready(
            requestedRate = requestedRate,
            resolvedRate = resolved.rate,
            effectiveRate = effectiveRate,
            levelIndex = resolved.levelIndex,
            snapped = resolved.snapped,
            clamped = resolved.clamped,
            kind = kind,
            spokenChars = spokenChars,
            punctuationCount = punctuation.total,
            pauseTotalMs = punctuation.pauseTotalMs,
            estimatedMs = estimatedMs,
            overLengthHint = spokenChars > OVER_LENGTH_CHARS,
            resplitSuggestion = spokenChars > RESPLIT_CHARS,
        )
    }

    // ---- 内部实现 ----

    /** 标点计数与停顿合计中间态；停顿按标点类别查表，不在分支里散落毫秒数。 */
    private data class PunctuationStats(val total: Int, val pauseTotalMs: Long)

    private fun countPunctuation(text: String): PunctuationStats {
        var total = 0
        var pause = 0L
        for (ch in text) {
            val ms = when {
                ch in COMMA_PAUSES -> PAUSE_COMMA_MS
                ch in PERIOD_PAUSES -> PAUSE_PERIOD_MS
                ch in DASH_PAUSES -> PAUSE_DASH_MS
                ch in ELLIPSIS_PAUSES -> PAUSE_ELLIPSIS_MS
                else -> 0L
            }
            if (ms > 0L) {
                total += 1
                pause += ms
            }
        }
        return PunctuationStats(total, pause)
    }

    /** 倍率解析结果；[levelIndex] 为排序后档位表下标，连续模式为 -1 留痕。 */
    private data class RateResolution(
        val rate: Double,
        val levelIndex: Int,
        val snapped: Boolean,
        val clamped: Boolean,
    )

    private fun resolveRate(requested: Double, levels: List<Double>, snap: Boolean): RateResolution {
        val sorted = levels.sorted()
        val min = sorted.first()
        val max = sorted.last()
        if (!snap) {
            val clamped = requested.coerceIn(min, max)
            return RateResolution(clamped, levelIndex = -1, snapped = false, clamped = clamped != requested)
        }
        // 最近档吸附：距离最小者命中；距离差小于容差视为等距，等距取低档（稳定序，同输入同档位号）。
        var bestIndex = 0
        var bestDist = Double.MAX_VALUE
        for (i in sorted.indices) {
            val dist = abs(sorted[i] - requested)
            if (dist < bestDist - SNAP_TIE_EPSILON) {
                bestDist = dist
                bestIndex = i
            }
        }
        val matched = sorted[bestIndex]
        val clamped = requested < min || requested > max
        return RateResolution(matched, levelIndex = bestIndex, snapped = true, clamped = clamped)
    }

    /**
     * 朗读字数时长：先乘后除；乘法阶段防 Long 溢出，结果再合上界闸；越界返回 null 交 [SpeechRateResult.EstimateOverflow]。
     */
    private fun safeSpokenTime(spokenChars: Int, perCharMs: Long, effectiveRate: Double): Long? {
        if (spokenChars <= 0) return 0L
        if (perCharMs > Long.MAX_VALUE / spokenChars.toLong()) return null
        val product = spokenChars.toLong() * perCharMs
        val spoken = product / effectiveRate
        if (spoken > ESTIMATE_CAP_MS) return null
        return spoken.roundToLong()
    }
}

/**
 * 片段体裁：标题 / 注释 / 正文；[slowdownFactor] 乘到倍率上，小于 1 表示相对减速。
 * 标题需停顿充分、读得从容，减速最多；注释为补充说明，轻度减速；正文按基准。
 * 系数规格未给，按朗读经验兜底：标题 0.85、注释 0.95、正文 1.0，待 B 段对齐。
 */
enum class FragmentKind(val label: String, val slowdownFactor: Double) {
    /** 标题：相对减速到 85%。 */
    TITLE("标题", 0.85),

    /** 注释：相对减速到 95%。 */
    NOTE("注释", 0.95),

    /** 正文：不减速。 */
    BODY("正文", 1.0),
}

/**
 * 语速档位与时长估算封闭结果：就绪 / 空文本 / 纯空白 / 纯标点 / 倍率非法 / 基准非法 /
 * 档位表空 / 估算溢出 八态互斥，禁 `null`。
 *
 * 合成引擎选择、播放控制与高亮样式不在本件，归后置接线层。
 */
sealed class SpeechRateResult {

    /** 就绪：倍率决策与时长估算已产出；[estimatedMs] 含朗读时长与标点停顿合计。 */
    data class Ready(
        val requestedRate: Double,
        val resolvedRate: Double,
        val effectiveRate: Double,
        val levelIndex: Int,
        val snapped: Boolean,
        val clamped: Boolean,
        val kind: FragmentKind,
        val spokenChars: Int,
        val punctuationCount: Int,
        val pauseTotalMs: Long,
        val estimatedMs: Long,
        val overLengthHint: Boolean,
        val resplitSuggestion: Boolean,
    ) : SpeechRateResult()

    /** 空文本：空串；[reason] 非空带处置方向，不拿空 Ready 冒充「无数据」。 */
    data class EmptyText(val reason: String) : SpeechRateResult()

    /** 纯空白：只含空白字符；无朗读字符，须上层回传有效片段。 */
    data class BlankText(val reason: String) : SpeechRateResult()

    /** 纯标点：朗读字数为 0 但有标点；估算为纯停顿合计，倍率仍按请求解析留痕。 */
    data class PurePunctuation(
        val reason: String,
        val kind: FragmentKind,
        val resolvedRate: Double,
        val effectiveRate: Double,
        val levelIndex: Int,
        val snapped: Boolean,
        val clamped: Boolean,
        val punctuationCount: Int,
        val pauseTotalMs: Long,
        val estimatedMs: Long,
    ) : SpeechRateResult()

    /** 倍率非法：0 / 负数 / NaN / 无穷；[requestedRate] 带回非法入参留痕，不按默认倍率静默收口。 */
    data class InvalidRate(val reason: String, val requestedRate: Double) : SpeechRateResult()

    /** 基准时长非法：每字基准时长 ≤ 0；[perCharMs] 带回非法入参留痕。 */
    data class InvalidBaseline(val reason: String, val perCharMs: Long) : SpeechRateResult()

    /** 档位表为空：无档可吸附 / 无界可钳；须上层回传有效档位表。 */
    data class EmptyLevelTable(val reason: String) : SpeechRateResult()

    /** 估算溢出：朗读时长或合计超出 [SpeechRatePolicy.ESTIMATE_CAP_MS]；不在本件内静默截断。 */
    data class EstimateOverflow(
        val reason: String,
        val spokenChars: Int,
        val perCharMs: Long,
    ) : SpeechRateResult()
}
