package io.legado.app.ui.book.read.ink

import io.legado.app.help.bubble.BubbleEnv
import io.legado.app.utils.getPrefString
import io.legado.app.utils.putPrefString
import io.legado.app.utils.removePref

/**
 * X109 查典历史 / 收藏持久化件。
 *
 * 职责收口（查典是国学特色功能：用过的东西要能找回来，不许每次重查）：
 * - 查询历史：最近 [HISTORY_LIMIT] 条，去重、最新在前；点回按原词重走 [InkLexiconBridge.lookup]。
 * - 收藏：用户在命中条目上主动收藏；条目存重查键（token）+ 展示词头 + 类型标签。
 *
 * 键名单点定义在 [Keys]，面板 / 卡片不另造键名；前缀 `inkD20.` 与旧面键族隔离，老用户旧偏好不被覆盖。
 *
 * 边界口径（数据可信 = 命）：
 * - Context 缺失（纯 JVM 单测 / 未预热）→ 读回不可用态、写不落盘，不抛穿渲染层；
 * - 偏好类型不符 / 串坏 / 解析失败 → 回落空表，不补造条目、不猜历史；
 * - 读写异常由 runCatching 收敛，页面据 [StoreRead.Broken] 出「暂不可用」兜底文案，不崩、不空白。
 */
internal object InkLexiconStore {

    /** 偏好键族：历史 / 收藏各一键，全仓只在此处命名，面板与卡片不许自造键名。 */
    object Keys {
        /** 查询历史：换行分隔的 token 裸串，最新在前。 */
        const val HISTORY = "inkD20.lexiconHistory"

        /** 收藏条目：每行 `token\tlabel\tkind`，按收藏先后排列。 */
        const val FAVORITES = "inkD20.lexiconFavorites"
    }

    /** 历史保留条数；超出后淘汰最旧。理由：查典历史是回看索引，50 条覆盖近期用字又不撑爆偏好。 */
    const val HISTORY_LIMIT = 50

    /** 一条收藏：[token] 为重查键（回填 lookup），[label] 为命中词头展示，[kind] 为类型标签。 */
    data class Favorite(
        val token: String,
        val label: String,
        val kind: String,
    )

    /**
     * 读取结果三态：[Ok] 为正常读出（可能是空表）；[Broken] 为偏好读写 / 解析异常或 Context 缺失，
     * 页面据此出「暂不可用」兜底文案，与「确实一条都没有」的空表区分呈现；[Loading] 为组合期
     * 先落的装载中态，IO 读完回填 Ok/Broken，页面据此出读取中占位，不在主线程同步读偏好。
     */
    sealed interface StoreRead<out T> {
        /** 正常读出：[items] 即本结果携带的列表（历史词表 / 收藏条目表），可能为空表。 */
        data class Ok<out T>(val items: T) : StoreRead<T>
        /** 读写 / 解析异常或 Context 缺失：不携带列表，上层据此出「暂不可用」兜底文案。 */
        class Broken<out T> : StoreRead<T>
        /** 装载中：尚未回填；协程读完后替换为 [Ok] 或 [Broken]。 */
        object Loading : StoreRead<Nothing>
    }

    // ── 历史 ──────────────────────────────────────────────────────────

    /**
     * 记录一次查典：空词不落；同词去重后置顶；截断到 [HISTORY_LIMIT]。
     * @return 落盘是否成功；false 时页面仍保留当前内存态，不伪造已存。
     */
    fun recordHistory(token: String): Boolean {
        val key = sanitize(token)
        if (key.isEmpty()) return false
        val current = when (val r = readHistory()) {
            is StoreRead.Ok -> r.items
            is StoreRead.Broken -> emptyList()
            is StoreRead.Loading -> emptyList()
        }
        val next = (listOf(key) + current.filterNot { it == key }).take(HISTORY_LIMIT)
        return persistLines(Keys.HISTORY, next)
    }

    /** 读历史（最新在前）；Context 缺失 / 偏好异常回落 [StoreRead.Broken]。 */
    fun readHistory(): StoreRead<List<String>> {
        val (raw, broken) = readRaw(Keys.HISTORY)
        if (broken) return StoreRead.Broken()
        if (raw == null) return StoreRead.Ok(emptyList())
        val items = raw.lineSequence().map { sanitize(it) }.filter { it.isNotEmpty() }.toList()
        return StoreRead.Ok(items)
    }

