package io.legado.app.core.shelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架分组与折叠纯函数单测：锁定状态 / 作者 / 标签 / 平铺四条主路径，
 * 以及空表、未知键、缺失标签、作者合并与歧义、超上限、截断、脏进度、确定性、折叠铺平边界。
 * 纯 JVM，无 android / ui 依赖；单测只写不跑，编译留待云端 CI。
 */
class ShelfGroupPolicyTest {

    private fun entry(
        id: String,
        title: String = id,
        author: String = "作者$id",
        progress: Float = 0f,
        tags: List<String> = emptyList(),
    ) = ShelfBookEntry(
        id = id,
        title = title,
        author = author,
        lastReadTime = 0L,
        addedTime = 0L,
        series = null,
        tags = tags,
        progress = progress,
        isNew = false,
    )

    /** 取常态成功分支；非 [ShelfGroupResult.Grouped] 直接断言失败。 */
    private fun asGrouped(result: ShelfGroupResult): ShelfGroupResult.Grouped =
        when (result) {
            is ShelfGroupResult.Grouped -> result
            else -> error("期望 Grouped 分支，实际：${result::class.simpleName}")
        }

    /** 取歧义分支；非 [ShelfGroupResult.Ambiguous] 直接断言失败。 */
    private fun asAmbiguous(result: ShelfGroupResult): ShelfGroupResult.Ambiguous =
        when (result) {
            is ShelfGroupResult.Ambiguous -> result
            else -> error("期望 Ambiguous 分支，实际：${result::class.simpleName}")
        }

    /** 取拒收分支；非 [ShelfGroupResult.Rejected] 直接断言失败。 */
    private fun asRejected(result: ShelfGroupResult): ShelfGroupResult.Rejected =
        when (result) {
            is ShelfGroupResult.Rejected -> result
            else -> error("期望 Rejected 分支，实际：${result::class.simpleName}")
        }

    /** 结果签名：组序 / 成员 / 可见序列 / 折叠数 / 留痕全部拍平成串，供确定性逐位比对。 */
    private fun signature(result: ShelfGroupResult): String = when (result) {
        is ShelfGroupResult.Grouped ->
            "G|groups=" + result.groups.joinToString(";") { g ->
                ShelfGroupPolicy.displayName(g.label) + ":" + g.entries.joinToString(",") { it.id }
            } + "|visible=" + result.visibleSequence.joinToString(",") { it.id } +
            "|collapsed=" + result.collapsedCount + "|traces=" + result.traces.joinToString("#")
        is ShelfGroupResult.Ambiguous ->
            "A|groups=" + result.groups.joinToString(";") { g ->
                ShelfGroupPolicy.displayName(g.label) + ":" + g.entries.joinToString(",") { it.id }
            } + "|visible=" + result.visibleSequence.joinToString(",") { it.id } +
            "|traces=" + result.traces.joinToString("#")
        is ShelfGroupResult.Rejected ->
            "R|reason=" + result.reason + "|rejected=" + result.rejected.joinToString(",") { it.id } +
            "|traces=" + result.traces.joinToString("#")
        is ShelfGroupResult.Empty -> "E|reason=" + result.reason
    }

    @Test
    fun `status basis splits reading unread finished in fixed reading-first order`() {
        // 断言①：状态三分组，组序固定 在读 → 未读 → 已读完，不随输入序抖动。
        val finished = entry("f", progress = 1f)
        val unread = entry("u", progress = 0f)
        val reading = entry("r", progress = 0.5f)
        val result = asGrouped(ShelfGroupPolicy.group(listOf(finished, unread, reading), ShelfGroupBasis.STATUS))

        assertEquals(listOf(ShelfGroupLabel.Reading, ShelfGroupLabel.Unread, ShelfGroupLabel.Finished),
            result.groups.map { it.label })
        assertEquals(listOf("r"), result.groups[0].entries.map { it.id })
        assertEquals(listOf("u"), result.groups[1].entries.map { it.id })
        assertEquals(listOf("f"), result.groups[2].entries.map { it.id })
    }

