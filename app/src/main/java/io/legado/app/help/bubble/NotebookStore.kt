package io.legado.app.help.bubble

import android.content.Context

/**
 * 生字本本地存储 + 单词级复习闭环（规格 原文-04 §1「生字本」）。
 *
 * 边界口径：
 * - 不接 Room / 不动数据层迁移；单表条目以 SharedPreferences 内的转义行格式持久化，
 *   条目字段 = 词条 / 书名 / 章节标题 / 首次落库时间 / 复习次数 / 最近复习时间 / 是否已掌握。
 * - 同书同词条去重；空词条不落库；任何持久化异常都兜住返回 false，不抛到 UI 层。
 * - [encode] / [decode] 与复习判定 / 排序 / 计数均为纯函数，宿主 JVM 单测可直接验收。
 * - 旧版 4 字段行（无复习三字段）解码时按默认值兜底，不丢历史生字；云同步载荷仍只带
 *   词条 / 书名 / 章节 / 时间戳，复习状态为本地态，不进远端契约（最小同步，不破坏既有链）。
 */
object NotebookStore {

    /** 一条生字本记录。 */
    data class Entry(
        val token: String,
        val bookName: String,
        val chapterTitle: String,
        val timestamp: Long,
        /** 已复习次数；新条目默认 0。 */
        val reviewCount: Int = 0,
        /** 最近一次复习时间戳（毫秒）；0 表示从未复习。 */
        val lastReviewed: Long = 0L,
        /** 是否已掌握；掌握后不再进待复习队列。 */
        val mastered: Boolean = false,
    )

    private const val PREFS_NAME = "luowen_notebook"
    private const val KEY_ENTRIES = "entries"

    /** 复习间隔：距上次复习（从未复习则距首次落库）超过 7 天即进入待复习队列。 */
    const val REVIEW_GAP_MS: Long = 7L * 24 * 60 * 60 * 1000

    /** 复习满 5 次自动掌握（规格：5 次后 mastered=1）。 */
    const val MAX_REVIEW_COUNT = 5

    private const val DAY_MS: Long = 24 * 60 * 60 * 1000

    /** 追加一条记录；同书同词条已存在时返回 false；落库成功返回 true。 */
    fun add(
        context: Context,
        token: String,
        bookName: String,
        chapterTitle: String,
        now: Long = System.currentTimeMillis(),
    ): Boolean {
        val clean = token.trim()
        if (clean.isEmpty()) return false
        val entries = list(context).toMutableList()
        if (entries.any { it.token == clean && it.bookName == bookName }) return false
        entries.add(Entry(clean, bookName.trim(), chapterTitle.trim(), now))
        return persist(context, entries)
    }

