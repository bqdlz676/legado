package io.legado.app.core.wire

import io.legado.app.core.badge.BadgeCapacity
import io.legado.app.core.badge.BadgeCorner
import io.legado.app.core.badge.BadgeResult
import io.legado.app.core.badge.BadgeType
import io.legado.app.core.badge.BookStateBadge
import io.legado.app.core.badge.BookStateSnapshot
import io.legado.app.core.health.LibraryHealthScan
import io.legado.app.core.health.LibraryHealthScan.BookChapter
import io.legado.app.core.health.LibraryHealthScan.HealthReport
import io.legado.app.core.health.LibraryHealthScan.Issue
import io.legado.app.core.health.LibraryHealthScan.LibraryBook
import io.legado.app.core.health.LibraryHealthScan.LibrarySnapshot
import io.legado.app.core.health.LibraryHealthScan.ProblemCode
import io.legado.app.core.health.LibraryHealthScan.ReadingProgress
import io.legado.app.core.sort.ShelfSortEntry
import io.legado.app.core.sort.ShelfSortKey
import io.legado.app.core.sort.ShelfSortPlanner
import io.legado.app.core.sort.ShelfSortRequest
import io.legado.app.core.sort.ShelfSortResult
import io.legado.app.core.sort.SortDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** [HostViewDescriptor] 映射层单测（纯 JVM，只用 org.junit）：三域 sealed 各态覆盖 + 空库 / 超量 / 挤空 / 全缺值 / 十万级边界。 */
class HostViewDescriptorTest {

    private companion object {
        const val NOW: Long = 1_700_000_000_000L
    }

    @Test
    fun `valid issues keep upstream order severity and action code`() {
        // 构造两条问题：阻断级在前、严重级在后；映射后次序与码值原样透传。
        val report = HealthReport.Valid(
            listOf(
                Issue(ProblemCode.PROGRESS_OUT_OF_RANGE, listOf("b"), 1, "明细一"),
                Issue(ProblemCode.DUP_BOOK, listOf("a"), 3, "明细二"),
            ),
        )
        val descriptor = report.toHealthPanelDescriptor()
        assertEquals(true, descriptor is HealthPanelDescriptor.Valid)
        val valid = descriptor as HealthPanelDescriptor.Valid

        assertEquals(2, valid.totalIssueCount)
        assertEquals(ProblemCode.PROGRESS_OUT_OF_RANGE, valid.issues[0].code)
        assertEquals(ProblemCode.DUP_BOOK, valid.issues[1].code)
        assertEquals(valid.issues[0].severity, valid.issues[0].code.severity)
        assertEquals(valid.issues[1].suggestion, valid.issues[1].code.suggestion)
        assertEquals(listOf("b"), valid.issues[0].ids)
        assertEquals(3, valid.issues[1].totalCount)
    }

    @Test
    fun `clean valid report yields empty issue list and clean header key`() {
        // 空输入边界：体检通过、问题清单为空，给空描述列表而不是 null。
        val clean = LibraryHealthScan.scan(
            LibrarySnapshot(
                books = listOf(LibraryBook("b1", "书名", "作者", "cover/b1.jpg")),
                chapters = listOf(BookChapter("b1", "c1", 1, "章一")),
                bookmarks = emptyList(),
                progress = listOf(ReadingProgress("b1", 1, "c1")),
            ),
        )
        val descriptor = clean.toHealthPanelDescriptor()
        assertEquals(true, descriptor is HealthPanelDescriptor.Valid)
        val valid = descriptor as HealthPanelDescriptor.Valid

        assertEquals(0, valid.issues.size)
        assertEquals(0, valid.totalIssueCount)
        assertEquals(WireReasonKeys.HEALTH_VALID_CLEAN, valid.headerKey)
    }

    @Test
    fun `empty library report maps to empty library descriptor`() {
        val report = HealthReport.EmptyLibrary("上游中文理由句")
        val descriptor = report.toHealthPanelDescriptor()
        assertEquals(true, descriptor is HealthPanelDescriptor.EmptyLibrary)
    }