    @Test
    fun `author basis groups books by same author`() {
        // 断言②：作者分组，同作者进同一组，组内成员不丢。
        val a = entry("a", author = "司马迁")
        val b = entry("b", author = "司马迁")
        val c = entry("c", author = "班固")
        val result = asGrouped(ShelfGroupPolicy.group(listOf(a, b, c), ShelfGroupBasis.AUTHOR))

        assertEquals(2, result.groups.size)
        val simma = result.groups.first { ShelfGroupPolicy.displayName(it.label) == "司马迁" }
        assertEquals(listOf("a", "b"), simma.entries.map { it.id })
    }

    @Test
    fun `tag basis puts multi-tag book into several groups and untagged fall back`() {
        // 断言③：一书多标签进多个标签组；无标签回落未分组；书籍不丢。
        val multi = entry("a", tags = listOf("诗词", "唐宋"))
        val untagged = entry("b", tags = emptyList())
        val result = asGrouped(ShelfGroupPolicy.group(listOf(multi, untagged), ShelfGroupBasis.TAG))

        val names = result.groups.map { ShelfGroupPolicy.displayName(it.label) }
        assertTrue(names.contains("诗词"))
        assertTrue(names.contains("唐宋"))
        assertTrue(names.contains(ShelfGroupPolicy.GROUP_UNGROUPED))
        assertEquals(listOf("a"), result.groups.first { ShelfGroupPolicy.displayName(it.label) == "诗词" }.entries.map { it.id })
        assertEquals(listOf("b"), result.groups.first { ShelfGroupPolicy.displayName(it.label) == ShelfGroupPolicy.GROUP_UNGROUPED }.entries.map { it.id })
    }

    @Test
    fun `none basis puts all books into one flat group`() {
        // 断言④：平铺单组，展示名为「全部」，成员沿用输入次序。
        val a = entry("a")
        val b = entry("b")
        val result = asGrouped(ShelfGroupPolicy.group(listOf(a, b), ShelfGroupBasis.NONE))

        assertEquals(1, result.groups.size)
        assertEquals(ShelfGroupLabel.Flat, result.groups[0].label)
        assertEquals(ShelfGroupPolicy.GROUP_NONE, ShelfGroupPolicy.displayName(result.groups[0].label))
        assertEquals(listOf("a", "b"), result.groups[0].entries.map { it.id })
    }

    @Test
    fun `empty book list returns explicit empty state with reason`() {
        // 断言⑤：空书目表落 Empty 态并带固定原因，不是空 list 壳。
        val result = ShelfGroupPolicy.group(emptyList<ShelfBookEntry>(), ShelfGroupBasis.STATUS)
        assertTrue(result is ShelfGroupResult.Empty)
        assertEquals(ShelfGroupPolicy.EMPTY_REASON, (result as ShelfGroupResult.Empty).reason)
    }

    @Test
    fun `unknown preference key falls back to ungrouped and leaves trace`() {
        // 断言⑥：无法识别的字符串偏好键归入未分组，留 UnknownBasis 痕，不崩不静默降级。
        val a = entry("a")
        val result = asGrouped(ShelfGroupPolicy.group(listOf(a), "random-mode-未知键"))

        assertEquals(1, result.groups.size)
        assertEquals(ShelfGroupLabel.Ungrouped, result.groups[0].label)
        val trace = result.traces.single() as ShelfGroupTrace.UnknownBasis
        assertEquals("random-mode-未知键", trace.rawPreference)
        assertEquals(ShelfGroupPolicy.GROUP_UNGROUPED, trace.fallbackGroup)
    }

    @Test
    fun `blank tag falls back to ungrouped with missing tag trace`() {
        // 断言⑦：标签全为空白视为标签缺失，回落未分组并留 MissingTag 痕。
        val a = entry("a", tags = listOf("  "))
        val result = asGrouped(ShelfGroupPolicy.group(listOf(a), ShelfGroupBasis.TAG))

        assertEquals(1, result.groups.size)
        assertEquals(ShelfGroupLabel.Ungrouped, result.groups[0].label)
        val trace = result.traces.single() as ShelfGroupTrace.MissingTag
        assertEquals("a", trace.bookId)
    }

