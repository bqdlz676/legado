package io.legado.app.core.a2.share2

/**
 * 分享层统计快照。
 *
 * @param shares 分享产物生成次数
 * @param excerptsTrimmed 触发超长截断的次数
 * @param attributionAssembled 出处行拼装次数
 * @param sizeClamped 受长度上限收口的次数
 * @param emptyAttributions 全空字段、出处行收口为空的次数
 * @param trimmedChars 累计被截掉的字符数
 * @param emptyExcerpts 空文案截取收口为空的次数
 * @param attributionChars 累计出处行字符数
 * @param excerptChars 累计正文截取段字符数
 */
data class ShareStatsSnapshot(
    val shares: Int,
    val excerptsTrimmed: Int,
    val attributionAssembled: Int,
    val sizeClamped: Int,
    val emptyAttributions: Int,
    val trimmedChars: Int,
    val emptyExcerpts: Int,
    val attributionChars: Int,
    val excerptChars: Int,
) {
    /** 空基线：计数归零，避免下游对空快照拆字段。 */
    companion object {
        val EMPTY = ShareStatsSnapshot(0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 分享层统计记录仪；正文截取、出处拼装与长度收口分别留痕。
 *
 * 为什么计数放在记录仪而不是拼装件：单件只回答一次产物，跨多次分享的累计
 * 属于会话级状态，单列一件避免业务件被统计职责污染。
 */
class ShareStatsRecorder {

    private var shares = 0
    private var trimmed = 0
    private var attributions = 0
    private var clamped = 0
    private var emptyAttribution = 0
    private var trimmedChars = 0
    private var emptyExcerpts = 0
    private var attributionChars = 0
    private var excerptChars = 0

    /** 记一次正文截取；按是否超长截断入账，连带累计截掉字符数、空截取与成段长度。 */
    fun recordExcerpt(trimmed: Boolean, droppedChars: Int, empty: Boolean, resultLength: Int) {
        shares++
        excerptChars += resultLength
        if (trimmed) {
            this.trimmed++
            clamped++
            trimmedChars += droppedChars
        }
        if (empty) emptyExcerpts++
    }

    /** 记一次出处行拼装；全空字段计入空出处，连带累计字符数。 */
    fun recordAttribution(assembled: String) {
        attributions++
        attributionChars += assembled.length
        if (assembled.isEmpty()) emptyAttribution++
    }

    /** 取当前快照；不暴露可变内部状态。 */
    fun snapshot(): ShareStatsSnapshot = ShareStatsSnapshot(
        shares = shares,
        excerptsTrimmed = trimmed,
        attributionAssembled = attributions,
        sizeClamped = clamped,
        emptyAttributions = emptyAttribution,
        trimmedChars = trimmedChars,
        emptyExcerpts = emptyExcerpts,
        attributionChars = attributionChars,
        excerptChars = excerptChars,
    )
}
