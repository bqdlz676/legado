package io.legado.app.core.backup

import io.legado.app.core.backup.BackupSegmenter.BackupEntry
import io.legado.app.core.backup.BackupSegmenter.BackupEntryKind
import io.legado.app.core.backup.BackupSegmenter.BackupSegment
import io.legado.app.core.backup.BackupSegmenter.ReceivedSegment
import io.legado.app.core.backup.BackupSegmenter.SegmentResult.EmptyData
import io.legado.app.core.backup.BackupSegmenter.SegmentResult.InvalidEntry
import io.legado.app.core.backup.BackupSegmenter.SegmentResult.InvalidSegmentLimit
import io.legado.app.core.backup.BackupSegmenter.SegmentResult.InvalidShardLimit
import io.legado.app.core.backup.BackupSegmenter.SegmentResult.OverShardLimit
import io.legado.app.core.backup.BackupSegmenter.SegmentResult.Segmented
import io.legado.app.core.backup.BackupSegmenter.VerifyResult.CheckMismatch
import io.legado.app.core.backup.BackupSegmenter.VerifyResult.Complete
import io.legado.app.core.backup.BackupSegmenter.VerifyResult.DuplicateSegment
import io.legado.app.core.backup.BackupSegmenter.VerifyResult.InvalidSequence
import io.legado.app.core.backup.BackupSegmenter.VerifyResult.MissingSegment
import io.legado.app.core.backup.BackupSegmenter.VerifyResult.OutOfOrder
import io.legado.app.core.backup.BackupSegmenter.VerifyResult.UnexpectedSegment
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [BackupSegmenter] 备份分段与校验单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：按字节上限贪心切段；单条超上限独占一段不切残片；超分片数拒绝；
 * 校验侧判完整 / 缺失 / 乱序 / 不符 / 重复 / 未知 / 序号非法；空数据与三类非法参数落对应 sealed
 * 失败态，禁 null 兜底、禁静默降级。每条用例标注「改坏哪条生产规则会让它红」。
 */
class BackupSegmenterTest {

    /** 夹具快捷构造：默认书签类、100 字节。 */
    private fun entry(label: String = "条目", bytes: Long = 100L, kind: BackupEntryKind = BackupEntryKind.Bookmark): BackupEntry =
        BackupEntry(kind = kind, label = label, byteSize = bytes)

    /** 夹具快捷切段：默认单段上限 200 字节，分片上限取缺省值。 */
    private fun cut(
        entries: List<BackupEntry>,
        limit: Long = 200L,
        maxSegments: Int = BackupSegmenter.DEFAULT_MAX_SEGMENT_COUNT,
    ) = BackupSegmenter.segment(entries, segmentBytesLimit = limit, maxSegments = maxSegments)

    /** 夹具快捷构造：把切段产出转成回包段（校验入参）。 */
    private fun receive(segments: List<BackupSegment>): List<ReceivedSegment> =
        segments.map { ReceivedSegment(segmentNo = it.segmentNo, checksum = it.checksum) }

    @Test
    fun `按字节上限贪心切段并求和段字节`() {
        // 红点：贪心卷界算错（该合的被拆开 / 该另起的被合并），段数与各段 estimatedBytes 断言会红。
        val entries = listOf(entry("一", 80), entry("二", 80), entry("三", 80))
        val result = cut(entries, limit = 200L)
        val planned = result as Segmented
        assertEquals(2, planned.segments.size)
        assertEquals(1, planned.segments[0].segmentNo)
        assertEquals(160L, planned.segments[0].estimatedBytes)
        assertEquals(2, planned.segments[1].segmentNo)
        assertEquals(80L, planned.segments[1].estimatedBytes)
    }

    @Test
    fun `单条超上限独占一段不切残片`() {
        // 红点：超段条目被切成残片，或未独占成段，段数 / 段内条目数 / oversizedSingle 断言会红。
        val entries = listOf(entry("大条", 600), entry("小条", 80))
        val result = cut(entries, limit = 200L)
        val planned = result as Segmented
        assertEquals(2, planned.segments.size)
        val giant = planned.segments[0]
        assertEquals(true, giant.oversizedSingle)
        assertEquals(1, giant.entries.size)
        assertEquals(600L, giant.estimatedBytes)
        val normal = planned.segments[1]
        assertEquals(false, normal.oversizedSingle)
        assertEquals(80L, normal.estimatedBytes)
        assertEquals(true, planned.notes.any { it.contains("单条超段") })
    }