    /** 读出全部记录（按落库先后）；无记录返回空列表。 */
    fun list(context: Context): List<Entry> = decode(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ENTRIES, null)
            .orEmpty(),
    )

    /**
     * 全量替换本地记录（云同步拉取侧专用）：与 [add] 的去重追加语义不同，
     * 直接用远端胜出清单整体覆盖；落库失败返回 false，不抛到 UI 层。
     */
    fun replaceAll(context: Context, entries: List<Entry>): Boolean = persist(context, entries)

    // ── 复习闭环纯函数（不触 Context，可 JVM 直测） ──────────────────────────

    /**
     * 是否到期待复习：未掌握、复习次数未满 [MAX_REVIEW_COUNT]，且距锚点时间超过 [REVIEW_GAP_MS]。
     * 锚点口径：复习过取 [Entry.lastReviewed]；从未复习回落 [Entry.timestamp]（首次落库时间）。
     */
    fun isDue(entry: Entry, now: Long): Boolean {
        if (entry.mastered) return false
        if (entry.reviewCount >= MAX_REVIEW_COUNT) return false
        return anchor(entry) < now - REVIEW_GAP_MS
    }

    /** 排序权重：距今天数 × (5 - reviewCount)，越大越靠前（越久没复习、复习次数越少越优先）。 */
    fun reviewWeight(entry: Entry, now: Long): Long {
        val days = ((now - anchor(entry)).coerceAtLeast(0L) / DAY_MS)
        val remaining = (MAX_REVIEW_COUNT - entry.reviewCount).coerceAtLeast(0)
        return days * remaining
    }

    /** 待复习清单：到期条目按权重降序；未到期 / 已掌握不入选。 */
    fun dueEntries(list: List<Entry>, now: Long = System.currentTimeMillis()): List<Entry> =
        list.filter { isDue(it, now) }.sortedByDescending { reviewWeight(it, now) }

    /** 待复习数量（到期条目计数）。 */
    fun pendingCount(list: List<Entry>, now: Long = System.currentTimeMillis()): Int =
        list.count { isDue(it, now) }

    /** 复习一次（纯函数）：次数 +1、刷新最近复习时间；满 5 次自动掌握。返回新条目。 */
    fun reviewOnce(entry: Entry, now: Long = System.currentTimeMillis()): Entry {
        val count = entry.reviewCount + 1
        return entry.copy(
            reviewCount = count,
            lastReviewed = now,
            mastered = entry.mastered || count >= MAX_REVIEW_COUNT,
        )
    }

    /** 手动标记已掌握（纯函数）。 */
    fun markMastered(entry: Entry): Entry = entry.copy(mastered = true)

    // ── 复习状态落库写回（定位键 = 词条 + 书名；失败返回 false，不抛到 UI 层） ──

    /** 复习一次并落库；条目不存在返回 false。 */
    fun reviewOnce(context: Context, entry: Entry, now: Long = System.currentTimeMillis()): Boolean =
        mutate(context, entry) { reviewOnce(it, now) }

    /** 标记已掌握并落库；条目不存在返回 false。 */
    fun markMastered(context: Context, entry: Entry): Boolean =
        mutate(context, entry) { markMastered(it) }

    private fun mutate(context: Context, entry: Entry, transform: (Entry) -> Entry): Boolean {
        val entries = list(context).toMutableList()
        val index = entries.indexOfFirst { it.token == entry.token && it.bookName == entry.bookName }
        if (index < 0) return false
        entries[index] = transform(entries[index])
        return persist(context, entries)
    }

    /** 复习锚点：复习过取最近复习时间，否则取首次落库时间。 */
    private fun anchor(entry: Entry): Long =
        if (entry.lastReviewed > 0L) entry.lastReviewed else entry.timestamp

    private fun persist(context: Context, entries: List<Entry>): Boolean = runCatching {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ENTRIES, encode(entries))
            .apply()
        true
    }.getOrDefault(false)

    /** 纯函数：条目列表 → 转义行文本（每行一条，字段以制表符分隔；7 字段）。 */
    internal fun encode(entries: List<Entry>): String = entries.joinToString("\n") { e ->
        listOf(
            e.token,
            e.bookName,
            e.chapterTitle,
            e.timestamp.toString(),
            e.reviewCount.toString(),
            e.lastReviewed.toString(),
            e.mastered.toString(),
        ).joinToString("\t") { escape(it) }
    }

    /**
     * 纯函数：转义行文本 → 条目列表。
     * 兼容旧版 4 字段行（复习三字段取默认值）；坏行 / 字段数越界 / 词条为空 / 时间戳非法一律跳过，不抛异常。
     */
    internal fun decode(raw: String): List<Entry> = raw.lineSequence()
        .filter { it.isNotBlank() }
        .mapNotNull { line ->
            val parts = line.split("\t").map(::unescape)
            if (parts.size < 4 || parts.size > 7) return@mapNotNull null
            val token = parts[0]
            val timestamp = parts[3].toLongOrNull() ?: return@mapNotNull null
            if (token.isBlank()) return@mapNotNull null
            Entry(
                token = token,
                bookName = parts[1],
                chapterTitle = parts[2],
                timestamp = timestamp,
                reviewCount = parts.getOrNull(4)?.toIntOrNull() ?: 0,
                lastReviewed = parts.getOrNull(5)?.toLongOrNull() ?: 0L,
                mastered = parts.getOrNull(6)?.toBooleanStrictOrNull() ?: false,
            )
        }
        .toList()

    private fun escape(s: String): String =
        s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n")

    private fun unescape(s: String): String {
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                val n = s[++i]
                when (n) {
                    't' -> sb.append('\t')
                    'n' -> sb.append('\n')
                    else -> sb.append(n)
                }
            } else {
                sb.append(c)
            }
            i++
        }
        return sb.toString()
    }
}
