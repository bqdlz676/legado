package io.legado.app.model

import io.legado.app.constant.AppLog
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.help.CacheManager
import io.legado.app.model.contentgate.ReviewQueueOps
import io.legado.app.model.contentgate.WhitelistOps
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject

/**
 * 拉取内容统一净化闸门（接线 R13）。
 *
 * 职责边界：
 * - 本对象只定义闸门接口形状、白名单 / 人工拦截持久化与拦截证据留痕；
 *   过滤规则本体由另一槽实现并通过 [provider] 接入。
 * - 章节正文、图片 URL、图片字节、音视频播放地址在落库 / 落缓存之前
 *   必须经过此处对应调用点，不允许存在绕过闸门直接入库的分支。
 * - provider 未安装（null）时按 [Verdict.Allow] 直通；契约约定：
 *   provider 接入后，识别不了的内容必须回落 [Verdict.Review]（入库但标记待复核），
 *   不允许直接当正常内容放行。
 */
object ContentGate {

    /** 被闸门评估的内容类别。 */
    enum class Kind {
        /** 章节正文（文本 / 漫画图片清单 HTML）。 */
        CHAPTER_TEXT,

        /** 漫画图片 URL 与待落盘字节。 */
        IMAGE_URL,

        /** 音频流地址 / 视频播放地址。 */
        MEDIA_URL,
    }

    /** 一次拦截的可回源证据：命中规则、来源 URL、原内容片段、类别、时刻。 */
    data class Evidence(
        val ruleId: String?,
        val ruleName: String?,
        val sourceUrl: String,
        val excerpt: String,
        val kind: Kind,
        val capturedAt: Long,
    )

    sealed interface Verdict {
        /** 放行；revised 为闸门修订后的内容（未修订时等于原文）。 */
        data class Allow(val revised: String) : Verdict

        /** 入库但标记待复核；evidence 可回源。 */
        data class Review(val reason: String, val evidence: Evidence) : Verdict

        /** 丢弃；不入库、不落缓存。 */
        data class Drop(val reason: String, val evidence: Evidence) : Verdict
    }

    /**
     * 媒体判定采样探针（R62）。
     *
     * 闸门判定过程不下载媒体文件；[durationMs] 只允许来自已经在播放 / 已 prepare
     * 的既有播放器采样（取不到为 null），[redirectHops] 为 URL 静态解析出的跳转链层数。
     * durationMs 为 null 时，时长类规则一律不生效，回落原 URL 判定，绝不放宽成 Allow。
     */
    data class MediaProbe(
        val durationMs: Long? = null,
        val redirectHops: Int = 0,
    ) {
        companion object {
            /** 无采样信息：时长未知、跳转链层数未知。 */
            val UNKNOWN = MediaProbe(null, 0)
        }
    }

    /** 规则提供方接口（由规则槽实现）。 */
    interface GateRuleProvider {
        fun siftText(ctx: Context, content: String): Verdict
        fun siftImageUrl(ctx: Context, url: String): Verdict
        fun siftMediaUrl(ctx: Context, url: String, probe: MediaProbe = MediaProbe.UNKNOWN): Verdict
        fun isWhitelisted(kind: Kind, key: String): Boolean
    }

    /** 规则提供方接入点；null 表示规则尚未安装。绑定动作挂账给规则槽。 */
    @Volatile
    var provider: GateRuleProvider? = null

    /**
     * 媒体采样解析器接入点（R62）；由播放器 / 缓存侧装配。
     * 只返回既有播放器已 prepare / 已播放媒体的采样结果，不下载媒体文件；
     * 返回 null 或时长未知时，时长类规则不生效，回落原 URL 判定。
     */
    @Volatile
    var mediaProbeResolver: ((String) -> MediaProbe)? = null

    /** 闸门评估上下文：携带书籍 / 章节身份，避免规则产物触碰主进程状态。 */
    data class Context(
        val bookUrl: String,
        val bookName: String,
        val bookOrigin: String,
        val chapterUrl: String,
        val chapterTitle: String,
        val kind: Kind,
    ) {
        companion object {
            fun of(book: Book, chapter: BookChapter, kind: Kind) = Context(
                bookUrl = book.bookUrl,
                bookName = book.name,
                bookOrigin = book.origin,
                chapterUrl = chapter.url,
                chapterTitle = chapter.title,
                kind = kind,
            )
        }
    }

