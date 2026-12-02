package io.legado.app.ui.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字体安装失败分类器单测：五种原因分类、建议动作映射、聚合去重与条数回报、
 * 重试累计转不可恢复、三类拒绝分支、幂等与稳定确定序。
 * 纯 JVM 驱动 [FontInstallClassifier]，不依赖 Robolectric 与 Android 框架。
 */
class FontInstallClassifierTest {

    private companion object {
        const val SAMPLE_PATH = "fonts/imported-song.ttf"
        const val SAMPLE_SIZE = 80_000L
    }

    private fun failure(
        path: String = SAMPLE_PATH,
        size: Long = SAMPLE_SIZE,
        reason: FontInstallReason?,
    ) = FontInstallFailure(path = path, sizeBytes = size, reason = reason)

    private fun asClassified(state: FontInstallState) = state as FontInstallState.Classified

    private fun asRetriable(state: FontInstallState) = state as FontInstallState.Retriable

    private fun asUnrecoverable(state: FontInstallState) = state as FontInstallState.Unrecoverable

    private fun asRejected(state: FontInstallState) = state as FontInstallState.Rejected

    // ---------- 五种原因各一 ----------

    @Test
    fun `not a font format classifies replace file`() {
        val state = FontInstallClassifier.classify(failure(reason = FontInstallReason.NOT_A_FONT_FORMAT))

        assertTrue(state is FontInstallState.Classified)
        val classified = asClassified(state)
        assertEquals(FontInstallReason.NOT_A_FONT_FORMAT, classified.reason)
        assertEquals(FontInstallAction.REPLACE_FILE, classified.action)
        assertEquals(SAMPLE_PATH, classified.path)
        assertEquals(SAMPLE_SIZE, classified.sizeBytes)
    }

    @Test
    fun `missing table classifies replace file`() {
        val state = FontInstallClassifier.classify(failure(reason = FontInstallReason.MISSING_TABLE))

        val classified = asClassified(state)
        assertEquals(FontInstallReason.MISSING_TABLE, classified.reason)
        assertEquals(FontInstallAction.REPLACE_FILE, classified.action)
    }

    @Test
    fun `oversize classifies replace file`() {
        val state = FontInstallClassifier.classify(
            failure(size = FontInstallThresholds.MAX_FILE_SIZE_BYTES + 1L, reason = FontInstallReason.OVERSIZE),
        )

        val classified = asClassified(state)
        assertEquals(FontInstallReason.OVERSIZE, classified.reason)
        assertEquals(FontInstallAction.REPLACE_FILE, classified.action)
    }

    @Test
    fun `name conflict classifies clear duplicate name`() {
        val state = FontInstallClassifier.classify(failure(reason = FontInstallReason.NAME_CONFLICT))

        val classified = asClassified(state)
        assertEquals(FontInstallReason.NAME_CONFLICT, classified.reason)
        assertEquals(FontInstallAction.CLEAR_DUPLICATE_NAME, classified.action)
    }

    @Test
    fun `permission denied starts retriable with retry action`() {
        val state = FontInstallClassifier.classify(failure(reason = FontInstallReason.PERMISSION_DENIED))

        assertTrue(state is FontInstallState.Retriable)
        val retriable = asRetriable(state)
        assertEquals(FontInstallReason.PERMISSION_DENIED, retriable.reason)
        assertEquals(FontInstallAction.OPEN_PERMISSION_SETTINGS, retriable.prerequisiteAction)
        assertEquals(FontInstallAction.RETRY, retriable.retryAction)
        assertEquals(1, retriable.retryCount)
    }

    // ---------- 建议动作映射 ----------

    @Test
    fun `every reason maps to a defined action`() {
        val expected = mapOf(
            FontInstallReason.NOT_A_FONT_FORMAT to FontInstallAction.REPLACE_FILE,
            FontInstallReason.MISSING_TABLE to FontInstallAction.REPLACE_FILE,
            FontInstallReason.OVERSIZE to FontInstallAction.REPLACE_FILE,
            FontInstallReason.NAME_CONFLICT to FontInstallAction.CLEAR_DUPLICATE_NAME,
            FontInstallReason.PERMISSION_DENIED to FontInstallAction.OPEN_PERMISSION_SETTINGS,
        )

        for (reason in FontInstallReason.entries) {
            val state = FontInstallClassifier.classify(failure(reason = reason))
            when (state) {
                is FontInstallState.Classified ->
                    assertEquals(expected[reason], state.action)
                is FontInstallState.Retriable ->
                    assertEquals(expected[reason], state.prerequisiteAction)
                else -> assertTrue("原因 $reason 既非已分类也非可重试", false)
            }
        }
    }

