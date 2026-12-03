package io.legado.app.ui.file

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FileSortPlanner] 纯 JVM 单测：六类边界态 + 三键方向 + 目录优先 + 次键破并列 + 稳定次序。
 *
 * 参考时刻固定为 [REFERENCE_TIME]；早于等于它的时间视为合法，晚于它判未来值。
 */
class FileSortPlannerTest {

    private companion object {
        const val REFERENCE_TIME = 1_700_000_000_000L
    }

    private fun entry(
        name: String,
        size: Long = 100L,
        modifiedAt: Long = 1_000L,
        dir: Boolean = false,
    ) = FileSortEntry(name = name, size = size, modifiedAt = modifiedAt, isDirectory = dir)

    private fun request(
        primary: String = "NAME",
        primaryDir: FileSortDirection = FileSortDirection.ASC,
        secondary: String? = null,
        secondaryDir: FileSortDirection = FileSortDirection.ASC,
    ) = FileSortRequest(
        primaryKey = primary,
        primaryDirection = primaryDir,
        secondaryKey = secondary,
        secondaryDirection = secondaryDir,
        referenceTime = REFERENCE_TIME,
    )

    private fun names(result: FileSortResult): List<String> =
        (result as FileSortResult.Sorted).entries.map { it.name }

    @Test
    fun `empty list rejects with EmptyList`() {
        val result = FileSortPlanner.plan(emptyList(), request())
        assertTrue("应为 EmptyList，实得 $result", result is FileSortResult.EmptyList)
    }

    @Test
    fun `over capacity rejects with OverCapacity`() {
        val entries = List(FileSortPlanner.MAX_ENTRIES + 1) { entry("f$it") }
        val result = FileSortPlanner.plan(entries, request())
        assertTrue("应为 OverCapacity，实得 $result", result is FileSortResult.OverCapacity)
        val over = result as FileSortResult.OverCapacity
        assertEquals(FileSortPlanner.MAX_ENTRIES + 1, over.entryCount)
        assertEquals(FileSortPlanner.MAX_ENTRIES, over.limit)
    }

    @Test
    fun `unknown primary key rejects InvalidKey`() {
        val result = FileSortPlanner.plan(listOf(entry("a")), request(primary = "CREATE_TIME"))
        assertTrue("应为 InvalidKey，实得 $result", result is FileSortResult.InvalidKey)
        assertEquals("CREATE_TIME", (result as FileSortResult.InvalidKey).keyName)
    }

    @Test
    fun `unknown secondary key rejects InvalidKey`() {
        val result = FileSortPlanner.plan(
            listOf(entry("a")),
            request(primary = "NAME", secondary = "LAST_READ"),
        )
        assertTrue("应为 InvalidKey，实得 $result", result is FileSortResult.InvalidKey)
        assertEquals("LAST_READ", (result as FileSortResult.InvalidKey).keyName)
    }

    @Test
    fun `duplicate primary and secondary key rejects DuplicateKey`() {
        val result = FileSortPlanner.plan(
            listOf(entry("a")),
            request(primary = "SIZE", secondary = "SIZE"),
        )
        assertTrue("应为 DuplicateKey，实得 $result", result is FileSortResult.DuplicateKey)
        val dup = result as FileSortResult.DuplicateKey
        assertEquals(FileSortKey.SIZE, dup.primary)
        assertEquals(FileSortKey.SIZE, dup.secondary)
    }

    @Test
    fun `negative size rejects InvalidSize`() {
        val result = FileSortPlanner.plan(listOf(entry("bad", size = -1L)), request())
        assertTrue("应为 InvalidSize，实得 $result", result is FileSortResult.InvalidSize)
        val bad = result as FileSortResult.InvalidSize
        assertEquals("bad", bad.entryName)
        assertEquals(-1L, bad.size)
    }

    @Test
    fun `future modified time rejects InvalidFutureTime`() {
        val future = REFERENCE_TIME + 1L
        val result = FileSortPlanner.plan(
            listOf(entry("later", modifiedAt = future)),
            request(),
        )
        assertTrue("应为 InvalidFutureTime，实得 $result", result is FileSortResult.InvalidFutureTime)
        val bad = result as FileSortResult.InvalidFutureTime
        assertEquals("later", bad.entryName)
        assertEquals(future, bad.modifiedAt)
        assertEquals(REFERENCE_TIME, bad.referenceTime)
    }

    @Test
    fun `directories precede files regardless of input order`() {
        val entries = listOf(entry("z.txt", dir = false), entry("aaa", dir = true))
        val result = FileSortPlanner.plan(entries, request())
        assertEquals(listOf("aaa", "z.txt"), names(result))
    }