    @Test
    fun `author case and whitespace variants merge under normalized key`() {
        // 断言⑧：大小写 / 内部空白差异归一后合并为一组，留 AuthorVariantMerged 痕列全部形态。
        val a = entry("a", author = "Cao Xueqin")
        val b = entry("b", author = "CAO XUEQIN")
        val c = entry("c", author = "cao  xueqin")
        val result = asGrouped(ShelfGroupPolicy.group(listOf(a, b, c), ShelfGroupBasis.AUTHOR))

        assertEquals(1, result.groups.size)
        assertEquals(listOf("a", "b", "c"), result.groups[0].entries.map { it.id })
        val trace = result.traces.single() as ShelfGroupTrace.AuthorVariantMerged
        assertEquals(setOf("Cao Xueqin", "CAO XUEQIN", "cao  xueqin"), trace.variants.toSet())
    }

    @Test
    fun `author ambiguity keeps separate groups and does not guess merge`() {
        // 断言⑨：指纹相同但归一布局仍多形（标点写法不一致）落 Ambiguous 态，各自成组留痕。
        val a = entry("a", author = "Smith, J.")
        val b = entry("b", author = "Smith J")
        val result = asAmbiguous(ShelfGroupPolicy.group(listOf(a, b), ShelfGroupBasis.AUTHOR))

        assertEquals(2, result.groups.size)
        assertEquals(setOf("a", "b"), result.groups.flatMap { it.entries }.map { it.id }.toSet())
        val trace = result.traces.single() as ShelfGroupTrace.AuthorAmbiguity
        assertEquals(setOf("Smith, J.", "Smith J"), trace.variants.toSet())
    }

    @Test
    fun `group over size limit is rejected with explicit reason`() {
        // 断言⑩：单组条目超 500 硬拒收，原因点名实际条数与上限，被拒条目原样带回。
        val books = List(ShelfGroupPolicy.MAX_GROUP_SIZE + 1) { i -> entry("b$i") }
        val result = asRejected(ShelfGroupPolicy.group(books, ShelfGroupBasis.NONE))

        assertEquals(ShelfGroupPolicy.MAX_GROUP_SIZE + 1, result.rejected.size)
        assertTrue(result.reason.contains((ShelfGroupPolicy.MAX_GROUP_SIZE + 1).toString()))
        assertTrue(result.reason.contains(ShelfGroupPolicy.MAX_GROUP_SIZE.toString()))
    }

    @Test
    fun `tag over length limit is truncated and trace records original length`() {
        // 断言⑪：标签超 32 字截断到 32 字入组，留 TagTruncated 痕记原始长度，条目不丢。
        val longTag = "唐".repeat(40)
        val a = entry("a", tags = listOf(longTag))
        val result = asGrouped(ShelfGroupPolicy.group(listOf(a), ShelfGroupBasis.TAG))

        val group = result.groups.single()
        val truncated = (group.label as ShelfGroupLabel.Tag).tag
        assertEquals(ShelfGroupPolicy.MAX_TAG_LENGTH, truncated.length)
        assertEquals(longTag.take(ShelfGroupPolicy.MAX_TAG_LENGTH), truncated)
        val trace = result.traces.single() as ShelfGroupTrace.TagTruncated
        assertEquals(40, trace.originalLength)
        assertEquals(longTag, trace.original)
        assertEquals(truncated, trace.truncated)
    }

    @Test
    fun `same input twice produces byte-identical grouped result`() {
        // 断言⑫：纯函数确定性——同一输入两次调用，签名逐位一致。
        val books = listOf(
            entry("a", author = "司马迁", progress = 0.5f, tags = listOf("史")),
            entry("b", author = "班固", progress = 0f, tags = listOf("史", "汉")),
            entry("c", author = " 司马迁 ", progress = 1f),
        )
        val first = ShelfGroupPolicy.group(books, ShelfGroupBasis.AUTHOR)
        val second = ShelfGroupPolicy.group(books, ShelfGroupBasis.AUTHOR)
        assertEquals(signature(first), signature(second))
    }