    @Test
    fun `overflow report keeps book count upper bound and reason key`() {
        val report = HealthReport.Overflow(bookCount = 120_000, reason = "上游中文理由句")
        val descriptor = report.toHealthPanelDescriptor()
        assertEquals(true, descriptor is HealthPanelDescriptor.Overflow)
        val overflow = descriptor as HealthPanelDescriptor.Overflow

        assertEquals(120_000, overflow.bookCount)
        assertEquals(LibraryHealthScan.MAX_BOOK_COUNT, overflow.upperBound)
        assertEquals(WireReasonKeys.HEALTH_OVERFLOW, overflow.reasonKey)
    }

    @Test
    fun `id conflict report keeps conflicting ids and reason key`() {
        val report = HealthReport.IdConflict(listOf("dup-1", "dup-2"), "上游中文理由句")
        val descriptor = report.toHealthPanelDescriptor()
        assertEquals(true, descriptor is HealthPanelDescriptor.IdConflict)
        val conflict = descriptor as HealthPanelDescriptor.IdConflict

        assertEquals(listOf("dup-1", "dup-2"), conflict.conflictingIds)
        assertEquals(WireReasonKeys.HEALTH_ID_CONFLICT, conflict.reasonKey)
    }

    @Test
    fun `hundred thousand issue list maps preserving head and tail`() {
        // 十万级问题清单边界：批量映射不丢序、不截断描述层。
        val issues = List(100_000) { index ->
            Issue(ProblemCode.NO_COVER, listOf("id-$index"), index, "明细")
        }
        val descriptor = HealthReport.Valid(issues).toHealthPanelDescriptor()
        val valid = descriptor as HealthPanelDescriptor.Valid

        assertEquals(100_000, valid.totalIssueCount)
        assertEquals("id-0", valid.issues.first().ids.first())
        assertEquals("id-99999", valid.issues.last().ids.first())
    }

    /** 取角标 Ready 分支；非该态直接红。 */
    private fun badgeReady(result: BadgeResult): BadgeResult.Ready {
        assertEquals(true, result is BadgeResult.Ready)
        return result as BadgeResult.Ready
    }

    private fun snapshot(
        progress: Double = 0.5,
        hasUnreadUpdate: Boolean = false,
        finished: Boolean = false,
        abandoned: Boolean = false,
        inShelf: Boolean = true,
        hasAnnotation: Boolean = false,
        fileMissing: Boolean = false,
        lastOpenedAt: Long? = null,
    ) = BookStateSnapshot(
        progress = progress,
        hasUnreadUpdate = hasUnreadUpdate,
        finished = finished,
        abandoned = abandoned,
        inShelf = inShelf,
        hasAnnotation = hasAnnotation,
        fileMissing = fileMissing,
        lastOpenedAt = lastOpenedAt,
    )

    @Test
    fun `ready badge exposes code corner priority tone and textKey`() {
        val result = BookStateBadge.adjudicate(
            snapshot(hasAnnotation = true, hasUnreadUpdate = true),
            NOW,
        )
        val descriptor = badgeReady(result).toBadgePanelDescriptor()
        assertEquals(true, descriptor is BadgePanelDescriptor.Ready)
        val ready = descriptor as BadgePanelDescriptor.Ready

        val annotation = ready.badges.first { it.code == BadgeType.ANNOTATION.code }
        assertEquals(BadgeType.ANNOTATION.code, annotation.code)
        assertEquals(BadgeType.ANNOTATION.textKey, annotation.textKey)
        assertEquals(BadgeType.ANNOTATION.tone, annotation.tone)
        assertEquals(BadgeType.ANNOTATION.priority, annotation.priority)
        assertEquals(BadgeCorner.BOTTOM_LEFT, annotation.corner)
    }