    @Test
    fun `name ascending orders lexicographically`() {
        val entries = listOf(entry("b.txt"), entry("a.txt"), entry("c.txt"))
        val result = FileSortPlanner.plan(entries, request(primary = "NAME"))
        assertEquals(listOf("a.txt", "b.txt", "c.txt"), names(result))
    }

    @Test
    fun `name descending reverses lexicographic order`() {
        val entries = listOf(entry("a.txt"), entry("c.txt"), entry("b.txt"))
        val result = FileSortPlanner.plan(
            entries,
            request(primary = "NAME", primaryDir = FileSortDirection.DESC),
        )
        assertEquals(listOf("c.txt", "b.txt", "a.txt"), names(result))
    }

    @Test
    fun `size ascending orders small to large`() {
        val entries = listOf(entry("big", size = 300L), entry("small", size = 100L), entry("mid", size = 200L))
        val result = FileSortPlanner.plan(entries, request(primary = "SIZE"))
        assertEquals(listOf("small", "mid", "big"), names(result))
    }

    @Test
    fun `size descending orders large to small`() {
        val entries = listOf(entry("small", size = 100L), entry("big", size = 300L), entry("mid", size = 200L))
        val result = FileSortPlanner.plan(
            entries,
            request(primary = "SIZE", primaryDir = FileSortDirection.DESC),
        )
        assertEquals(listOf("big", "mid", "small"), names(result))
    }

    @Test
    fun `modified time ascending orders old to new`() {
        val entries = listOf(
            entry("new", modifiedAt = 3_000L),
            entry("old", modifiedAt = 1_000L),
            entry("mid", modifiedAt = 2_000L),
        )
        val result = FileSortPlanner.plan(entries, request(primary = "MODIFIED_TIME"))
        assertEquals(listOf("old", "mid", "new"), names(result))
    }

    @Test
    fun `modified time descending orders new to old`() {
        val entries = listOf(
            entry("old", modifiedAt = 1_000L),
            entry("new", modifiedAt = 3_000L),
            entry("mid", modifiedAt = 2_000L),
        )
        val result = FileSortPlanner.plan(
            entries,
            request(primary = "MODIFIED_TIME", primaryDir = FileSortDirection.DESC),
        )
        assertEquals(listOf("new", "mid", "old"), names(result))
    }

    @Test
    fun `secondary key breaks primary tie`() {
        val entries = listOf(
            entry("b", size = 100L),
            entry("a", size = 100L),
            entry("c", size = 200L),
        )
        val result = FileSortPlanner.plan(
            entries,
            request(primary = "SIZE", secondary = "NAME"),
        )
        assertEquals(listOf("a", "b", "c"), names(result))
    }

    @Test
    fun `identical compare fields keep input order stably`() {
        val entries = listOf(
            entry("dup", size = 30L, modifiedAt = 100L),
            entry("dup", size = 10L, modifiedAt = 100L),
            entry("dup", size = 20L, modifiedAt = 100L),
        )
        val result = FileSortPlanner.plan(entries, request(primary = "NAME"))
        val sizes = (result as FileSortResult.Sorted).entries.map { it.size }
        assertEquals(listOf(30L, 10L, 20L), sizes)
    }

    @Test
    fun `blank name sinks to tail`() {
        val entries = listOf(entry("b"), entry("   "), entry("a"))
        val result = FileSortPlanner.plan(entries, request(primary = "NAME"))
        assertEquals(listOf("a", "b", "   "), names(result))
    }

    @Test
    fun `planner does not mutate input list`() {
        val input = listOf(entry("z"), entry("a"), entry("m"))
        val snapshot = input.map { it.name }
        FileSortPlanner.plan(input, request())
        assertEquals(snapshot, input.map { it.name })
    }

    @Test
    fun `missing secondary key still sorts by primary`() {
        val entries = listOf(entry("x", size = 200L), entry("y", size = 100L))
        val result = FileSortPlanner.plan(entries, request(primary = "SIZE"))
        assertEquals(listOf("y", "x"), names(result))
    }

    @Test
    fun `time equal to reference time is accepted`() {
        val entries = listOf(
            entry("later", modifiedAt = REFERENCE_TIME),
            entry("earlier", modifiedAt = REFERENCE_TIME - 1L),
        )
        val result = FileSortPlanner.plan(entries, request(primary = "MODIFIED_TIME"))
        assertEquals(listOf("earlier", "later"), names(result))
    }
}
