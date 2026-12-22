package io.legado.app.ui.main.bookshelf

import io.legado.app.core.compute.DefaultTextNormalizer
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup
import io.legado.app.help.book.isLocal
import io.legado.app.help.search.pinyin.PinyinBookIndex

/**
 * X101 · 书架本地搜索 / 筛选纯 JVM 层（不依赖 Compose / Android，宿主单测可直接喂 `List<Book>`）。
 *
 * 口径（全部回源真实 Book 字段，不造第二套状态）：
 * - 搜索：书名 / 作者 / 来源名 / 来源标识 / 分类 / 简介六字段子串包含；空白与大小写规整后比较；空词不缩窄结果。
 *   （此处有意偏离旧 View 版：旧版 `Book.contains` 大小写敏感，本层双侧 `lowercase()` 后比较为大小写不敏感，
 *   搜索体验更好，属改进而非退化；字段表与旧版六字段一致。）
 * - 阅读状态：章节进度三分——未读（进度 0）/ 在读（0 < 进度 < 1）/ 读完（进度 ≥ 1）；
 *   进度尺子与卡片 [ShelfBookMath.progressOf] 同一把（`durChapterIndex + 1 / totalChapterNum`，夹紧 0..1）。
 * - 分组：`book.group` 位掩码与真实 [BookGroup.groupId] 按位与命中；无用户组位的书卷归「未分组」合成项（groupId = 0L）。
 * - 来源：本地书取文件名（`originName`），联网书取书源名（`originName`）；缺兜底串，不返回空串。
 *
 * 本层只做判定与 facet 推导，不碰数据库订阅、不碰画面；过滤结果顺序沿用入参
 * （书架「最近阅读时间降序」仍由宿主既有 `sortedByDescending { durChapterTime }` 负责）。
 */

/** 阅读状态三分册；[label] 为画面直读文案。 */
enum class ShelfReadStatus(val label: String) {
    UNREAD("未读"),
    READING("在读"),
    FINISHED("读完"),
}

/**
 * 书架筛选态（会话内内存持有，不落盘）。
 *
 * 不落盘理由：筛选是一次性视图收窄，不是阅读偏好；若持久化，下次进书架会残留上一次的条件，
 * 主入口首屏看不到全架。进程内保留即可——切 Tab / 重组 / 旋转配置变更都在进程内，状态随 Fragment 字段保留；
 * 进程死亡后清空属预期行为，不恢复旧条件。
 */
data class ShelfFilterState(
    val query: String = "",
    val statuses: Set<ShelfReadStatus> = emptySet(),
    val groupIds: Set<Long> = emptySet(),
    val sourceKeys: Set<String> = emptySet(),
) {
    /** 是否存在任一收窄条件（空词 + 三类全空 = 不过滤）。 */
    val active: Boolean
        get() = query.isNotBlank() ||
            statuses.isNotEmpty() ||
            groupIds.isNotEmpty() ||
            sourceKeys.isNotEmpty()

    /** 复位全部条件，回到全架。 */
    fun reset(): ShelfFilterState = ShelfFilterState()
}

/** 状态 facet：在册状态 + 当前书架计数 + 选中位。 */
data class ShelfStatusFacet(
    val status: ShelfReadStatus,
    val count: Int,
    val selected: Boolean,
)

/** 分组 facet：[groupId] = 0L 为「未分组」合成项；[label] 取真实分组名。 */
data class ShelfGroupFacet(
    val groupId: Long,
    val label: String,
    val count: Int,
    val selected: Boolean,
)

/** 来源 facet：[key] 为来源展示键（本地文件名 / 联网书源名），[label] 与 key 同文。 */
data class ShelfSourceFacet(
    val key: String,
    val label: String,
    val count: Int,
    val selected: Boolean,
)

object ShelfLocalFilter {

    /** 空白 / 大小写规整：连续空白压单空格、去首尾、转小写；规整后空白串回落空串。 */
    fun normalize(raw: String): String =
        DefaultTextNormalizer().normalize(raw).trim().lowercase()

    /**
     * 查询词命中判定：先跑六字段子串（[Book.name] / [Book.author] / [Book.originName] /
     * [Book.origin] / [Book.kind] / [Book.intro]，与旧 View 版 `Book.contains` 字段表一致）；
     * 子串未命中且查询为纯拉丁 / 数字串时，再走 [PinyinBookIndex] 拼音归一匹配书名 / 作者
     * （离线可用，不依赖网络；缺音字按原字保留，不猜读音）。空词恒 true。
     * 每字段一次规整 + 一次包含判定，O(1) 内存，不建集合、不爆分配。
     */
    fun matchesQuery(book: Book, query: String): Boolean {
        val q = normalize(query)
        if (q.isEmpty()) return true
        if (substringHit(book, q)) return true
        // 拉丁查询：拼音归一兜底；汉字查询不进拼音分支（汉字子串已在上一步覆盖）。
        if (PinyinBookIndex.isLatinQuery(q)) {
            val entry = PinyinBookIndex.BookEntry(book.name, book.author, book.originName)
            return PinyinBookIndex.score(entry, q) >= 0
        }
        return false
    }

