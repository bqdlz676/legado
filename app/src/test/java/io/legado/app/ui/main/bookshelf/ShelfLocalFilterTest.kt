package io.legado.app.ui.main.bookshelf

import io.legado.app.constant.BookType
import io.legado.app.data.entities.Book
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 书架本地筛选纯层 [ShelfLocalFilter] 纯 JVM 单测（不碰 Room / Robolectric / Android framework）。
 *
 * 口径全部回源 `ShelfLocalFilter.kt`（main 基线）：
 * - 查询词匹配：书名 / 作者 / 来源名 / 来源标识 / 分类 / 简介六字段子串，规整（空白折叠 + 转小写）后比较；
 *   大小写不敏感（有意偏离旧 View 版的敏感比较，属改进）；空词恒 true。
 * - 状态三分：未读 / 在读 / 读完，进度尺子与卡片同一把。
 * - 叠加规则：类内多选为或（成员命中），类间相与（查询 + 状态 + 分组 + 来源同时命中）。
 * - 复位：[ShelfFilterState.reset] 回到全架。
 *
 * 每条用例标注「验证行为 → 依据源码行号」。
 */
class ShelfLocalFilterTest {

    private companion object {
        /** 未读：总章数未知回落 0（ShelfLocalFilter.kt:101-102、108）。 */
        const val UNREAD = 0
        /** 在读：4/10 = 0.4（ShelfLocalFilter.kt:110）。 */
        const val READING_INDEX = 3
        /** 读完：10/10 = 1.0（ShelfLocalFilter.kt:109）。 */
        const val FINISHED_INDEX = 9
        const val TOTAL = 10
    }

    /** 最小书卷构造：只喂筛选口径用到的字段，其余走实体默认值。kind / intro 缺省 null（旧版缺字段同样不参与）。 */
    private fun book(
        name: String,
        author: String,
        originName: String,
        origin: String,
        group: Long,
        durChapterIndex: Int,
        totalChapterNum: Int,
        kind: String? = null,
        intro: String? = null,
    ): Book = Book(
        bookUrl = "url-$name",
        name = name,
        author = author,
        originName = originName,
        origin = origin,
        kind = kind,
        intro = intro,
        group = group,
        durChapterIndex = durChapterIndex,
        totalChapterNum = totalChapterNum,
        type = BookType.text,
    )

    /** 样例架：未读 A/E、在读 B/D、读完 C；分组 1={A,C}、2={B}、未分组={D,E}；来源 起点={A,C}。kind / intro 各带唯一关键词供六字段命中。 */
    private fun sampleShelf(): List<Book> = listOf(
        book("大道朝天", "猫腻", "起点中文网", "https://www.qidian.com", 1L, UNREAD, 0, "东方玄幻", "朝天大道起于微末"),
        book("剑来", "烽火戏诸侯", "纵横中文网", "https://www.zongheng.com", 2L, READING_INDEX, TOTAL, "古典仙侠", "剑气长存三千里"),
        book("庆余年", "猫腻", "起点中文网", "https://www.qidian.com", 1L, FINISHED_INDEX, TOTAL, "权谋历史", "庆余年执笔入庙堂"),
        book("雪中悍刀行", "烽火戏诸侯", "刺猬猫阅读", "https://www.ciweimao.com", 0L, 5, TOTAL, "武侠玄幻", "北凉刀雪中行"),
        book("Sword Art Online", "川原砾", "角川文库", "https://www.kadokawa.co.jp", 0L, UNREAD, 0, "轻小说", "浮游城与飞行石"),
    )

    // ---------------------------------------------------------------------
    // 1. 空筛选（默认态）：返回全量、计数正确、不改序、返回新列表
    // ---------------------------------------------------------------------

    @Test
    fun `空筛选默认态返回全量书卷且计数与原架一致`() {
        val books = sampleShelf()
        val state = ShelfFilterState()

        // 依据：active L45-48（空词 + 三类全空 = 不过滤）；apply L142-143（!active → toList 原样拷贝）。
        val result = ShelfLocalFilter.apply(books, state)

        assertEquals(books.size, result.size)
        assertEquals(books.map { it.name }, result.map { it.name })
        // 全架条数 = rawCount；过滤后条数 = resultCount；空筛选二者相等。
        val rawCount = books.size
        val resultCount = result.size
        assertEquals(rawCount, resultCount)
        assertTrue(state.active.not())
    }

    @Test
    fun `空筛选返回的是拷贝列表而非原引用`() {
        val books = sampleShelf()

        // 依据：apply L143 `books.toList()`，条件为空时拷贝一份，调用方改动不回写原架。
        val result = ShelfLocalFilter.apply(books, ShelfFilterState())

        assertNotNull(result)
        assertTrue(result !== books)
    }

    // ---------------------------------------------------------------------
    // 2. 单维单选 / 单维多选
    // ---------------------------------------------------------------------

