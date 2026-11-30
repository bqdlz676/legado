package io.legado.app.core.shelf

/**
 * 书架排序键（四类，对齐老书架既有口径）。
 *
 * 口径回源：
 * - [LAST_READ] 最近阅读：按阅读时间降序，回源 `app/src/main/java/io/legado/app/ui/main/bookshelf/InkShelfFragment.kt:165`
 *   （`list.sortedByDescending { it.durChapterTime }`）。
 * - [ADDED_TIME] 添加时间：按入库时间降序。
 * - [TITLE] 书名：字典序升序。
 * - [AUTHOR] 作者：字典序升序。
 *
 * 为什么归 core：排序规则是零平台依赖的纯 JVM 规则，可在纯 JVM 下单测；视觉侧不得自排顺序。
 */
enum class ShelfOrderKey {
    LAST_READ,
    ADDED_TIME,
    TITLE,
    AUTHOR,
}

/**
 * 书架分组模式。
 *
 * 口径回源：[NONE] 无分组平铺，回源 `InkShelfFragment.kt:131` 注释「新书架是单组平铺，
 * 没有旧版『子分组退回根分组』层级」；[SERIES] 按系列；[TAG] 按标签。
 */
enum class ShelfGroupMode {
    NONE,
    SERIES,
    TAG,
}

/**
 * 书架书籍纯数据快照（core 侧不持有 Room 实体）。
 *
 * 接入层（Fragment / DAO 映射）负责把 `Book` 实体换算成本模型；core 只认这份不可变数据，
 * 不 import `io.legado.app.data.entities.Book`，保证纯 JVM 可复用。
 *
 * @param id 稳定标识：bookUrl 优先，空串回落「书名|作者」（回源 `ShelfBookUi.kt:89`）
 * @param lastReadTime 最近阅读时间戳（毫秒），驱动 [ShelfOrderKey.LAST_READ]
 * @param addedTime 入库时间戳（毫秒），驱动 [ShelfOrderKey.ADDED_TIME]
 * @param series 系列名；空白 / null 落「未分系列」组
 * @param tags 标签集合；空集合落「未标签」组
 * @param progress 阅读进度 0f..1f（功能面只读数值，不画进度线）
 * @param isNew 是否最近新增（7 天窗口判定回源 `ShelfTokens.kt:111` / `ShelfBookUi.kt:64-68`）
 */
data class ShelfBookEntry(
    val id: String,
    val title: String,
    val author: String,
    val lastReadTime: Long,
    val addedTime: Long,
    val series: String?,
    val tags: List<String>,
    val progress: Float,
    val isNew: Boolean,
)

/**
 * 排序与分组纯函数规则（功能内核，零 android / 零 ui import）。
 *
 * 稳定排序保证：Kotlin `sortedWith` 本身稳定（相等元素保持原相对顺序）；本策略在主键并列时
 * 再按 [ShelfBookEntry.id] 字典序兜底，消除并列不确定性——同一份输入跑两次，结果逐位一致，
 * 不会出现同键并列元素互相抖动。
 */
object ShelfOrderPolicy {

    /** [ShelfGroupMode.NONE] 下唯一分组名。 */
    const val GROUP_NONE: String = "全部"

    /** 系列缺失时的兜底分组名。 */
    const val GROUP_NO_SERIES: String = "未分系列"

    /** 标签缺失时的兜底分组名。 */
    const val GROUP_NO_TAG: String = "未标签"

    /**
     * 主键比较：返回负 / 零 / 正；并列返回 0，交给 [sort] 的 id 兜底键。
     *
     * 时间类一律降序（新的在前）；文本类一律升序（字典序）。
     */
    private fun primaryCompare(key: ShelfOrderKey, a: ShelfBookEntry, b: ShelfBookEntry): Int = when (key) {
        ShelfOrderKey.LAST_READ -> b.lastReadTime.compareTo(a.lastReadTime)
        ShelfOrderKey.ADDED_TIME -> b.addedTime.compareTo(a.addedTime)
        ShelfOrderKey.TITLE -> compareText(a.title, b.title)
        ShelfOrderKey.AUTHOR -> compareText(a.author, b.author)
    }

    /**
     * 文本比较：先折叠空白，再按 UTF-16 代码单元（Char）字典序比较（Kotlin `String.compareTo` 语义）。
     *
     * 口径说明：BMP 平面内字符（码点 ≤ U+FFFF，含常用汉字）的 UTF-16 代码单元即码点本身，
     * 在此序下等价于码点序；补充平面字符（码点 > U+FFFF）以代理对两个代码单元参与比较，
     * 其次序与纯码点序在「BMP 字符 / 补充平面字符」混合比较时可能不一致。
     *
     * 为什么不用 `java.text.Collator`：Collator 依赖默认 Locale，纯 JVM 单测在不同时区 /
     * 语言环境下结果可能漂移；当前 UTF-16 代码单元序确定、可复现，中文拼音 / 笔画 /
     * 本地化观感差异归后续视觉 / 本地化批次。若将来改 Collator / 码点序 / 拼音序，
     * 必须同步改本注释与 `ShelfOrderPolicyTest.kt` 中文用例的期望次序。
     */
    private fun compareText(x: String, y: String): Int =
        x.trim().replace(Regex("\\s+"), " ").compareTo(y.trim().replace(Regex("\\s+"), " "))

    /**
     * 稳定排序：先主键，并列按 id 字典序兜底。
     *
     * @return 新列表；输入列表本身不被改写（纯函数）。
     */
    fun sort(books: List<ShelfBookEntry>, key: ShelfOrderKey): List<ShelfBookEntry> =
        books.sortedWith(Comparator { a, b ->
            val primary = primaryCompare(key, a, b)
            if (primary != 0) primary else a.id.compareTo(b.id)
        })

    /**
     * 分组：返回 组名 -> 组内书籍（组内顺序沿用 [books] 既有次序，调用方应先经 [sort] 排好）。
     *
     * - [ShelfGroupMode.NONE]：整书单组；空列表返回空 Map（不留空组壳）。
     * - [ShelfGroupMode.SERIES]：系列空白回落 [GROUP_NO_SERIES]。
     * - [ShelfGroupMode.TAG]：一书多标签时进入多个标签组；无标签回落 [GROUP_NO_TAG]；
     *   组名按首次出现顺序收录（[LinkedHashMap]）。
     */
    fun group(books: List<ShelfBookEntry>, mode: ShelfGroupMode): Map<String, List<ShelfBookEntry>> = when (mode) {
        ShelfGroupMode.NONE ->
            if (books.isEmpty()) emptyMap() else mapOf(GROUP_NONE to books)

        ShelfGroupMode.SERIES ->
            books.groupBy { book ->
                book.series?.takeIf { it.isNotBlank() } ?: GROUP_NO_SERIES
            }

        ShelfGroupMode.TAG -> {
            val result = LinkedHashMap<String, MutableList<ShelfBookEntry>>()
            for (book in books) {
                val tags = book.tags.map { it.trim() }.filter { it.isNotBlank() }
                if (tags.isEmpty()) {
                    result.getOrPut(GROUP_NO_TAG) { mutableListOf() }.add(book)
                } else {
                    tags.forEach { tag ->
                        result.getOrPut(tag) { mutableListOf() }.add(book)
                    }
                }
            }
            result
        }
    }
}