    @Test
    fun `段数超分片上限落超分片数态并报需要段数`() {
        // 红点：碎段超上限仍继续出段，或不报需要的段数，状态类型与 neededSegments 断言会红。
        val entries = List(3) { entry("条$it", 1L) }
        val result = cut(entries, limit = 1L, maxSegments = 2)
        val over = result as OverShardLimit
        assertEquals(3, over.neededSegments)
        assertEquals(2, over.maxSegments)
        assertEquals(true, over.reason.contains("超分片数"))
    }

    @Test
    fun `完整校验全部到齐有序且校验相符`() {
        // 红点：到齐有序仍判缺失 / 乱序 / 不符，或段数计数错，Complete 断言会红。
        // 上限取 150：两条 100 字节不并入同段（实现为 inclusive 装填，200 上限下两条合一段）。
        val planned = cut(listOf(entry("一", 100), entry("二", 100)), limit = 150L) as Segmented
        val verdict = BackupSegmenter.verify(planned.segments, receive(planned.segments))
        val complete = verdict as Complete
        assertEquals(2, complete.segmentCount)
    }

    @Test
    fun `段缺失列出缺失序号`() {
        // 红点：缺段被当成完整，或缺号列错，状态类型与 missing 断言会红。
        val planned = cut(listOf(entry("一", 80), entry("二", 80), entry("三", 80)), limit = 200L) as Segmented
        val received = receive(planned.segments).filter { it.segmentNo != 2 }
        val verdict = BackupSegmenter.verify(planned.segments, received)
        val missing = verdict as MissingSegment
        assertEquals(listOf(2), missing.missing)
    }

    @Test
    fun `段乱序列出首处逆序对与位置`() {
        // 红点：逆序漏判，或首处逆序对 / 位置取错，OutOfOrder 字段断言会红。
        val planned = cut(List(3) { entry("条$it", 100) }, limit = 150L) as Segmented
        val received = listOf(
            ReceivedSegment(1, planned.segments[0].checksum),
            ReceivedSegment(3, planned.segments[2].checksum),
            ReceivedSegment(2, planned.segments[1].checksum),
        )
        val verdict = BackupSegmenter.verify(planned.segments, received)
        val disorder = verdict as OutOfOrder
        assertEquals(3 to 2, disorder.firstInversion)
        assertEquals(1, disorder.position)
    }

    @Test
    fun `校验不符列出不符段与两侧值`() {
        // 红点：篡改校验值仍判完整，或两侧值取反 / 取错，MismatchItem 字段断言会红。
        val planned = cut(listOf(entry("一", 100), entry("二", 100)), limit = 150L) as Segmented
        val tampered = planned.segments[0].checksum
        val received = listOf(
            ReceivedSegment(1, "00000000"),
            ReceivedSegment(2, planned.segments[1].checksum),
        )
        val verdict = BackupSegmenter.verify(planned.segments, received)
        val mismatch = verdict as CheckMismatch
        assertEquals(1, mismatch.items.size)
        val item = mismatch.items.single()
        assertEquals(1, item.segmentNo)
        assertEquals(tampered, item.expectedChecksum)
        assertEquals("00000000", item.receivedChecksum)
    }

    @Test
    fun `重复段列出被重复的序号`() {
        // 红点：同序号重复出现被当成完整，或重复序号漏列，DuplicateSegment 断言会红。
        val planned = cut(listOf(entry("一", 100), entry("二", 100)), limit = 150L) as Segmented
        val received = listOf(
            ReceivedSegment(1, planned.segments[0].checksum),
            ReceivedSegment(1, planned.segments[0].checksum),
            ReceivedSegment(2, planned.segments[1].checksum),
        )
        val verdict = BackupSegmenter.verify(planned.segments, received)
        val duplicate = verdict as DuplicateSegment
        assertEquals(listOf(1), duplicate.duplicates)
    }

    @Test
    fun `空条目列表落无数据态`() {
        // 红点：空列表被默认成空段出段，状态类型断言会红。
        val result = cut(emptyList())
        assertEquals(EmptyData::class, result::class)
        assertEquals(true, (result as EmptyData).reason.contains("无数据"))
    }