    @Test
    fun `状态单选只保留该状态书卷`() {
        val books = sampleShelf()

        // 依据：match L135（statuses 非空且 statusOf(book) !in 选中集 → 剔除）。
        val result = ShelfLocalFilter.apply(books, ShelfFilterState(statuses = setOf(ShelfReadStatus.UNREAD)))

        assertEquals(listOf("大道朝天", "Sword Art Online"), result.map { it.name })
    }

    @Test
    fun `状态多选类内为或：未读与读完同时在册`() {
        val books = sampleShelf()

        // 依据：L135 成员判定 `in state.statuses`，多选状态之间是或，不是相与。
        val result = ShelfLocalFilter.apply(
            books,
            ShelfFilterState(statuses = setOf(ShelfReadStatus.UNREAD, ShelfReadStatus.FINISHED)),
        )

        assertEquals(listOf("大道朝天", "庆余年", "Sword Art Online"), result.map { it.name })
    }

    @Test
    fun `分组多选类内为或：位掩码命中任一组即入列`() {
        val books = sampleShelf()

        // 依据：inAnyGroup L125-130（groupIds.any { 位与 > 0 } 为或；0L 仅命中无用户组位的书卷）。
        val result = ShelfLocalFilter.apply(books, ShelfFilterState(groupIds = setOf(1L, 2L)))

        assertEquals(listOf("大道朝天", "剑来", "庆余年"), result.map { it.name })
    }

    @Test
    fun `来源多选类内为或：命中任一来源键即入列`() {
        val books = sampleShelf()

        // 依据：match L137（sourceKey(book) !in 选中集 → 剔除）；sourceKey L116-122。
        val result = ShelfLocalFilter.apply(
            books,
            ShelfFilterState(sourceKeys = setOf("起点中文网", "纵横中文网")),
        )

        assertEquals(listOf("大道朝天", "剑来", "庆余年"), result.map { it.name })
    }

    // ---------------------------------------------------------------------
    // 3. 类间相与：状态 + 分组同时生效，取交集
    // ---------------------------------------------------------------------

    @Test
    fun `状态与分组类间相与：只保留同时满足两者的书卷`() {
        val books = sampleShelf()

        // 依据：match L133-138 串联四道关卡，任一不过即 false；状态集与分组集之间是相与。
        val result = ShelfLocalFilter.apply(
            books,
            ShelfFilterState(statuses = setOf(ShelfReadStatus.UNREAD), groupIds = setOf(1L)),
        )

        // A 未读且在 1 组；E 未读但未分组；C 在 1 组但已读完。交集仅 A。
        assertEquals(listOf("大道朝天"), result.map { it.name })
    }

    // ---------------------------------------------------------------------
    // 4. 查询词：命中书名 / 作者 / 来源名 / 来源标识 / 分类 / 简介、大小写、空词
    // ---------------------------------------------------------------------

    @Test
    fun `查询词命中书名子串`() {
        val books = sampleShelf()

        // 依据：matchesQuery L90-92（normalize(book.name).contains(q)）。
        val result = ShelfLocalFilter.apply(books, ShelfFilterState(query = "剑来"))

        assertEquals(listOf("剑来"), result.map { it.name })
    }

    @Test
    fun `查询词命中作者子串`() {
        val books = sampleShelf()

        // 依据：matchesQuery L93（normalize(book.author).contains(q)，与书名分支为或）。
        val result = ShelfLocalFilter.apply(books, ShelfFilterState(query = "猫腻"))

        assertEquals(listOf("大道朝天", "庆余年"), result.map { it.name })
    }

    @Test
    fun `查询词经小写规整后大小写不敏感`() {
        val books = sampleShelf()

        // 依据：normalize L81-82（DefaultTextNormalizer 折叠空白后 `.lowercase()`）；
        // 比较 L90 双侧都已规整，大写关键词可命中小写 / 混写书名。
        val lower = ShelfLocalFilter.apply(books, ShelfFilterState(query = "sword"))
        val upper = ShelfLocalFilter.apply(books, ShelfFilterState(query = "SWORD"))

        assertEquals(listOf("Sword Art Online"), lower.map { it.name })
        assertEquals(listOf("Sword Art Online"), upper.map { it.name })
    }

    @Test
    fun `查询词可命中来源名 originName`() {
        val books = sampleShelf()

        // 依据：matchesQuery originName 分支 normalize(book.originName).contains(q)；“纵横”只出现在 B 的来源名。
        val result = ShelfLocalFilter.apply(books, ShelfFilterState(query = "纵横"))

        assertEquals(listOf("剑来"), result.map { it.name })
    }

