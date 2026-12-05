package io.legado.app.ui.replace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ReplaceScopeResolver] 与 [ReplaceScopeState] 生效范围状态机单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：全部书命中任意书 / 全部书忽略杂散成员 / 书单命中 / 书单不命中 / 分类命中 / 分类不命中 /
 * 当前书命中 / 当前书缺 id 拒绝 / 空成员集拒绝 / 纯空白成员拒绝 / 重复成员拒绝并列出 / 大小写重复
 * 视为同名 / 成员超上限拒绝 / 大小写不敏感命中 / 首尾空白归一 / 幂等 / 单成员计数 / 书单与分类
 * 互不串 / 大样本稳定 / 输出序不依赖输入序 / 拒绝态不命中 / 当前书 id 不符不命中 / 正好等于上限
 * 放行 / 重置基线 / 分类空集不命中；每个 sealed 分支与每条拒绝原因码至少一条断言。本件不跑编译，
 * 红绿只认云端 CI；断言均为可失败断言，禁 `assertTrue(true)` 式空转。
 */
class ReplaceScopeResolverTest {

    private fun model(
        type: ScopeType,
        vararg members: String,
    ) = ReplaceScopeModel(type = type, members = members.toList())

    private fun resolve(
        model: ReplaceScopeModel,
        currentBookId: String? = null,
    ): ReplaceScopeState = ReplaceScopeResolver.resolve(model, currentBookId)

    private fun target(
        bookId: String = "book-1",
        bookListNames: List<String> = emptyList(),
        categoryNames: List<String> = emptyList(),
    ) = BookScopeTarget(
        bookId = bookId,
        bookListNames = bookListNames,
        categoryNames = categoryNames,
    )

    @Test
    fun `all books reaches unrestricted and matches any target`() {
        val state = resolve(model(ScopeType.ALL_BOOKS))

        assertTrue(state is ReplaceScopeState.Unrestricted)
        assertTrue(
            ReplaceScopeResolver.applies(
                state,
                target(bookListNames = emptyList(), categoryNames = emptyList()),
            ),
        )
    }

    @Test
    fun `all books ignores stray member names`() {
        val state = resolve(model(ScopeType.ALL_BOOKS, "书单甲", "分类乙"))

        assertTrue(state is ReplaceScopeState.Unrestricted)
    }

    @Test
    fun `book list hits when target list matches a member`() {
        val state = resolve(model(ScopeType.BOOK_LIST, "科幻书单"))

        val active = state as ReplaceScopeState.Active
        assertEquals(ScopeType.BOOK_LIST, active.type)
        assertEquals(1, active.memberCount)
        assertTrue(ReplaceScopeResolver.applies(state, target(bookListNames = listOf("科幻书单"))))
    }

    @Test
    fun `book list misses when target list absent from members`() {
        val state = resolve(model(ScopeType.BOOK_LIST, "科幻书单"))

        assertFalse(
            ReplaceScopeResolver.applies(state, target(bookListNames = listOf("历史书单"))),
        )
    }

    @Test
    fun `category hits when target category matches a member`() {
        val state = resolve(model(ScopeType.CATEGORY, "玄幻"))

        val active = state as ReplaceScopeState.Active
        assertEquals(ScopeType.CATEGORY, active.type)
        assertTrue(ReplaceScopeResolver.applies(state, target(categoryNames = listOf("玄幻"))))
    }

    @Test
    fun `category misses when target category absent from members`() {
        val state = resolve(model(ScopeType.CATEGORY, "玄幻"))

        assertFalse(ReplaceScopeResolver.applies(state, target(categoryNames = listOf("言情"))))
    }

    @Test
    fun `current book hits when current id matches`() {
        val state = resolve(model(ScopeType.CURRENT_BOOK), currentBookId = "book-1")

        val active = state as ReplaceScopeState.Active
        assertEquals(ScopeType.CURRENT_BOOK, active.type)
        assertEquals(1, active.memberCount)
        assertEquals(listOf("book-1"), active.members)
        assertTrue(ReplaceScopeResolver.applies(state, target(bookId = "book-1")))
    }