    /** 六字段子串包含：双侧规整后大小写不敏感；见层 KDoc 字段表。 */
    private fun substringHit(book: Book, q: String): Boolean =
        normalize(book.name).contains(q)
            || normalize(book.author).contains(q)
            || normalize(book.originName).contains(q)
            || normalize(book.origin).contains(q)
            || book.kind?.let { normalize(it).contains(q) } == true
            || book.intro?.let { normalize(it).contains(q) } == true

    /** 章节口径进度：与卡片同一把尺子（总章数未知时回落 0）。 */
    private fun progressOf(book: Book): Float =
        ShelfBookMath.progressOf(book.durChapterIndex, book.totalChapterNum)

    /** 阅读状态三分；总章数未知（0）回落未读。 */
    fun statusOf(book: Book): ShelfReadStatus {
        val progress = progressOf(book)
        return when {
            progress <= 0f -> ShelfReadStatus.UNREAD
            progress >= 1f -> ShelfReadStatus.FINISHED
            else -> ShelfReadStatus.READING
        }
    }

    /** 来源展示键：本地取文件名，联网取书源名；缺兜底不返回空串。 */
    fun sourceKey(book: Book): String {
        val named = book.originName.trim()
        if (named.isNotEmpty()) return named
        if (book.isLocal) return "本地书卷"
        val origin = book.origin.trim()
        return if (origin.isNotEmpty()) origin else "未知来源"
    }

    /** 书卷是否命中任一选中分组（位掩码与）；「未分组」合成键 0L 仅命中无用户组位的书卷。 */
    private fun inAnyGroup(book: Book, groupIds: Set<Long>): Boolean {
        val hasUserGroup = groupIds.any { it != 0L && book.group and it > 0L }
        if (hasUserGroup) return true
        // 选了「未分组」且该书确无任何用户组位 → 命中。
        return groupIds.contains(0L)
    }

    /** 单书是否命中当前筛选态：查询 + 三类叠加；类内多选为或（成员命中任一即入列），类间相与（四类同时命中）。 */
    fun match(book: Book, state: ShelfFilterState): Boolean {
        if (!matchesQuery(book, state.query)) return false
        if (state.statuses.isNotEmpty() && statusOf(book) !in state.statuses) return false
        if (state.groupIds.isNotEmpty() && !inAnyGroup(book, state.groupIds)) return false
        if (state.sourceKeys.isNotEmpty() && sourceKey(book) !in state.sourceKeys) return false
        return true
    }

    /** 应用筛选：返回命中书卷新列表（不改名、不改序、不判重）；条件为空时原样拷贝。 */
    fun apply(books: List<Book>, state: ShelfFilterState): List<Book> =
        if (!state.active) books.toList() else books.filter { match(it, state) }

    /** 状态 facet：三类全量在册，计数来自当前书架。 */
    fun statusFacets(
        books: List<Book>,
        selected: Set<ShelfReadStatus>,
    ): List<ShelfStatusFacet> = enumValues<ShelfReadStatus>().map { status ->
        ShelfStatusFacet(
            status = status,
            count = books.count { statusOf(it) == status },
            selected = status in selected,
        )
    }

    /**
     * 分组 facet：只列当前书架上有书的真实用户组（groupId > 0）+ 「未分组」合成项；
     * 空组不占芯片位；选中的组即使当前计数为 0 也保留，避免筛选态下芯片突然消失。
     */
    fun groupFacets(
        books: List<Book>,
        groups: List<BookGroup>,
        selected: Set<Long>,
    ): List<ShelfGroupFacet> {
        val userGroups = groups.filter { it.groupId > 0 }
        val rows = userGroups.map { group ->
            val count = books.count { it.group and group.groupId > 0L }
            ShelfGroupFacet(
                groupId = group.groupId,
                label = group.groupName,
                count = count,
                selected = group.groupId in selected,
            )
        }.filter { it.count > 0 || it.selected }
        val ungroupedCount = books.count { book ->
            userGroups.none { book.group and it.groupId > 0L }
        }
        val ungrouped = ShelfGroupFacet(
            groupId = 0L,
            label = "未分组",
            count = ungroupedCount,
            selected = 0L in selected,
        )
        return if (ungroupedCount > 0 || ungrouped.selected) rows + ungrouped else rows
    }

    /** 来源 facet：按来源键聚合计数，书多的排前；同名来源不重复出芯片。 */
    fun sourceFacets(
        books: List<Book>,
        selected: Set<String>,
    ): List<ShelfSourceFacet> = books
        .groupBy { sourceKey(it) }
        .map { (key, list) ->
            ShelfSourceFacet(
                key = key,
                label = key,
                count = list.size,
                selected = key in selected,
            )
        }
        .sortedByDescending { it.count }
}