    // ---------- 聚合去重与条数回报 ----------

    @Test
    fun `same reason failures aggregate deduped and report count`() {
        val inputs = listOf(
            failure(path = "fonts/a.ttf", reason = FontInstallReason.NOT_A_FONT_FORMAT),
            failure(path = "fonts/b.ttf", reason = FontInstallReason.NOT_A_FONT_FORMAT),
            failure(path = "fonts/a.ttf", reason = FontInstallReason.NOT_A_FONT_FORMAT),
        )

        val aggregate = FontInstallClassifier.aggregate(inputs)

        assertEquals(1, aggregate.groups.size)
        val group = aggregate.groups.first()
        assertEquals(3, group.count)
        assertEquals(FontInstallReason.NOT_A_FONT_FORMAT, group.reason)
        assertEquals(listOf("fonts/a.ttf", "fonts/b.ttf"), group.paths)
        assertEquals(3, aggregate.total)
    }

    @Test
    fun `two different reasons form two groups`() {
        val inputs = listOf(
            failure(path = "fonts/a.ttf", reason = FontInstallReason.OVERSIZE),
            failure(path = "fonts/b.ttf", reason = FontInstallReason.NAME_CONFLICT),
        )

        val aggregate = FontInstallClassifier.aggregate(inputs)

        assertEquals(2, aggregate.groups.size)
        assertEquals(1, aggregate.groups[0].count)
        assertEquals(1, aggregate.groups[1].count)
        assertEquals(2, aggregate.total)
    }

    @Test
    fun `single failure aggregate has one group and total one`() {
        val aggregate = FontInstallClassifier.aggregate(
            listOf(failure(reason = FontInstallReason.MISSING_TABLE)),
        )

        assertEquals(1, aggregate.groups.size)
        assertEquals(1, aggregate.total)
        assertEquals(1, aggregate.groups.first().count)
    }

    @Test
    fun `aggregate total counts rejected inputs too`() {
        val inputs = listOf(
            failure(path = "fonts/a.ttf", reason = FontInstallReason.OVERSIZE),
            failure(path = "", reason = FontInstallReason.OVERSIZE),
            failure(path = "fonts/b.ttf", size = 0L, reason = null),
        )

        val aggregate = FontInstallClassifier.aggregate(inputs)

        assertEquals(3, aggregate.total)
        assertEquals(3, aggregate.groups.sumOf { it.count })
        val rejectGroups = aggregate.groups.filter { it.rejectReason != null }
        assertEquals(2, rejectGroups.size)
    }

    // ---------- 重试累计 ----------

    @Test
    fun `retry once stays retriable within limit`() {
        val first = FontInstallClassifier.classify(failure(reason = FontInstallReason.PERMISSION_DENIED))
        val retriable = asRetriable(first)
        assertEquals(1, retriable.retryCount)

        val next = FontInstallClassifier.retry(first)

        assertTrue(next is FontInstallState.Retriable)
        assertEquals(2, asRetriable(next).retryCount)
    }

    @Test
    fun `retryable reason exceeding limit becomes unrecoverable`() {
        val inputs = listOf(
            failure(path = "fonts/a.ttf", reason = FontInstallReason.PERMISSION_DENIED),
            failure(path = "fonts/a.ttf", reason = FontInstallReason.PERMISSION_DENIED),
            failure(path = "fonts/a.ttf", reason = FontInstallReason.PERMISSION_DENIED),
        )

        val aggregate = FontInstallClassifier.aggregate(inputs)

        assertEquals(1, aggregate.groups.size)
        val state = aggregate.groups.first().state
        assertTrue(state is FontInstallState.Unrecoverable)
        assertEquals(FontInstallReason.PERMISSION_DENIED, asUnrecoverable(state).reason)
    }

