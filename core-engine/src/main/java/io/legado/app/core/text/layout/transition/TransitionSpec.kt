package io.legado.app.core.text.layout.transition

/**
 * 章节转场规格：停驻、淡入、淡出三段时长与缓动族。
 *
 * 〔为什么归 core〕三段时长与缓动选择是纯参数裁决，不触碰 View / Paint / 时钟；
 * 上层过场页只消费解析后的有效时长，坏参数在本件内回落默认，不抛异常、不留空态。
 *
 * 〔合法性口径〕
 *  - 任一段 <0：判 [invalid]，三段整体回落默认（[DEFAULT_HOLD_MS] / [DEFAULT_FADE_IN_MS] /
 *    [DEFAULT_FADE_OUT_MS]），缓动回落 [Easing.EASE_OUT]。负时长无法参与时间轴，整段回默认
 *    比局部钳零更稳，避免一段负一段正造成阶段进度倒挂。
 *  - 三段全 0：判 [invalid]，每段钳到 [MIN_SEGMENT_MS]（1ms），缓动保留入参；全 0 等于瞬时切章，
 *    过场页无帧可画，给最小 1ms 让时间轴仍能分出三段。
 *  - 其余非负取值原样生效。
 *
 * 〔纯度承诺〕无 IO、无 clock、无随机；同一实例两次取有效字段必得同一结果。
 */
data class TransitionSpec(
    /** 停驻段时长（ms）：标题在过场页停留、不进不出的时长。 */
    val holdMs: Long,
    /** 淡入段时长（ms）：标题由隐到显。 */
    val fadeInMs: Long,
    /** 淡出段时长（ms）：标题由显到隐。 */
    val fadeOutMs: Long,
    /** 缓动族；负时长回落时一并回落 EASE_OUT。 */
    val easing: Easing,
) {

    /** 是否含负时长：负段不参与时间轴，整体回默认。 */
    private val hasNegativeSegment: Boolean
        get() = holdMs < 0L || fadeInMs < 0L || fadeOutMs < 0L

    /** 三段全 0：过场无帧可画，各段给最小 1ms。 */
    private val allSegmentsZero: Boolean
        get() = holdMs == 0L && fadeInMs == 0L && fadeOutMs == 0L

    /** 规格是否可按入参生效；false 时有效时长走回落默认或最小钳底。 */
    val invalid: Boolean
        get() = hasNegativeSegment || allSegmentsZero

    /** 有效停驻段时长：负时长回默认；全 0 钳最小 1ms；其余原样。 */
    val effectiveHoldMs: Long
        get() = when {
            hasNegativeSegment -> DEFAULT_HOLD_MS
            allSegmentsZero -> MIN_SEGMENT_MS
            else -> holdMs
        }

    /** 有效淡入段时长：口径同 [effectiveHoldMs]。 */
    val effectiveFadeInMs: Long
        get() = when {
            hasNegativeSegment -> DEFAULT_FADE_IN_MS
            allSegmentsZero -> MIN_SEGMENT_MS
            else -> fadeInMs
        }

    /** 有效淡出段时长：口径同 [effectiveHoldMs]。 */
    val effectiveFadeOutMs: Long
        get() = when {
            hasNegativeSegment -> DEFAULT_FADE_OUT_MS
            allSegmentsZero -> MIN_SEGMENT_MS
            else -> fadeOutMs
        }

    /** 有效缓动：负时长回落 EASE_OUT；其余保留入参。 */
    val effectiveEasing: Easing
        get() = if (hasNegativeSegment) Easing.EASE_OUT else easing

    /** 转场总时长（ms）= 有效三段之和；时间轴只认本值。 */
    val totalMs: Long
        get() = effectiveFadeInMs + effectiveHoldMs + effectiveFadeOutMs

    companion object {
        /** 默认停驻时长：豪华章先停一会儿，900ms 够读者读完一行章名。 */
        const val DEFAULT_HOLD_MS: Long = 900L

        /** 默认淡入时长：260ms 与常规页面淡入同量级，不拖。 */
        const val DEFAULT_FADE_IN_MS: Long = 260L

        /** 默认淡出时长：360ms 略长于淡入，收束留余韵。 */
        const val DEFAULT_FADE_OUT_MS: Long = 360L

        /** 全 0 时单段最小时长：1ms 保三段可分，不除零。 */
        const val MIN_SEGMENT_MS: Long = 1L

        /** 默认规格：三段合法、缓动 EASE_OUT，供上层缺省取用。 */
        fun default(): TransitionSpec =
            TransitionSpec(DEFAULT_HOLD_MS, DEFAULT_FADE_IN_MS, DEFAULT_FADE_OUT_MS, Easing.EASE_OUT)
    }
}