    private const val WHITELIST_KEY = "content_gate_whitelist_v1"
    private const val DENY_KEY = "content_gate_deny_v1"
    private const val REVIEW_QUEUE_KEY = "content_gate_review_queue_v1"
    private const val EXCERPT_MAX = 200

    /** 复核队列条数上限：只留最近 N 条，避免永久缓存无限增长。 */
    const val REVIEW_QUEUE_MAX = 200

    // region 复核条目处置状态

    const val REVIEW_PENDING = "PENDING"
    const val REVIEW_ALLOWED = "ALLOWED"
    const val REVIEW_DROPPED = "DROPPED"
    const val REVIEW_IGNORED = "IGNORED"

    /**
     * 一条复核队列记录（R62）。
     *
     * 与章节侧车 `gateReview` 互补：侧车只挂正文 / 媒体章节身份；本队列是三类内容
     * （含图片 URL）统一可查询的待复核台账，落 CacheManager 永久口径，不新增 Room 实体。
     */
    data class ReviewEntry(
        val recordKey: String,
        val kind: Kind,
        val sourceUrl: String,
        val excerpt: String,
        val ruleId: String?,
        val ruleName: String?,
        val reason: String,
        val capturedAt: Long,
        val bookUrl: String?,
        val bookName: String?,
        val chapterUrl: String?,
        val chapterTitle: String?,
        val disposition: String,
        val resolvedAt: Long,
        val resolvedNote: String?,
    )

    // region 白名单（持久化在 appDb.cacheDao，CacheManager 永久口径 saveTime=0，不新增 Room 实体）

    /** 一条白名单记录：类别 + 放行 key（章节 URL / 图片 URL / 媒体 URL）。 */
    data class WhitelistEntry(val kind: Kind, val key: String)

    /** 白名单命中判定：key 为章节 URL 或媒体 / 图片 URL。 */
    fun isWhitelisted(kind: Kind, key: String): Boolean {
        if (key.isBlank()) return false
        val whitelist = readWhitelist() ?: return false
        return whitelist[kind.name]?.any { it == key } == true
    }

    /** 追加一条白名单；同 key 不重复写入。 */
    fun addWhitelist(kind: Kind, key: String) {
        if (key.isBlank()) return
        val current = readWhitelist() ?: emptyMap()
        val updated = WhitelistOps.add(current, kind.name, key)
        if (updated != current) {
            CacheManager.put(WHITELIST_KEY, GSON.toJson(updated), 0)
        }
    }

    /** 列出全部已放行条目；存储损坏 / 类别无法识别的条目跳过，不拼出无身份记录。 */
    fun listWhitelist(): List<WhitelistEntry> {
        val whitelist = readWhitelist() ?: return emptyList()
        return WhitelistOps.entries(whitelist).mapNotNull { (kindName, key) ->
            val kind = runCatching { Kind.valueOf(kindName) }.getOrNull() ?: return@mapNotNull null
            WhitelistEntry(kind, key)
        }
    }

    /**
     * 撤销单条白名单；写回后下次闸门判定即不再命中（读取方每次现读 CacheManager）。
     * 某类别清空后不留下空数组；整表清空时删除整条缓存。
     */
    fun removeWhitelist(kind: Kind, key: String) {
        if (key.isBlank()) return
        val current = readWhitelist() ?: return
        val updated = WhitelistOps.remove(current, kind.name, key)
        if (updated.isEmpty()) {
            CacheManager.delete(WHITELIST_KEY)
        } else {
            CacheManager.put(WHITELIST_KEY, GSON.toJson(updated), 0)
        }
    }

    /** 清空全部白名单；删除持久行与内存缓存，不保留空壳 JSON。 */
    fun clearWhitelist() {
        CacheManager.delete(WHITELIST_KEY)
    }