    @Test
    fun `六字段全覆盖：书名作者来源名来源标识分类简介各一条命中样例`() {
        val books = sampleShelf()

        // 依据：matchesQuery 六字段分支 name / author / originName / origin / kind / intro，与旧版 Book.contains 字段表一致。
        // 书名：“剑来”仅 B 名中含。
        assertEquals(listOf("剑来"), ShelfLocalFilter.apply(books, ShelfFilterState(query = "剑来")).map { it.name })
        // 作者：“猫腻”在 A / C 作者中含。
        assertEquals(listOf("大道朝天", "庆余年"), ShelfLocalFilter.apply(books, ShelfFilterState(query = "猫腻")).map { it.name })
        // 来源名：“纵横”仅 B 的 originName 中含。
        assertEquals(listOf("剑来"), ShelfLocalFilter.apply(books, ShelfFilterState(query = "纵横")).map { it.name })
        // 来源标识：“zongheng”仅 B 的 origin（书源 URL）中含，URL 经 lowercase 后子串命中。
        assertEquals(listOf("剑来"), ShelfLocalFilter.apply(books, ShelfFilterState(query = "zongheng")).map { it.name })
        // 分类：“权谋”仅 C 的 kind 中含。
        assertEquals(listOf("庆余年"), ShelfLocalFilter.apply(books, ShelfFilterState(query = "权谋")).map { it.name })
        // 简介：“北凉刀”仅 D 的 intro 中含。
        assertEquals(listOf("雪中悍刀行"), ShelfLocalFilter.apply(books, ShelfFilterState(query = "北凉刀")).map { it.name })
    }

    @Test
    fun `分类与简介为 null 时不参与命中且不抛空指针`() {
        val books = listOf(
            book("无名卷", "佚名", "本地", "local-book", 0L, UNREAD, 0, kind = null, intro = null),
        )

        // 依据：matchesQuery kind / intro 分支用 ?.let { } == true 兜住 null；空字段不命中非空查询词。
        val result = ShelfLocalFilter.apply(books, ShelfFilterState(query = "任意分类或简介词"))

        assertEquals(0, result.size)
    }

    @Test
    fun `空词与纯空白词返回全量`() {
        val books = sampleShelf()

        // 依据：matchesQuery L91（q 为空恒 true）；active L46（query.isNotBlank()，纯空白不算收窄条件）。
        val empty = ShelfLocalFilter.apply(books, ShelfFilterState(query = ""))
        val blank = ShelfLocalFilter.apply(books, ShelfFilterState(query = "   "))

        assertEquals(books.size, empty.size)
        assertEquals(books.size, blank.size)
    }

    // ---------------------------------------------------------------------
    // 5. 零命中：rawCount > 0 但结果 0，raw 与 result 计数区分
    // ---------------------------------------------------------------------

    @Test
    fun `零命中时 rawCount 为全架条数而 resultCount 为 0`() {
        val books = sampleShelf()

        // 依据：apply L142 过滤出命中子集；纯层不持有计数字段，rawCount = 原架 size、
        // resultCount = 过滤后 size，二者由宿主从列表长度导出。
        val result = ShelfLocalFilter.apply(books, ShelfFilterState(query = "不存在的星轨书卷"))

        val rawCount = books.size
        val resultCount = result.size

        assertTrue(rawCount > 0)
        assertEquals(0, resultCount)
        assertTrue(result.isEmpty())
    }

    // ---------------------------------------------------------------------
    // 6. reset：复位后回全量
    // ---------------------------------------------------------------------

    @Test
    fun `reset 清除全部条件后回全架`() {
        val books = sampleShelf()
        val dirty = ShelfFilterState(
            query = "猫腻",
            statuses = setOf(ShelfReadStatus.FINISHED),
            groupIds = setOf(1L),
            sourceKeys = setOf("起点中文网"),
        )

        // 依据：reset L52（返回默认 ShelfFilterState()，查询 / 三类选中位全部清空）。
        val reset = dirty.reset()
        val result = ShelfLocalFilter.apply(books, reset)

        assertEquals(ShelfFilterState(), reset)
        assertEquals(books.size, result.size)
        assertEquals(books.map { it.name }, result.map { it.name })
    }

    // ---------------------------------------------------------------------
    // 7. 边界：空书架（0 本）不崩、返回空而非 null
    // ---------------------------------------------------------------------

    @Test
    fun `空书架在默认态与生效筛选下都返回非空空列表`() {
        val empty: List<Book> = emptyList()

        // 依据：apply L142-143；空架不过滤出 null，filter 空集仍得空集。
        val defaultResult = ShelfLocalFilter.apply(empty, ShelfFilterState())
        val filteredResult = ShelfLocalFilter.apply(
            empty,
            ShelfFilterState(query = "任意词", statuses = setOf(ShelfReadStatus.UNREAD)),
        )

        assertNotNull(defaultResult)
        assertNotNull(filteredResult)
        assertTrue(defaultResult.isEmpty())
        assertTrue(filteredResult.isEmpty())
    }
}