    @Test
    fun `unrecoverable classified and rejected do not retry`() {
        val unrecoverable = FontInstallState.Unrecoverable(
            reason = FontInstallReason.PERMISSION_DENIED,
            action = FontInstallAction.OPEN_PERMISSION_SETTINGS,
            path = SAMPLE_PATH,
            sizeBytes = SAMPLE_SIZE,
        )
        val classified = asClassified(
            FontInstallClassifier.classify(failure(reason = FontInstallReason.OVERSIZE)),
        )
        val rejected = asRejected(
            FontInstallClassifier.classify(failure(path = "", reason = null)),
        )

        assertSame(unrecoverable, FontInstallClassifier.retry(unrecoverable))
        assertSame(classified, FontInstallClassifier.retry(classified))
        assertSame(rejected, FontInstallClassifier.retry(rejected))
    }

    // ---------- 拒绝分支 ----------

    @Test
    fun `blank path rejected empty path`() {
        val state = FontInstallClassifier.classify(failure(path = "   ", reason = FontInstallReason.OVERSIZE))

        val rejected = asRejected(state)
        assertEquals(FontInstallRejectReason.EMPTY_PATH, rejected.rejectReason)
        assertEquals("   ", rejected.path)
        assertTrue(rejected.detail.isNotBlank())
    }

    @Test
    fun `unknown reason rejected`() {
        val state = FontInstallClassifier.classify(failure(reason = null))

        val rejected = asRejected(state)
        assertEquals(FontInstallRejectReason.UNKNOWN_REASON, rejected.rejectReason)
        assertTrue(rejected.detail.isNotBlank())
    }

    @Test
    fun `zero and negative size rejected non positive`() {
        val zero = FontInstallClassifier.classify(failure(size = 0L, reason = FontInstallReason.OVERSIZE))
        val negative = FontInstallClassifier.classify(failure(size = -1L, reason = FontInstallReason.OVERSIZE))

        assertEquals(FontInstallRejectReason.NON_POSITIVE_SIZE, asRejected(zero).rejectReason)
        assertEquals(FontInstallRejectReason.NON_POSITIVE_SIZE, asRejected(negative).rejectReason)
    }

    // ---------- 幂等与稳定确定序 ----------

    @Test
    fun `classify same input is idempotent`() {
        val input = failure(reason = FontInstallReason.NAME_CONFLICT)

        assertEquals(FontInstallClassifier.classify(input), FontInstallClassifier.classify(input))
    }

    @Test
    fun `aggregate groups follow reason priority`() {
        val inputs = listOf(
            failure(path = "fonts/d.ttf", reason = FontInstallReason.NAME_CONFLICT),
            failure(path = "fonts/c.ttf", reason = FontInstallReason.OVERSIZE),
            failure(path = "fonts/b.ttf", reason = FontInstallReason.MISSING_TABLE),
            failure(path = "fonts/a.ttf", reason = FontInstallReason.NOT_A_FONT_FORMAT),
        )

        val aggregate = FontInstallClassifier.aggregate(inputs)
        val ordered = aggregate.groups.map { it.reason }

        assertEquals(
            listOf(
                FontInstallReason.NOT_A_FONT_FORMAT,
                FontInstallReason.MISSING_TABLE,
                FontInstallReason.OVERSIZE,
                FontInstallReason.NAME_CONFLICT,
            ),
            ordered,
        )
    }

    @Test
    fun `large sample aggregate is deterministic across repeats`() {
        val reasons = FontInstallReason.entries.toList()
        val inputs = buildList {
            repeat(30) { index ->
                val reason = reasons[index % reasons.size]
                add(failure(path = "fonts/f$index.ttf", size = 40_000L + index, reason = reason))
            }
        }

        val first = FontInstallClassifier.aggregate(inputs)
        val repeats = List(5) { FontInstallClassifier.aggregate(inputs) }

        for (other in repeats) {
            assertEquals(first.groups.map { it.reason to it.count to it.paths },
                other.groups.map { it.reason to it.count to it.paths })
        }
        assertEquals(first.total, inputs.size)
    }

    // ---------- 阈值锚点 ----------

    @Test
    fun `size threshold anchors 200KB per slice 14`() {
        assertEquals(200L * 1024, FontInstallThresholds.MAX_FILE_SIZE_BYTES)
    }

    @Test
    fun `retry limit threshold is two`() {
        assertEquals(2, FontInstallThresholds.MAX_RETRY_COUNT)
    }
}