    @Test
    fun `collapsed group entries are excluded from visible sequence and counted`() {
        // 断言⑬：折叠组成员不出现在可见序列，折叠组数计数正确；展开组成员照常铺平。
        val reading = entry("r", progress = 0.5f)
        val unread = entry("u", progress = 0f)
        val collapsed = setOf(ShelfGroupPolicy.groupKey(ShelfGroupLabel.Reading))
        val result = asGrouped(ShelfGroupPolicy.group(listOf(reading, unread), ShelfGroupBasis.STATUS, collapsed))

        assertEquals(1, result.collapsedCount)
        assertTrue(result.groups.first { it.label == ShelfGroupLabel.Reading }.collapsed)
        assertFalse(result.groups.first { it.label == ShelfGroupLabel.Unread }.collapsed)
        assertEquals(listOf("u"), result.visibleSequence.map { it.id })
    }

    @Test
    fun `negative progress is rejected as dirty data with trace`() {
        // 断言⑭：进度为负属不可信脏数据，硬拒收并留 DirtyProgress 痕。
        val a = entry("a", progress = -0.5f)
        val result = asRejected(ShelfGroupPolicy.group(listOf(a), ShelfGroupBasis.STATUS))

        assertEquals(listOf("a"), result.rejected.map { it.id })
        assertTrue(result.reason.contains("进度脏值"))
        val trace = result.traces.single() as ShelfGroupTrace.DirtyProgress
        assertEquals("a", trace.bookId)
        assertEquals(-0.5f, trace.progress, 0f)
    }

    @Test
    fun `blank author falls back to ungrouped with missing author trace`() {
        // 断言⑮：作者归一后为空回落未分组，留 MissingAuthor 痕，条目不丢。
        val a = entry("a", author = "   ")
        val result = asGrouped(ShelfGroupPolicy.group(listOf(a), ShelfGroupBasis.AUTHOR))

        assertEquals(1, result.groups.size)
        assertEquals(ShelfGroupLabel.Ungrouped, result.groups[0].label)
        val trace = result.traces.single() as ShelfGroupTrace.MissingAuthor
        assertEquals("a", trace.bookId)
    }

    @Test
    fun `author groups are ordered by display name with deterministic tie break`() {
        // 断言⑯：作者组按展示名 UTF-16 代码单元序排列；ASCII 名 b 在 a 之后。
        val b = entry("b", author = "author-b")
        val a = entry("a", author = "author-a")
        val result = asGrouped(ShelfGroupPolicy.group(listOf(b, a), ShelfGroupBasis.AUTHOR))

        assertEquals(listOf("author-a", "author-b"), result.groups.map { ShelfGroupPolicy.displayName(it.label) })
    }

    @Test
    fun `progress boundaries zero one and middle map to unread finished reading`() {
        // 断言⑰：边界值 0f → 未读，1f → 已读完，开区间 (0,1) → 在读。
        val zero = entry("u", progress = 0f)
        val one = entry("f", progress = 1f)
        val middle = entry("r", progress = 0.0001f)
        val result = asGrouped(ShelfGroupPolicy.group(listOf(zero, one, middle), ShelfGroupBasis.STATUS))

        val byLabel = result.groups.associate { it.label to it.entries.map { e -> e.id } }
        assertEquals(listOf("r"), byLabel[ShelfGroupLabel.Reading])
        assertEquals(listOf("u"), byLabel[ShelfGroupLabel.Unread])
        assertEquals(listOf("f"), byLabel[ShelfGroupLabel.Finished])
    }

    @Test
    fun `untagged book is not lost in tag basis visible sequence`() {
        // 断言⑱：标签维度下未标签书回落未分组，可见序列仍含其 id，不被分组吞掉。
        val multi = entry("a", tags = listOf("诗词"))
        val untagged = entry("b", tags = emptyList())
        val result = asGrouped(ShelfGroupPolicy.group(listOf(multi, untagged), ShelfGroupBasis.TAG))

        assertTrue(result.visibleSequence.map { it.id }.contains("b"))
        assertTrue(result.visibleSequence.map { it.id }.contains("a"))
    }

    @Test
    fun `empty list with unknown preference key still returns empty state`() {
        // 断言⑲：空表优先落 Empty；即使偏好键未知，也不构造空组壳。
        val result = ShelfGroupPolicy.group(emptyList<ShelfBookEntry>(), "nope-未知")
        assertTrue(result is ShelfGroupResult.Empty)
        assertEquals(ShelfGroupPolicy.EMPTY_REASON, (result as ShelfGroupResult.Empty).reason)
    }
}
