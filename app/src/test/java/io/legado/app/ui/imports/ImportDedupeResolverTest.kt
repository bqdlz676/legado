package io.legado.app.ui.imports

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ImportDedupeResolver] 与 [ImportDedupeState] 纯状态机单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖：空批次、全条目非法、同名不同源互不顶替、空白键、批次超上限、单条字段类型错六类
 * 边界；新条目 / 更新候选分类；批内同名同源保留最新、并列取首现；部分失败成功项仍提交；
 * 时间戳 / 名 / 键逐条拒绝码；拒绝清单按下标排序；非法条目不进接受清单。每个 sealed 分支
 * 与每条拒绝码至少一条断言；本件不跑编译，红绿只认云端 CI；断言均为可失败断言。
 */
class ImportDedupeResolverTest {

    /** 构造待导入条目；缺省字段合法，各用例只覆盖本条关心的维度。 */
    private fun entry(
        name: String = "书源甲",
        url: String,
        time: Long = 1000L,
        mismatch: String = "",
    ) = ImportSourceEntry(
        sourceName = name,
        sourceUrl = url,
        lastUpdateTime = time,
        mismatchedField = mismatch,
    )

    /** 从计划态取计划；其余状态直接断言类型。 */
    private fun planOf(state: ImportDedupeState): ImportDedupePlan = when (state) {
        is ImportDedupeState.Planned -> state.plan
        is ImportDedupeState.Rejected -> throw AssertionError("期望计划落定，实际整批拒绝：${state.reason}")
    }

    @Test
    fun `空批次落整批拒绝且原因为空批次`() {
        val state = ImportDedupeResolver.resolve(existingKeys = emptySet(), entries = emptyList())

        assertTrue(state is ImportDedupeState.Rejected)
        assertEquals(
            ImportBatchRejectReason.EMPTY_BATCH,
            (state as ImportDedupeState.Rejected).reason,
        )
        assertTrue(state.rejected.isEmpty())
    }

    @Test
    fun `全部条目缺关键字段落全非法拒绝并逐条携带原因`() {
        val entries = listOf(
            entry(name = "", url = "   "),
            entry(name = "", url = ""),
        )

        val state = ImportDedupeResolver.resolve(emptySet(), entries)

        assertTrue(state is ImportDedupeState.Rejected)
        val rejected = (state as ImportDedupeState.Rejected)
        assertEquals(ImportBatchRejectReason.ALL_ENTRIES_INVALID, rejected.reason)
        assertEquals(2, rejected.rejected.size)
        assertTrue(rejected.rejected.all { it.reasonText.isNotEmpty() })
    }

    @Test
    fun `同名不同源两条各自接受互不顶替`() {
        val entries = listOf(
            entry(name = "同名源", url = "https://a.example.com"),
            entry(name = "同名源", url = "https://b.example.com"),
        )

        val state = ImportDedupeResolver.resolve(emptySet(), entries)
        val plan = planOf(state)

        assertEquals(2, plan.acceptedCount)
        assertEquals(0, plan.rejectedCount)
        val urls = plan.accepted.map { it.entry.sourceUrl }.toSet()
        assertEquals(setOf("https://a.example.com", "https://b.example.com"), urls)
    }

    @Test
    fun `去重主键为空白字符串落键空白拒绝`() {
        val state = ImportDedupeResolver.resolve(
            emptySet(),
            listOf(entry(name = "有名无址", url = "  ")),
        )

        val rejected = state as ImportDedupeState.Rejected
        assertEquals(ImportBatchRejectReason.ALL_ENTRIES_INVALID, rejected.reason)
        assertEquals(ImportEntryRejectReason.BLANK_SOURCE_KEY, rejected.rejected.first().reason)
    }

    @Test
    fun `批次超上限落批量上限拒绝且不逐条落地`() {
        val entries = List(ImportDedupeLimits.MAX_BATCH_SIZE + 1) { index ->
            entry(url = "https://s$index.example.com", time = index.toLong())
        }

        val state = ImportDedupeResolver.resolve(emptySet(), entries)

        assertTrue(state is ImportDedupeState.Rejected)
        assertEquals(ImportBatchRejectReason.BATCH_LIMIT, (state as ImportDedupeState.Rejected).reason)
    }

