package io.legado.app.help.storage

import io.legado.app.core.port.ClockPort
import io.legado.app.help.SystemClockPort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * [Backup] 时钟注入试点（Q-853）纯 JVM 契约测试。
 *
 * 口径：注入固定时钟，把「时钟毫秒 → 备份压缩包文件名日期段 / 自动备份间隔判定」两条
 * 纯表达式用合成值锁死。不实例化 Android 绑定的 `Backup` object（其依赖 appCtx /
 * appDb / 偏好存储，纯 JVM 环境不可装配）；固定时钟取出的毫秒直接喂给同包 internal
 * 纯函数，验证时间值确实来自端口而非真实系统时钟。样例全为合成数字与 ASCII，不引用
 * 任何语料种子条目。
 */
class BackupClockTest {

    /** 测试缝 Fake：在内存固定一个 epoch 毫秒，重复调用不推进。 */
    private class FixedClock(private val millis: Long) : ClockPort {
        override fun nowMillis(): Long = millis
    }

    private val fixedMillis = 1_700_000_000_000L

    /** 与生产助手同一格式化口径（默认 Locale / 时区），回算期望日期段，消除 CI 时区差异。 */
    private fun expectedDate(millis: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(millis))

    @Test
    fun `zip file name carries fixed clock date segment when device name blank`() {
        val clock = FixedClock(fixedMillis)
        val name = zipFileNameFor(clock.nowMillis(), null)
        assertEquals("backup${expectedDate(fixedMillis)}.zip", name)
    }

    @Test
    fun `zip file name appends synthetic device name when present`() {
        val clock = FixedClock(fixedMillis)
        val name = zipFileNameFor(clock.nowMillis(), "unit-test-device")
        assertEquals("backup${expectedDate(fixedMillis)}-unit-test-device.zip", name)
    }

    @Test
    fun `shouldBackup is true once interval elapsed and false before it`() {
        val oneDay = TimeUnit.DAYS.toMillis(1)
        val now = fixedMillis
        // 距上次备份整 1 天：比较方向为 >=，到期即判定应备份。
        assertTrue(shouldBackupAt(now, now - oneDay, 1))
        // 距上次备份半天：未到间隔，不触发自动备份。
        assertFalse(shouldBackupAt(now, now - oneDay / 2, 1))
        // 距上次备份 2 天：超过 1 天间隔，应备份。
        assertTrue(shouldBackupAt(now, now - 2 * oneDay, 1))
    }

    @Test
    fun `system default clock port returns positive epoch millis`() {
        // 默认实现口径：SystemClockPort.nowMillis() 返回平台 epoch 毫秒（Long），
        // 生产缺省路径与被收敛前的系统时钟逐毫秒等价。
        val now = SystemClockPort.nowMillis()
        assertTrue(now > 0L)
    }
}
