package io.legado.app.core.data.progsync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ProgSyncLww] 晚覆盖早裁决单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：时间戳晚者胜（双向）；同刻按内容哈希字典序确定性兜底，正反手结果一致；
 * 内容一致记 Identical；单边采纳；按身份分组合并。每条用例标注「改坏哪条规则会让它红」。
 */
class ProgSyncLwwTest {

    private fun progress(
        bookId: String = "book-1",
        chapterId: String = "ch-1",
        offset: Int = 10,
        lastModified: Long = 1000L,
    ) = ReadProgressEntry(
        bookId = bookId,
        chapterId = chapterId,
        chapterIndex = 0,
        charOffset = offset,
        lastModified = lastModified,
    )

    @Test
    fun `远端时间戳晚于本地时远端整条覆盖`() {
        // 红点：按偏移 / 章节猜新旧，或反过来取本地，胜者本断言红。
        val local = progress(offset = 10, lastModified = 1000L)
        val remote = progress(offset = 40, lastModified = 2000L)
        val decision = ProgSyncLww.choose(local, remote)
        assertEquals(ProgSyncLww.Basis.LaterTimestamp, decision.basis)
        assertFalse(decision.winnerIsExisting)
        assertEquals(40, (decision.winner as ReadProgressEntry).charOffset)
    }

    @Test
    fun `本地时间戳晚于远端时本地整条覆盖`() {
        // 红点：晚者胜只认远端方向，本地更晚反被压住，本断言红。
        val local = progress(offset = 70, lastModified = 3000L)
        val remote = progress(offset = 20, lastModified = 1000L)
        val decision = ProgSyncLww.choose(local, remote)
        assertEquals(ProgSyncLww.Basis.LaterTimestamp, decision.basis)
        assertTrue(decision.winnerIsExisting)
        assertEquals(70, (decision.winner as ReadProgressEntry).charOffset)
    }

    @Test
    fun `同刻冲突按内容哈希确定性兜底正反手结果一致`() {
        // 红点：同刻按先传入侧 / 设备位置定胜者，正反手结论相反（乒乓死循环），本断言红。
        val a = progress(offset = 11, lastModified = 2000L)
        val b = progress(offset = 22, lastModified = 2000L)
        val first = ProgSyncLww.choose(a, b)
        val second = ProgSyncLww.choose(b, a)
        assertEquals(ProgSyncLww.Basis.HashTiebreak, first.basis)
        assertEquals(first.winner, second.winner)
        // 胜者必为两者之一，不凭空造第三条。
        assertTrue(first.winner == a || first.winner == b)
    }

    @Test
    fun `两端内容一致记 Identical 不产生新覆盖`() {
        // 红点：一致内容被判成哈希兜底 / 晚覆盖，本断言拿到非 Identical 即红。
        val a = progress(offset = 20, lastModified = 1000L)
        val b = progress(offset = 20, lastModified = 1000L)
        val decision = ProgSyncLww.choose(a, b)
        assertEquals(ProgSyncLww.Basis.Identical, decision.basis)
        assertSame(a, decision.winner)
    }

    @Test
    fun `仅一侧有记录时单边采纳`() {
        // 红点：单边被压成空 / 抛异常，本断言红。
        val local = progress(offset = 12, lastModified = 1000L)
        val withRemoteNull = ProgSyncLww.choose(local, null)
        assertEquals(ProgSyncLww.Basis.SingleSide, withRemoteNull.basis)
        assertSame(local, withRemoteNull.winner)

        val remote = progress(offset = 33, lastModified = 1500L)
        val withLocalNull = ProgSyncLww.choose(null, remote)
        assertEquals(ProgSyncLww.Basis.SingleSide, withLocalNull.basis)
        assertSame(remote, withLocalNull.winner)
    }

    @Test
    fun `合并按条目身份分组各取胜者不同身份互不覆盖`() {
        // 红点：跨身份互相覆盖，或同身份漏裁决，本断言红。
        val local = listOf(
            progress(bookId = "book-a", offset = 1, lastModified = 1000L),
            progress(bookId = "book-b", offset = 5, lastModified = 1000L),
        )
        val remote = listOf(
            progress(bookId = "book-a", offset = 9, lastModified = 2000L),
            progress(bookId = "book-c", offset = 7, lastModified = 1500L),
        )
        val merged = ProgSyncLww.mergeEntries(local, remote)
        val byBook = merged.associate { (it as ReadProgressEntry).bookId to it.charOffset }
        assertEquals(9, byBook["book-a"]) // 远端晚，覆盖
        assertEquals(5, byBook["book-b"]) // 仅本地
        assertEquals(7, byBook["book-c"]) // 仅远端
        assertEquals(3, merged.size)
    }
}