    @Test
    fun `单条字段类型错落类型错拒绝其余条目成功`() {
        val entries = listOf(
            entry(url = "https://ok.example.com"),
            entry(url = "https://bad.example.com", mismatch = "bookSourceName"),
        )

        val state = ImportDedupeResolver.resolve(emptySet(), entries)
        val plan = planOf(state)

        assertEquals(1, plan.acceptedCount)
        assertEquals(1, plan.rejectedCount)
        assertEquals(
            ImportEntryRejectReason.FIELD_TYPE_MISMATCH,
            plan.rejected.first().reason,
        )
    }

    @Test
    fun `存量键集合外的全新条目分类为新条目`() {
        val state = ImportDedupeResolver.resolve(
            existingKeys = setOf("https://stored.example.com"),
            entries = listOf(entry(url = "https://fresh.example.com")),
        )

        val accepted = planOf(state).accepted
        assertEquals(1, accepted.size)
        assertTrue(accepted.first() is ImportEntryVerdict.AcceptedNew)
    }

    @Test
    fun `存量同键条目分类为更新候选`() {
        val state = ImportDedupeResolver.resolve(
            existingKeys = setOf("https://stored.example.com"),
            entries = listOf(entry(url = "https://stored.example.com")),
        )

        val accepted = planOf(state).accepted
        assertEquals(1, accepted.size)
        assertTrue(accepted.first() is ImportEntryVerdict.AcceptedUpdate)
    }

    @Test
    fun `批内同地址重复保留时间戳最新一条`() {
        val entries = listOf(
            entry(url = "https://dup.example.com", time = 1000L),
            entry(url = "https://dup.example.com", time = 3000L),
            entry(url = "https://dup.example.com", time = 2000L),
        )

        val state = ImportDedupeResolver.resolve(emptySet(), entries)
        val plan = planOf(state)

        assertEquals(1, plan.acceptedCount)
        assertEquals(2, plan.rejectedCount)
        assertEquals(3000L, plan.accepted.first().entry.lastUpdateTime)
        assertTrue(plan.rejected.all { it.reason == ImportEntryRejectReason.DUP_IN_BATCH })
    }

    @Test
    fun `部分失败时成功项仍进入提交计划`() {
        val entries = listOf(
            entry(url = "https://good-1.example.com"),
            entry(name = "", url = "https://bad.example.com"),
            entry(url = "https://good-2.example.com"),
        )

        val state = ImportDedupeResolver.resolve(emptySet(), entries)
        val plan = planOf(state)

        assertEquals(2, plan.acceptedCount)
        assertEquals(1, plan.rejectedCount)
        val acceptedUrls = plan.accepted.map { it.entry.sourceUrl }.toSet()
        assertEquals(setOf("https://good-1.example.com", "https://good-2.example.com"), acceptedUrls)
    }

    @Test
    fun `时间戳负值落时间戳非法拒绝`() {
        val state = ImportDedupeResolver.resolve(
            emptySet(),
            listOf(entry(url = "https://neg.example.com", time = -1L)),
        )

        val rejected = state as ImportDedupeState.Rejected
        assertEquals(ImportEntryRejectReason.INVALID_TIMESTAMP, rejected.rejected.first().reason)
    }

    @Test
    fun `书源名为空白串落名空白拒绝`() {
        val state = ImportDedupeResolver.resolve(
            emptySet(),
            listOf(entry(name = "", url = "https://noname.example.com")),
        )

        val rejected = state as ImportDedupeState.Rejected
        assertEquals(ImportEntryRejectReason.BLANK_SOURCE_NAME, rejected.rejected.first().reason)
    }

