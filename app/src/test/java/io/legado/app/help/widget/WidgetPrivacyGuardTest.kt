package io.legado.app.help.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WIDGET-HOME-01 组件隐私过滤 / 退出占位 / 刷新幂等测试。
 * 断言：未同意隐私/未登录只出占位；后台收敛书名；退出登录不显示旧用户数据；同会话两次刷新幂等。
 * 纯 JVM，不依赖 Android Context / RemoteViews。
 */
class WidgetPrivacyGuardTest {

    private data class TestProvider(
        private val poem: WidgetPoem?,
        private val progress: WidgetProgress,
    ) : WidgetDataProvider {
        override fun poem(): WidgetPoem? = poem
        override fun progress(): WidgetProgress = progress
    }

    private val provider = TestProvider(
        poem = WidgetPoem("关关雎鸠", "诗经"),
        progress = WidgetProgress("红楼梦", "第一回", 0.1f, listOf("之", "乎")),
    )

    @Test
    fun `privacy not agreed shows placeholder only`() {
        val session = WidgetSessionState(
            agreedPrivacy = false, loggedIn = true, inBackground = false, themeKey = "skin",
        )
        val decision = WidgetPrivacyGuard.decide(session, provider)
        assertTrue(decision.showPlaceholder)
        assertNull(decision.poem)
        assertNull(decision.progress.bookName)
    }

    @Test
    fun `logged out shows placeholder without old personal data`() {
        val session = WidgetSessionState(
            agreedPrivacy = true, loggedIn = false, inBackground = false, themeKey = "skin",
        )
        val decision = WidgetPrivacyGuard.decide(session, provider)
        assertTrue(decision.showPlaceholder)
        assertEquals(WidgetPrivacyGuard.REASON_LOGGED_OUT, decision.placeholderReason)
    }

    @Test
    fun `background mode hides book name but keeps poem`() {
        val session = WidgetSessionState(
            agreedPrivacy = true, loggedIn = true, inBackground = true, themeKey = "skin",
        )
        val decision = WidgetPrivacyGuard.decide(session, provider)
        assertFalse(decision.showPlaceholder)
        assertNull(decision.progress.bookName)
        assertEquals("关关雎鸠", decision.poem?.text)
    }

    @Test
    fun `refresh is idempotent for same session`() {
        val session = WidgetSessionState(
            agreedPrivacy = true, loggedIn = true, inBackground = false, themeKey = "skin",
        )
        val first = WidgetPrivacyGuard.decide(session, provider)
        val second = WidgetPrivacyGuard.decide(session, provider)
        val sig1 = WidgetPrivacyGuard.signature(first, session)
        val sig2 = WidgetPrivacyGuard.signature(second, session)
        assertTrue(WidgetPrivacyGuard.isIdempotent(sig1, sig2))
        assertEquals(sig1, sig2)
    }

    @Test
    fun `no data falls back to placeholder`() {
        val empty = TestProvider(null, WidgetProgress(null, null, null, emptyList()))
        val session = WidgetSessionState(true, true, false, "skin")
        val decision = WidgetPrivacyGuard.decide(session, empty)
        assertTrue(decision.showPlaceholder)
        assertEquals(WidgetPrivacyGuard.REASON_NO_DATA, decision.placeholderReason)
    }
}
