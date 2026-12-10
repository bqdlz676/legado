package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnnotationListGrouper
import io.legado.app.core.annotate.AnnotationListState.AnnotationEntry
import io.legado.app.core.annotate.AnnotationListState.AnnotationTier
import io.legado.app.core.annotate.AnnotationListState.DEFAULT_SORT_KEY_CODE
import io.legado.app.core.annotate.AnnotationListState.GroupKey
import io.legado.app.core.annotate.AnnotationListState.ListState
import io.legado.app.core.annotate.AnnotationListState.MAX_ENTRY_COUNT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AnnotationListGrouper] 回归 pin 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [AnnotationListGrouper] / [AnnotationListState]
 * 既有公开入口的既有分支行为逐条钉死：每条断言注释标注被 pin 的源码文件与行号；条目上限 / 默认排序键
 * 沿用源码当前取值，源码常量无注释处写「沿用既有实现，不新增口径」。既有 [AnnotationListGrouperTest]
 * 已覆盖三键建组、时间 / 标识组内排序、组间定序、花名册空组过滤、脏字段整批拒绝、超上限截断留痕、
 * 空输入、未登记排序键、不分组忽略花名册、反转输入稳定序等分支；本件只补空白标识回显占位、花名册
 * 去重计数、等值上限不截断、档位不参与定序、拒绝原因已知码清单、常量冻结与幂等。
 *
 * 〔覆盖〕拒绝分支（空白标识条目整批拒绝）、边界值（条目数等值上限不截断）、上限触顶留痕口径、
 * 空组计数（花名册去重）、幂等（同输入两次结果一致）、冻结常量。
 */
class AnnotationListGrouperPinContractTest {

    /** 夹具快捷构造条目；默认第 0 章、作者「砚秋」、创建时刻 1000ms、普通档。 */
    private fun entry(
        id: String,
        chapterIndex: Int = 0,
        author: String = "砚秋",
        createdAt: Long = 1000L,
        tier: AnnotationTier = AnnotationTier.Normal,
    ): AnnotationEntry = AnnotationEntry(
        id = id,
        chapterIndex = chapterIndex,
        author = author,
        createdAt = createdAt,
        tier = tier,
    )

    // ---- 拒绝分支 ----

    /** 条目标识空白：整批拒绝，拒绝清单以占位符〈空白标识〉回显该脏条目位置。 */
    @Test
    fun pin_blankIdEntry_rejectedPlaceholderId() {
        // AnnotationListGrouper.kt:107-111 id.isNotBlank() 为校验闸首项
        // AnnotationListGrouper.kt:127-128 空白标识回显占位符「〈空白标识〉」
        val state = AnnotationListGrouper.group(
            listOf(entry(id = "   ")),
            GroupKey.ByChapter,
        )
        val rejected = state as ListState.RejectedInvalidEntry
        assertEquals(listOf("〈空白标识〉"), rejected.offendingIds)
        assertTrue(rejected.reason.contains("整批拒绝"))
    }

    // ---- 空组计数：花名册去重 ----

    /** 章节花名册重复项去重后比对：同一空章不重复计入被过滤空组数。 */
    @Test
    fun pin_chapterRosterDuplicates_countedOnce() {
        // AnnotationListGrouper.kt:189-192 expectedChapters.distinct() 后计数，重复花名册项不重复计
        val entries = listOf(entry("c0", chapterIndex = 0))
        val state = AnnotationListGrouper.group(
            entries,
            GroupKey.ByChapter,
            expectedChapters = listOf(0, 0, 5, 5),
        )
        val filtered = state as ListState.EmptyGroupsFiltered
        assertEquals(1, filtered.filteredEmptyGroupCount)
        assertEquals(1, filtered.groupCount)
    }

    /** 作者花名册重复项去重后比对：同一空作者不重复计入被过滤空组数。 */
    @Test
    fun pin_authorRosterDuplicates_countedOnce() {
        // AnnotationListGrouper.kt:194-197 expectedAuthors.distinct() 后计数
        val entries = listOf(entry("y1", author = "砚秋"))
        val state = AnnotationListGrouper.group(
            entries,
            GroupKey.ByAuthor,
            expectedAuthors = listOf("砚秋", "砚秋", "松云", "松云"),
        )
        val filtered = state as ListState.EmptyGroupsFiltered
        assertEquals(1, filtered.filteredEmptyGroupCount)
        assertEquals(1, filtered.groupCount)
    }