    @Test
    fun `批内重复时间戳并列取首现条目`() {
        val entries = listOf(
            entry(name = "首现", url = "https://tie.example.com", time = 1000L),
            entry(name = "后到", url = "https://tie.example.com", time = 1000L),
        )

        val plan = planOf(ImportDedupeResolver.resolve(emptySet(), entries))

        assertEquals(1, plan.acceptedCount)
        assertEquals("首现", plan.accepted.first().entry.sourceName)
    }

    @Test
    fun `计划计数与拒绝清单原因逐条可定位`() {
        val entries = listOf(
            entry(url = "https://ok.example.com"),
            entry(url = "https://no-name.example.com", name = ""),
        )

        val plan = planOf(ImportDedupeResolver.resolve(emptySet(), entries))

        assertEquals(plan.acceptedCount, plan.accepted.size)
        assertEquals(plan.rejectedCount, plan.rejected.size)
        assertEquals(1, plan.rejected.first().index)
        assertTrue(plan.rejected.first().reasonText.contains("名"))
    }

    @Test
    fun `同名混合场景同名同源顶替而同名不同源并存`() {
        val entries = listOf(
            entry(name = "common", url = "https://x.example.com", time = 1000L),
            entry(name = "common", url = "https://x.example.com", time = 2000L),
            entry(name = "common", url = "https://y.example.com", time = 1000L),
        )

        val plan = planOf(ImportDedupeResolver.resolve(emptySet(), entries))

        assertEquals(2, plan.acceptedCount)
        assertEquals(1, plan.rejectedCount)
        val acceptedUrls = plan.accepted.map { it.entry.sourceUrl }.toSet()
        assertEquals(setOf("https://x.example.com", "https://y.example.com"), acceptedUrls)
    }

    @Test
    fun `空存量键集合单条合法条目落计划新条目`() {
        val state = ImportDedupeResolver.resolve(
            existingKeys = emptySet(),
            entries = listOf(entry(url = "https://only.example.com")),
        )

        val plan = planOf(state)
        assertEquals(1, plan.acceptedCount)
        assertTrue(plan.accepted.first() is ImportEntryVerdict.AcceptedNew)
    }

    @Test
    fun `三条同地址仅最新一条接受其余两条拒绝`() {
        val entries = listOf(
            entry(url = "https://tri.example.com", time = 100L),
            entry(url = "https://tri.example.com", time = 500L),
            entry(url = "https://tri.example.com", time = 300L),
        )

        val plan = planOf(ImportDedupeResolver.resolve(emptySet(), entries))

        assertEquals(1, plan.acceptedCount)
        assertEquals(2, plan.rejectedCount)
        assertEquals(500L, plan.accepted.first().entry.lastUpdateTime)
    }

    @Test
    fun `非法条目不进入接受清单`() {
        val entries = listOf(
            entry(url = "https://good.example.com"),
            entry(url = "https://type-bad.example.com", mismatch = "bookSourceUrl"),
        )

        val plan = planOf(ImportDedupeResolver.resolve(emptySet(), entries))

        assertFalse(plan.accepted.any { it is ImportEntryVerdict.Rejected })
        assertEquals(1, plan.acceptedCount)
    }

    @Test
    fun `类型错优先于键空白按确定序判定`() {
        val state = ImportDedupeResolver.resolve(
            emptySet(),
            listOf(entry(url = "", mismatch = "bookSourceName")),
        )

        val rejected = state as ImportDedupeState.Rejected
        assertEquals(ImportEntryRejectReason.FIELD_TYPE_MISMATCH, rejected.rejected.first().reason)
    }

    @Test
    fun `拒绝清单按批次原始下标排序`() {
        val entries = listOf(
            entry(url = "https://good-1.example.com"),
            entry(name = "", url = "https://bad-1.example.com"),
            entry(url = "https://good-2.example.com"),
            entry(url = "https://bad-2.example.com", mismatch = "enabled"),
        )

        val plan = planOf(ImportDedupeResolver.resolve(emptySet(), entries))

        assertEquals(listOf(1, 3), plan.rejected.map { it.index })
    }
}
