package io.legado.app.core.host.authorpage

import io.legado.app.core.host.authorpage.AuthorEvent
import io.legado.app.core.host.authorpage.AuthorInfo
import io.legado.app.core.host.authorpage.AuthorMark
import io.legado.app.core.host.authorpage.AuthorPageStats
import io.legado.app.core.host.authorpage.AuthorStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 作者主页状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class AuthorPageHostTest {

    private fun host() = AuthorPageHost()

    private fun author(
        name: String,
        bio: String?,
        bookCount: Int,
        followState: String,
    ) = AuthorInfo(name = name, bio = bio, bookCount = bookCount, followState = followState)

    @Test
    fun `fresh host starts in empty stage`() {
        val h = host()
        assertEquals(AuthorStage.Empty, h.stage)
        assertNull(h.state.info)
        assertTrue(h.state.books.isEmpty())
        assertFalse(h.state.loading)
    }

    @Test
    fun `data ready with consistent author lands ready`() {
        val h = host()
        h.dispatch(
            AuthorEvent.DataReady(
                info = author("司马迁", "西汉史学家", 3, "NONE"),
                books = listOf("史记", "报任安书", "悲士不遇赋"),
            ),
        )
        assertEquals(AuthorStage.Ready, h.stage)
        assertEquals(3, h.state.info?.bookCount)
        assertEquals(3, h.state.books.size)
        assertEquals(1, h.stats.eventTotal)
    }

    @Test
    fun `invalid follow state falls back to none and counts invalid`() {
        val h = host()
        h.dispatch(
            AuthorEvent.DataReady(
                info = author("曹植", "建安才子", 2, "STRANGER"),
                books = listOf("洛神赋", "白马篇"),
            ),
        )
        assertEquals(AuthorStage.Degraded, h.stage)
        assertEquals("NONE", h.state.info?.followState)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(AuthorMark.INVALID, h.lastMark)
    }

    @Test
    fun `toggle follow switches none to following and counts toggled`() {
        val h = host()
        h.dispatch(
            AuthorEvent.DataReady(
                info = author("陶渊明", "田园诗人", 2, "NONE"),
                books = listOf("桃花源记", "归去来兮辞"),
            ),
        )
        h.dispatch(AuthorEvent.ToggleFollow)
        assertEquals("FOLLOWING", h.state.info?.followState)
        assertEquals(1, h.stats.toggledCount)
        assertEquals(AuthorMark.TOGGLED, h.lastMark)
    }

    @Test
    fun `toggle follow switches following back to none`() {
        val h = host()
        h.dispatch(
            AuthorEvent.DataReady(
                info = author("谢灵运", "山水诗祖", 1, "FOLLOWING"),
                books = listOf("登池上楼"),
            ),
        )
        h.dispatch(AuthorEvent.ToggleFollow)
        assertEquals("NONE", h.state.info?.followState)
        assertEquals(1, h.stats.toggledCount)
    }

    @Test
    fun `book count reconciled to actual books size`() {
        val h = host()
        h.dispatch(
            AuthorEvent.DataReady(
                info = author("杜甫", "诗圣", 99, "NONE"),
                books = listOf("登高", "春望", "茅屋为秋风所破歌"),
            ),
        )
        assertEquals(3, h.state.info?.bookCount)
        assertEquals(1, h.stats.reconciledCount)
        assertEquals(AuthorMark.RECONCILED, h.lastMark)
    }

    @Test
    fun `null bio falls back to placeholder and counts fallback`() {
        val h = host()
        h.dispatch(
            AuthorEvent.DataReady(
                info = author("佚名", null, 1, "NONE"),
                books = listOf("古谣谚"),
            ),
        )
        assertEquals("暂无简介", h.state.info?.bio)
        assertEquals(1, h.stats.fallbackCount)
    }

    @Test
    fun `toggle follow without author rejected`() {
        val h = host()
        h.dispatch(AuthorEvent.ToggleFollow)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(AuthorMark.REJECTED, h.lastMark)
        assertEquals("NO_AUTHOR", h.lastHint)
    }

    @Test
    fun `retry before data missing rejected`() {
        val h = host()
        h.dispatch(AuthorEvent.Retry)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals("RETRY_NOT_ELIGIBLE", h.lastHint)
        assertFalse(h.state.loading)
    }

    @Test
    fun `retry accepted after data missing then second retry rejected`() {
        val h = host()
        h.dispatch(
            AuthorEvent.DataReady(
                info = author("韩愈", "古文运动", 2, "NONE"),
                books = listOf("师说", "进学解"),
            ),
        )
        h.dispatch(AuthorEvent.DataMissing("network down"))
        h.dispatch(AuthorEvent.Retry)
        assertTrue(h.state.loading)
        assertEquals("RETRY", h.lastHint)
        h.dispatch(AuthorEvent.Retry)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals("RETRY_NOT_ELIGIBLE", h.lastHint)
    }

    @Test
    fun `data missing with author fails and keeps books`() {
        val h = host()
        h.dispatch(
            AuthorEvent.DataReady(
                info = author("柳宗元", "唐宋八家", 1, "NONE"),
                books = listOf("永州八记"),
            ),
        )
        h.dispatch(AuthorEvent.DataMissing("offline"))
        assertEquals(AuthorStage.Failed, h.stage)
        assertEquals(1, h.state.books.size)
        assertEquals("offline", h.reason)
    }

    @Test
    fun `data missing without author lands empty`() {
        val h = host()
        h.dispatch(AuthorEvent.DataMissing("offline"))
        assertEquals(AuthorStage.Empty, h.stage)
        assertNull(h.state.info)
    }

    @Test
    fun `reset clears author books and loading`() {
        val h = host()
        h.dispatch(
            AuthorEvent.DataReady(
                info = author("欧阳修", "醉翁", 2, "FOLLOWING"),
                books = listOf("醉翁亭记", "秋声赋"),
            ),
        )
        h.dispatch(AuthorEvent.DataMissing("down"))
        h.dispatch(AuthorEvent.Retry)
        h.dispatch(AuthorEvent.Reset)
        assertNull(h.state.info)
        assertTrue(h.state.books.isEmpty())
        assertFalse(h.state.loading)
        assertEquals(AuthorStage.Empty, h.stage)
    }

    @Test
    fun `invalid and reconciled both present degrades with invalid mark`() {
        val h = host()
        h.dispatch(
            AuthorEvent.DataReady(
                info = author("李商隐", "无题诗人", 50, "STRANGER"),
                books = listOf("锦瑟", "夜雨寄北"),
            ),
        )
        assertEquals(AuthorStage.Degraded, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(1, h.stats.reconciledCount)
        assertEquals(AuthorMark.INVALID, h.lastMark)
    }

    @Test
    fun `toggle follow without author carries reason`() {
        val h = host()
        h.dispatch(AuthorEvent.ToggleFollow)
        assertEquals("toggle follow without author", h.reason)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `retry without eligibility carries reason`() {
        val h = host()
        h.dispatch(AuthorEvent.Retry)
        assertEquals("retry without prior data missing", h.reason)
        assertEquals("RETRY_NOT_ELIGIBLE", h.lastHint)
    }

    @Test
    fun `stats snapshot carries stable keys and empty is zero`() {
        val h = host()
        h.dispatch(
            AuthorEvent.DataReady(
                info = author("陆游", "爱国诗人", 1, "NONE"),
                books = listOf("示儿"),
            ),
        )
        val snap: Map<String, Int> = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["reconciledCount"])
        assertEquals(0, snap["toggledCount"])
        assertEquals(0, snap["fallbackCount"])
        assertEquals(0, AuthorPageStats.Empty.eventTotal)
        assertNull(h.reason)
    }
}
