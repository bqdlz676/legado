package io.legado.app.core.text.layout.excerptstyle

/** 出处拆分状态：完整拆出 / 无出处 / 只拆到人名 / 拆分失败兜底。 */
enum class SourceStatus {
    /** 破折号后拆出书名（人名可缺，如「——《诗经》」）。 */
    OK,

    /** 段尾无破折号：整段作正文，出处为空。 */
    NO_ATTRIBUTION,

    /** 有破折号但无书名号：出处只到人名；不许把正文整段吞成出处。 */
    PARTIAL_ATTRIBUTION,

    /** 破折号前正文为空：宁可整段当正文，不把正文全吞成出处；返原文兜底。 */
    INVALID,
}

/**
 * 引文正文与出处拆分结果。
 *
 * @property body 引文正文；[status] 为 [SourceStatus.INVALID] 时回退为整段原文。
 * @property attribution 出处人名（如「孔子」）；拆不到为 null。
 * @property work 出处书名（如《论语·学而》内文）；拆不到为 null。
 * @property status 拆分留痕状态，供统计对账。
 */
data class SourceSplit(
    val body: String,
    val attribution: String?,
    val work: String?,
    val status: SourceStatus,
)

/** 书名号结构：只取《》之间的内文，书名号本身不进 [SourceSplit.work]。 */
private val BOOK_REGEX = Regex("《([^》]*)》")

/** 段尾出处破折号：双破折号「——」为正文惯例，单「—」与半角「--」为容错口径。 */
private const val DASH_PAIR = "——"
private const val DASH_SINGLE = "—"
private const val DASH_PAIR_ASCII = "--"

/**
 * 出处拆分件：从引文末尾识别「——人名《书名》」结构，正文、人名、书名三段分开。
 * 纯字符串运算，不改入参；重复调用同一输入结果一致。
 */
class Source {

    /**
     * 拆一段引文。无破折号整段归正文；拆后正文为空时返原文兜底，出处留空。
     */
    fun source(text: String): SourceSplit {
        val trimmed = text.trim()
        val dash = lastDash(trimmed)

        if (dash == null) {
            return SourceSplit(body = trimmed, attribution = null, work = null, status = SourceStatus.NO_ATTRIBUTION)
        }

        val body = trimmed.substring(0, dash.index).trim()
        val tail = trimmed.substring(dash.index + dash.length).trim()

        // 破折号前无正文：整段都是出处会把引文正文吞掉，故回退整段当正文、出处留空。
        if (body.isEmpty()) {
            return SourceSplit(body = trimmed, attribution = null, work = null, status = SourceStatus.INVALID)
        }

        val bookMatch = BOOK_REGEX.find(tail)
        if (bookMatch != null) {
            val work = bookMatch.groupValues[1]
            val attribution = BOOK_REGEX.replace(tail, " ").trim().ifEmpty { null }
            return SourceSplit(body = body, attribution = attribution, work = work, status = SourceStatus.OK)
        }

        if (tail.isEmpty()) {
            return SourceSplit(body = body, attribution = null, work = null, status = SourceStatus.NO_ATTRIBUTION)
        }

        // 有破折号、有人名、无书名：出处只到人名即算拆成功，不向正文回吞。
        return SourceSplit(body = body, attribution = tail, work = null, status = SourceStatus.PARTIAL_ATTRIBUTION)
    }

    /** 取段尾最后一处出处破折号；正文插话中的破折号不应截断真正的尾出处。 */
    private fun lastDash(text: String): DashHit? {
        val pair = text.lastIndexOf(DASH_PAIR)
        if (pair >= 0) return DashHit(pair, DASH_PAIR.length)

        val single = text.lastIndexOf(DASH_SINGLE)
        if (single >= 0) return DashHit(single, DASH_SINGLE.length)

        val ascii = text.lastIndexOf(DASH_PAIR_ASCII)
        if (ascii >= 0) return DashHit(ascii, DASH_PAIR_ASCII.length)

        return null
    }

    private data class DashHit(val index: Int, val length: Int)
}
