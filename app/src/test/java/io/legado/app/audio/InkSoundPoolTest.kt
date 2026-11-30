package io.legado.app.audio

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D27 全 App 响应音效 · InkSoundPool 单测（纯 JVM，不依赖音频硬件 / Android Context）。
 *
 * 把守口径（docs/路线-D27-全App音效.md:144 至 :159 批 0/1 判据）：
 * ① 注册表十四项在位：12 个可播键 + 2 项明确静音（气泡消失 / 放大镜消失）；
 * ② 两项静音键经 `play` 为安全 no-op，底层池零调用；
 * ③ 未知键 / 缺资产路径静默 no-op，不抛异常，告警链路逐条记录；
 * ④ 假工厂捕获 maxStreams 实参，断言并发上限 4 被真实设置；
 * ⑤ 占位期预加载不触达底层池解码，逐条记占位告警。
 */
class InkSoundPoolTest {

    /** 告警记录桩：逐条留存消息与异常，供断言降级链路被触发（不触达 Android 日志）。 */
    private class RecordingSink : InkSoundPool.SfxWarningSink {
        val messages = mutableListOf<String>()
        val throwables = mutableListOf<Throwable?>()

        override fun onSfxWarning(message: String, throwable: Throwable?) {
            messages += message
            throwables += throwable
        }
    }

    /** 假池 spy：只记调用次数与命中键 / soundId，不发声。 */
    private class FakePool : InkSoundPool.SfxSoundPool {
        var loadCount = 0
        var playCount = 0
        val loadedKeys = mutableListOf<String>()
        val playedIds = mutableListOf<Int>()

        override fun load(assetKey: String): Int {
            loadCount++
            loadedKeys += assetKey
            return 100 + loadCount
        }

        override fun playSound(soundId: Int, volume: Float, priority: Int) {
            playCount++
            playedIds += soundId
        }
    }

    /** 假工厂：捕获创建池时的 maxStreams 实参，并留存创建出的假池供断言。 */
    private class FakeFactory : InkSoundPool.SfxPoolFactory {
        var capturedMaxStreams: Int? = null
        val pools = mutableListOf<FakePool>()

        override fun create(maxStreams: Int): InkSoundPool.SfxSoundPool {
            capturedMaxStreams = maxStreams
            val pool = FakePool()
            pools += pool
            return pool
        }
    }

    @After
    fun tearDown() {
        InkSoundPool.resetForTest()
    }

    @Test
    fun `注册表十四项齐全，十二可播键与两项静音标记在位`() {
        assertEquals(14, SfxAssetRegistry.ALL.size)
        assertEquals(
            SfxAssetKeys.ALL.toSet(),
            SfxAssetRegistry.ALL.map { it.assetKey }.toSet(),
        )
        assertEquals(12, SfxAssetKeys.PLAYABLE.size)
        assertEquals(2, SfxAssetKeys.SILENT.size)

        val silentEntries = SfxAssetRegistry.ALL.filter { it.silent }
        assertEquals(2, silentEntries.size)
        assertEquals(SfxAssetKeys.SILENT, silentEntries.map { it.assetKey })

        assertTrue(
            SfxAssetRegistry.entryFor(SfxAssetKeys.SFX_BUBBLE_DISMISS)!!.silent,
        )
        assertTrue(
            SfxAssetRegistry.entryFor(SfxAssetKeys.SFX_MAGNIFIER_DISMISS)!!.silent,
        )
        // 可播键逐条与切片-23:52 至 :63 preload 骨架映射对齐。
        assertEquals(
            SfxAssetKeys.PLAYABLE,
            SfxAssetRegistry.ALL.filterNot { it.silent }.map { it.assetKey },
        )
    }

    @Test
    fun `两项静音键经 play 调用为安全 no-op，底层池零调用`() {
        val factory = FakeFactory()
        val sink = RecordingSink()
        InkSoundPool.bindFactory(factory)
        InkSoundPool.bindWarningSink(sink)

        InkSoundPool.play(SfxAssetKeys.SFX_BUBBLE_DISMISS)
        InkSoundPool.play(SfxAssetKeys.SFX_MAGNIFIER_DISMISS)

        assertEquals("静音项不触达底层池播放", 0, factory.pools.first().playCount)
        assertEquals("静音项不产生降级告警", 0, sink.messages.size)
    }

    @Test
    fun `未知键 play 不抛异常并走静默降级`() {
        val sink = RecordingSink()
        InkSoundPool.bindWarningSink(sink)

        InkSoundPool.play("sfx.not_a_real_key")

        assertEquals(1, sink.messages.size)
        assertTrue(sink.messages[0].contains("未知资产键"))
        assertTrue(sink.throwables.all { it == null })
    }

    @Test
    fun `占位期缺资产 play 不抛异常，底层池零发声`() {
        val factory = FakeFactory()
        val sink = RecordingSink()
        InkSoundPool.bindFactory(factory)
        InkSoundPool.bindWarningSink(sink)

        for (key in SfxAssetKeys.PLAYABLE) {
            InkSoundPool.play(key)
        }

        assertEquals("占位 soundIds 为空，可播键不应发声", 0, factory.pools.first().playCount)
        assertTrue(sink.messages.any { it.contains("资产缺失") })
        assertTrue(sink.throwables.all { it == null })
    }

    @Test
    fun `假工厂以 maxStreams 四创建池，并发上限真实设置`() {
        val factory = FakeFactory()
        InkSoundPool.bindFactory(factory)

        assertEquals(InkSoundPool.MAX_STREAMS, factory.capturedMaxStreams)
        assertEquals(4, factory.capturedMaxStreams)
        assertEquals(1, factory.pools.size)
    }

    @Test
    fun `预加载占位期逐条记占位告警，不触达底层池解码`() {
        val factory = FakeFactory()
        val sink = RecordingSink()
        InkSoundPool.bindFactory(factory)
        InkSoundPool.bindWarningSink(sink)

        InkSoundPool.preload()

        assertEquals("占位条目不触达 load", 0, factory.pools.first().loadCount)
        assertEquals(12, sink.messages.size)
        assertTrue(sink.messages.all { it.contains("占位缺失") })
        assertTrue(sink.throwables.all { it == null })
    }
}
