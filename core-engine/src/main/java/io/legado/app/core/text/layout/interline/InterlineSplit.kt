package io.legado.app.core.text.layout.interline

import kotlin.math.min

/**
 * 句读标点集：换槽优先落在句读之后，不在实字中间硬切。
 *
 * 为什么只认停顿标点：避头尾、悬挂、连排占位压缩归既有 linebreak / punctuation 兄弟层，
 * 本件只做「槽与槽之间从哪里断开」的裁决，不复核标点禁则。
 */
private val CLAUSE_PUNCTUATION = setOf(
    '，', '。', '、', '；', '：', '！', '？',
    '「', '」', '『', '』', '《', '》', '…', '—', '·',
)

/**
 * 一对双行槽：左槽文本 + 右槽文本。
 *
 * @property left 左槽片段；每对必有内容（空注不产对）。
 * @property right 右槽片段；注文收尾不足一右槽时为空串，不留虚槽、不补空字。
 */
data class InterlinePair(
    val left: String,
    val right: String,
) {

    /** 本对是否末行单行兜底：右槽空即只占左槽，是分页与统计识别末行的依据。 */
    val singleLine: Boolean get() = right.isEmpty()
}

/**
 * 注文双行切槽器：左槽排满再排右槽，成对输出；句读处优先换槽。
 *
 * 〔切槽口径〕
 * 1. 左槽先取；窗口容量内最后一个句读标点之后断开；窗口内无句读才按容量硬切。
 * 2. 右槽同口径；右槽取尽注文即止，末对右槽可空。
 * 3. 空注 / 纯空白直出空表，不产对、不补字、不改写注文。
 */
object InterlineSplit {

    /**
     * 切分一条注文为双行槽对序列。
     *
     * @param span 注条目；文本原样保留，只在槽界断开。
     * @param charsPerSlot 单槽容量（字数）；非正按 1 兜底，不除零。
     * @return 槽对序列，序与注文一致；空注为空表。
     */
    fun split(span: InterlineSpan, charsPerSlot: Int): List<InterlinePair> {
        if (span.contentLength == 0) return emptyList()
        val capacity = charsPerSlot.coerceAtLeast(1)

        val pairs = mutableListOf<InterlinePair>()
        var rest = span.text
        while (rest.isNotEmpty()) {
            val left = takeSlot(rest, capacity)
            rest = rest.substring(left.length)
            val right = if (rest.isEmpty()) "" else takeSlot(rest, capacity)
            rest = rest.substring(right.length)
            pairs += InterlinePair(left, right)
        }
        return pairs
    }

    /**
     * 取一个槽的文本。
     *
     * 为什么句读断点取窗口内最后一个：靠前的句读会把槽切碎、双行密度失真；
     * 靠后的句读既保停顿完整又尽量填满槽。窗口内无句读才硬切，避免把无标点专名串留到溢出。
     */
    private fun takeSlot(source: String, capacity: Int): String {
        val windowEnd = min(source.length, capacity)
        if (windowEnd <= 0) return ""
        val lastPunct = source.substring(0, windowEnd).indexOfLast { it in CLAUSE_PUNCTUATION }
        val cut = if (lastPunct >= 0) lastPunct + 1 else windowEnd
        return source.substring(0, cut)
    }
}