    @Test
    fun `ready dropped badges preserve code priority and reason`() {
        // 容量压到 1，超候选被挤掉并留痕；落选描述原样透传原因码。
        val result = BookStateBadge.adjudicate(
            snapshot(hasAnnotation = true, hasUnreadUpdate = true, fileMissing = true),
            NOW,
            BadgeCapacity(maxCount = 1, corners = BadgeCorner.values().toList()),
        )
        val descriptor = badgeReady(result).toBadgePanelDescriptor()
        val ready = descriptor as BadgePanelDescriptor.Ready

        assertTrue(ready.dropped.isNotEmpty())
        val dropped = ready.dropped.first()
        assertTrue(dropped.code.isNotBlank())
        assertTrue(dropped.priority > 0)
    }

    @Test
    fun `not in shelf maps to descriptor branch`() {
        val result = BookStateBadge.adjudicate(snapshot(inShelf = false), NOW)
        val descriptor = result.toBadgePanelDescriptor()
        assertEquals(true, descriptor is BadgePanelDescriptor.NotInShelf)
    }

    @Test
    fun `invalid capacity maps to descriptor branch`() {
        val result = BookStateBadge.adjudicate(
            snapshot(),
            NOW,
            BadgeCapacity(maxCount = -1, corners = emptyList()),
        )
        val descriptor = result.toBadgePanelDescriptor()
        assertEquals(true, descriptor is BadgePanelDescriptor.InvalidCapacity)
    }

    @Test
    fun `invalid progress maps to descriptor branch`() {
        val result = BookStateBadge.adjudicate(snapshot(progress = 1.5), NOW)
        val descriptor = result.toBadgePanelDescriptor()
        assertEquals(true, descriptor is BadgePanelDescriptor.InvalidProgress)
    }

    @Test
    fun `clock backward maps to descriptor branch`() {
        val result = BookStateBadge.adjudicate(snapshot(lastOpenedAt = NOW + 1_000L), NOW)
        val descriptor = result.toBadgePanelDescriptor()
        assertEquals(true, descriptor is BadgePanelDescriptor.ClockBackward)
    }

    @Test
    fun `capacity zero squeezes selected badges empty but keeps dropped trace`() {
        // 角标被挤空边界：入选列表为空不算错误态，落选候选仍留痕。
        val result = BookStateBadge.adjudicate(
            snapshot(hasAnnotation = true, fileMissing = true),
            NOW,
            BadgeCapacity(maxCount = 0, corners = BadgeCorner.values().toList()),
        )
        val descriptor = badgeReady(result).toBadgePanelDescriptor()
        val ready = descriptor as BadgePanelDescriptor.Ready

        assertEquals(0, ready.badges.size)
        assertTrue(ready.dropped.isNotEmpty())
    }

    private fun entry(
        id: String,
        title: String = "书$id",
        author: String = "作者$id",
        lastReadTime: Long? = 100L,
        addedTime: Long? = 100L,
        progress: Float = 0.5f,
        manualOrder: Int? = null,
        pinned: Boolean = false,
    ) = ShelfSortEntry(
        id = id,
        title = title,
        author = author,
        lastReadTime = lastReadTime,
        addedTime = addedTime,
        progress = progress,
        manualOrder = manualOrder,
        pinned = pinned,
    )

    private fun request(
        primary: String,
        primaryDir: SortDirection = SortDirection.DESC,
        secondary: String? = null,
    ) = ShelfSortRequest(
        primaryKey = primary,
        primaryDirection = primaryDir,
        secondaryKey = secondary,
    )

    @Test
    fun `sorted order descriptor carries position keys and missing fields`() {
        val books = listOf(entry("a", title = "甲"), entry("b", title = "乙"))
        val result = ShelfSortPlanner.plan(books, request("TITLE", SortDirection.ASC))
        val descriptor = result.toOrderDescriptor(request("TITLE", SortDirection.ASC))

        assertEquals(true, descriptor is ShelfOrderDescriptor.Ordered)
        val ordered = descriptor as ShelfOrderDescriptor.Ordered
        assertEquals(ShelfSortKey.TITLE, ordered.primaryKey)
        assertEquals(null, ordered.secondaryKey)
        assertEquals(2, ordered.items.size)
        assertEquals(0, ordered.items[0].position)
        assertEquals(1, ordered.items[1].position)
        assertEquals("b", ordered.items[0].id)
    }