    /** 删单条历史；空词不处理。返回落盘是否成功。 */
    fun removeHistory(token: String): Boolean {
        val key = sanitize(token)
        if (key.isEmpty()) return false
        val current = when (val r = readHistory()) {
            is StoreRead.Ok -> r.items
            is StoreRead.Broken -> emptyList()
            is StoreRead.Loading -> emptyList()
        }
        val next = current.filterNot { it == key }
        return persistLines(Keys.HISTORY, next)
    }

    /** 清空历史；返回落盘是否成功。 */
    fun clearHistory(): Boolean = removeKey(Keys.HISTORY)

    // ── 收藏 ──────────────────────────────────────────────────────────

    /**
     * 收藏命中条目；同 token 重复收藏只刷新展示词头 / 类型并置顶，不重复入列。返回落盘是否成功。
     */
    fun addFavorite(token: String, label: String, kind: String): Boolean {
        val key = sanitize(token)
        if (key.isEmpty()) return false
        val entry = Favorite(key, sanitize(label).ifEmpty { key }, sanitize(kind))
        val current = when (val r = readFavorites()) {
            is StoreRead.Ok -> r.items
            is StoreRead.Broken -> emptyList()
            is StoreRead.Loading -> emptyList()
        }
        val next = listOf(entry) + current.filterNot { it.token == key }
        return persistFavoriteLines(next)
    }

    /** 取消收藏；返回落盘是否成功。 */
    fun removeFavorite(token: String): Boolean {
        val key = sanitize(token)
        if (key.isEmpty()) return false
        val current = when (val r = readFavorites()) {
            is StoreRead.Ok -> r.items
            is StoreRead.Broken -> emptyList()
            is StoreRead.Loading -> emptyList()
        }
        val next = current.filterNot { it.token == key }
        return persistFavoriteLines(next)
    }

    /** 读收藏；Context 缺失 / 偏好异常回落 [StoreRead.Broken]。 */
    fun readFavorites(): StoreRead<List<Favorite>> {
        val (raw, broken) = readRaw(Keys.FAVORITES)
        if (broken) return StoreRead.Broken()
        if (raw == null) return StoreRead.Ok(emptyList())
        val items = raw.lineSequence().mapNotNull { line ->
            val p = line.split('\t')
            if (p.size < 2) return@mapNotNull null
            val token = sanitize(p[0])
            val label = sanitize(p.getOrElse(1) { "" })
            val kind = sanitize(p.getOrElse(2) { "" })
            if (token.isEmpty()) null else Favorite(token, label.ifEmpty { token }, kind)
        }.toList()
        return StoreRead.Ok(items)
    }

    /** 是否已收藏（按 token）；读异常按未收藏处理，不误标已藏。 */
    fun isFavorite(token: String): Boolean {
        val key = sanitize(token)
        if (key.isEmpty()) return false
        return when (val r = readFavorites()) {
            is StoreRead.Ok -> r.items.any { it.token == key }
            is StoreRead.Broken -> false
            is StoreRead.Loading -> false
        }
    }

    // ── 内部读写 ───────────────────────────────────────────────────────

    /**
     * 读原始串；返回 `(值, 是否异常)`。Context 取不到或 SP 抛异常（含类型不符 ClassCastException）
     * 一律标 broken，调用方据此走兜底呈现，不把异常抛到 Compose 层。
     */
    private fun readRaw(key: String): Pair<String?, Boolean> {
        val ctx = BubbleEnv.ctx() ?: return null to true
        return runCatching { ctx.getPrefString(key, null) }
            .fold(onSuccess = { it to false }, onFailure = { null to true })
    }

    private fun persistLines(key: String, items: List<String>): Boolean {
        val ctx = BubbleEnv.ctx() ?: return false
        val raw = items.joinToString("\n")
        return runCatching { ctx.putPrefString(key, raw) }.isSuccess
    }

    private fun persistFavoriteLines(items: List<Favorite>): Boolean {
        val ctx = BubbleEnv.ctx() ?: return false
        val raw = items.joinToString("\n") { "${it.token}\t${it.label}\t${it.kind}" }
        return runCatching { ctx.putPrefString(Keys.FAVORITES, raw) }.isSuccess
    }

    private fun removeKey(key: String): Boolean {
        val ctx = BubbleEnv.ctx() ?: return false
        return runCatching { ctx.removePref(key) }.isSuccess
    }

    /** 剥除控制字符（换行 / 制表 / 回车），避免污染行 / 字段分隔；其余字符原样保留，不做繁简转换。 */
    private fun sanitize(raw: String): String =
        raw.trim().replace('\n', ' ').replace('\r', ' ').replace('\t', ' ').trim()
}
