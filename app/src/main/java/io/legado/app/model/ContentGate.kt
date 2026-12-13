package io.legado.app.model

import io.legado.app.constant.AppLog
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.help.CacheManager
import io.legado.app.model.contentgate.WhitelistOps
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject

/**
 * 拉取内容统一净化闸门（接线 R13）。
 *
 * 职责边界：
 * - 本对象只定义闸门接口形状、白名单持久化与拦截证据留痕；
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
     * 规则提供方接口（由规则槽实现）。
     * 每个方法都必须先自行核对白名单；白名单命中直接 Allow。
     */
    interface GateRuleProvider {
        fun siftText(ctx: Context, content: String): Verdict
        fun siftImageUrl(ctx: Context, url: String): Verdict
        fun siftMediaUrl(ctx: Context, url: String): Verdict
        fun isWhitelisted(kind: Kind, key: String): Boolean
    }

    /** 规则提供方接入点；null 表示规则尚未安装。绑定动作挂账给规则槽。 */
    @Volatile
    var provider: GateRuleProvider? = null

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
    private const val EXCERPT_MAX = 200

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

    // region 闸门调用点

    /** 章节正文评估。 */
    fun siftText(ctx: Context, content: String): Verdict {
        val ruleProvider = provider ?: return Verdict.Allow(content)
        if (ruleProvider.isWhitelisted(Kind.CHAPTER_TEXT, ctx.chapterUrl)) {
            return Verdict.Allow(content)
        }
        return ruleProvider.siftText(ctx, content)
    }

    /** 图片 URL / 字节评估。 */
    fun siftImageUrl(ctx: Context, url: String): Verdict {
        val ruleProvider = provider ?: return Verdict.Allow(url)
        if (ruleProvider.isWhitelisted(Kind.IMAGE_URL, url)) {
            return Verdict.Allow(url)
        }
        return ruleProvider.siftImageUrl(ctx, url)
    }

    /** 音频流地址 / 视频播放地址评估。 */
    fun siftMediaUrl(ctx: Context, url: String): Verdict {
        val ruleProvider = provider ?: return Verdict.Allow(url)
        if (ruleProvider.isWhitelisted(Kind.MEDIA_URL, url)) {
            return Verdict.Allow(url)
        }
        return ruleProvider.siftMediaUrl(ctx, url)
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
