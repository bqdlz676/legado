package io.legado.app.core.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ProgressMergePolicy] 阅读进度云同步合并单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：晚覆盖先写、同刻按 deviceId 字典序裁决、单边采纳、bookId
 * 不匹配拒绝、时间戳非法、时钟回拨、偏移越界截断、完全一致无变化、三方合并、确定性；
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class ProgressMergePolicyTest {

    /** 造一条进度记录：默认同书同章，只在具体用例里覆盖需要区分的字段。 */
    private fun rec(
        bookId: String = "book-1",
        chapterId: String = "001",
        charOffset: Int = 10,
        deviceId: String = "dev-a",
        updatedAt: Long = 1000L,
        percent: Float? = null,
    ) = ProgressRecord(bookId, chapterId, charOffset, deviceId, updatedAt, percent)

    /** 取 Merged 分支；非该态直接红，避免空断言。 */
    private fun merged(result: ProgressMergeResult): ProgressMergeResult.Merged {
        assertEquals(true, result is ProgressMergeResult.Merged)
        return result as ProgressMergeResult.Merged
    }

    /** 取 SingleSide 分支；非该态直接红。 */
    private fun single(result: ProgressMergeResult): ProgressMergeResult.SingleSide {
        assertEquals(true, result is ProgressMergeResult.SingleSide)
        return result as ProgressMergeResult.SingleSide
    }

    /** 取 BookIdMismatch 分支；非该态直接红。 */
    private fun mismatch(result: ProgressMergeResult): ProgressMergeResult.BookIdMismatch {
        assertEquals(true, result is ProgressMergeResult.BookIdMismatch)
        return result as ProgressMergeResult.BookIdMismatch
    }

    /** 取 SuspiciousTimeline 分支；非该态直接红。 */
    private fun suspicious(result: ProgressMergeResult): ProgressMergeResult.SuspiciousTimeline {
        assertEquals(true, result is ProgressMergeResult.SuspiciousTimeline)
        return result as ProgressMergeResult.SuspiciousTimeline
    }

    /** 取 NoChange 分支；非该态直接红。 */
    private fun noChange(result: ProgressMergeResult): ProgressMergeResult.NoChange {
        assertEquals(true, result is ProgressMergeResult.NoChange)
        return result as ProgressMergeResult.NoChange
    }

    /** 取 NoData 分支；非该态直接红。 */
    private fun noData(result: ProgressMergeResult): ProgressMergeResult.NoData {
        assertEquals(true, result is ProgressMergeResult.NoData)
        return result as ProgressMergeResult.NoData
    }

    @Test
    fun `远端时间戳晚于本地时远端覆盖本地`() {
        // 红点：裁决反过来取了本地，或按 offset / chapter 比较，胜者侧别与字段本断言红。
        val local = rec(deviceId = "dev-a", updatedAt = 1000L, charOffset = 10)
        val remote = rec(deviceId = "dev-b", updatedAt = 2000L, charOffset = 40)
        val result = merged(ProgressMergePolicy.merge(local, remote))
        assertEquals(MergeSide.Remote, result.winnerSide)
        assertEquals(ConflictKind.LaterWins, result.conflict)
        assertEquals("dev-b", result.winner.deviceId)
        assertEquals(40, result.winner.charOffset)
        assertEquals("dev-a", result.loser.deviceId)
        assertFalse(result.notes.contains(MergeNote.SameMomentConflict))
    }

    @Test
    fun `本地时间戳晚于远端时本地覆盖远端`() {
        // 红点：晚者胜规则只认远端方向，本地更晚却被远端压住，本断言红。
        val local = rec(deviceId = "dev-a", updatedAt = 3000L, charOffset = 70)
        val remote = rec(deviceId = "dev-b", updatedAt = 1000L, charOffset = 20)
        val result = merged(ProgressMergePolicy.merge(local, remote))
        assertEquals(MergeSide.Local, result.winnerSide)
        assertEquals(ConflictKind.LaterWins, result.conflict)
        assertEquals("dev-a", result.winner.deviceId)
        assertEquals(70, result.winner.charOffset)
    }

    @Test
    fun `同时间戳按 deviceId 字典序大者胜并记同刻冲突`() {
        // 红点：同刻分支改取先传入一侧 / 取字典序小者，胜者 deviceId 与同刻留痕本断言红。
        val local = rec(deviceId = "dev-a", updatedAt = 2000L)
        val remote = rec(deviceId = "dev-b", updatedAt = 2000L)
        val result = merged(ProgressMergePolicy.merge(local, remote))
        assertEquals(ConflictKind.SameMomentTiebreak, result.conflict)
        assertEquals("dev-b", result.winner.deviceId)
        assertTrue(result.notes.contains(MergeNote.SameMomentConflict))
        assertTrue(result.reason.contains("同刻冲突"))
    }

    @Test
    fun `同时间戳同 deviceId 再按 chapterId 字典序定序`() {
        // 红点：同刻同 deviceId 分支漏掉 chapterId 兜底，按输入顺序留先传侧，本断言红。
        val local = rec(deviceId = "dev-x", chapterId = "001", updatedAt = 2000L)
        val remote = rec(deviceId = "dev-x", chapterId = "002", updatedAt = 2000L)
        val result = merged(ProgressMergePolicy.merge(local, remote))
        assertEquals(ConflictKind.SameMomentTiebreak, result.conflict)
        assertEquals("002", result.winner.chapterId)
    }

    @Test
    fun `仅本地有记录时单边采纳本地并标单边`() {
        // 红点：单边被压成 Merged / NoData，或单边留痕缺失，本断言红。
        val local = rec(deviceId = "dev-a", updatedAt = 1000L, charOffset = 12)
        val result = single(ProgressMergePolicy.merge(local, null))
        assertEquals(MergeSide.Local, result.side)
        assertEquals("dev-a", result.record.deviceId)
        assertEquals(12, result.record.charOffset)
        assertTrue(result.notes.contains(MergeNote.SingleSideLocal))
    }

    @Test
    fun `仅远端有记录时单边采纳远端并标单边`() {
        // 红点：单边侧别记成 Local，或远端记录字段被改写，本断言红。
        val remote = rec(deviceId = "dev-b", updatedAt = 1500L, charOffset = 33)
        val result = single(ProgressMergePolicy.merge(null, remote))
        assertEquals(MergeSide.Remote, result.side)
        assertEquals("dev-b", result.record.deviceId)
        assertEquals(33, result.record.charOffset)
        assertTrue(result.notes.contains(MergeNote.SingleSideRemote))
    }

    @Test
    fun `bookId 不一致拒绝合并并带两侧 bookId`() {
        // 红点：跨书被静默按晚者合并，或返回结论不带两侧 bookId，本断言红。
        val local = rec(bookId = "book-a", updatedAt = 1000L)
        val remote = rec(bookId = "book-b", updatedAt = 2000L)
        val result = mismatch(ProgressMergePolicy.merge(local, remote))
        assertEquals("book-a", result.localBookId)
        assertEquals("book-b", result.remoteBookId)
        assertTrue(result.reason.contains("book-a"))
        assertTrue(result.reason.contains("book-b"))
    }

    @Test
    fun `时间戳为零进入可疑时序并保留两条原始记录`() {
        // 红点：0 时间戳被静默按 0 参与裁决，或原始记录被丢弃，本断言拿到 Merged 即红。
        val local = rec(updatedAt = 0L)
        val remote = rec(deviceId = "dev-b", updatedAt = 2000L)
        val result = suspicious(ProgressMergePolicy.merge(local, remote))
        assertEquals(local, result.local)
        assertEquals(remote, result.remote)
        assertTrue(result.reasons.any { it.contains("updatedAt=0") })
    }

    @Test
    fun `时间戳为负进入可疑时序`() {
        // 红点：负时间戳被当成合法时间戳参与晚覆盖早，本断言红。
        val local = rec(updatedAt = 1000L)
        val remote = rec(deviceId = "dev-b", updatedAt = -5L)
        val result = suspicious(ProgressMergePolicy.merge(local, remote))
        assertTrue(result.reasons.any { it.contains("updatedAt=-5") })
        assertEquals(remote, result.remote)
    }

    @Test
    fun `远端更早但章节更靠后判定时钟回拨不自动裁决`() {
        // 红点：回拨被当成正常晚覆盖早，按时间戳取本地胜者，本断言拿到 Merged 即红。
        val local = rec(chapterId = "002", updatedAt = 2000L)
        val remote = rec(deviceId = "dev-b", chapterId = "003", updatedAt = 1000L)
        val result = suspicious(ProgressMergePolicy.merge(local, remote))
        assertTrue(result.reasons.any { it.contains("时钟回拨") })
        assertEquals(local, result.local)
        assertEquals(remote, result.remote)
    }

    @Test
    fun `偏移超出章长截断到章末并标越界截断`() {
        // 红点：越界偏移被原样保留，或截断后不留越界标记，本断言红。
        val local = rec(charOffset = 10, updatedAt = 1000L)
        val remote = rec(deviceId = "dev-b", charOffset = 80, updatedAt = 2000L)
        val lengths = mapOf("001" to 50)
        val result = merged(ProgressMergePolicy.merge(local, remote, lengths))
        assertEquals(50, result.winner.charOffset)
        assertTrue(result.notes.contains(MergeNote.OutOfBoundTruncated))
    }

    @Test
    fun `双方完全一致返回无变化而非合并成功`() {
        // 红点：一致记录被判成 Merged 产生新裁决，或无变化分支不带规范化记录，本断言红。
        val local = rec(charOffset = 20, updatedAt = 1000L, percent = 0.5f)
        val remote = rec(charOffset = 20, updatedAt = 1000L, percent = 0.5f)
        val result = noChange(ProgressMergePolicy.merge(local, remote))
        assertEquals("book-1", result.record.bookId)
        assertEquals(20, result.record.charOffset)
        assertEquals(0.5f, result.record.percent)
        assertTrue(result.reason.contains("无变化"))
    }

    @Test
    fun `多设备三方合并取全局最晚者`() {
        // 红点：三方只两两比较导致胜者不是全局最晚，或多设备侧别记成 Local/Remote，本断言红。
        val a = rec(deviceId = "dev-a", updatedAt = 1000L)
        val b = rec(deviceId = "dev-b", updatedAt = 2000L)
        val c = rec(deviceId = "dev-c", updatedAt = 1500L)
        val result = merged(ProgressMergePolicy.mergeAll(listOf(a, b, c)))
        assertEquals(MergeSide.Device, result.winnerSide)
        assertEquals("dev-b", result.winner.deviceId)
        assertEquals(ConflictKind.LaterWins, result.conflict)
    }

    @Test
    fun `同输入两次调用结果完全一致确定性`() {
        // 红点：裁决依赖哈希遍历序 / 输入顺序，两次调用胜者、负者、留痕不一致，本断言红。
        val local = rec(deviceId = "dev-a", updatedAt = 2000L, charOffset = 10)
        val remote = rec(deviceId = "dev-b", updatedAt = 2000L, charOffset = 40)
        val first = merged(ProgressMergePolicy.merge(local, remote))
        val second = merged(ProgressMergePolicy.merge(local, remote))
        assertEquals(first.winner, second.winner)
        assertEquals(first.loser, second.loser)
        assertEquals(first.winnerSide, second.winnerSide)
        assertEquals(first.conflict, second.conflict)
        assertEquals(first.notes, second.notes)
    }

    @Test
    fun `三方同刻冲突按 deviceId 字典序裁决并留痕`() {
        // 红点：三方同刻未记同刻冲突，或字典序取反，胜者 deviceId 本断言红。
        val a = rec(deviceId = "dev-a", updatedAt = 2000L)
        val b = rec(deviceId = "dev-c", updatedAt = 2000L)
        val c = rec(deviceId = "dev-b", updatedAt = 2000L)
        val result = merged(ProgressMergePolicy.mergeAll(listOf(a, b, c)))
        assertEquals(ConflictKind.SameMomentTiebreak, result.conflict)
        assertEquals("dev-c", result.winner.deviceId)
        assertTrue(result.notes.contains(MergeNote.SameMomentConflict))
    }

    @Test
    fun `单边记录偏移越界同样截断留痕`() {
        // 红点：单边分支跳过越界校验，80 偏移被原样采纳，本断言红。
        val remote = rec(deviceId = "dev-b", charOffset = 80, updatedAt = 2000L)
        val lengths = mapOf("001" to 50)
        val result = single(ProgressMergePolicy.merge(null, remote, lengths))
        assertEquals(50, result.record.charOffset)
        assertTrue(result.notes.contains(MergeNote.OutOfBoundTruncated))
    }

    @Test
    fun `章长未收录记长度未知且不猜长度截断`() {
        // 红点：未收录章长被静默按 0 / 任意长度截断，或不留长度未知标记，本断言红。
        val local = rec(charOffset = 10, updatedAt = 1000L)
        val remote = rec(deviceId = "dev-b", charOffset = 80, updatedAt = 2000L)
        val result = merged(ProgressMergePolicy.merge(local, remote, emptyMap()))
        assertEquals(80, result.winner.charOffset)
        assertTrue(result.notes.contains(MergeNote.LengthUnknown))
        assertFalse(result.notes.contains(MergeNote.OutOfBoundTruncated))
    }

    @Test
    fun `负偏移钳到零并留痕`() {
        // 红点：负偏移被原样带入库，或钳制后不留标记，本断言红。
        val local = rec(charOffset = 10, updatedAt = 1000L)
        val remote = rec(deviceId = "dev-b", charOffset = -5, updatedAt = 2000L)
        val lengths = mapOf("001" to 50)
        val result = merged(ProgressMergePolicy.merge(local, remote, lengths))
        assertEquals(0, result.winner.charOffset)
        assertTrue(result.notes.contains(MergeNote.NegativeOffsetClamped))
    }

    @Test
    fun `多设备 bookId 不一致拒绝合并`() {
        // 红点：三方跨书被静默取全局最晚，本断言拿到 Merged 即红。
        val a = rec(bookId = "book-a", deviceId = "dev-a", updatedAt = 1000L)
        val b = rec(bookId = "book-a", deviceId = "dev-b", updatedAt = 2000L)
        val c = rec(bookId = "book-c", deviceId = "dev-c", updatedAt = 1500L)
        val result = mismatch(ProgressMergePolicy.mergeAll(listOf(a, b, c)))
        assertEquals("book-a", result.localBookId)
        assertEquals("book-c", result.remoteBookId)
    }

    @Test
    fun `两侧记录均为空返回空数据态`() {
        // 红点：双 null 被压成单边空记录 / 合并空表，上层收不到空数据信号，本断言红。
        val result = noData(ProgressMergePolicy.merge(null, null))
        assertTrue(result.reason.contains("均为空"))
    }

    @Test
    fun `多设备全量一致返回无变化`() {
        // 红点：三方一致被判成 Merged，本断言拿到 Merged 即红。
        val a = rec(charOffset = 20, updatedAt = 1000L)
        val b = rec(charOffset = 20, updatedAt = 1000L)
        val c = rec(charOffset = 20, updatedAt = 1000L)
        val result = noChange(ProgressMergePolicy.mergeAll(listOf(a, b, c)))
        assertEquals(20, result.record.charOffset)
        assertTrue(result.reason.contains("完全一致"))
    }

    @Test
    fun `可选 percent 随胜者原样携带不被重算`() {
        // 红点：合并时 percent 被清空 / 改成默认值，上层进度条读到空值，本断言红。
        val local = rec(updatedAt = 1000L, percent = 0.2f)
        val remote = rec(deviceId = "dev-b", updatedAt = 2000L, percent = 0.75f)
        val result = merged(ProgressMergePolicy.merge(local, remote))
        assertEquals(0.75f, result.winner.percent)
        assertEquals(0.2f, result.loser.percent)
    }

    @Test
    fun `空记录列表返回空数据态`() {
        // 红点：空列表被压成单边空记录，本断言拿到 SingleSide / Merged 即红。
        val result = noData(ProgressMergePolicy.mergeAll(emptyList()))
        assertTrue(result.reason.contains("列表为空"))
    }
}
