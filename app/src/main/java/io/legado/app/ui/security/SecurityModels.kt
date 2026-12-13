package io.legado.app.ui.security

import io.legado.app.model.ContentGate

/**
 * 安全台 · 领域模型（R16）。
 *
 * 本层只做记录建模与日志文本解析；不新造判定逻辑，闸门分级结论仍由
 * [ContentGate.provider]（DefaultGateRuleProvider）产出，本件只消费其 Verdict 与 Evidence。
 */

/** 闸门处置结论：Review=入库待复核；Drop=丢弃隔离。 */
enum class ThreatVerdict(val label: String) {
    REVIEW("待复核"),
    DROP("已拦截"),
}

/** 被评估内容类别，与 [ContentGate.Kind] 一一对应。 */
enum class ThreatKind(val label: String) {
    CHAPTER_TEXT("正文"),
    IMAGE_URL("图片"),
    MEDIA_URL("媒体");

    fun toGateKind(): ContentGate.Kind = when (this) {
        CHAPTER_TEXT -> ContentGate.Kind.CHAPTER_TEXT
        IMAGE_URL -> ContentGate.Kind.IMAGE_URL
        MEDIA_URL -> ContentGate.Kind.MEDIA_URL
    }

    companion object {
        fun fromGateKind(kind: ContentGate.Kind): ThreatKind = when (kind) {
            ContentGate.Kind.CHAPTER_TEXT -> CHAPTER_TEXT
            ContentGate.Kind.IMAGE_URL -> IMAGE_URL
            ContentGate.Kind.MEDIA_URL -> MEDIA_URL
        }

        fun fromName(name: String?): ThreatKind =
            entries.firstOrNull { it.name == name } ?: CHAPTER_TEXT
    }
}

/**
 * 一条威胁档案记录。
 *
 * @param pending 仍挂在章节侧车 `gateReview` 上（待复核未处置）；日志留痕条目为 false。
 * @param bookUrl / chapterUrl 侧车可回的书籍 · 章节身份；日志条目可能为空。
 */
data class ThreatRecord(
    val recordKey: String,
    val kind: ThreatKind,
    val verdict: ThreatVerdict,
    val ruleId: String?,
    val ruleName: String?,
    val sourceUrl: String,
    val excerpt: String,
    val capturedAt: Long,
    val bookUrl: String?,
    val bookName: String?,
    val chapterUrl: String?,
    val chapterTitle: String?,
    val pending: Boolean,
)

/** 书源静态体检命中项。 */
data class SourceHit(
    val field: String,
    val verdict: ThreatVerdict,
    val ruleId: String?,
    val ruleName: String?,
    val excerpt: String,
)

/** 书源体检分级：高=含 Drop；留意=仅 Review；洁净=全部 Allow。 */
enum class SourceGrade(val label: String) {
    HIGH("高风险"),
    WATCH("留意"),
    CLEAN("洁净"),
}

/** 单个书源的体检结果。 */
data class SourceScanResult(
    val sourceUrl: String,
    val sourceName: String,
    val sourceGroup: String?,
    val enabled: Boolean,
    val grade: SourceGrade,
    val hits: List<SourceHit>,
    val scannedAt: Long,
)

/** 隔离区条目：被闸门丢弃 / 未挂复核标记的记录。 */
data class IsolationEntry(
    val recordKey: String,
    val kind: ThreatKind,
    val verdict: ThreatVerdict,
    val ruleId: String?,
    val ruleName: String?,
    val sourceUrl: String,
    val excerpt: String,
    val capturedAt: Long,
    val restored: Boolean,
)

/** 复核队列处置状态，与 [ContentGate] 复核台账 disposition 一一对应。 */
enum class ReviewDisposition(val label: String) {
    PENDING("待复核"),
    ALLOWED("已放行"),
    DROPPED("已拦截"),
    IGNORED("已忽略");

    companion object {
        fun fromName(name: String?): ReviewDisposition =
            entries.firstOrNull { it.name == name } ?: PENDING
    }
}

/**
 * 复核队列条目（R62）：消费 UI 直读 [ContentGate] 复核台账，三类内容统一可处置。
 *
 * @param pending 仍待处置；已放行 / 已拦截 / 已忽略为留痕状态。
 */
data class ReviewQueueEntry(
    val recordKey: String,
    val kind: ThreatKind,
    val disposition: ReviewDisposition,
    val ruleId: String?,
    val ruleName: String?,
    val sourceUrl: String,
    val excerpt: String,
    val reason: String,
    val capturedAt: Long,
    val bookUrl: String?,
    val bookName: String?,
    val chapterUrl: String?,
    val chapterTitle: String?,
)

/**
 * AppLog 闸门留痕文本解析。
 *
 * 留痕格式（ContentGate.recordInterception）：
 * `ContentGate[<KIND>] <ruleName> ruleId=<id> url=<url> excerpt=<excerpt>`
 * 解析失败返回 null，不允许拼出无证据结论。
 */
object ThreatLogParser {

    private const val PREFIX = "ContentGate["

    fun parse(message: String?, at: Long): ThreatRecord? {
        if (message.isNullOrBlank() || !message.startsWith(PREFIX)) return null
        val kindName = message.substringAfter("[").substringBefore("]", "")
        val body = message.substringAfter("] ", "")
        if (body.isBlank()) return null

        val ruleId = between(body, "ruleId=", " url=").ifBlank { null }
        val url = between(body, " url=", " excerpt=")
        val excerpt = body.substringAfter(" excerpt=", "").trim()
        val ruleName = body.substringBefore(" ruleId=", body).trim().ifBlank { null }
        if (url.isBlank() && excerpt.isBlank()) return null

        val kind = ThreatKind.fromName(kindName)
        val recordKey = buildKey(kind.name, ruleId, url)
        return ThreatRecord(
            recordKey = recordKey,
            kind = kind,
            verdict = ThreatVerdict.DROP,
            ruleId = ruleId,
            ruleName = ruleName,
            sourceUrl = url,
            excerpt = excerpt,
            capturedAt = at,
            bookUrl = null,
            bookName = null,
            chapterUrl = url.takeIf { kind == ThreatKind.CHAPTER_TEXT },
            chapterTitle = null,
            pending = false,
        )
    }

    /** 稳定去重键：类别 + 规则 + 来源；片段不进身份，避免同一证据留痕截尾不同而重复入账。 */
    fun buildKey(kind: String, ruleId: String?, url: String): String =
        listOf(kind, ruleId ?: "-", url).joinToString("|")

    private fun between(s: String, start: String, end: String): String {
        val i = s.indexOf(start)
        if (i < 0) return ""
        val rest = s.substring(i + start.length)
        val j = rest.indexOf(end)
        return if (j < 0) rest else rest.substring(0, j)
    }
}
