package io.legado.app.ui.book.read.host

import io.legado.app.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-259 [ThemeHost2Store] 纯 JVM 单测：四主题映射、色值透传、未知主题兜底、
 * 重绘副作用登记。色值资源映射表直接对 R.color.ink_* 常量断言，不引入裸色号。
 */
class ThemeHost2Test {

    /** 假解析器：把资源 id 映射为确定的 ARGB Long，便于断言透传。 */
    private val fakeResolver = ThemeColorResolver { resId ->
        (resId.toLong() * 31L + 11L) and 0xFFFFFFFFL
    }

    @Test
    fun `初始为无数据态 id 与展示名均为空`() {
        val store = ThemeHost2Store(resolver = fakeResolver)

        assertTrue(store.state.isNoData)
        assertEquals("", store.state.id)
        assertEquals("", store.state.name)
    }

    @Test
    fun `initTheme 落地默认纸白主题`() {
        val store = ThemeHost2Store(resolver = fakeResolver)

        store.initTheme()

        assertEquals("paper-white", store.state.id)
        assertEquals("纸白", store.state.name)
        assertFalse(store.state.isFailure)
    }

    @Test
    fun `四主题枚举 id 与中文名一一对应`() {
        assertEquals("paper-white", ThemeHost2Kind.PAPER_WHITE.id)
        assertEquals("纸白", ThemeHost2Kind.PAPER_WHITE.displayName)
        assertEquals("ink-jade", ThemeHost2Kind.INK_JADE.id)
        assertEquals("墨玉", ThemeHost2Kind.INK_JADE.displayName)
        assertEquals("warm-gold", ThemeHost2Kind.WARM_GOLD.id)
        assertEquals("暖金", ThemeHost2Kind.WARM_GOLD.displayName)
        assertEquals("night-cyan", ThemeHost2Kind.NIGHT_CYAN.id)
        assertEquals("夜青", ThemeHost2Kind.NIGHT_CYAN.displayName)
    }

    @Test
    fun `切换主题后状态持有解析器透传的三色值`() {
        val store = ThemeHost2Store(resolver = fakeResolver)
        store.initTheme()

        store.switchTheme("ink-jade")

        assertEquals(fakeResolver.resolve(ThemeHost2Kind.INK_JADE.bgRes), store.state.bgArgb)
        assertEquals(fakeResolver.resolve(ThemeHost2Kind.INK_JADE.fgRes), store.state.fgArgb)
        assertEquals(fakeResolver.resolve(ThemeHost2Kind.INK_JADE.accentRes), store.state.accentArgb)
    }

    @Test
    fun `四主题背景资源互不相同`() {
        val bgs = ThemeHost2Kind.entries.map { it.bgRes }
        assertEquals(4, bgs.distinct().size)
    }

    @Test
    fun `四主题前景资源互不相同`() {
        val fgs = ThemeHost2Kind.entries.map { it.fgRes }
        assertEquals(4, fgs.distinct().size)
    }

    @Test
    fun `未知主题id落失败态 原因具体 旧主题保留`() {
        val store = ThemeHost2Store(resolver = fakeResolver)
        store.initTheme()

        store.switchTheme("neon-pink")

        assertTrue(store.state.isFailure)
        assertEquals("未知主题：neon-pink", store.state.error)
        assertEquals("paper-white", store.state.id)
    }

    @Test
    fun `失败后切回已知主题恢复已载态`() {
        val store = ThemeHost2Store(resolver = fakeResolver)
        store.initTheme()
        store.switchTheme("neon-pink")
        assertTrue(store.state.isFailure)

        store.switchTheme("warm-gold")

        assertFalse(store.state.isFailure)
        assertEquals("warm-gold", store.state.id)
        assertEquals("暖金", store.state.name)
    }

    @Test
    fun `切换主题登记重绘副作用 不重建页面`() {
        var repaints = 0
        val store = ThemeHost2Store(resolver = fakeResolver, onRepaint = { repaints++ })
        store.initTheme()

        store.switchTheme("night-cyan")

        assertEquals(2, repaints)
    }

    @Test
    fun `主题id 带首尾空白被归一化`() {
        val store = ThemeHost2Store(resolver = fakeResolver)
        store.initTheme()

        store.switchTheme("  warm-gold  ")

        assertEquals("warm-gold", store.state.id)
    }

    @Test
    fun `解析器抛异常落失败态 不崩溃 保留旧主题`() {
        val broken = ThemeColorResolver { throw IllegalStateException("boom") }
        val store = ThemeHost2Store(resolver = broken)
        store.initTheme()

        store.switchTheme("ink-jade")

        assertTrue(store.state.isFailure)
        assertTrue(store.state.error!!.startsWith("主题色解析失败"))
    }

    @Test
    fun `prepareSwitch 进入加载态 不覆盖上一主题色值`() {
        val store = ThemeHost2Store(resolver = fakeResolver)
        store.initTheme()
        val before = store.state.bgArgb

        store.prepareSwitch(ThemeHost2Kind.NIGHT_CYAN)

        assertTrue(store.resolving)
        assertEquals(before, store.state.bgArgb)
    }

    @Test
    fun `解析成功后退出加载态`() {
        val store = ThemeHost2Store(resolver = fakeResolver)
        store.initTheme()

        store.switchTheme("ink-jade")

        assertFalse(store.resolving)
    }

    @Test
    fun `State 不可变 copy 不改写原对象`() {
        val original = ThemeHost2State("paper-white", 1L, 2L, 3L, "纸白")
        val copied = original.copy(id = "ink-jade", error = "e")

        assertEquals("paper-white", original.id)
        assertEquals(null, original.error)
        assertEquals("ink-jade", copied.id)
    }

    @Test
    fun `纸白背景映射到绢帛底色资源`() {
        assertEquals(R.color.ink_bg_page, ThemeHost2Kind.PAPER_WHITE.bgRes)
        assertNotEquals(R.color.ink_text_primary, ThemeHost2Kind.PAPER_WHITE.bgRes)
    }
}
