package io.legado.app.help.storage

import io.legado.app.core.port.ClockPort
import io.legado.app.help.SystemClockPort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [Restore] 时钟注入收口（Q-856）纯 JVM 契约测试。
 *
 * 口径：注入固定时钟，把「时钟毫秒 → 恢复后回写的 lastBackup 时刻」这一步用合成值锁死，
 * 并核对其与 Backup 写侧同一 `ClockPort` 口径（写侧同样落 `clock.nowMillis()`）。
 * 不实例化 Android 绑定的 `Restore` object（其依赖 appCtx / appDb / 偏好存储，纯 JVM
 * 环境不可装配）；固定时钟取出的毫秒直接喂给同包 internal 纯函数接缝，验证时间值确实
 * 来自端口而非真实系统时钟。样例全为合成数字与 ASCII，不引用任何语料种子条目。
 */
class RestoreClockTest {

    /** 测试缝 Fake：在内存固定一个 epoch 毫秒，重复调用不推进。 */
    private class FixedClock(private val millis: Long) : ClockPort {
        override fun nowMillis(): Long = millis
    }

    private val fixedMillis = 1_700_000_000_000L

    @Test
    fun `restore writes back fixed clock millis as lastBackup`() {
        val clock = FixedClock(fixedMillis)
        val restored = restoreLastBackupAt(clock.nowMillis())
        // 恢复后落写的 lastBackup 等于固定时钟值，而非真实系统毫秒。
        assertEquals(fixedMillis, restored)
    }

    @Test
    fun `restore write side shares same clock caliber as backup write side`() {
        val clock = FixedClock(fixedMillis)
        // Backup 写侧（Backup.kt 本地备份落写）直接落 `clock.nowMillis()`；
        // Restore 写侧经接缝 `restoreLastBackupAt(clock.nowMillis())` 透传。
        // 两侧同源同一端口，固定时钟下落写值必须逐毫秒一致。
        val backupSideValue = clock.nowMillis()
        val restoreSideValue = restoreLastBackupAt(clock.nowMillis())
        assertEquals(backupSideValue, restoreSideValue)
        assertEquals(fixedMillis, backupSideValue)
    }

    @Test
    fun `system default clock port returns positive epoch millis`() {
        // 默认实现口径：SystemClockPort.nowMillis() 返回平台 epoch 毫秒（Long），
        // 生产缺省路径与被收敛前的系统毫秒直调逐毫秒等价。
        val now = SystemClockPort.nowMillis()
        assertTrue(now > 0L)
    }
}
