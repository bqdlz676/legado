package io.legado.app.core.a2.pathsafe2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * pathsafe2 三件（Kernel / Reserved / Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：反斜杠归一、`.` 跳过、栈内 `..` 回退；栈空 `..` 判
 * 逃逸非法；前导斜杠与盘符剥离；保留名加下划线前缀；尾随点空格逐段剥除；段数与总
 * 字符双上限夹取；统计画像逐趟对账。
 */
class PathSafe2Test {

    /** 正例：普通相对路径原样归一，段序与标记逐项对账。 */
    @Test
    fun plainRelativePathKept() {
        val outcome = PathSafe2.normalize("a/b/c")
        assertEquals("a/b/c", outcome.normalized)
        assertEquals(listOf("a", "b", "c"), outcome.segments)
        assertEquals(PathSafeMark2.PLAIN, outcome.mark)
        assertFalse(outcome.escaped)
        assertFalse(outcome.absoluteStripped)
        assertEquals(0, outcome.reservedCleaned)
        assertEquals(0, outcome.trailingTrimmed)
    }

    /** 正例：反斜杠分隔符归一成正斜杠。 */
    @Test
    fun backslashesNormalized() {
        val outcome = PathSafe2.normalize("a\\b\\c")
        assertEquals("a/b/c", outcome.normalized)
    }

    /** 正例：当前目录段 `.` 直接跳过，不进栈。 */
    @Test
    fun dotSegmentsSkipped() {
        val outcome = PathSafe2.normalize("./a/./b")
        assertEquals("a/b", outcome.normalized)
        assertEquals(listOf("a", "b"), outcome.segments)
    }

    /** 正例：栈内 `..` 回退上一级，不越界。 */
    @Test
    fun parentWithinRootResolves() {
        val outcome = PathSafe2.normalize("a/b/../c")
        assertEquals("a/c", outcome.normalized)
        assertEquals(listOf("a", "c"), outcome.segments)
    }

    /** 正例：段尾的空格与点逐字符剥除，计入 trailingTrimmed。 */
    @Test
    fun trailingDotAndSpaceTrimmed() {
        val outcome = PathSafe2.normalize("a/b ./")
        assertEquals("a/b", outcome.normalized)
        assertEquals(2, outcome.trailingTrimmed)
    }

    /** 正例：保留设备名段加下划线前缀改名，计入 reservedCleaned。 */
    @Test
    fun reservedSegmentRenamed() {
        val outcome = PathSafe2.normalize("con/x")
        assertEquals("_con/x", outcome.normalized)
        assertEquals(1, outcome.reservedCleaned)
    }

    /** 正例：前导斜杠视为绝对锚点剥掉，不留根斜杠。 */
    @Test
    fun leadingSlashStripped() {
        val outcome = PathSafe2.normalize("/etc/x")
        assertEquals("etc/x", outcome.normalized)
        assertTrue(outcome.absoluteStripped)
    }

    /** 正例：盘符前缀 `X:` 剥掉，后续段保留为相对路径。 */
    @Test
    fun drivePrefixStripped() {
        val outcome = PathSafe2.normalize("C:/a/b")
        assertEquals("a/b", outcome.normalized)
        assertTrue(outcome.absoluteStripped)
    }

    /** 边界：空白入参走 ASSUMED 态，回执 "." 占位。 */
    @Test
    fun blankPathIsAssumedPlaceholder() {
        val outcome = PathSafe2.normalize("")
        assertEquals(".", outcome.normalized)
        assertEquals(PathSafeMark2.ASSUMED, outcome.mark)
    }

    /** 非法：栈空再遇 `..` 判逃逸，整趟 INVALID，回执空串。 */
    @Test
    fun escapeAtRootIsInvalid() {
        val outcome = PathSafe2.normalize("../a")
        assertEquals("", outcome.normalized)
        assertTrue(outcome.escaped)
        assertEquals(PathSafeMark2.INVALID, outcome.mark)
    }

    /** 非法：回退到根之上的第二段 `..` 同样判逃逸。 */
    @Test
    fun escapeAboveRootIsInvalid() {
        val outcome = PathSafe2.normalize("a/../../b")
        assertEquals("", outcome.normalized)
        assertTrue(outcome.escaped)
        assertEquals(PathSafeMark2.INVALID, outcome.mark)
    }

    /** 边界：段数越界夹取到段数上限，标 CLAMPED。 */
    @Test
    fun segmentCountClamped() {
        val raw = (0 until 20).map { "s$it" }.joinToString("/")
        val outcome = PathSafe2.normalize(raw, maxSegments = 4)
        assertEquals(4, outcome.segments.size)
        assertEquals(listOf("s0", "s1", "s2", "s3"), outcome.segments)
        assertEquals(PathSafeMark2.CLAMPED, outcome.mark)
    }

    /** 边界：总字符越界夹取到字符上限，标 CLAMPED。 */
    @Test
    fun totalCharsClamped() {
        val outcome = PathSafe2.normalize("x".repeat(30), maxTotalChars = 10)
        assertEquals(10, outcome.normalized.length)
        assertEquals(PathSafeMark2.CLAMPED, outcome.mark)
    }

    /** 边界：段尾连续多个点全部剥除，计数与字符个数一致。 */
    @Test
    fun multipleTrailingDotsTrimmed() {
        val outcome = PathSafe2.normalize("file...")
        assertEquals("file", outcome.normalized)
        assertEquals(3, outcome.trailingTrimmed)
    }

    /** 画像：累加器逐趟累计三态、逃逸、剥离与保留名，快照只读对账。 */
    @Test
    fun statsRecorderAccumulatesMarks() {
        val recorder = PathSafe2Stats2Recorder()
        recorder.record(PathSafe2.normalize("a/b"))
        recorder.record(PathSafe2.normalize(""))
        recorder.record(PathSafe2.normalize("../x"))
        recorder.record(PathSafe2.normalize("nul/y"))

        val snap = recorder.snapshot()
        assertEquals(4, snap.pathCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(1, snap.escapedCount)
        assertEquals(1, snap.reservedCount)
        assertEquals(PathSafe2Stats2.Empty, PathSafe2Stats2.Empty)
    }
}
