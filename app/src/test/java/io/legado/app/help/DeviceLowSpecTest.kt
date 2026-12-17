package io.legado.app.help

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 低端机统一判定单测（纯 JVM）：内存 <4GB、核数 <4、常规机、读数缺失四档边界，
 * 另验内存缺失回落核数口径与三开关策略派生。
 */
class DeviceLowSpecTest {

    private val gb: Long = 1024L * 1024L * 1024L

    @Test
    fun `内存不足 4GB 判低端`() {
        assertTrue(DeviceLowSpec.evaluate(totalMemBytes = 3 * gb, cores = 8))
    }

    @Test
    fun `核数少于 4 判低端`() {
        assertTrue(DeviceLowSpec.evaluate(totalMemBytes = 8 * gb, cores = 2))
    }

    @Test
    fun `内存核数均达标判常规`() {
        assertFalse(DeviceLowSpec.evaluate(totalMemBytes = 8 * gb, cores = 8))
    }

    @Test
    fun `读数缺失保守返 false 不崩`() {
        assertFalse(DeviceLowSpec.evaluate(totalMemBytes = null, cores = null))
        assertFalse(DeviceLowSpec.evaluate(totalMemBytes = 0L, cores = 0))
        // 内存缺失：核数 2 仍低端，核数 8 常规。
        assertTrue(DeviceLowSpec.evaluate(totalMemBytes = null, cores = 2))
        assertFalse(DeviceLowSpec.evaluate(totalMemBytes = null, cores = 8))
    }

    @Test
    fun `低端策略三开关全开常规全关`() {
        assertEquals(LowSpecPolicy.LOW, DeviceLowSpec.policy(true))
        assertEquals(LowSpecPolicy.FULL, DeviceLowSpec.policy(false))
        assertTrue(DeviceLowSpec.policy(true).shadowsDisabled)
        assertFalse(DeviceLowSpec.policy(false).fogReduced)
    }
}