    // ---- 边界值：上限等值放行 ----

    /** 条目数等值上限：仅 > MAX_ENTRY_COUNT 截断，等值 500 条不触发 capped、不漏报条目。 */
    @Test
    fun pin_entryCountExactlyMax_notCapped() {
        // AnnotationListGrouper.kt:67-77 entries.size > MAX_ENTRY_COUNT 才截断，等值不触发
        // AnnotationListState.kt:40 MAX_ENTRY_COUNT = 500（兜底取值：规格未载明列表条目条数）
        val entries = (0 until MAX_ENTRY_COUNT).map { index ->
            entry(id = "id-$index", chapterIndex = 0, createdAt = (index + 1).toLong())
        }
        val state = AnnotationListGrouper.group(entries, GroupKey.ByChapter)
        val grouped = state as ListState.Grouped
        assertFalse(grouped.capped)
        assertEquals(0, grouped.droppedCount)
        assertEquals(MAX_ENTRY_COUNT, grouped.totalCount)
        assertEquals(MAX_ENTRY_COUNT, grouped.groups.single().memberCount)
    }

    // ---- 定序口径 ----

    /** 档位不参与组内定序：同时间条目按标识字典序兜底，High/ Normal 档位不改变先后。 */
    @Test
    fun pin_tierDoesNotAffectMemberOrder() {
        // AnnotationListGrouper.kt:107-111 校验闸不含档位字段；档位仅随条目携带回显
        // AnnotationListGrouper.kt:203-206 TimeAsc：createdAt 升序，平局按 id 字典序兜底
        val entries = listOf(
            entry("b", tier = AnnotationTier.Highlight, createdAt = 1000L),
            entry("a", tier = AnnotationTier.Normal, createdAt = 1000L),
        )
        val state = AnnotationListGrouper.group(entries, GroupKey.ByChapter)
        val members = (state as ListState.Grouped).groups.single().members
        assertEquals(listOf("a", "b"), members.map { it.id })
    }

    /** 未登记排序键拒绝：原因清单回带已登记识别码，便于上层核对可选项。 */
    @Test
    fun pin_invalidSortKeyReasonListsKnownCodes() {
        // AnnotationListGrouper.kt:49-53 未登记码落 RejectedInvalidSortKey，原因 join 已知码
        // AnnotationListState.kt:66 TimeAsc("time-asc")；:69 IdAsc("id-asc")
        val state = AnnotationListGrouper.group(
            listOf(entry("a1")),
            GroupKey.ByChapter,
            sortKeyCode = "time-desc",
        )
        val rejected = state as ListState.RejectedInvalidSortKey
        assertEquals("time-desc", rejected.offendingCode)
        assertTrue(rejected.reason.contains("time-asc"))
        assertTrue(rejected.reason.contains("id-asc"))
    }

    // ---- 幂等 ----

    /** 同输入两次分组结果逐字段一致；分组器纯函数，不依赖输入原序之外的可变状态。 */
    @Test
    fun pin_idempotentSameInputEqualFullState() {
        // AnnotationListGrouper.kt:26 幂等：同输入两次调用分组与次序一致
        val entries = listOf(
            entry("x1", chapterIndex = 1, author = "松云", createdAt = 300L),
            entry("x2", chapterIndex = 0, author = "砚秋", createdAt = 100L),
            entry("x3", chapterIndex = 1, author = "松云", createdAt = 200L),
        )
        assertEquals(
            AnnotationListGrouper.group(entries, GroupKey.ByChapter),
            AnnotationListGrouper.group(entries, GroupKey.ByChapter),
        )
    }

    // ---- 冻结常量 ----

    /** 条目上限与默认排序键沿用既有实现，钉当前取值防漂移。 */
    @Test
    fun pin_frozenConstants() {
        // AnnotationListState.kt:40 MAX_ENTRY_COUNT = 500（兜底取值：规格未载明列表条目条数）
        assertEquals(500, MAX_ENTRY_COUNT)
        // AnnotationListState.kt:43 DEFAULT_SORT_KEY_CODE = "time-asc"（沿用既有实现，不新增口径）
        assertEquals("time-asc", DEFAULT_SORT_KEY_CODE)
    }
}