    @Test
    fun `empty shelf maps to empty shelf descriptor`() {
        val result = ShelfSortPlanner.plan(emptyList(), request("TITLE"))
        val descriptor = result.toOrderDescriptor(request("TITLE"))
        assertEquals(true, descriptor is ShelfOrderDescriptor.EmptyShelf)
    }

    @Test
    fun `invalid key keeps raw key name and reason key`() {
        val result = ShelfSortPlanner.plan(listOf(entry("a")), request("NO_SUCH_KEY"))
        val descriptor = result.toOrderDescriptor(request("NO_SUCH_KEY"))
        assertEquals(true, descriptor is ShelfOrderDescriptor.InvalidKey)
        val invalid = descriptor as ShelfOrderDescriptor.InvalidKey

        assertEquals("NO_SUCH_KEY", invalid.keyName)
        assertEquals(WireReasonKeys.SORT_INVALID_KEY, invalid.reasonKey)
    }

    @Test
    fun `duplicate key descriptor keeps both keys`() {
        val result = ShelfSortPlanner.plan(listOf(entry("a")), request("TITLE", secondary = "TITLE"))
        val descriptor = result.toOrderDescriptor(request("TITLE", secondary = "TITLE"))
        assertEquals(true, descriptor is ShelfOrderDescriptor.DuplicateKey)
        val dup = descriptor as ShelfOrderDescriptor.DuplicateKey

        assertEquals(ShelfSortKey.TITLE, dup.primary)
        assertEquals(ShelfSortKey.TITLE, dup.secondary)
    }

    @Test
    fun `duplicate manual order keeps order number and ids`() {
        val books = listOf(entry("a", manualOrder = 5), entry("b", manualOrder = 5))
        val result = ShelfSortPlanner.plan(books, request("MANUAL_ORDER"))
        val descriptor = result.toOrderDescriptor(request("MANUAL_ORDER"))
        assertEquals(true, descriptor is ShelfOrderDescriptor.DuplicateManualOrder)
        val dup = descriptor as ShelfOrderDescriptor.DuplicateManualOrder

        assertEquals(5, dup.manualOrder)
        assertEquals(listOf("a", "b"), dup.ids)
    }

    @Test
    fun `pinned invalid maps to descriptor branch`() {
        val descriptor = ShelfSortResult.PinnedInvalid.toOrderDescriptor(request("TITLE"))
        assertEquals(true, descriptor is ShelfOrderDescriptor.PinnedInvalid)
    }

    @Test
    fun `all missing values produce full missing field markers`() {
        // 排序键全缺值边界：时间 / 文本 / 手序全空，缺值标记逐项列出。
        val books = listOf(
            entry("a", title = "", author = "", lastReadTime = null, addedTime = null, manualOrder = null),
            entry("b", title = "", author = "", lastReadTime = null, addedTime = null, manualOrder = null),
        )
        val result = ShelfSortPlanner.plan(books, request("TITLE", SortDirection.ASC))
        val descriptor = result.toOrderDescriptor(request("TITLE", SortDirection.ASC))
        val ordered = descriptor as ShelfOrderDescriptor.Ordered

        val missing = ordered.items[0].missingFields
        assertTrue(missing.contains(MissingField.LAST_READ_TIME))
        assertTrue(missing.contains(MissingField.ADDED_TIME))
        assertTrue(missing.contains(MissingField.TITLE))
        assertTrue(missing.contains(MissingField.AUTHOR))
        assertTrue(missing.contains(MissingField.MANUAL_ORDER))
    }

    @Test
    fun `mapping is deterministic for same input`() {
        val books = listOf(entry("a", title = "甲"), entry("b", title = "乙"))
        val req = request("TITLE", SortDirection.ASC)
        val first = ShelfSortPlanner.plan(books, req).toOrderDescriptor(req)
        val second = ShelfSortPlanner.plan(books, req).toOrderDescriptor(req)
        assertEquals(first, second)
    }
}