    private fun readWhitelist(): Map<String, List<String>>? {
        val raw = CacheManager.get(WHITELIST_KEY) ?: return null
        return GSON.fromJsonObject<Map<String, List<String>>>(raw).getOrNull()
    }

    // endregion

    // region 人工拦截名单（持久化口径与白名单同通道，不改形状、不新增 Room 实体）

    /** 人工拦截命中判定：key 为章节 URL 或媒体 / 图片 URL。 */
    fun isDenied(kind: Kind, key: String): Boolean {
        if (key.isBlank()) return false
        val deny = readDeny() ?: return false
        return deny[kind.name]?.any { it == key } == true
    }

    /** 追加一条人工拦截；同 key 不重复写入。 */
    fun addDeny(kind: Kind, key: String) {
        if (key.isBlank()) return
        val current = readDeny() ?: emptyMap()
        val updated = WhitelistOps.add(current, kind.name, key)
        if (updated != current) {
            CacheManager.put(DENY_KEY, GSON.toJson(updated), 0)
        }
    }

    /** 列出全部人工拦截条目；类别无法识别的条目跳过。 */
    fun listDeny(): List<WhitelistEntry> {
        val deny = readDeny() ?: return emptyList()
        return WhitelistOps.entries(deny).mapNotNull { (kindName, key) ->
            val kind = runCatching { Kind.valueOf(kindName) }.getOrNull() ?: return@mapNotNull null
            WhitelistEntry(kind, key)
        }
    }

    private fun readDeny(): Map<String, List<String>>? {
        val raw = CacheManager.get(DENY_KEY) ?: return null
        return GSON.fromJsonObject<Map<String, List<String>>>(raw).getOrNull()
    }

    // endregion

    // region 复核队列（R62）

    /** 把 Review 结论入账复核队列；同 key 待复核条目刷新时刻，已处置条目不复活。 */
    fun enqueueReview(ctx: Context, review: Verdict.Review) {
        val evidence = review.evidence
        val entry = ReviewEntry(
            recordKey = reviewKey(ctx.kind, evidence.ruleId, evidence.sourceUrl),
            kind = ctx.kind,
            sourceUrl = evidence.sourceUrl.ifBlank { ctx.chapterUrl },
            excerpt = evidence.excerpt,
            ruleId = evidence.ruleId,
            ruleName = evidence.ruleName,
            reason = review.reason,
            capturedAt = evidence.capturedAt,
            bookUrl = ctx.bookUrl.ifBlank { null },
            bookName = ctx.bookName.ifBlank { null },
            chapterUrl = ctx.chapterUrl.ifBlank { null },
            chapterTitle = ctx.chapterTitle.ifBlank { null },
            disposition = REVIEW_PENDING,
            resolvedAt = 0L,
            resolvedNote = null,
        )
        writeQueue(ReviewQueueOps.upsert(readQueue(), entry, REVIEW_QUEUE_MAX))
    }

    /** 复核队列全量（含已处置留痕），按捕获时刻倒序。 */
    fun listReviews(): List<ReviewEntry> =
        readQueue().sortedByDescending { it.capturedAt }

    /** 处置一条复核记录：放行 / 拦截 / 忽略；记录不存在时原样保留。 */
    fun resolveReview(recordKey: String, disposition: String, note: String? = null) {
        val queue = ReviewQueueOps.resolve(
            readQueue(),
            recordKey,
            disposition,
            System.currentTimeMillis(),
            note,
        )
        writeQueue(queue)
    }

    private fun readQueue(): List<ReviewEntry> {
        val raw = CacheManager.get(REVIEW_QUEUE_KEY) ?: return emptyList()
        return GSON.fromJsonObject<List<ReviewEntry>>(raw).getOrNull().orEmpty()
    }

    private fun writeQueue(queue: List<ReviewEntry>) {
        if (queue.isEmpty()) {
            CacheManager.delete(REVIEW_QUEUE_KEY)
        } else {
            CacheManager.put(REVIEW_QUEUE_KEY, GSON.toJson(queue), 0)
        }
    }

    private fun reviewKey(kind: Kind, ruleId: String?, sourceUrl: String): String =
        listOf(kind.name, ruleId ?: "-", sourceUrl).joinToString("|")

