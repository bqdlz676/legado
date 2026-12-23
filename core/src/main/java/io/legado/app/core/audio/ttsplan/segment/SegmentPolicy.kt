package io.legado.app.core.audio.ttsplan.segment

/**
 * 朗读分段参数与标点表（纯 JVM，零平台依赖）。
 *
 * 为什么存在：TTS 朗读要把章节正文切成可逐段播报的短句；切多长、在哪切、无标点时
 * 硬切多长，都是可调口径，集中在本件一处，避免分段器里散落魔法数。
 *
 * 〔划界〕本件只持有参数与标点表，不做切分动作；切分流程归 [TtsSegmenter]，
 * 引号配对状态归 [QuoteGuard]，结果模型归 [SegmentReport]。
 */
data class SegmentPolicy(
    /** 常规段长上限（字符）；达到上限后遇句末标点 / 空白即可收口，超出由强切兜底。 */
    val maxCharsPerSegment: Int = DEFAULT_MAX_CHARS,
    /** 超长无标点强切长度（字符）；到这个长度仍未遇到句末标点，硬切并留痕。 */
    val hardBreakChars: Int = DEFAULT_HARD_BREAK_CHARS,
    /** 句末标点集合；只在引号外命中才允许断句。 */
    val sentenceEnders: Set<Char> = DEFAULT_SENTENCE_ENDERS,
) {

    /** 校验参数合法性；返回原因串，合法为 null。分段器据此走拒绝分支，不在构造处抛异常。 */
    fun reasonIfInvalid(): String? = when {
        // 为什么：上限 ≤0 时分段器无收口依据，直接拒绝，不静默兜底成 1。
        maxCharsPerSegment <= 0 -> "常规段长上限必须为正：$maxCharsPerSegment"
        // 为什么：强切长度短于常规上限会让常规上限永远够不到，口径倒挂。
        hardBreakChars < maxCharsPerSegment ->
            "强切长度 $hardBreakChars 不得短于常规上限 $maxCharsPerSegment"
        // 为什么：标点表为空时只能靠强切，正常断句口径失效，视为配置非法。
        sentenceEnders.isEmpty() -> "句末标点表不能为空：无标点时只能靠强切"
        else -> null
    }

    public companion object {
        /** 兜底常规段长：朗读单句不宜过长，80 字一档贴合口语换气。 */
        const val DEFAULT_MAX_CHARS: Int = 80

        /** 兜底强切长度：120 字仍无标点，说明原文缺停顿，硬切防止单段无限膨胀。 */
        const val DEFAULT_HARD_BREAK_CHARS: Int = 120

        /** 兜底句末标点：中英文句号 / 问号 / 叹号 / 分号 / 省略号。 */
        val DEFAULT_SENTENCE_ENDERS: Set<Char> =
            setOf('。', '！', '？', '；', '!', '?', ';', '…')
    }
}
