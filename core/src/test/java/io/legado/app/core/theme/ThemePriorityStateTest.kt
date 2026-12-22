package io.legado.app.core.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FEED-THEME-01 主题优先级状态机与减弱动效持久化测试。
 * 断言：手动 > 定时 > 跟随系统优先级；手动切换 toast 文案；定时失败下次启动补齐；别名只改映射；
 * 减弱动效键落盘口径；加载动效不阻塞阅读。纯 JVM。
 */
class ThemePriorityStateTest {

    @Test
    fun `manual wins over scheduled and system`() {
        val r = ThemePriorityPolicy.resolve(manualDark = false, scheduledDark = true, systemDark = true)
        assertEquals(false, r.effectiveDark)
        assertEquals(ThemeSource.MANUAL, r.source)
    }

    @Test
    fun `scheduled wins over system when manual absent`() {
        val r = ThemePriorityPolicy.resolve(manualDark = null, scheduledDark = true, systemDark = false)
        assertEquals(true, r.effectiveDark)
        assertEquals(ThemeSource.SCHEDULED, r.source)
    }

    @Test
    fun `system fallback when others absent`() {
        val r = ThemePriorityPolicy.resolve(manualDark = null, scheduledDark = null, systemDark = true)
        assertEquals(true, r.effectiveDark)
        assertEquals(ThemeSource.SYSTEM, r.source)
        val unknown = ThemePriorityPolicy.resolve(null, null, null)
        assertFalse(unknown.effectiveDark)
    }

    @Test
    fun `manual switch toast copy present`() {
        assertTrue(ThemePriorityPolicy.MANUAL_SWITCH_TOAST.isNotBlank())
        assertTrue(ThemePriorityPolicy.MATERIAL_VERSION_HINT.isNotBlank())
    }

    @Test
    fun `scheduled failure retries next launch`() {
        assertTrue(ThemePriorityPolicy.shouldRetryScheduledNextLaunch(scheduledFailed = true))
        assertFalse(ThemePriorityPolicy.shouldRetryScheduledNextLaunch(scheduledFailed = false))
    }

    @Test
    fun `alias maps to page key without changing route`() {
        assertEquals("skin_silk_gold", ThemePriorityPolicy.pageKeyFor("silk-gold-dark"))
        // 未登记别名回落原 key。
        assertEquals("custom_key", ThemePriorityPolicy.pageKeyFor("custom_key"))
    }

    @Test
    fun `reduce motion degrades to static and does not block reading`() {
        assertTrue(ReduceMotionPrefKeys.DEGRADE_TO_STATIC_PROGRESS)
        assertFalse(ReduceMotionPrefKeys.LOADING_BLOCKS_READING)
        assertEquals("reduceMotion", ReduceMotionPrefKeys.REDUCE_MOTION)
    }
}