    // endregion

    // region 闸门调用点

    /** 章节正文评估。 */
    fun siftText(ctx: Context, content: String): Verdict {
        val ruleProvider = provider ?: return Verdict.Allow(content)
        if (ruleProvider.isWhitelisted(Kind.CHAPTER_TEXT, ctx.chapterUrl)) {
            return Verdict.Allow(content)
        }
        if (isDenied(Kind.CHAPTER_TEXT, ctx.chapterUrl)) {
            return denyDrop(ctx.chapterUrl, Kind.CHAPTER_TEXT)
        }
        val verdict = ruleProvider.siftText(ctx, content)
        if (verdict is Verdict.Review) enqueueReview(ctx, verdict)
        return verdict
    }

    /** 图片 URL / 字节评估。 */
    fun siftImageUrl(ctx: Context, url: String): Verdict {
        val ruleProvider = provider ?: return Verdict.Allow(url)
        if (ruleProvider.isWhitelisted(Kind.IMAGE_URL, url)) {
            return Verdict.Allow(url)
        }
        if (isDenied(Kind.IMAGE_URL, url)) {
            return denyDrop(url, Kind.IMAGE_URL)
        }
        val verdict = ruleProvider.siftImageUrl(ctx, url)
        if (verdict is Verdict.Review) enqueueReview(ctx, verdict)
        return verdict
    }

    /** 音频流地址 / 视频播放地址评估；probe 携带既有播放器采样的时长与跳转链层数。 */
    fun siftMediaUrl(ctx: Context, url: String, probe: MediaProbe = MediaProbe.UNKNOWN): Verdict {
        val ruleProvider = provider ?: return Verdict.Allow(url)
        if (ruleProvider.isWhitelisted(Kind.MEDIA_URL, url)) {
            return Verdict.Allow(url)
        }
        if (isDenied(Kind.MEDIA_URL, url)) {
            return denyDrop(url, Kind.MEDIA_URL)
        }
        // 入参未带采样时长时，由播放器 / 缓存侧解析器补采；取不到仍为未知，不放宽判定。
        val resolvedProbe = mediaProbeResolver?.invoke(url)?.takeIf { it.durationMs != null }
        val effectiveProbe = if (probe.durationMs != null) probe else resolvedProbe ?: probe
        val verdict = ruleProvider.siftMediaUrl(ctx, url, effectiveProbe)
        if (verdict is Verdict.Review) enqueueReview(ctx, verdict)
        return verdict
    }

    private fun denyDrop(sourceUrl: String, kind: Kind): Verdict.Drop {
        val evidence = buildEvidence(
            kind = kind,
            sourceUrl = sourceUrl,
            excerpt = sourceUrl,
            ruleId = "MANUAL_DENY",
            ruleName = "人工拦截规则",
        )
        return Verdict.Drop("人工拦截规则", evidence)
    }

    // endregion

    /**
     * 拦截证据留痕：写进拉取日志（AppLog），记录规则标识、规则名、URL、原内容片段。
     * 不允许只留一句“发现广告”。
     */
    fun recordInterception(evidence: Evidence) {
        val excerpt = evidence.excerpt
            .replace('\n', ' ')
            .replace('\r', ' ')
            .take(EXCERPT_MAX)
        AppLog.put(
            "ContentGate[${evidence.kind}] ${if (evidence.ruleName.isNullOrBlank()) "-" else evidence.ruleName} " +
                "ruleId=${evidence.ruleId ?: "-"} url=${evidence.sourceUrl} excerpt=$excerpt"
        )
    }

    /** 构造证据片段：截断原文，供 Review / Drop 留痕。 */
    fun buildEvidence(
        kind: Kind,
        sourceUrl: String,
        excerpt: String,
        ruleId: String? = null,
        ruleName: String? = null,
    ) = Evidence(
        ruleId = ruleId,
        ruleName = ruleName,
        sourceUrl = sourceUrl,
        excerpt = excerpt,
        kind = kind,
        capturedAt = System.currentTimeMillis(),
    )
}
