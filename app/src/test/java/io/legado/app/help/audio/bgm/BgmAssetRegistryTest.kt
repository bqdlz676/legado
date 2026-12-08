package io.legado.app.help.audio.bgm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D26 推演 BGM · 批 1 资产管线单测（纯 JVM，不依赖音频硬件 / Android Context）。
 *
 * 把守口径（docs/路线-D26-推演BGM.md:204 至 docs/路线-D26-推演BGM.md:205）：
 * ① 五键占位逐个可达（注册表条目在位、状态占位、文件名 / 来源表条目号未落档）；
 * ② 缺资产 / 未知键路径静默 no-op，不抛异常，warning 链路逐条记录；
 * ③ 占位条目不计 CC0 成品资产计数；键名与 BgmAssetKeys.ALL 一一对应。
 */
class BgmAssetRegistryTest {

    /** 告警记录桩：逐条留存消息与异常，供断言降级链路被触发（不触达 Android 日志）。 */
    private class RecordingSink : BgmWarningSink {
        val messages = mutableListOf<String>()
        val throwables = mutableListOf<Throwable?>()

        override fun onBgmWarning(message: String, throwable: Throwable?) {
            messages += message
            throwables += throwable
        }
    }

    @Test
    fun `五键条目齐全且与键位常量一一对应`() {
        assertEquals(5, BgmAssetRegistry.ALL.size)
        assertEquals(BgmAssetKeys.ALL, BgmAssetRegistry.ALL.map { it.assetKey })
        assertEquals(5, BgmAssetRegistry.ALL.distinctBy { it.assetKey }.size)
    }

    @Test
    fun `每条占位条目文件名与来源表条目号未落档且不计成品计数`() {
        for (entry in BgmAssetRegistry.ALL) {
            assertNull("占位期文件名必须为 null: ${entry.assetKey}", entry.fileName)
            assertNull("占位期来源表条目号必须为 null: ${entry.assetKey}", entry.sourceTableEntry)
            assertTrue("占位条目必须标记占位: ${entry.assetKey}", entry.isPlaceholder)
            assertFalse("占位条目不计入 CC0 成品计数: ${entry.assetKey}", entry.countedInLicenseLedger)
            assertEquals(BgmAssetStatus.PLACEHOLDER, entry.status)
        }
    }

    @Test
    fun `五键经占位池逐个可达且不抛异常，逐条记占位告警`() {
        val sink = RecordingSink()
        val pool = BgmPlaceholderPool(sink)
        for (key in BgmAssetKeys.ALL) {
            val entry = assertNotNull(BgmAssetRegistry.entryFor(key))
            val phase = entry.usagePhases.first()
            // 不抛异常即占位降级路径成立；异常外抛会让本方法直接红。
            pool.play(key, phase)
        }
        assertEquals("五键各产生一条占位告警", 5, sink.messages.size)
        assertTrue(sink.messages.all { it.contains("占位缺失") })
        assertTrue(sink.throwables.all { it == null })
    }

    @Test
    fun `未知键走静默 no-op 降级并记告警，不抛异常`() {
        val sink = RecordingSink()
        val pool = BgmPlaceholderPool(sink)
        pool.play("bgm.not_a_real_key", BgmPhase.DEPLOY)
        assertEquals(1, sink.messages.size)
        assertTrue(sink.messages[0].contains("未知资产键"))
        assertNull(sink.throwables[0])
    }

    @Test
    fun `注册表按键回查命中，未知键返回 null`() {
        assertEquals(
            BgmAssetKeys.DRUM_BASS,
            BgmAssetRegistry.entryFor(BgmAssetKeys.DRUM_BASS)?.assetKey,
        )
        assertNull(BgmAssetRegistry.entryFor("bgm.not_a_real_key"))
    }
}