    @Test
    fun `current book rejects when id missing`() {
        val state = resolve(model(ScopeType.CURRENT_BOOK), currentBookId = null)

        val rejected = state as ReplaceScopeState.Rejected
        assertEquals(ScopeRejectReason.CURRENT_BOOK_ID_MISSING, rejected.reason)
        assertEquals(0, rejected.receivedCount)
        assertFalse(ReplaceScopeResolver.applies(state, target(bookId = "book-1")))
    }

    @Test
    fun `empty member set rejected for book list`() {
        val state = resolve(model(ScopeType.BOOK_LIST))

        val rejected = state as ReplaceScopeState.Rejected
        assertEquals(ScopeRejectReason.EMPTY_MEMBER_SET, rejected.reason)
        assertEquals(0, rejected.receivedCount)
        assertEquals(ReplaceScopeLimits.MAX_MEMBERS, rejected.limit)
    }

    @Test
    fun `blank-only members rejected as empty member set`() {
        val state = resolve(model(ScopeType.CATEGORY, "   ", "\t"))

        val rejected = state as ReplaceScopeState.Rejected
        assertEquals(ScopeRejectReason.EMPTY_MEMBER_SET, rejected.reason)
        assertEquals(2, rejected.receivedCount)
    }

    @Test
    fun `duplicate members rejected and listed by name`() {
        val state = resolve(model(ScopeType.BOOK_LIST, "甲", "甲", "乙", "乙  "))

        val rejected = state as ReplaceScopeState.Rejected
        assertEquals(ScopeRejectReason.DUPLICATE_MEMBER, rejected.reason)
        // 排序口径按主控代拍板取 Unicode 码位序：乙 U+4E59 < 甲 U+7532。
        assertEquals(listOf("乙", "甲"), rejected.duplicates)
        assertFalse(ReplaceScopeResolver.applies(state, target(bookListNames = listOf("甲"))))
    }

    @Test
    fun `mixed case duplicate treated as same member after normalization`() {
        val state = resolve(model(ScopeType.BOOK_LIST, "Novel", "novel"))

        val rejected = state as ReplaceScopeState.Rejected
        assertEquals(ScopeRejectReason.DUPLICATE_MEMBER, rejected.reason)
        assertEquals(listOf("novel"), rejected.duplicates)
    }

    @Test
    fun `members over limit rejected without truncating trailing members`() {
        val tooMany = (1..ReplaceScopeLimits.MAX_MEMBERS + 1).map { "成员-$it" }
        val state = resolve(ReplaceScopeModel(ScopeType.CATEGORY, tooMany))

        val rejected = state as ReplaceScopeState.Rejected
        assertEquals(ScopeRejectReason.MEMBER_OVER_LIMIT, rejected.reason)
        assertEquals(ReplaceScopeLimits.MAX_MEMBERS + 1, rejected.receivedCount)
        assertEquals(ReplaceScopeLimits.MAX_MEMBERS, rejected.limit)
    }

    @Test
    fun `membership matching is case insensitive`() {
        val state = resolve(model(ScopeType.BOOK_LIST, "CLASS-A"))

        assertTrue(
            ReplaceScopeResolver.applies(state, target(bookListNames = listOf("class-a"))),
        )
    }

    @Test
    fun `leading and trailing whitespace normalized on members and target`() {
        val state = resolve(model(ScopeType.CATEGORY, "  科幻  "))

        val active = state as ReplaceScopeState.Active
        assertEquals(listOf("科幻"), active.members)
        assertTrue(ReplaceScopeResolver.applies(state, target(categoryNames = listOf("  科幻 "))))
    }

    @Test
    fun `resolve is idempotent for the same input`() {
        val first = resolve(model(ScopeType.BOOK_LIST, "乙", "甲"))
        val second = resolve(model(ScopeType.BOOK_LIST, "乙", "甲"))

        assertEquals(first, second)
    }

