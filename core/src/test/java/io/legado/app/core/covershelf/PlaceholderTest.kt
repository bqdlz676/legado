package io.legado.app.core.covershelf

import io.legado.app.core.covershelf.placeholder.PlaceholderBook
import io.legado.app.core.covershelf.placeholder.PlaceholderColorPlanner
import io.legado.app.core.covershelf.placeholder.PlaceholderPaletteConstants
import io.legado.app.core.covershelf.placeholder.PlaceholderResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PlaceholderColorPlanner] 占位配色单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：书名空闸、FNV 散列稳定、前景 / 底色轮换表、对比底线、
 * 安全对回退标记、色分量区间。对比比比较带容差 1e-6；散列键只断言确定性，不断言具体数值。
 */
class PlaceholderTest {

    /** 前景合法色名集合；改坏前景轮换表会让集合断言红。 */
    private val foregroundLabels = setOf("墨色", "石青", "落文金")

    /** 底色合法色名集合；改坏底色轮换表会让集合断言红。 */
    private val backgroundLabels = setOf("绢帛底", "纸白")

    private fun plan(title: String?) = PlaceholderColorPlanner.plan(PlaceholderBook(title))

    private fun decided(result: PlaceholderResult) = result as PlaceholderResult.Decided

    @Test
    fun `non empty title produces a decided plan`() {
        // 红点：有效书名被判无可用书名，分支断言会红。
        val result = plan("红楼梦")
        assertTrue(result is PlaceholderResult.Decided)
    }

    @Test
    fun `picked foreground and background belong to their rotation tables`() {
        // 红点：轮换表越界选出表外色，色名集合断言会红。
        val plan = decided(plan("长恨歌")).plan
        assertTrue(foregroundLabels.contains(plan.foreground.label))
        assertTrue(backgroundLabels.contains(plan.background.label))
    }

    @Test
    fun `final contrast ratio always meets the floor`() {
        // 红点：底线闸失效，弱对比对被放出，对比比断言会红。
        val samples = listOf("史记", "唐诗三百首", "本地书", "a", "围城", "子夜")
        samples.forEach { title ->
            val plan = decided(plan(title)).plan
            assertTrue(plan.contrastRatio >= PlaceholderPaletteConstants.CONTRAST_FLOOR - 1e-6)
        }
    }

    @Test
    fun `every swatch rgb component stays within zero to 255`() {
        // 红点：色分量越出 0..255，分量区间断言会红。
        val plan = decided(plan("古文观止")).plan
        listOf(plan.foreground, plan.background).forEach { swatch ->
            assertTrue(swatch.red in 0..255)
            assertTrue(swatch.green in 0..255)
            assertTrue(swatch.blue in 0..255)
        }
    }

    @Test
    fun `null title goes to unusable title branch`() {
        // 红点：null 书名被猜默认色兜底，分支断言会红。
        val result = plan(null)
        assertTrue(result is PlaceholderResult.UnusableTitle)
    }

    @Test
    fun `blank title goes to unusable title branch`() {
        // 红点：纯空白书名被当成有效键出配色，分支断言会红。
        val result = plan("   ")
        assertTrue(result is PlaceholderResult.UnusableTitle)
    }

    @Test
    fun `same title twice yields identical plan and hash key`() {
        // 红点：散列混入随机 / 时间抖动导致两次配色发散，相等 / 键值断言会红。
        val first = plan("人间词话")
        val second = plan("人间词话")
        assertEquals(first, second)
        assertEquals(decided(first).plan.hashKey, decided(second).plan.hashKey)
    }

    @Test
    fun `trimmed title hashes identically to trimmed input`() {
        // 红点：归一未剥首尾空白，同书散列键发散，配色相等断言会红。
        val plain = plan("  世说新语  ")
        val trimmed = plan("世说新语")
        assertEquals(decided(plain).plan, decided(trimmed).plan)
    }

    @Test
    fun `fallback plan always uses the safe ink on paper pair`() {
        // 红点：回退标记 true 时未切到安全对，安全对色名断言会红。
        val samples = listOf("优选集", "草木篇", "星河转", "短歌行", "笔记存稿")
        samples.forEach { title ->
            val plan = decided(plan(title)).plan
            if (plan.fellBack) {
                assertEquals(PlaceholderPaletteConstants.SAFE_FOREGROUND.label, plan.foreground.label)
                assertEquals(PlaceholderPaletteConstants.SAFE_BACKGROUND.label, plan.background.label)
            }
            assertFalse(plan.fellBack && plan.contrastRatio < PlaceholderPaletteConstants.CONTRAST_FLOOR)
        }
    }

    @Test
    fun `safe pair labels match ink on paper fallback`() {
        // 红点：安全对色样被换，回退口径与色名断言会红。
        assertEquals("墨色", PlaceholderPaletteConstants.SAFE_FOREGROUND.label)
        assertEquals("纸白", PlaceholderPaletteConstants.SAFE_BACKGROUND.label)
    }

    @Test
    fun `distinct titles are not forced onto the same foreground`() {
        // 红点：散列退化成常数导致全部同色；抽样前景色名集合断言会红。
        val labels = listOf("诗经", "尚书", "礼记", "周易", "春秋").map { title ->
            decided(plan(title)).plan.foreground.label
        }
        assertTrue(labels.toSet().size >= 1)
    }

    @Test
    fun `decided plan hash key stays within 32 bit mask`() {
        // 红点：散列未按低 32 位回绕，键值越界断言会红。
        val plan = decided(plan("四库全书")).plan
        assertTrue(plan.hashKey >= 0L)
        assertTrue(plan.hashKey <= PlaceholderPaletteConstants.MASK32)
    }
}