    @Test
    fun `段上限非正落段上限非法态`() {
        // 红点：上限 ≤0 被静默兜底出段，状态类型与理由断言会红。
        val result = cut(listOf(entry("一", 100)), limit = 0L)
        assertEquals(InvalidSegmentLimit::class, result::class)
        assertEquals(true, (result as InvalidSegmentLimit).reason.contains("段上限非法"))
    }

    @Test
    fun `条目字节为负落条目非法态`() {
        // 红点：负字节被按 0 静默入段，状态类型与 offendingLabels 断言会红。
        val result = cut(listOf(entry("残条", -5)))
        val bad = result as InvalidEntry
        assertEquals(true, bad.reason.contains("条目非法"))
        assertEquals(listOf("残条"), bad.offendingLabels)
    }

    @Test
    fun `回包序号非正落序号非法态`() {
        // 红点：序号 ≤0 被静默接受继续比对，状态类型与 offending 断言会红。
        val planned = cut(listOf(entry("一", 100)), limit = 200L) as Segmented
        val verdict = BackupSegmenter.verify(planned.segments, listOf(ReceivedSegment(0, "00000000")))
        val invalid = verdict as InvalidSequence
        assertEquals(listOf(0), invalid.offending)
    }

    @Test
    fun `校验值为八位小写十六进制`() {
        // 红点：校验值宽度不足 / 超出 8 位 / 混入大写或非十六进制字符，正则与长度断言会红。
        val planned = cut(listOf(entry("一", 80), entry("二", 80)), limit = 200L) as Segmented
        val hexRegex = Regex("^[0-9a-f]{8}$")
        planned.segments.forEach { segment ->
            assertEquals(8, segment.checksum.length)
            assertEquals(true, hexRegex.matches(segment.checksum))
        }
    }

    @Test
    fun `同输入两次切段结果完全一致`() {
        // 红点：切段混入时钟 / 随机序 / 不稳定哈希，两次段列表或校验值不一致，相等性断言会红。
        val entries = listOf(entry("一", 80), entry("二", 80), entry("三", 80))
        val first = cut(entries, limit = 200L) as Segmented
        val second = cut(entries, limit = 200L) as Segmented
        assertEquals(first.segments.map { it.segmentNo }, second.segments.map { it.segmentNo })
        assertEquals(first.segments.map { it.estimatedBytes }, second.segments.map { it.estimatedBytes })
        assertEquals(first.segments.map { it.checksum }, second.segments.map { it.checksum })
        assertEquals(first.segments.map { it.oversizedSingle }, second.segments.map { it.oversizedSingle })
        assertEquals(first.notes, second.notes)
    }

    @Test
    fun `分片上限非正落分片上限非法态`() {
        // 红点：分片上限 ≤0 被静默按缺省值处理而出段，状态类型断言会红。
        val result = cut(listOf(entry("一", 100)), maxSegments = 0)
        assertEquals(InvalidShardLimit::class, result::class)
        assertEquals(true, (result as InvalidShardLimit).reason.contains("分片上限非法"))
    }

    @Test
    fun `回包出现未知序号落未知段态`() {
        // 红点：期望外的序号被忽略或误判成不符，状态类型与 unexpected 断言会红。
        val planned = cut(listOf(entry("一", 100), entry("二", 100)), limit = 150L) as Segmented
        val received = listOf(
            ReceivedSegment(1, planned.segments[0].checksum),
            ReceivedSegment(2, planned.segments[1].checksum),
            ReceivedSegment(9, "deadbeef"),
        )
        val verdict = BackupSegmenter.verify(planned.segments, received)
        val unknown = verdict as UnexpectedSegment
        assertEquals(listOf(9), unknown.unexpected)
    }

    @Test
    fun `零字节条目可正常入段`() {
        // 红点：零字节条目被误判非法或丢弃，段数与 estimatedBytes 断言会红。
        val result = cut(listOf(entry("空条", 0L)), limit = 200L)
        val planned = result as Segmented
        assertEquals(1, planned.segments.size)
        assertEquals(0L, planned.segments.single().estimatedBytes)
    }

    @Test
    fun `不同条目内容产出不同校验值`() {
        // 红点：校验值退化成常量或与内容无关，两条不同条目校验值相等性断言会红。
        val left = cut(listOf(entry("甲条目", 100)), limit = 200L) as Segmented
        val right = cut(listOf(entry("乙条目", 100)), limit = 200L) as Segmented
        assertEquals(false, left.segments.single().checksum == right.segments.single().checksum)
    }
}