    @Test
    fun `single member active carries count one`() {
        val state = resolve(model(ScopeType.CATEGORY, "悬疑"))

        val active = state as ReplaceScopeState.Active
        assertEquals(1, active.memberCount)
        assertEquals(listOf("悬疑"), active.members)
    }

    @Test
    fun `book list and category do not cross each other`() {
        val listState = resolve(model(ScopeType.BOOK_LIST, "书单A"))
        val categoryState = resolve(model(ScopeType.CATEGORY, "分类X"))

        assertFalse(
            ReplaceScopeResolver.applies(listState, target(categoryNames = listOf("书单A"))),
        )
        assertFalse(
            ReplaceScopeResolver.applies(categoryState, target(bookListNames = listOf("分类X"))),
        )
    }

    @Test
    fun `large sample resolves stably across repeated calls`() {
        val sample = (1..40).map { "样本-$it" }
        val first = resolve(ReplaceScopeModel(ScopeType.BOOK_LIST, sample))
        val second = resolve(ReplaceScopeModel(ScopeType.BOOK_LIST, sample))

        assertEquals(first, second)
        assertEquals(40, (first as ReplaceScopeState.Active).memberCount)
    }

    @Test
    fun `output member order does not depend on input order`() {
        val state = resolve(model(ScopeType.CATEGORY, "丙", "甲", "乙"))

        val active = state as ReplaceScopeState.Active
        // Unicode 码位序：丙 U+4E19 < 乙 U+4E59 < 甲 U+7532。
        assertEquals(listOf("丙", "乙", "甲"), active.members)
    }

    @Test
    fun `rejected state never applies to any target`() {
        val state = resolve(model(ScopeType.BOOK_LIST, "重复", "重复"))

        assertFalse(ReplaceScopeResolver.applies(state, target(bookListNames = listOf("重复"))))
        assertFalse(ReplaceScopeResolver.applies(state, target(categoryNames = listOf("重复"))))
    }

    @Test
    fun `current book with mismatched id does not apply`() {
        val state = resolve(model(ScopeType.CURRENT_BOOK), currentBookId = "book-1")

        assertFalse(ReplaceScopeResolver.applies(state, target(bookId = "book-2")))
    }

    @Test
    fun `exactly limit members are accepted`() {
        val atLimit = (1..ReplaceScopeLimits.MAX_MEMBERS).map { "成员-$it" }
        val state = resolve(ReplaceScopeModel(ScopeType.BOOK_LIST, atLimit))

        val active = state as ReplaceScopeState.Active
        assertEquals(ReplaceScopeLimits.MAX_MEMBERS, active.memberCount)
    }

    @Test
    fun `reduce reset returns empty member rejected baseline`() {
        val submitted = resolve(model(ScopeType.CATEGORY, "悬疑"))
        val reset = ReplaceScopeResolver.reduce(submitted, ReplaceScopeEvent.Reset)

        val rejected = reset as ReplaceScopeState.Rejected
        assertEquals(ScopeRejectReason.EMPTY_MEMBER_SET, rejected.reason)
        assertEquals(0, rejected.receivedCount)
        assertTrue(rejected.duplicates.isEmpty())
    }

    @Test
    fun `category empty rejected state does not apply`() {
        val state = resolve(model(ScopeType.CATEGORY))

        assertFalse(ReplaceScopeResolver.applies(state, target(categoryNames = listOf("科幻"))))
    }

    @Test
    fun `scope submitted event resolves model through reduce`() {
        val event = ReplaceScopeEvent.ScopeSubmitted(
            model = model(ScopeType.BOOK_LIST, "历史书单"),
            currentBookId = null,
        )
        val state = ReplaceScopeResolver.reduce(
            ReplaceScopeState.Rejected(
                reason = ScopeRejectReason.EMPTY_MEMBER_SET,
                message = "基线",
                receivedCount = 0,
                limit = ReplaceScopeLimits.MAX_MEMBERS,
                duplicates = emptyList(),
            ),
            event,
        )

        val active = state as ReplaceScopeState.Active
        assertEquals(ScopeType.BOOK_LIST, active.type)
        assertEquals(listOf("历史书单"), active.members)
    }
}
